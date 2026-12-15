package com.orb.agent

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

const val DEFAULT_MODEL = "openai/gpt-oss-20b"

data class Msg(val role: String, val text: String)

data class Chat(val id: String, val title: String, val msgs: List<Msg>, val updated: Long)

class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("orb_prefs", Context.MODE_PRIVATE)

    var apiKey: String
        get() = p.getString("key", "") ?: ""
        set(v) {
            p.edit().putString("key", v.trim()).apply()
        }

    var model: String
        get() = p.getString("model", DEFAULT_MODEL) ?: DEFAULT_MODEL
        set(v) {
            p.edit().putString("model", v.trim().ifEmpty { DEFAULT_MODEL }).apply()
        }

    var voiceLang: String
        get() = p.getString("vlang", "auto") ?: "auto"
        set(v) {
            p.edit().putString("vlang", v).apply()
        }

    var ball: Boolean
        get() = p.getBoolean("ball", true)
        set(v) {
            p.edit().putBoolean("ball", v).apply()
        }

    var roman: Boolean
        get() = p.getBoolean("roman", true)
        set(v) {
            p.edit().putBoolean("roman", v).apply()
        }

    var speak: Boolean
        get() = p.getBoolean("speak", true)
        set(v) {
            p.edit().putBoolean("speak", v).apply()
        }

    fun loadChats(): List<Chat> {
        val raw = p.getString("chats", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<Chat>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val ms = o.getJSONArray("m")
                val msgs = ArrayList<Msg>()
                for (j in 0 until ms.length()) {
                    val m = ms.getJSONObject(j)
                    msgs.add(Msg(m.getString("r"), m.getString("x")))
                }
                out.add(Chat(o.getString("id"), o.getString("t"), msgs, o.optLong("u", 0L)))
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveChats(chats: List<Chat>) {
        val arr = JSONArray()
        for (c in chats) {
            val ms = JSONArray()
            for (m in c.msgs) {
                ms.put(JSONObject().put("r", m.role).put("x", m.text))
            }
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("t", c.title)
                    .put("u", c.updated)
                    .put("m", ms)
            )
        }
        p.edit().putString("chats", arr.toString()).apply()
    }
}
