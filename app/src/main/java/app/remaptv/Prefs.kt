package app.remaptv

import android.content.Context

/** Guarda as configurações do app em SharedPreferences. */
object Prefs {
    const val DEFAULT_MAP = """# Formato:  scan:<scancode> = alvo    ou    key:<keycode> = alvo
# Alvos: pkg:<pacote> | settings | tv | none
# Códigos de TCLs parecidas. Confirme os da sua TV na linha "Última tecla" da tela inicial do app.
scan:242 = pkg:com.netflix.ninja
key:4062 = pkg:com.netflix.ninja
scan:245 = pkg:com.google.android.youtube.tv
key:4065 = pkg:com.google.android.youtube.tv
scan:752 = pkg:com.amazon.amazonvideo.livingroom
key:4099 = pkg:com.amazon.amazonvideo.livingroom
# Engrenagem (configurações)
scan:233 = settings
key:176 = settings
"""

    const val DEFAULT_TV_PKG = "com.tcl.tv"
    const val POWER_ON_DELAY_MS = 2500L

    private fun sp(c: Context) = c.getSharedPreferences("remaptv", Context.MODE_PRIVATE)

    fun mapText(c: Context): String = sp(c).getString("map", DEFAULT_MAP) ?: DEFAULT_MAP

    fun setMapText(c: Context, text: String) {
        sp(c).edit().putString("map", text).apply()
    }

    /** Converte o texto de mapeamento em "scan:242" -> "pkg:com.netflix.ninja". */
    fun map(c: Context): Map<String, String> {
        val out = HashMap<String, String>()
        for (line in mapText(c).lines()) {
            val l = line.trim()
            if (l.isEmpty() || l.startsWith("#")) continue
            val i = l.indexOf('=')
            if (i < 0) continue
            out[l.substring(0, i).trim()] = l.substring(i + 1).trim()
        }
        return out
    }

    fun last(c: Context): String = sp(c).getString("last", "(nenhuma ainda)") ?: ""

    fun setLast(c: Context, v: String) {
        sp(c).edit().putString("last", v).apply()
    }

    fun powerOn(c: Context): Boolean = sp(c).getBoolean("power_on", true)

    fun setPowerOn(c: Context, v: Boolean) {
        sp(c).edit().putBoolean("power_on", v).apply()
    }

    fun tvPkg(c: Context): String = sp(c).getString("tv_pkg", DEFAULT_TV_PKG) ?: DEFAULT_TV_PKG

    fun setTvPkg(c: Context, v: String) {
        sp(c).edit().putString("tv_pkg", v.trim().ifEmpty { DEFAULT_TV_PKG }).apply()
    }
}
