package com.stepan.boostr.data

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

/**
 * Ukládá celý stav jako jeden JSON do SharedPreferences.
 * Bez dalších knihoven, org.json je přímo v Androidu.
 */
class Persistence(context: Context) {

    private val prefs = context.getSharedPreferences("boostr", Context.MODE_PRIVATE)

    fun save(s: BoostrState) {
        prefs.edit().putString(KEY, toJson(s).toString()).apply()
    }

    fun load(): BoostrState? {
        val raw = prefs.getString(KEY, null) ?: return null
        return try {
            fromJson(JSONObject(raw))
        } catch (e: Exception) {
            Log.w("BoostrPersistence", "Corrupted settings, using defaults", e)
            null
        }
    }

    private fun toJson(s: BoostrState) = JSONObject().apply {
        put("enabled", s.enabled)
        put("boostDb", s.boostDb.toDouble())
        put("preampDb", s.preampDb.toDouble())
        put("bands", floats(s.bands))
        put("activePreset", s.activePreset ?: JSONObject.NULL)
        put("customPresets", JSONArray().apply {
            s.customPresets.forEach { put(JSONObject().put("name", it.name).put("bands", floats(it.bands))) }
        })
        put("effects", JSONObject().apply {
            s.effects.forEach { (id, e) -> put(id.name, JSONObject().put("enabled", e.enabled).put("value", e.value.toDouble())) }
        })
        put("mode", s.mode.name)
        put("accent", s.accent)
        put("assignments", JSONArray().apply {
            s.assignments.forEach {
                put(JSONObject().put("key", it.deviceKey).put("name", it.deviceName).put("preset", it.preset))
            }
        })
        put("onboardingDone", s.onboardingDone)
    }

    private fun fromJson(o: JSONObject): BoostrState {
        val d = BoostrState()
        val bands = o.optJSONArray("bands")?.let(::readFloats)?.takeIf { it.size == EQ_FREQS.size } ?: d.bands

        val customs = buildList {
            val arr = o.optJSONArray("customPresets") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val p = arr.getJSONObject(i)
                val b = readFloats(p.getJSONArray("bands"))
                if (b.size == EQ_FREQS.size) add(Preset(p.getString("name"), b))
            }
        }

        val effects = DEFAULT_EFFECTS.mapValues { (id, def) ->
            o.optJSONObject("effects")?.optJSONObject(id.name)?.let {
                EffectState(it.optBoolean("enabled", def.enabled), it.optDouble("value", def.value.toDouble()).toFloat().coerceIn(id.min, id.max))
            } ?: def
        }

        val assignments = buildList {
            val arr = o.optJSONArray("assignments") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val a = arr.getJSONObject(i)
                add(DeviceAssignment(a.getString("key"), a.getString("name"), a.getString("preset")))
            }
        }

        return BoostrState(
            enabled = o.optBoolean("enabled", d.enabled),
            boostDb = o.optDouble("boostDb", d.boostDb.toDouble()).toFloat().coerceIn(0f, MAX_BOOST_DB),
            preampDb = o.optDouble("preampDb", d.preampDb.toDouble()).toFloat(),
            bands = bands,
            activePreset = if (o.isNull("activePreset")) null else o.optString("activePreset", "Flat"),
            customPresets = customs,
            effects = effects,
            mode = runCatching { ProcessingMode.valueOf(o.getString("mode")) }.getOrDefault(d.mode),
            accent = o.optLong("accent", d.accent),
            assignments = assignments,
            onboardingDone = o.optBoolean("onboardingDone", false),
        )
    }

    private fun floats(list: List<Float>) = JSONArray().apply { list.forEach { put(it.toDouble()) } }

    private fun readFloats(arr: JSONArray): List<Float> = List(arr.length()) { arr.getDouble(it).toFloat() }

    private companion object {
        const val KEY = "state_v1"
    }
}
