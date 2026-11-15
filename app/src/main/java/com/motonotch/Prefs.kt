package com.motonotch

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64

class Prefs(context: Context) {
    val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("moto_notch", Context.MODE_PRIVATE)

    /** 0 = follow system, 1 = light, 2 = dark */
    var theme: Int
        get() = sp.getInt("theme", 0)
        set(v) = sp.edit().putInt("theme", v).apply()

    /** The software internet switch. Off by default. */
    var internetEnabled: Boolean
        get() = sp.getBoolean("internet", false)
        set(v) = sp.edit().putBoolean("internet", v).apply()

    // Notch zone: the cutout is auto-detected, these are manual adjustments in dp.
    var widthAdj: Int
        get() = sp.getInt("zone_w", 0)
        set(v) = sp.edit().putInt("zone_w", v).apply()
    var heightAdj: Int
        get() = sp.getInt("zone_h", 0)
        set(v) = sp.edit().putInt("zone_h", v).apply()
    var xOff: Int
        get() = sp.getInt("zone_x", 0)
        set(v) = sp.edit().putInt("zone_x", v).apply()
    var yOff: Int
        get() = sp.getInt("zone_y", 0)
        set(v) = sp.edit().putInt("zone_y", v).apply()
    var showOutline: Boolean
        get() = sp.getBoolean("outline", false)
        set(v) = sp.edit().putBoolean("outline", v).apply()

    fun resetZone() {
        sp.edit().remove("zone_w").remove("zone_h").remove("zone_x").remove("zone_y").apply()
    }

    // Gestures
    fun action(g: Gesture): Action = Action.decode(sp.getString("g_" + g.name, null))
    fun setAction(g: Gesture, a: Action) = sp.edit().putString("g_" + g.name, a.encode()).apply()

    // Per-app block list
    var blocked: Set<String>
        get() = sp.getStringSet("blocked", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("blocked", HashSet(v)).apply()

    // AI: 0 = OpenAI, 1 = Anthropic, 2 = Gemini
    var aiProvider: Int
        get() = sp.getInt("ai_provider", 0)
        set(v) = sp.edit().putInt("ai_provider", v).apply()

    fun model(provider: Int): String =
        sp.getString("model_$provider", AiClient.DEFAULT_MODELS[provider]) ?: AiClient.DEFAULT_MODELS[provider]

    fun setModel(provider: Int, m: String) = sp.edit().putString("model_$provider", m.trim()).apply()

    fun hasKey(provider: Int): Boolean = sp.contains("key_$provider")

    fun getKey(provider: Int): String? {
        val s = sp.getString("key_$provider", null) ?: return null
        return try {
            String(Crypto.decrypt(Base64.decode(s, Base64.NO_WRAP)))
        } catch (e: Exception) {
            null
        }
    }

    fun setKey(provider: Int, key: String) {
        if (key.isBlank()) {
            sp.edit().remove("key_$provider").apply()
        } else {
            val enc = Base64.encodeToString(Crypto.encrypt(key.trim().toByteArray()), Base64.NO_WRAP)
            sp.edit().putString("key_$provider", enc).apply()
        }
    }
}
