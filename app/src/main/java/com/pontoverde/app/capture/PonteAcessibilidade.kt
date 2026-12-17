package com.pontoverde.app.capture

import android.content.ComponentName
import android.content.pm.PackageManager
import android.provider.Settings
import com.pontoverde.app.BuildConfig
import com.pontoverde.app.PontoVerdeApp

/**
 * Religamento do serviço de acessibilidade, com dois caminhos:
 *
 * 1. **Direto** — se o app recebeu `WRITE_SECURE_SETTINGS` por adb
 *    (`adb shell pm grant com.pontoverde.app android.permission.WRITE_SECURE_SETTINGS`),
 *    escreve nas configurações do sistema sem shell nenhum. É o caminho que
 *    funciona mesmo com o Shizuku parado.
 * 2. **Shizuku** — se estiver instalado e autorizado, usa o shell emprestado.
 *
 * O caminho direto existe porque no DeX o sistema chega a desligar a
 * acessibilidade inteira (`accessibility_enabled = 0`) quando um display é
 * removido; sem ele, o vigia acorda mas não tem como religar sozinho.
 */
object PonteAcessibilidade {

    private val servico = ComponentName(
        BuildConfig.APPLICATION_ID,
        LeitorDeOfertasService::class.java.name,
    ).flattenToString()

    /** O caminho direto está liberado neste aparelho? */
    fun diretoDisponivel(): Boolean = runCatching {
        PontoVerdeApp.instancia.checkSelfPermission(
            android.Manifest.permission.WRITE_SECURE_SETTINGS,
        ) == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    /**
     * Bloqueante: chamar fora da thread principal. Devolve uma frase para a
     * tela ou para o log do vigia.
     */
    fun religar(): String {
        religarDireto()?.let { return it }
        return PonteShizuku.religarAcessibilidade()
    }

    /** Devolve a frase de sucesso, ou nulo quando o caminho direto não dá. */
    private fun religarDireto(): String? = runCatching {
        val resolvedor = PontoVerdeApp.instancia.contentResolver
        val chave = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        val atual = Settings.Secure.getString(resolvedor, chave).orEmpty()
        val sem = atual.split(':').filter { it.isNotEmpty() && it != servico }
        // Tira e recoloca: só reescrever o mesmo valor não força o rebind.
        Settings.Secure.putString(resolvedor, chave, sem.joinToString(":"))
        Thread.sleep(400)
        Settings.Secure.putString(resolvedor, chave, (sem + servico).joinToString(":"))
        Settings.Secure.putInt(resolvedor, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        val novo = Settings.Secure.getString(resolvedor, chave).orEmpty()
        if (novo.contains(servico)) "acessibilidade religada (direto)" else null
    }.getOrNull()
}
