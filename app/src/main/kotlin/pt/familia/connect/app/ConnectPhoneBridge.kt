package pt.familia.connect.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import org.fossify.phone.activities.CallActivity
import org.fossify.phone.extensions.getStateCompat
import org.fossify.phone.extensions.isConference
import org.fossify.phone.helpers.CallManager
import org.fossify.phone.helpers.CallManagerListener
import org.fossify.phone.helpers.getCallContact
import org.fossify.phone.models.AudioRoute
import pt.familia.connect.core.ConnectSettings
import pt.familia.connect.core.PhoneCallControl
import pt.familia.connect.core.PhoneCallInfo
import pt.familia.connect.core.PhoneCalls
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Fossify Connect: ponte entre o `CallManager` da Fossify e o ecrã de chamada simplificado.
 *
 * Ficheiro exclusivo do fork (não existe no upstream). A única ligação ao código original é
 * `CallActivity.getStartIntent`, que pergunta aqui se deve abrir o ecrã simplificado.
 * O ecrã simplificado só é usado quando o modo simplificado está ligado e há **uma** chamada
 * normal. Conferências e chamadas em espera vão sempre para o ecrã completo da Fossify.
 */
object ConnectPhoneBridge : PhoneCallControl {

    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private var contactFor: Call? = null
    private var contactName = ""
    private var contactPhoto: Uri? = null

    private val fossifyListener = object : CallManagerListener {
        override fun onStateChanged() = notifyListeners()
        override fun onAudioStateChanged(audioState: AudioRoute) = notifyListeners()
        override fun onPrimaryCallChanged(call: Call) = notifyListeners()
    }

    @Volatile
    private var installed = false

    fun install() {
        if (installed) return
        installed = true
        PhoneCalls.control = this
        CallManager.addListener(fossifyListener)
    }

    /** @return o ecrã simplificado, ou null para manter o ecrã da Fossify. */
    /** No modo simplificado, a chamada recebida abre o ecrã inteiro mesmo com o aparelho desbloqueado. */
    fun wantsFullScreen(context: Context): Boolean =
        ConnectSettings.isSimpleModeEnabled(context) && PhoneCalls.screenIntent(context) != null

    fun simpleCallScreenIntent(context: Context): Intent? {
        install()
        if (!ConnectSettings.isSimpleModeEnabled(context)) return null
        val call = CallManager.getPrimaryCall() ?: return null
        if (call.isConference() || CallManager.getCallStates().size > 1) return null
        loadContact(context)
        return PhoneCalls.screenIntent(context)
    }

    override fun current(): PhoneCallInfo? {
        val call = CallManager.getPrimaryCall() ?: return null
        val status = when (call.getStateCompat()) {
            Call.STATE_RINGING -> PhoneCallInfo.Status.INCOMING
            Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_SELECT_PHONE_ACCOUNT, Call.STATE_NEW -> PhoneCallInfo.Status.DIALING
            Call.STATE_ACTIVE -> PhoneCallInfo.Status.ACTIVE
            Call.STATE_HOLDING -> PhoneCallInfo.Status.HOLDING
            else -> PhoneCallInfo.Status.ENDED
        }
        val handleNumber = runCatching { call.details?.handle?.schemeSpecificPart }.getOrNull().orEmpty()
        @Suppress("DEPRECATION") // a Fossify usa a mesma API
        val audio = CallManager.inCallService?.callAudioState
        return PhoneCallInfo(
            name = contactName.takeIf { contactFor == call && it.isNotBlank() } ?: handleNumber,
            number = handleNumber,
            photoUri = contactPhoto.takeIf { contactFor == call },
            status = status,
            connectedAtMillis = call.details?.connectTimeMillis ?: 0L,
            speakerOn = CallManager.getCallAudioRoute() == AudioRoute.SPEAKER,
            micMuted = audio?.isMuted == true,
        )
    }

    /** O nome e a fotografia vêm da agenda (pesquisa em segundo plano da Fossify). */
    fun loadContact(context: Context) {
        val call = CallManager.getPrimaryCall() ?: return
        if (contactFor == call) return
        getCallContact(context.applicationContext, call) { contact ->
            main.post {
                contactFor = call
                contactName = contact.name
                contactPhoto = contact.photoUri.takeIf { it.isNotBlank() }?.let(Uri::parse)
                notifyListeners()
            }
        }
    }

    override fun addListener(listener: () -> Unit) {
        listeners += listener
    }

    override fun removeListener(listener: () -> Unit) {
        listeners -= listener
    }

    override fun accept() = CallManager.accept()
    override fun reject() = CallManager.reject()
    override fun hangUp() = CallManager.reject() // a Fossify usa reject() para recusar ou desligar

    override fun setSpeaker(on: Boolean) {
        CallManager.setAudioRoute(
            if (on) android.telecom.CallAudioState.ROUTE_SPEAKER else android.telecom.CallAudioState.ROUTE_WIRED_OR_EARPIECE
        )
    }

    override fun setMuted(muted: Boolean) {
        CallManager.inCallService?.setMuted(muted)
        notifyListeners()
    }

    override fun fullScreenIntent(context: Context): Intent = CallActivity.getFossifyStartIntent(context)

    private fun notifyListeners() {
        main.post { listeners.forEach { it() } }
    }
}
