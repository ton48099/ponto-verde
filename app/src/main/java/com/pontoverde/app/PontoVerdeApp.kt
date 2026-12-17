package com.pontoverde.app

import android.app.Application
import com.pontoverde.app.capture.LogTreino
import com.pontoverde.app.capture.PonteShizuku
import com.pontoverde.app.capture.TelaPretaOverlay
import com.pontoverde.app.data.Preferencias
import com.pontoverde.app.data.Repositorio

class PontoVerdeApp : Application() {

    lateinit var prefs: Preferencias
        private set
    lateinit var repositorio: Repositorio
        private set

    override fun onCreate() {
        super.onCreate()
        instancia = this
        prefs = Preferencias(this)
        repositorio = Repositorio(this)
        if (BuildConfig.MODO_PRESENTE) {
            // A versão de presente não guarda log de treino: desliga as chaves
            // antigas e apaga o que tiver sobrado de uma instalação de teste.
            prefs.atualizar { it.copy(registrarLog = false, salvarTexto = false) }
            Thread { LogTreino.limpar(this) }.start()
        }
        // A tela preta pertence ao processo, não à tela do app: assim ela volta
        // ligada depois de um fechamento e vale com o app aberto no Smart Connect.
        TelaPretaOverlay.iniciar(this)
        // Opcional: só registra ouvintes; sem Shizuku instalado não faz nada.
        PonteShizuku.iniciar()
    }

    companion object {
        lateinit var instancia: PontoVerdeApp
            private set
    }
}
