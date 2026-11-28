package app.remaptv

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var lastKey: TextView
    private lateinit var mapEdit: EditText
    private lateinit var tvEdit: EditText
    private lateinit var powerBtn: Button

    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(64, 48, 64, 48)
        }

        fun label(text: String) = TextView(this).apply {
            this.text = text
            textSize = 18f
            setPadding(0, 16, 0, 8)
        }

        fun button(text: String, onClick: () -> Unit) = Button(this).apply {
            this.text = text
            setOnClickListener { onClick() }
        }

        root.addView(label("RemapTV: remapeia os botões do controle"))
        status = label("")
        root.addView(status)

        root.addView(button("1) Ativar o serviço de acessibilidade") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        root.addView(button("2) Permitir exibir sobre outros apps") {
            try {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                )
            } catch (e: Exception) {
                Toast.makeText(
                    this,
                    "Sem essa tela na TV. Use no computador: adb shell appops set $packageName SYSTEM_ALERT_WINDOW allow",
                    Toast.LENGTH_LONG
                ).show()
            }
        })

        lastKey = label("")
        root.addView(lastKey)

        root.addView(label("Mapeamento dos botões (uma linha por botão):"))
        mapEdit = EditText(this).apply {
            setText(Prefs.mapText(this@MainActivity))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 8
            textSize = 14f
        }
        root.addView(mapEdit)
        root.addView(button("Salvar mapeamento") {
            Prefs.setMapText(this, mapEdit.text.toString())
            Toast.makeText(this, "Salvo", Toast.LENGTH_SHORT).show()
        })

        root.addView(label("Ao ligar a TV:"))
        powerBtn = button("") {
            Prefs.setPowerOn(this, !Prefs.powerOn(this))
            refresh()
        }
        root.addView(powerBtn)

        root.addView(label("Pacote do app de TV ao vivo (padrão: ${Prefs.DEFAULT_TV_PKG}):"))
        tvEdit = EditText(this).apply {
            setText(Prefs.tvPkg(this@MainActivity))
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine(true)
        }
        root.addView(tvEdit)
        root.addView(button("Salvar pacote e testar abrir a TV agora") {
            Prefs.setTvPkg(this, tvEdit.text.toString())
            Actions.run(this, "tv")
        })

        val scroll = ScrollView(this)
        scroll.addView(root)
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        handler.post(tick)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    private fun serviceEnabled(): Boolean {
        val enabled = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.contains("$packageName/")
    }

    private fun refresh() {
        val svc = if (serviceEnabled()) "ATIVO" else "INATIVO (faça o passo 1)"
        val overlay = if (Settings.canDrawOverlays(this)) "permitido" else "não permitido (passo 2)"
        status.text = "Serviço: $svc\nExibir sobre outros apps: $overlay"
        lastKey.text = "Última tecla (aperte um botão do controle): ${Prefs.last(this)}"
        powerBtn.text = if (Prefs.powerOn(this)) "Abrir a TV ao ligar: LIGADO (tocar para desligar)"
        else "Abrir a TV ao ligar: DESLIGADO (tocar para ligar)"
    }
}
