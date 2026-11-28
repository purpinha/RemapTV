package app.remaptv

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/** Modo "aperte um botão": a tela do app liga e o serviço entrega a próxima tecla. */
object Capture {
    @Volatile var until = 0L
    @Volatile var result: Pair<Int, Int>? = null // (scan, key)
    @Volatile var consumingUpFor = -1

    fun start() {
        result = null
        until = SystemClock.elapsedRealtime() + 30_000L
    }

    fun stop() {
        until = 0L
    }

    val active get() = SystemClock.elapsedRealtime() < until
}

/**
 * Intercepta os botões do controle. Se o botão estiver mapeado, ele é consumido
 * e a ação configurada é executada. Os demais botões passam normalmente.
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
        val learnable = event.keyCode !in NOT_LEARNABLE

        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && learnable) {
            Prefs.setLast(this, "keyCode=${event.keyCode}  scanCode=${event.scanCode}")
        }

        // Modo de captura: entrega a tecla para a tela do app e não deixa ela fazer mais nada.
        if (learnable && Capture.active) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                Capture.result = event.scanCode to event.keyCode
                Capture.consumingUpFor = event.keyCode
                Capture.stop()
            }
            return true
        }
        if (event.action == KeyEvent.ACTION_UP && event.keyCode == Capture.consumingUpFor) {
            Capture.consumingUpFor = -1
            return true
        }

        val m = Prefs.find(this, event.scanCode, event.keyCode) ?: return false

        // Consome os dois eventos (descer e subir) e age só quando o botão é solto.
        if (event.action == KeyEvent.ACTION_UP) {
            Actions.run(this, m.target)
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
        /** Teclas de navegação: nunca são capturadas nem remapeadas pela tela de aprendizado. */
        val NOT_LEARNABLE = setOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_POWER,
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
        )
    }
}
