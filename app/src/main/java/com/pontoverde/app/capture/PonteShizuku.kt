package com.pontoverde.app.capture

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import com.pontoverde.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku

/**
 * Ponte opcional com o Shizuku.
 *
 * O Shizuku empresta um shell (uid 2000) para o app. Aqui ele serve só para
 * uma coisa: religar o serviço de acessibilidade sem obrigar o usuário a
 * passar pelas configurações do sistema.
 *
 * Regra de ouro: isto é opcional. Sem o Shizuku instalado, parado ou sem
 * autorização, o app tem que continuar funcionando exatamente como antes —
 * por isso tudo é `runCatching` e o estado é lido a cada chamada.
 */
object PonteShizuku {

    const val PACOTE_SHIZUKU = "moe.shizuku.privileged.api"
    const val PEDIDO_PERMISSAO = 4242

    /** Muda quando o estado pode ter mudado; a tela de dev observa isto. */
    val versao = MutableStateFlow(0)

    private val servico = ComponentName(
        BuildConfig.APPLICATION_ID,
        LeitorDeOfertasService::class.java.name,
    ).flattenToString()

    private var registrado = false

    /** Registra os ouvintes uma vez. Pode ser chamado sem Shizuku instalado. */
    fun iniciar() {
        if (registrado) return
        registrado = true
        runCatching {
            Shizuku.addRequestPermissionResultListener { _, _ -> versao.value++ }
            Shizuku.addBinderReceivedListener { versao.value++ }
            Shizuku.addBinderDeadListener { versao.value++ }
        }
    }

    fun instalado(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(PACOTE_SHIZUKU, 0)
        true
    }.getOrDefault(false)

    /** Serviço do Shizuku está de pé e o binder respondeu. */
    fun vivo(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun autorizado(): Boolean = vivo() && runCatching {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun pedirPermissao() {
        if (!vivo()) return
        runCatching { Shizuku.requestPermission(PEDIDO_PERMISSAO) }
    }

    /** Texto curto para o resumo da seção na tela de dev. */
    fun resumo(context: Context): String = when {
        !instalado(context) -> "não instalado"
        !vivo() -> "instalado, serviço parado"
        !autorizado() -> "rodando, sem permissão"
        else -> "rodando e autorizado"
    }

    /**
     * Força o sistema a religar o serviço de acessibilidade do Ponto Verde.
     *
     * Não basta acrescentar o serviço à lista: quando o Android mata o processo
     * no DeX, o serviço fica "enabled" mas sem binding, e reescrever o mesmo
     * valor não faz o sistema religar. Por isso tira e recoloca o componente,
     * preservando os outros serviços que o usuário tenha ligado.
     *
     * Bloqueante: chamar fora da thread principal. Devolve uma frase para a tela.
     */
    fun religarAcessibilidade(): String {
        if (!autorizado()) return "sem permissão do Shizuku"

        val comando = """
            atual=${'$'}(settings get secure enabled_accessibility_services)
            if [ "${'$'}atual" = "null" ]; then atual=""; fi
            sem=${'$'}(echo "${'$'}atual" | sed "s#:$servico##g; s#$servico:##g; s#^$servico${'$'}##")
            settings put secure enabled_accessibility_services "${'$'}sem"
            sleep 0.4
            if [ -z "${'$'}sem" ]; then novo="$servico"; else novo="${'$'}sem:$servico"; fi
            settings put secure enabled_accessibility_services "${'$'}novo"
            settings put secure accessibility_enabled 1
            settings get secure enabled_accessibility_services
        """.trimIndent()

        return runCatching {
            // A api pública 13.1.5 não expõe newProcess; o AIDL do Shizuku
            // expõe. É o mesmo caminho que o Shizuku usa para o rish.
            val remoto = IShizukuService.Stub.asInterface(Shizuku.getBinder())
            val processo = remoto.newProcess(arrayOf("sh", "-c", comando), null, null)
            val saida = ParcelFileDescriptor.AutoCloseInputStream(processo.inputStream)
                .bufferedReader().use { it.readText() }.trim()
            val erro = ParcelFileDescriptor.AutoCloseInputStream(processo.errorStream)
                .bufferedReader().use { it.readText() }.trim()
            val codigo = processo.waitFor()
            versao.value++
            when {
                codigo != 0 -> "falhou (código $codigo): ${erro.ifBlank { saida }}"
                saida.contains(servico) -> "acessibilidade religada"
                else -> "o comando rodou, mas o sistema não listou o serviço: $saida"
            }
        }.getOrElse { t ->
            "erro: ${t.message ?: t.javaClass.simpleName}"
        }
    }
}
