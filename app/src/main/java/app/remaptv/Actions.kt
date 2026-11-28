package app.remaptv

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log

private const val TAG = "RemapTV"

/** Executa o alvo configurado para um botão. */
object Actions {
    fun run(ctx: Context, target: String) {
        try {
            when {
                target == "none" -> Unit
                target == "settings" -> start(ctx, Intent(Settings.ACTION_SETTINGS))
                target == "tv" -> openPackage(ctx, Prefs.tvPkg(ctx))
                target.startsWith("pkg:") -> openPackage(ctx, target.removePrefix("pkg:").trim())
                else -> Log.w(TAG, "alvo desconhecido: $target")
            }
        } catch (e: Exception) {
            Log.w(TAG, "falha ao executar $target", e)
        }
    }

    private fun openPackage(ctx: Context, pkg: String) {
        val pm = ctx.packageManager
        val intent = pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg)
        if (intent == null) {
            Log.w(TAG, "app não encontrado ou sem tela de abertura: $pkg")
            return
        }
        start(ctx, intent)
    }

    private fun start(ctx: Context, intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
    }
}

/** "Ao ligar a TV, abrir a TV". Chamado pelo boot e pelo evento de tela ligada. */
object PowerOn {
    private var lastTrigger = 0L

    fun trigger(ctx: Context) {
        val app = ctx.applicationContext
        if (!Prefs.powerOn(app)) return
        val now = SystemClock.elapsedRealtime()
        if (lastTrigger != 0L && now - lastTrigger < 10_000L) return
        lastTrigger = now
        Handler(Looper.getMainLooper()).postDelayed({ Actions.run(app, "tv") }, Prefs.POWER_ON_DELAY_MS)
    }
}
