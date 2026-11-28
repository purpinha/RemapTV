package app.remaptv

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var fixRow: LinearLayout
    private lateinit var list: LinearLayout
    private lateinit var powerBtn: Button
    private lateinit var tvAppBtn: Button
    private lateinit var lastKey: TextView

    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            refreshStatus()
            handler.postDelayed(this, 1000)
        }
    }

    private var captureDialog: AlertDialog? = null
    private val capturePoll = object : Runnable {
        override fun run() {
            val r = Capture.result
            if (r != null) {
                Capture.result = null
                captureDialog?.dismiss()
                onCaptured(r.first, r.second)
            } else if (captureDialog?.isShowing == true) {
                handler.postDelayed(this, 150)
            }
        }
    }

    private val apps: List<AppInfo> by lazy { loadApps() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(48), dp(24), dp(48), dp(24))
        }

        root.addView(text("RemapTV", 28f, bold = true))
        status = text("", 16f)
        root.addView(status)
        fixRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(fixRow)

        root.addView(section("Botões remapeados"))
        root.addView(text("Selecione um botão da lista para mudar a ação ou voltar ao normal.", 14f, dim = true))
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(list)
        root.addView(button("+  Adicionar botão") { startCapture() })

        root.addView(section("Ao ligar a TV"))
        powerBtn = button("") {
            Prefs.setPowerOn(this, !Prefs.powerOn(this))
            refreshPower()
        }
        root.addView(powerBtn)
        tvAppBtn = button("") {
            pickApp("App de TV ao vivo") { pkg ->
                Prefs.setTvPkg(this, pkg)
                refreshPower()
            }
        }
        root.addView(tvAppBtn)
        root.addView(button("Testar: abrir a TV ao vivo agora") { Actions.run(this, "tv") })

        root.addView(section("Diagnóstico"))
        lastKey = text("", 14f, dim = true)
        root.addView(lastKey)

        val scroll = ScrollView(this)
        scroll.addView(root)
        setContentView(scroll)

        refreshList()
        refreshPower()
    }

    override fun onResume() {
        super.onResume()
        handler.post(tick)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    override fun onDestroy() {
        Capture.stop()
        super.onDestroy()
    }

    // ---------- Captura de botão ----------

    private fun startCapture() {
        if (!serviceEnabled()) {
            toast("Ative o serviço de acessibilidade primeiro.")
            return
        }
        Capture.start()
        captureDialog = dialog()
            .setTitle("Aperte o botão do controle")
            .setMessage("Aperte agora o botão que você quer mudar (por exemplo: TV, TCL Home, TCL Channel, Perfil).\n\nSetas, OK, Voltar, Home, volume e liga/desliga não podem ser mudados.")
            .setNegativeButton("Cancelar", null)
            .setOnDismissListener { Capture.stop() }
            .show()
        handler.post(capturePoll)
    }

    private fun onCaptured(scan: Int, key: Int) {
        val existing = Prefs.find(this, scan, key)
        if (existing != null) {
            editMapping(existing)
            return
        }
        val name = KeyNames.name(scan, key)
        chooseAction(name) { target ->
            Prefs.upsert(this, Mapping(scan, key, name, target))
            refreshList()
            toast("$name: ${describe(target)}")
        }
    }

    // ---------- Lista ----------

    private fun refreshList() {
        list.removeAllViews()
        val items = Prefs.mappings(this).sortedBy { it.name }
        if (items.isEmpty()) {
            list.addView(text("Nenhum botão remapeado ainda.", 16f, dim = true))
        }
        for (m in items) {
            list.addView(button("${m.name}   →   ${describe(m.target)}", left = true) { editMapping(m) })
        }
    }

    private fun editMapping(m: Mapping) {
        dialog()
            .setTitle(m.name)
            .setItems(arrayOf("Mudar a ação", "Renomear", "Remover (o botão volta ao normal)")) { _, which ->
                when (which) {
                    0 -> chooseAction(m.name) { t ->
                        Prefs.upsert(this, m.copy(target = t))
                        refreshList()
                    }
                    1 -> rename(m)
                    2 -> {
                        Prefs.remove(this, m)
                        refreshList()
                    }
                }
            }
            .setNegativeButton("Fechar", null)
            .show()
    }

    private fun rename(m: Mapping) {
        val input = EditText(this).apply {
            setText(m.name)
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT
        }
        dialog()
            .setTitle("Nome do botão")
            .setView(input)
            .setPositiveButton("Salvar") { _, _ ->
                val n = input.text.toString().trim()
                if (n.isNotEmpty()) {
                    Prefs.upsert(this, m.copy(name = n))
                    refreshList()
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ---------- Escolha da ação ----------

    private fun chooseAction(title: String, onPick: (String) -> Unit) {
        val labels = arrayOf(
            "Abrir um app…",
            "Abrir a TV ao vivo (${appLabel(Prefs.tvPkg(this))})",
            "Abrir as Configurações",
            "Não fazer nada",
        )
        dialog()
            .setTitle("O que o botão \"$title\" deve fazer?")
            .setItems(labels) { _, which ->
                when (which) {
                    0 -> pickApp("Escolha o app") { pkg -> onPick("pkg:$pkg") }
                    1 -> onPick("tv")
                    2 -> onPick("settings")
                    3 -> onPick("none")
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun describe(target: String): String = when {
        target == "tv" -> "TV ao vivo"
        target == "settings" -> "Configurações"
        target == "none" -> "não faz nada"
        target.startsWith("pkg:") -> appLabel(target.removePrefix("pkg:"))
        else -> target
    }

    // ---------- Seletor de apps com ícones ----------

    data class AppInfo(val pkg: String, val label: String, val icon: Drawable?)

    private fun loadApps(): List<AppInfo> {
        val pm = packageManager
        val seen = HashSet<String>()
        val out = ArrayList<AppInfo>()
        for (cat in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(cat)
            for (ri in pm.queryIntentActivities(intent, 0)) {
                val pkg = ri.activityInfo.packageName
                if (pkg == packageName || !seen.add(pkg)) continue
                val icon = try {
                    ri.loadIcon(pm)
                } catch (e: Exception) {
                    null
                }
                out.add(AppInfo(pkg, ri.loadLabel(pm).toString(), icon))
            }
        }
        return out.sortedBy { it.label.lowercase() }
    }

    private fun appLabel(pkg: String): String =
        apps.firstOrNull { it.pkg == pkg }?.label ?: try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) {
            pkg
        }

    private fun pickApp(title: String, onPick: (String) -> Unit) {
        val size = dp(40)
        val adapter = object : BaseAdapter() {
            override fun getCount() = apps.size
            override fun getItem(position: Int) = apps[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
                val a = apps[position]
                val tv = (convertView as? TextView) ?: TextView(this@MainActivity).apply {
                    setPadding(dp(16), dp(10), dp(16), dp(10))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                    gravity = Gravity.CENTER_VERTICAL
                    compoundDrawablePadding = dp(16)
                }
                tv.text = a.label
                a.icon?.mutate()?.setBounds(0, 0, size, size)
                tv.setCompoundDrawables(a.icon, null, null, null)
                return tv
            }
        }
        dialog()
            .setTitle(title)
            .setAdapter(adapter) { _, which -> onPick(apps[which].pkg) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ---------- Status ----------

    private fun serviceEnabled(): Boolean {
        val enabled = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.contains("$packageName/")
    }

    private var lastFixState = ""

    private fun refreshStatus() {
        val svc = serviceEnabled()
        val overlay = Settings.canDrawOverlays(this)
        status.text = if (svc && overlay) "✓ Tudo pronto: o app está funcionando."
        else "⚠ Falta configurar: " + listOfNotNull(
            if (!svc) "serviço de acessibilidade" else null,
            if (!overlay) "exibir sobre outros apps" else null,
        ).joinToString(" e ")
        status.setTextColor(if (svc && overlay) Color.rgb(120, 220, 140) else Color.rgb(255, 190, 90))

        val state = "$svc/$overlay"
        if (state != lastFixState) {
            lastFixState = state
            fixRow.removeAllViews()
            if (!svc) fixRow.addView(button("Ativar acessibilidade") {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            })
            if (!overlay) fixRow.addView(button("Permitir exibir sobre apps") {
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                } catch (e: Exception) {
                    toast("Use no computador: adb shell appops set $packageName SYSTEM_ALERT_WINDOW allow")
                }
            })
        }
        lastKey.text = "Última tecla lida: ${Prefs.last(this)}"
    }

    private fun refreshPower() {
        powerBtn.text = if (Prefs.powerOn(this)) "Abrir a TV ao vivo ao ligar:  LIGADO"
        else "Abrir a TV ao vivo ao ligar:  DESLIGADO"
        tvAppBtn.text = "App de TV ao vivo:  ${appLabel(Prefs.tvPkg(this))}  (trocar)"
    }

    // ---------- Pequenos construtores de tela ----------

    private fun dialog() = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun text(s: String, size: Float, bold: Boolean = false, dim: Boolean = false) = TextView(this).apply {
        text = s
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        if (dim) alpha = 0.7f
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun section(s: String) = text(s, 20f, bold = true).apply { setPadding(0, dp(24), 0, dp(6)) }

    private fun button(s: String, left: Boolean = false, onClick: () -> Unit) = Button(this).apply {
        text = s
        isAllCaps = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        if (left) gravity = Gravity.START or Gravity.CENTER_VERTICAL
        setOnClickListener { onClick() }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}
