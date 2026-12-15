package com.orb.agent

import android.content.Context
import android.content.pm.PackageManager
import org.json.JSONArray
import org.json.JSONObject

data class AppEntry(
    val name: String,
    val packageName: String,
    val category: String,
    val systemApp: Boolean
)

class MindMapEngine(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(
        "orb_mind_map", Context.MODE_PRIVATE
    )

    private val categories = mapOf(
        "Entertainment" to listOf(
            "youtube", "netflix", "spotify", "mx player",
            "prime video", "hotstar", "music"
        ),
        "Social Media" to listOf(
            "instagram", "facebook", "snapchat",
            "twitter", "threads", "x "
        ),
        "Communication" to listOf(
            "whatsapp", "telegram", "discord",
            "phone", "messages", "messaging"
        ),
        "Shopping" to listOf(
            "amazon", "flipkart", "meesho"
        ),
        "Camera & Media" to listOf(
            "camera", "gallery", "photos"
        ),
        "Editing" to listOf(
            "capcut", "inshot", "vn editor"
        ),
        "Productivity" to listOf(
            "notes", "calendar", "documents", "files", "drive"
        ),
        "Utilities" to listOf(
            "settings", "clock", "calculator"
        )
    )

    fun scan(): List<AppEntry> {
        val pm = appContext.packageManager

        val apps = pm.getInstalledApplications(
            PackageManager.GET_META_DATA
        )

        val result = apps.mapNotNull { info ->
            val launchIntent = pm.getLaunchIntentForPackage(info.packageName)
                ?: return@mapNotNull null

            val name = pm.getApplicationLabel(info).toString()
            val lower = name.lowercase()

            val category = categories.entries.firstOrNull { entry ->
                entry.value.any { lower.contains(it) }
            }?.key ?: "Local Apps"

            AppEntry(
                name = name,
                packageName = info.packageName,
                category = category,
                systemApp = (info.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
            )
        }.distinctBy { it.packageName }
            .sortedBy { it.name.lowercase() }

        save(result)
        return result
    }

    fun saved(): List<AppEntry> {
        val raw = prefs.getString("inventory", null) ?: return emptyList()

        return try {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val item = array.getJSONObject(i)
                AppEntry(
                    name = item.getString("name"),
                    packageName = item.getString("package"),
                    category = item.getString("category"),
                    systemApp = item.optBoolean("system", false)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun appsIn(category: String): List<AppEntry> {
        return saved().filter {
            it.category.equals(category, ignoreCase = true)
        }
    }

    fun findApp(query: String): AppEntry? {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return null

        return saved().firstOrNull {
            it.name.lowercase() == q ||
                it.packageName.lowercase() == q
        } ?: saved().firstOrNull {
            it.name.lowercase().contains(q)
        }
    }

    private fun save(apps: List<AppEntry>) {
        val array = JSONArray()

        apps.forEach { app ->
            array.put(
                JSONObject()
                    .put("name", app.name)
                    .put("package", app.packageName)
                    .put("category", app.category)
                    .put("system", app.systemApp)
            )
        }

        prefs.edit()
            .putString("inventory", array.toString())
            .putLong("last_scan", System.currentTimeMillis())
            .apply()
    }

    fun lastScanTime(): Long {
        return prefs.getLong("last_scan", 0L)
    }
}
