package com.example.commands

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val icon: Drawable?
)

class InstalledAppResolver(private val context: Context) {

    private var cachedApps: List<InstalledAppInfo>? = null

    private val aliasMap: Map<String, List<String>> = mapOf(
        "telegram" to listOf("telegram", "tg", "телеграм", "org.telegram.messenger", "org.telegram.plus"),
        "youtube" to listOf("youtube", "yutub", "ютуб", "com.google.android.youtube"),
        "instagram" to listOf("instagram", "insta", "инстаграм", "com.instagram.android"),
        "whatsapp" to listOf("whatsapp", "vatsap", "ватсап", "com.whatsapp"),
        "chrome" to listOf("chrome", "xrom", "brauzer", "browser", "хром", "com.android.chrome"),
        "settings" to listOf("settings", "sozlamalar", "sozlama", "настройки", "com.android.settings"),
        "camera" to listOf("camera", "kamera", "камера"),
        "phone" to listOf("phone", "telefon", "qo'ng'iroq", "qongiroq", "телефон", "dialer"),
        "messages" to listOf("messages", "xabarlar", "sms", "сообщения"),
        "clock" to listOf("clock", "soat", "budilnik", "alarm", "часы"),
        "calculator" to listOf("calculator", "kalkulyator", "калькулятор"),
        "calendar" to listOf("calendar", "kalendar", "taqvim", "календарь"),
        "gallery" to listOf("gallery", "galereya", "photos", "rasmlar", "галерея"),
        "maps" to listOf("maps", "xarita", "google maps", "карта", "карты"),
        "play store" to listOf("play store", "play market", "google play", "плей маркет"),
        "gmail" to listOf("gmail", "pochta", "email", "почта"),
        "contacts" to listOf("contacts", "kontaktlar", "контакты"),
        "music" to listOf("music", "musiqa", "youtube music", "spotify", "музыка"),
        "files" to listOf("files", "fayllar", "файлы")
    )

    fun getInstalledLaunchableApps(forceRefresh: Boolean = false): List<InstalledAppInfo> {
        if (!forceRefresh && cachedApps != null) {
            return cachedApps!!
        }
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

        val apps = resolveInfos
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
                if (label.isEmpty()) return@mapNotNull null
                val icon = runCatching { info.loadIcon(pm) }.getOrNull()
                InstalledAppInfo(packageName = pkg, label = label, icon = icon)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }

        cachedApps = apps
        return apps
    }

    fun findBestMatchingApp(rawTarget: String): InstalledAppInfo? {
        val apps = getInstalledLaunchableApps()
        val query = cleanAppQuery(rawTarget)
        if (query.isBlank()) return null

        // 1. Exact label match
        apps.firstOrNull { it.label.lowercase() == query }?.let { return it }

        // 2. Prefix or substring match on label
        apps.firstOrNull { it.label.lowercase().startsWith(query) }?.let { return it }
        apps.firstOrNull { it.label.lowercase().contains(query) || query.contains(it.label.lowercase()) }
            ?.let { return it }

        // 3. Multilingual alias matching (e.g., "tg" -> Telegram, "sozlamalar" -> Settings)
        for ((canonical, aliases) in aliasMap) {
            if (aliases.any { query == it || query.contains(it) }) {
                apps.firstOrNull { app ->
                    val lbl = app.label.lowercase()
                    val pkg = app.packageName.lowercase()
                    lbl.contains(canonical) || aliases.any { lbl.contains(it) || pkg.contains(it) }
                }?.let { return it }
            }
        }

        // 4. Package name match
        apps.firstOrNull { it.packageName.lowercase().contains(query) }?.let { return it }

        return null
    }

    fun launchApp(app: InstalledAppInfo): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(app.packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    fun cleanAppQuery(raw: String): String {
        var cleaned = raw.trim().lowercase()
        val trailingVerbs = listOf(
            "ni ochib ber", "ni oching", "ni och", "ni ishga tushir", "ni yoq",
            "ga kir", "ochib ber", "oching", "och", "ishga tushir", "open", "launch",
            "start", "открой", "открыть", "запусти"
        )
        val leadingVerbs = listOf(
            "open ", "launch ", "start ", "run ", "och ", "открой ", "запусти "
        )
        leadingVerbs.forEach { verb ->
            if (cleaned.startsWith(verb)) cleaned = cleaned.removePrefix(verb).trim()
        }
        trailingVerbs.forEach { verb ->
            if (cleaned.endsWith(verb)) cleaned = cleaned.removeSuffix(verb).trim()
        }
        val suffixes = listOf("ni", "ga", "ka", "qa", "da")
        suffixes.forEach { suffix ->
            if (cleaned.length > suffix.length + 2 && cleaned.endsWith(suffix)) {
                cleaned = cleaned.removeSuffix(suffix).trim()
            }
        }
        return cleaned
    }
}
