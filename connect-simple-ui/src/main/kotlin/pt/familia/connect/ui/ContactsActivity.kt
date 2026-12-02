package pt.familia.connect.ui

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView
import pt.familia.connect.core.FamilyContact
import pt.familia.connect.core.FamilyContacts
import java.text.Normalizer
import java.util.concurrent.Executors

/**
 * Todos os contactos com número (Figma "M8"). Letra grande, pesquisa por nome sem acentos e um
 * botão Ligar em cada linha. Não altera a agenda: só lê.
 */
class ContactsActivity : Activity() {

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val adapter = RowAdapter()
    private var all: List<FamilyContact> = emptyList()
    private lateinit var emptyView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.connect_ui_contacts)
        emptyView = findViewById(R.id.connect_ui_contacts_empty)
        findViewById<ListView>(R.id.connect_ui_contacts_list).adapter = adapter
        findViewById<Button>(R.id.connect_ui_contacts_back).setOnClickListener { finish() }
        findViewById<EditText>(R.id.connect_ui_contacts_search).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = filter(s?.toString().orEmpty())
        })
    }

    override fun onResume() {
        super.onResume()
        io.execute {
            val list = FamilyContacts.allWithPhone(this)
            main.post {
                if (isDestroyed) return@post
                all = list
                filter(findViewById<EditText>(R.id.connect_ui_contacts_search).text.toString())
            }
        }
    }

    private fun filter(query: String) {
        val q = normalize(query)
        adapter.items = if (q.isEmpty()) all else all.filter { normalize(it.name).contains(q) || (it.phoneNumber ?: "").replace(" ", "").contains(q) }
        adapter.notifyDataSetChanged()
        emptyView.visibility = if (adapter.items.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        CallActions.onPermissionResult(this, requestCode, grantResults)
    }

    override fun onDestroy() {
        io.shutdown()
        super.onDestroy()
    }

    private inner class RowAdapter : BaseAdapter() {
        var items: List<FamilyContact> = emptyList()
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = items[position].contactId
        override fun isEnabled(position: Int) = false

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: LayoutInflater.from(parent.context).inflate(R.layout.connect_ui_contact_row, parent, false)
            val contact = items[position]
            view.findViewById<TextView>(R.id.connect_ui_row_name).text = contact.name
            bindAvatar(
                this@ContactsActivity, contact,
                view.findViewById<ImageView>(R.id.connect_ui_row_photo),
                view.findViewById(R.id.connect_ui_row_initials),
                (60 * resources.displayMetrics.density).toInt(),
            )
            view.findViewById<Button>(R.id.connect_ui_row_call).apply {
                contentDescription = getString(R.string.connect_ui_call_description, contact.name)
                setOnClickListener { CallActions.phoneCall(this@ContactsActivity, contact) }
            }
            return view
        }
    }

    private companion object {
        fun normalize(s: String): String =
            Normalizer.normalize(s.trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
    }
}
