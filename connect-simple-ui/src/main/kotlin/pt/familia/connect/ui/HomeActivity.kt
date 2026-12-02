package pt.familia.connect.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.net.Uri
import android.provider.CallLog
import android.provider.Settings
import android.telecom.TelecomManager
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.GridView
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import pt.familia.connect.core.FamilyContact
import pt.familia.connect.core.FamilyContacts
import java.util.concurrent.Executors

/**
 * Ecrã inicial (Figma: "1 · Início").
 *
 * - Relógio e data grandes no topo. Um toque longo de 3 segundos no relógio ou na roda dentada
 *   (canto de baixo) abre a configuração do cuidador; um toque curto na roda explica como.
 * - Barra de baixo: "Todos os contactos", com letra grande e Ligar em cada linha.
 * - Aviso de chamada perdida de um familiar, com "Ligar de volta".
 * - Um cartão por familiar (favoritos da agenda), com Ligar e Vídeo diretos: um toque e a
 *   chamada começa. Não há ecrã intermédio.
 * - Telemóvel: uma coluna de cartões, a deslizar. Tablet: 2 a 5 colunas, conforme a largura.
 */
class HomeActivity : Activity() {

    private lateinit var grid: GridView
    private lateinit var empty: View
    private lateinit var banner: Button
    private lateinit var missedBox: View
    private val adapter = FamilyAdapter()
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    /** Pede as permissões uma só vez: pedir em cada onResume entra em ciclo se forem recusadas. */
    private var askedPermissions = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.connect_ui_home)
        grid = findViewById(R.id.connect_ui_home_grid)
        empty = findViewById(R.id.connect_ui_home_empty)
        banner = findViewById(R.id.connect_ui_home_banner)
        missedBox = findViewById(R.id.connect_ui_home_missed)
        grid.adapter = adapter
        askedPermissions = savedInstanceState?.getBoolean(STATE_ASKED) ?: false
        setupCaregiverGesture(findViewById(R.id.connect_ui_home_clock), showHint = false)
        setupCaregiverGesture(findViewById(R.id.connect_ui_home_settings), showHint = true)
        findViewById<Button>(R.id.connect_ui_home_contacts).setOnClickListener {
            startActivity(Intent(this, ContactsActivity::class.java))
        }
        // Data na língua do aparelho ("quarta-feira, 2 de dezembro" / "Wednesday, December 2").
        val datePattern = DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "EEEEdMMMM")
        findViewById<android.widget.TextClock>(R.id.connect_ui_home_date).apply {
            format12Hour = datePattern
            format24Hour = datePattern
        }
        findViewById<Button>(R.id.connect_ui_home_setup).setOnClickListener {
            if (FamilyContacts.canRead(this)) startActivity(Intent(this, CaregiverActivity::class.java))
            else askContactsPermission()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_ASKED, askedPermissions)
    }

    private fun missingPermissions() = listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG)
        .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

    /**
     * Pede os contactos. Se já foram recusados com "não perguntar outra vez", o Android não mostra
     * a janela: abre-se a página da app nas Definições, onde o cuidador liga as permissões.
     */
    private fun askContactsPermission() {
        val missing = missingPermissions()
        val blocked = askedPermissions && missing.none { shouldShowRequestPermissionRationale(it) }
        if (missing.isEmpty()) return
        if (blocked) {
            Toast.makeText(this, R.string.connect_ui_home_allow_settings, Toast.LENGTH_LONG).show()
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } else {
            askedPermissions = true
            requestPermissions(missing.toTypedArray(), REQ_PERMISSIONS)
        }
    }

    override fun onResume() {
        super.onResume()
        grid.numColumns = columnsFor(resources.configuration.screenWidthDp, isTablet())
        if (!askedPermissions && missingPermissions().isNotEmpty()) askContactsPermission()
        updateDialerBanner()
        reload()
    }

    private fun reload() {
        io.execute {
            val family = FamilyContacts.favorites(this)
            val missed = MissedCalls.latest(this, family)
            main.post {
                if (isDestroyed) return@post
                adapter.items = family
                adapter.notifyDataSetChanged()
                // A altura da grelha só é conhecida depois do primeiro layout: volta a medir os cartões.
                if (isTablet()) grid.post { adapter.notifyDataSetChanged() }
                empty.visibility = if (family.isEmpty()) View.VISIBLE else View.GONE
                // Sem permissão, a lista vem vazia por outra razão: diz-se qual e como resolver.
                val canRead = FamilyContacts.canRead(this)
                findViewById<TextView>(R.id.connect_ui_home_empty_text).setText(
                    if (canRead) R.string.connect_ui_home_empty else R.string.connect_ui_home_no_permission,
                )
                findViewById<Button>(R.id.connect_ui_home_setup).setText(
                    if (canRead) R.string.connect_ui_home_setup else R.string.connect_ui_home_allow,
                )
                showMissed(missed)
            }
        }
    }

    private fun showMissed(missed: MissedCalls.Missed?) {
        if (missed == null) {
            missedBox.visibility = View.GONE
            return
        }
        missedBox.visibility = View.VISIBLE
        findViewById<TextView>(R.id.connect_ui_home_missed_title).text =
            getString(R.string.connect_ui_missed_title, missed.contact.name)
        val time = DateFormat.getTimeFormat(this).format(missed.timeMillis)
        findViewById<TextView>(R.id.connect_ui_home_missed_when).text = getString(
            if (MissedCalls.isToday(missed.timeMillis)) R.string.connect_ui_missed_today else R.string.connect_ui_missed_yesterday,
            time,
        )
        findViewById<Button>(R.id.connect_ui_home_missed_call).apply {
            contentDescription = getString(R.string.connect_ui_call_description, missed.contact.name)
            setOnClickListener { CallActions.phoneCall(this@HomeActivity, missed.contact) }
        }
    }

    /** Sem ser o telefone predefinido, a app não recebe chamadas. O aviso é um botão grande. */
    private fun updateDialerBanner() {
        val telecom = getSystemService(TelecomManager::class.java)
        val isDefault = telecom?.defaultDialerPackage == packageName
        banner.visibility = if (isDefault) View.GONE else View.VISIBLE
        banner.setOnClickListener {
            val request = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_DIALER)
            } else {
                Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
                    .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName)
            }
            startActivityForResult(request, REQ_DIALER)
        }
    }

    /**
     * Toque longo de 3 segundos: evita que o idoso entre na configuração por engano. Na roda
     * dentada, um toque curto mostra como se faz, para o cuidador nunca ficar sem saber.
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun setupCaregiverGesture(view: View, showHint: Boolean) {
        var opened = false
        val open = Runnable {
            opened = true
            startActivity(Intent(this, CaregiverActivity::class.java))
        }
        view.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    opened = false
                    v.isPressed = true
                    v.postDelayed(open, CAREGIVER_HOLD_MS)
                }
                MotionEvent.ACTION_UP -> {
                    v.isPressed = false
                    v.removeCallbacks(open)
                    if (showHint && !opened) Toast.makeText(this, R.string.connect_ui_home_settings_hint, Toast.LENGTH_LONG).show()
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    v.removeCallbacks(open)
                }
            }
            true
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        CallActions.onPermissionResult(this, requestCode, grantResults)
        if (requestCode == REQ_PERMISSIONS) reload()
    }

    @Deprecated("Activity.onBackPressed")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        // Este é o ecrã principal: "voltar" não faz sair para um sítio desconhecido.
    }

    override fun onDestroy() {
        io.shutdown()
        super.onDestroy()
    }

    private fun isTablet() = resources.getBoolean(R.bool.connect_ui_tablet)

    /** Altura da fotografia no tablet: até 3/4 da largura da coluna, sem ultrapassar o espaço livre. */
    private fun tabletPhotoHeight(columnWidth: Int): Int {
        val d = resources.displayMetrics.density
        val gridHeight = if (grid.height > 0) grid.height else (resources.displayMetrics.heightPixels * 0.62f).toInt()
        // nome (~76 dp) + 2 botões (96 dp cada) + espaços (12 + 16 dp) + margens da grelha (8 + 40 dp)
        val fixed = ((76 + 96 * 2 + 12 + 16 + 8 + 40) * d).toInt()
        val minPhoto = (120 * d).toInt()
        return (gridHeight - fixed).coerceIn(minPhoto, maxOf(minPhoto, (columnWidth * 0.75).toInt()))
    }

    private inner class FamilyAdapter : BaseAdapter() {
        var items: List<FamilyContact> = emptyList()

        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = items[position].contactId
        override fun isEnabled(position: Int) = false // os toques vão para os botões, não para o cartão

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(parent.context).inflate(R.layout.connect_ui_tile, parent, false)
            val contact = items[position]
            // Largura do ecrã e não do pai: na primeira medição, o pai ainda pode ter largura 0.
            val size = resources.displayMetrics.widthPixels / maxOf(grid.numColumns, 1)
            // Tablet: a fotografia acompanha a largura da coluna, mas o cartão inteiro (fotografia,
            // nome e dois botões) tem de caber na altura da grelha. Telemóvel: círculo fixo de 112 dp.
            if (isTablet()) view.findViewById<View>(R.id.connect_ui_tile_frame).layoutParams.height = tabletPhotoHeight(size)
            view.findViewById<TextView>(R.id.connect_ui_tile_name).text = contact.name
            bindAvatar(
                this@HomeActivity, contact,
                view.findViewById<ImageView>(R.id.connect_ui_tile_photo),
                view.findViewById(R.id.connect_ui_tile_initials), size,
            )
            view.findViewById<Button>(R.id.connect_ui_tile_call).apply {
                val hasNumber = !contact.phoneNumber.isNullOrBlank()
                visibility = if (hasNumber) View.VISIBLE else View.GONE
                contentDescription = getString(R.string.connect_ui_call_description, contact.name)
                setOnClickListener { CallActions.phoneCall(this@HomeActivity, contact) }
            }
            view.findViewById<Button>(R.id.connect_ui_tile_video).apply {
                // Sem vídeo configurado, o botão fica visível mas esbatido: o cuidador sabe o que falta.
                alpha = if (CallActions.hasVideo(this@HomeActivity, contact)) 1f else 0.35f
                contentDescription = getString(R.string.connect_ui_video_description, contact.name)
                setOnClickListener { CallActions.videoCall(this@HomeActivity, contact) }
            }
            return view
        }
    }

    companion object {
        private const val REQ_PERMISSIONS = 61
        private const val REQ_DIALER = 62
        private const val CAREGIVER_HOLD_MS = 3000L
        private const val STATE_ASKED = "asked_permissions"

        /**
         * Telemóvel (Figma "M1"): 1 coluna ao alto e 2 deitado.
         * Tablet (Figma "1"): uma coluna por cada ~300 dp, ou seja 4 num tablet de 10″ deitado e até 5 em 15″.
         */
        internal fun columnsFor(widthDp: Int, tablet: Boolean) =
            if (tablet) (widthDp / 300).coerceIn(2, 5) else if (widthDp >= 600) 2 else 1

        /** Fossify Phone completa (histórico, marcador, definições), através do filtro que a MainActivity já tem. */
        internal fun fullPhoneIntent(activity: Activity): Intent =
            Intent(Intent.ACTION_VIEW)
                .setType(CallLog.Calls.CONTENT_TYPE) // "vnd.android.cursor.dir/calls"
                .setPackage(activity.packageName)
    }
}
