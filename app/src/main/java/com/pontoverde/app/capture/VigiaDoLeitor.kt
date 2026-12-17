package com.pontoverde.app.capture

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.pontoverde.app.MainActivity
import com.pontoverde.app.PontoVerdeApp
import com.pontoverde.app.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Vigia do copiloto, em duas camadas:
 *
 * 1. **Notificação permanente** com a hora da última oferta lida e um cronômetro
 *    ("há 3 min"). O cronômetro é desenhado pelo próprio sistema a partir do
 *    horário gravado, então ele **continua contando mesmo se o Android matar o
 *    app** — a notificação fica na gaveta com o tempo certo.
 * 2. **Alarme** marcado para [LIMITE_MS] depois de cada leitura. Ele acorda o app
 *    (mesmo morto) e [VigiaRecebedor] aproveita para religar a acessibilidade
 *    quando o sistema desligou o serviço (troca de modo do DeX). Cada leitura
 *    nova remarca o alarme.
 *
 * Não há mais aviso sonoro: a notificação permanente já mostra há quanto tempo
 * o copiloto não lê nada.
 */
object VigiaDoLeitor {

    /** Depois de quanto tempo sem ler a oferta o leitor é dado como parado. */
    const val LIMITE_MS: Long = 10 * 60_000L

    val LIMITE_MINUTOS: Long get() = LIMITE_MS / 60_000L

    private const val TAG = "PontoVerde"
    private const val CANAL_ATIVO = "vigia_ativo"
    private const val ID_ATIVO = 101
    private const val PREFS = "vigia"
    private const val CHAVE_ULTIMA = "ultima"
    private const val PEDIDO_ALARME = 55
    private const val PEDIDO_ABRIR = 56
    private val HORA: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun podeNotificar(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun ultimaLeitura(context: Context): Long? =
        prefs(context).getLong(CHAVE_ULTIMA, 0L).takeIf { it > 0L }

    /** Chamado quando o serviço conecta e quando o copiloto é ligado. */
    fun ligar(context: Context) {
        criarCanais(context)
        atualizarAtiva(context)
        // Mesmo sem nenhuma leitura ainda, o alarme é armado: é ele que acorda
        // o app depois de o Android matar o processo (inclusive na troca de
        // modo do DeX). Antes, sem leitura, o alarme nunca era marcado.
        val ultima = ultimaLeitura(context)
        agendar(context, (ultima ?: System.currentTimeMillis()) + LIMITE_MS)
    }

    /** Remarca o próximo alarme depois de o recebedor acordar. */
    fun rearmar(context: Context) {
        agendar(context, System.currentTimeMillis() + LIMITE_MS)
    }

    /**
     * Chama o vigia logo depois de uma queda do serviço, sem esperar os
     * [LIMITE_MINUTOS] minutos. É o que dá ao recebedor a chance de religar a
     * acessibilidade enquanto o sistema ainda está com o componente na lista.
     */
    fun acordar(context: Context) {
        agendar(context, System.currentTimeMillis() + 30_000L)
    }

    /** Chamado a cada oferta lida: atualiza a notificação e remarca o alarme. */
    fun registrarLeitura(context: Context) {
        val agora = System.currentTimeMillis()
        prefs(context).edit().putLong(CHAVE_ULTIMA, agora).apply()
        atualizarAtiva(context)
        agendar(context, agora + LIMITE_MS)
    }

    /** Copiloto desligado ou serviço encerrado: a vigia não tem mais o que vigiar. */
    fun desligar(context: Context) {
        cancelarAlarme(context)
        gerenciador(context).cancel(ID_ATIVO)
    }

    private fun atualizarAtiva(context: Context) {
        if (!podeNotificar(context)) return
        criarCanais(context)
        val ultima = ultimaLeitura(context)
        val texto = if (ultima == null) {
            "Ainda não leu nenhuma oferta"
        } else {
            val hora = Instant.ofEpochMilli(ultima).atZone(ZoneId.systemDefault()).format(HORA)
            "Última oferta lida às $hora"
        }
        val construtor = Notification.Builder(context, CANAL_ATIVO)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Copiloto ativo")
            .setContentText(texto)
            .setContentIntent(abrirApp(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
        if (ultima != null) {
            // O cronômetro é do sistema: segue correndo mesmo sem o app vivo.
            construtor.setWhen(ultima).setShowWhen(true).setUsesChronometer(true)
        } else {
            construtor.setShowWhen(false)
        }
        gerenciador(context).notify(ID_ATIVO, construtor.build())
    }

    private fun criarCanais(context: Context) {
        val nm = gerenciador(context)
        // O canal do aviso de inatividade saiu na 0.2.7. O Android guarda os
        // canais antigos entre versões, então apaga o que sobrou na atualização.
        nm.deleteNotificationChannel("vigia_alerta")
        val ativo = NotificationChannel(
            CANAL_ATIVO,
            "Copiloto ativo",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Hora da última oferta lida, sempre visível"
            setShowBadge(false)
        }
        nm.createNotificationChannel(ativo)
    }

    private fun agendar(context: Context, quando: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        // Inexato de propósito: não pede SCHEDULE_EXACT_ALARM e fura o Doze,
        // que é justamente onde o app costuma ser congelado.
        val marcado = runCatching {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, alarme(context))
        }.isSuccess
        Log.i(TAG, "vigia: alarme em ${(quando - System.currentTimeMillis()) / 60_000L} min (marcado=$marcado)")
    }

    private fun cancelarAlarme(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(alarme(context))
    }

    private fun alarme(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            PEDIDO_ALARME,
            Intent(context, VigiaRecebedor::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun abrirApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            PEDIDO_ABRIR,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun gerenciador(context: Context) =
        context.getSystemService(NotificationManager::class.java)

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/**
 * Acorda para conferir a vigia. Recebe o alarme marcado em cada leitura e é a
 * única parte que ainda funciona depois de o Android matar o processo do app.
 *
 * Tenta religar o serviço de acessibilidade pelo Shizuku quando o processo
 * voltou mas o serviço continua fora do ar — é o que acontecia no DeX quando o
 * sistema matava o app na troca de modo.
 */
class VigiaRecebedor : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendente = goAsync()
        val app = context.applicationContext
        Thread {
            try {
                val cfg = PontoVerdeApp.instancia.prefs.estado.value
                if (cfg.capturaLigada && !EstadoLeitor.ativo.value) {
                    // Deixa o sistema terminar de religar sozinho, se for o caso.
                    Thread.sleep(2500)
                    if (!EstadoLeitor.ativo.value) {
                        val resultado = PonteAcessibilidade.religar()
                        Log.i(TAG, "vigia: serviço fora do ar; religar: $resultado")
                    }
                }
                VigiaDoLeitor.rearmar(app)
            } catch (t: Throwable) {
                Log.w(TAG, "vigia: falha ao conferir: ${t.message}")
                VigiaDoLeitor.rearmar(app)
            } finally {
                pendente.finish()
            }
        }.start()
    }

    private companion object {
        const val TAG = "PontoVerde"
    }
}
