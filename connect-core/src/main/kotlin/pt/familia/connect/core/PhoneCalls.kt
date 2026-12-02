package pt.familia.connect.core

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Chamada telefónica normal (GSM/VoLTE), tal como a interface simplificada precisa de a ver.
 * Quem a fornece é a app (ponte para o `CallManager` da Fossify); quem a mostra é o módulo de
 * interface. Nenhum dos dois conhece o outro.
 */
data class PhoneCallInfo(
    val name: String,
    val number: String,
    val photoUri: Uri?,
    val status: Status,
    /** Momento em que a chamada foi atendida (0 se ainda não foi). */
    val connectedAtMillis: Long,
    val speakerOn: Boolean,
    val micMuted: Boolean,
) {
    enum class Status { INCOMING, DIALING, ACTIVE, HOLDING, ENDED }
}

/** Controlo da chamada atual. As funções não fazem nada se não houver chamada. */
interface PhoneCallControl {
    fun current(): PhoneCallInfo?
    fun addListener(listener: () -> Unit)
    fun removeListener(listener: () -> Unit)
    fun accept()
    fun reject()
    fun hangUp()
    fun setSpeaker(on: Boolean)
    fun setMuted(muted: Boolean)

    /** Ecrã de chamada completo da Fossify (teclado, espera, conferência, escolha de áudio). */
    fun fullScreenIntent(context: Context): Intent
}

/** Registo das chamadas telefónicas (preenchido pela app) e do ecrã simplificado (pela interface). */
object PhoneCalls {
    @Volatile
    var control: PhoneCallControl? = null

    @Volatile
    private var screenFactory: ((Context) -> Intent)? = null

    fun registerScreen(factory: (Context) -> Intent) {
        screenFactory = factory
    }

    /** @return null se o módulo de interface simplificada não estiver incluído. */
    fun screenIntent(context: Context): Intent? = screenFactory?.invoke(context)
}
