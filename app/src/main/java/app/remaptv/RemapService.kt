package app.remaptv

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Intercepta os botões do controle. Se o botão estiver no mapeamento, ele é consumido
 * e o app configurado é aberto. Os demais botões passam normalmente.
 */
class RemapService : AccessibilityService() {

    private val screenOnReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            PowerOn.trigger(applicationContext)
        }
    }

    private var receiverRegistered = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (!receiverRegistered) {
            registerReceiver(screenOnReceiver, IntentFilter(Intent.ACTION_SCREEN_ON))
            receiverRegistered = true
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        // Guarda a última tecla (menos setas, OK e voltar) para a tela de diagnóstico.
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && event.keyCode !in IGNORED_FOR_LEARNING) {
            Prefs.setLast(this, "keyCode=${event.keyCode}  scanCode=${event.scanCode}")
        }

        val map = Prefs.map(this)
        val target = map["scan:${event.scanCode}"] ?: map["key:${event.keyCode}"] ?: return false

        // Consome os dois eventos (descer e subir) e age só quando o botão é solto.
        if (event.action == KeyEvent.ACTION_UP) {
            Actions.run(this, target)
        }
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onDestroy() {
        if (receiverRegistered) {
            try {
                unregisterReceiver(screenOnReceiver)
            } catch (e: Exception) {
                // já removido
            }
            receiverRegistered = false
        }
        super.onDestroy()
    }

    companion object {
        private val IGNORED_FOR_LEARNING = setOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_BACK,
        )
    }
}
