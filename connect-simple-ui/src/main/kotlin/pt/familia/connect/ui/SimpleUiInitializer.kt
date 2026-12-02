package pt.familia.connect.ui

import android.content.Context
import android.content.Intent
import pt.familia.connect.core.ConnectServices
import pt.familia.connect.core.ModuleInitializer
import pt.familia.connect.core.PhoneCalls

/** Regista o ecrã principal, o ecrã de chamadas de vídeo recebidas e o ecrã de chamada de voz. */
class SimpleUiInitializer : ModuleInitializer() {
    override fun initialize(context: Context) {
        ConnectServices.registerHome { Intent(it, HomeActivity::class.java) }
        ConnectServices.registerIncomingPresenter(IncomingCallNotifier)
        PhoneCalls.registerScreen { PhoneCallActivity.intent(it) }
    }
}
