package pt.familia.connect.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import pt.familia.connect.core.PhoneCallInfo
import pt.familia.connect.core.PhoneCallInfo.Status
import pt.familia.connect.core.PhoneCalls

/**
 * Chamada telefónica normal no modo simplificado (Figma: "7 · Chamada de voz" / "M7").
 *
 * - A tocar: fotografia, "Ana está a ligar" e dois botões enormes, Rejeitar e Atender.
 * - A ligar / em chamada: estado com cronómetro, controlos grandes (Altifalante, Microfone,
 *   Mais baixo, Mais alto) e Desligar.
 * - "Teclado e mais opções" abre o ecrã completo da Fossify (teclado, espera, conferência).
 *
 * A chamada em si é sempre gerida pela Fossify (Telecom): este ecrã só mostra e envia ordens.
 */
class PhoneCallActivity : Activity() {

    private val main = Handler(Looper.getMainLooper())
    private val listener: () -> Unit = { render() }
    private lateinit var audio: AudioManager
    private var finishing = false

    private val ticker = object : Runnable {
        override fun run() {
            render()
            main.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val control = PhoneCalls.control ?: return finish()
        showOverLockScreen()
        volumeControlStream = AudioManager.STREAM_VOICE_CALL
        audio = getSystemService(AudioManager::class.java)
        setContentView(R.layout.connect_ui_call)

        findViewById<Button>(R.id.connect_ui_call_accept).setOnClickListener { control.accept() }
        findViewById<Button>(R.id.connect_ui_call_reject).setOnClickListener { control.reject() }
        findViewById<Button>(R.id.connect_ui_call_hangup).setOnClickListener { control.hangUp() }
        findViewById<Button>(R.id.connect_ui_call_speaker).setOnClickListener {
            control.current()?.let { control.setSpeaker(!it.speakerOn) }
        }
        findViewById<Button>(R.id.connect_ui_call_mic).setOnClickListener {
            control.current()?.let { control.setMuted(!it.micMuted) }
        }
        findViewById<Button>(R.id.connect_ui_call_vol_down).setOnClickListener { adjustVolume(AudioManager.ADJUST_LOWER) }
        findViewById<Button>(R.id.connect_ui_call_vol_up).setOnClickListener { adjustVolume(AudioManager.ADJUST_RAISE) }
        findViewById<TextView>(R.id.connect_ui_call_more).setOnClickListener {
            startActivity(control.fullScreenIntent(this))
        }
        control.addListener(listener)
        render()
    }

    /**
     * O ecrã é singleInstance: se uma chamada nova chegar enquanto ainda mostra "Chamada
     * terminada", o Android entrega-a aqui. Cancela o fecho e mostra a chamada nova.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        main.removeCallbacksAndMessages(null)
        finishing = false
        boundPhoto = null
        render()
        if (!isFinishing) main.post(ticker)
    }

    override fun onResume() {
        super.onResume()
        main.post(ticker)
    }

    override fun onPause() {
        main.removeCallbacks(ticker)
        super.onPause()
    }

    private fun render() {
        if (finishing) return
        val info = PhoneCalls.control?.current()
        if (info == null || info.status == Status.ENDED) {
            showEnded()
            return
        }
        bindCaller(info)
        val incoming = info.status == Status.INCOMING
        findViewById<View>(R.id.connect_ui_call_incoming).visibility = if (incoming) View.VISIBLE else View.GONE
        findViewById<View>(R.id.connect_ui_call_controls).visibility = if (incoming) View.GONE else View.VISIBLE

        val status = findViewById<TextView>(R.id.connect_ui_call_status)
        status.text = when (info.status) {
            Status.INCOMING -> getString(R.string.connect_ui_call_incoming)
            Status.DIALING -> getString(R.string.connect_ui_call_dialing)
            Status.HOLDING -> getString(R.string.connect_ui_call_holding)
            Status.ACTIVE -> getString(R.string.connect_ui_call_active, elapsed(info.connectedAtMillis))
            Status.ENDED -> getString(R.string.connect_ui_call_ended)
        }
        // Só o nome (ou número) no título, para nunca ficar cortado; o estado diz "Está a ligar".
        findViewById<TextView>(R.id.connect_ui_call_name).apply {
            text = info.name
            contentDescription = if (incoming) getString(R.string.connect_ui_call_incoming_title, info.name) else info.name
        }

        setToggle(findViewById(R.id.connect_ui_call_speaker), info.speakerOn)
        findViewById<Button>(R.id.connect_ui_call_mic).apply {
            setText(if (info.micMuted) R.string.connect_ui_call_mic_off else R.string.connect_ui_call_mic)
            setToggle(this, info.micMuted)
        }
    }

    private var boundPhoto: String? = null

    private fun bindCaller(info: PhoneCallInfo) {
        val key = info.photoUri?.toString() ?: "sem:${info.name}"
        if (key == boundPhoto) return
        boundPhoto = key
        val photo = findViewById<ImageView>(R.id.connect_ui_call_photo)
        clipToShape(photo.parent as? View)
        val initials = findViewById<TextView>(R.id.connect_ui_call_initials)
        initials.text = initialsOf(info.name)
        val bitmap = info.photoUri?.let { uri ->
            runCatching { contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } }.getOrNull()
        }
        if (bitmap != null) {
            photo.setImageBitmap(bitmap)
            photo.visibility = View.VISIBLE
            initials.visibility = View.GONE
        } else {
            photo.visibility = View.GONE
            initials.visibility = View.VISIBLE
        }
    }

    /** Ligado = fundo branco e texto escuro (Figma: "Altifalante" ligado). */
    private fun setToggle(button: Button, on: Boolean) {
        button.setBackgroundResource(if (on) R.drawable.connect_bg_controlo_ativo else R.drawable.connect_bg_controlo)
        val color = getColor(if (on) R.color.connect_texto else android.R.color.white)
        button.setTextColor(color)
        button.compoundDrawablesRelative.forEach { it?.setTint(color) }
    }

    private fun showEnded() {
        finishing = true
        findViewById<TextView>(R.id.connect_ui_call_status)?.setText(R.string.connect_ui_call_ended)
        findViewById<View>(R.id.connect_ui_call_incoming)?.visibility = View.GONE
        findViewById<View>(R.id.connect_ui_call_controls)?.visibility = View.GONE
        main.postDelayed({ finish() }, ENDED_DELAY_MS)
    }

    private fun elapsed(connectedAt: Long): String {
        if (connectedAt <= 0) return "00:00"
        val s = ((System.currentTimeMillis() - connectedAt) / 1000).coerceAtLeast(0)
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
    }

    private fun adjustVolume(direction: Int) {
        audio.adjustStreamVolume(AudioManager.STREAM_VOICE_CALL, direction, AudioManager.FLAG_SHOW_UI)
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    @Deprecated("Activity.onBackPressed")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        // Durante a chamada, "voltar" não esconde o ecrã: desliga-se no botão vermelho.
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        PhoneCalls.control?.removeListener(listener)
        super.onDestroy()
    }

    companion object {
        private const val ENDED_DELAY_MS = 1500L

        fun intent(context: Context): Intent =
            Intent(context, PhoneCallActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
    }
}
