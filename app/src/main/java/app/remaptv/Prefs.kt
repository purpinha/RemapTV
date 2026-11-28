package app.remaptv

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Um botão remapeado. scan > 0 tem prioridade; senão compara o keyCode. */
data class Mapping(val scan: Int, val key: Int, val name: String, val target: String) {
    fun matches(s: Int, k: Int): Boolean = if (scan > 0) scan == s else key == k
    fun sameButton(o: Mapping): Boolean = matches(o.scan, o.key)
}

/** Guarda as configurações do app em SharedPreferences. */
object Prefs {
    const val DEFAULT_TV_PKG = "com.tcl.tv"
    const val POWER_ON_DELAY_MS = 2500L

    @Volatile
    private var cache: List<Mapping>? = null

    private fun sp(c: Context) = c.getSharedPreferences("remaptv", Context.MODE_PRIVATE)

    fun mappings(c: Context): List<Mapping> {
        cache?.let { return it }
        val p = sp(c)
        val list = if (p.contains("map_v2")) {
            parse(p.getString("map_v2", "[]") ?: "[]")
        } else {
            migrate(p.getString("map", null)).also { save(c, it) }
        }
        cache = list
        return list
    }

    fun save(c: Context, list: List<Mapping>) {
        val arr = JSONArray()
        for (m in list) {
            arr.put(
                JSONObject()
                    .put("scan", m.scan)
                    .put("key", m.key)
                    .put("name", m.name)
                    .put("target", m.target)
            )
        }
        sp(c).edit().putString("map_v2", arr.toString()).apply()
        cache = list
    }

    fun upsert(c: Context, m: Mapping) {
        val list = mappings(c).filterNot { it.sameButton(m) } + m
        save(c, list)
    }

    fun remove(c: Context, m: Mapping) {
        save(c, mappings(c).filterNot { it.sameButton(m) })
    }

    fun find(c: Context, scan: Int, key: Int): Mapping? =
        mappings(c).firstOrNull { it.matches(scan, key) }

    private fun parse(json: String): List<Mapping> {
        val out = ArrayList<Mapping>()
        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Mapping(o.optInt("scan"), o.optInt("key"), o.optString("name"), o.optString("target")))
            }
        } catch (e: Exception) {
            // configuração corrompida: começa vazia
        }
        return out
    }

    /** Converte o formato de texto da versão 0.1 ("scan:242 = pkg:..."). */
    private fun migrate(text: String?): List<Mapping> {
        if (text == null) return emptyList()
        val out = ArrayList<Mapping>()
        val usedTargets = HashSet<String>()
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") && it.contains('=') }
        // Primeiro as linhas por scanCode, depois as por keyCode cujo alvo ainda não apareceu.
        for (prefix in listOf("scan:", "key:")) {
            for (l in lines) {
                val left = l.substringBefore('=').trim()
                val target = l.substringAfter('=').trim()
                if (!left.startsWith(prefix)) continue
                val code = left.removePrefix(prefix).trim().toIntOrNull() ?: continue
                if (prefix == "key:" && target in usedTargets) continue
                val m = if (prefix == "scan:") Mapping(code, 0, KeyNames.name(code, 0), target)
                else Mapping(0, code, KeyNames.name(0, code), target)
                if (out.none { it.sameButton(m) }) out.add(m)
                usedTargets.add(target)
            }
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

/** Nomes amigáveis para os botões conhecidos do controle TCL. */
object KeyNames {
    private val byScan = mapOf(
        233 to "Engrenagem (configurações)",
        365 to "TV",
        242 to "Netflix",
        245 to "YouTube",
        752 to "Prime Video",
    )
    private val byKey = mapOf(
        4077 to "Engrenagem (configurações)",
        4001 to "TV",
        4062 to "Netflix",
        4065 to "YouTube",
        4099 to "Prime Video",
        176 to "Engrenagem (configurações)",
    )

    fun name(scan: Int, key: Int): String =
        byScan[scan] ?: byKey[key] ?: "Botão (código $scan / $key)"
}
