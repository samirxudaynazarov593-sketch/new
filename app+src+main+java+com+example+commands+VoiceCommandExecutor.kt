package com.example.commands

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import android.view.KeyEvent
import com.example.accessibility.AccessibilityBridge
import com.example.accessibility.ScrollDirection

enum class ExecutionOrigin {
    LOCAL_COMMAND,
    GEMINI_AI_ACTION,
    GEMINI_AI_ANSWER
}

data class CommandExecutionResult(
    val handled: Boolean,
    val success: Boolean,
    val title: String,
    val replyText: String,
    val needsAccessibilitySetup: Boolean = false
)

class VoiceCommandExecutor(
    private val context: Context,
    private val appResolver: InstalledAppResolver
) {

    fun tryExecuteLocalCommand(rawText: String): CommandExecutionResult {
        val text = rawText.trim()
        val lower = text.lowercase()

        if (lower.isBlank()) {
            return CommandExecutionResult(false, false, "", "")
        }

        // 1. Numbered tap (Voice Access style: "3 ni bos", "tap 3", "3")
        val numberRegex = Regex("^(?:tap|click|bos|tanla)?\\s*(\\d{1,2})\\s*(?:ni\\s+bos|ni\\s+tanla|bos)?$")
        val numberMatch = numberRegex.matchEntire(lower)
        if (numberMatch != null) {
            val number = numberMatch.groupValues[1].toIntOrNull()
            if (number != null) {
                return executeNumberTap(number)
            }
        }

        // 2. Show / Hide numbered overlay
        if (matchesAny(lower, "raqamlarni ko'rsat", "raqamlar", "show numbers", "numbers on", "номера")) {
            return toggleNumbersOverlay(true)
        }
        if (matchesAny(lower, "raqamlarni yop", "raqamlarni o'chir", "hide numbers", "numbers off")) {
            return toggleNumbersOverlay(false)
        }

        // 3. System Accessibility navigation
        if (matchesAny(lower, "orqaga", "orqaga qayt", "back", "go back", "назад")) {
            return performAccessibilityAction(
                title = "Orqaga qaytish",
                successReply = "Orqaga qaytildi."
            ) { AccessibilityBridge.performGlobal(AccessibilityService.GLOBAL_ACTION_BACK) }
        }
        if (matchesAny(lower, "bosh ekran", "uyga", "asosiy ekran", "home", "go home", "домой")) {
            return performAccessibilityAction(
                title = "Bosh ekran",
                successReply = "Bosh ekranga o‘tildi."
            ) { AccessibilityBridge.performGlobal(AccessibilityService.GLOBAL_ACTION_HOME) }
        }
        if (matchesAny(lower, "oxirgi ilovalar", "recent", "recents", "недавние")) {
            return performAccessibilityAction(
                title = "Oxirgi ilovalar",
                successReply = "Oxirgi ilovalar oynasi ochildi."
            ) { AccessibilityBridge.performGlobal(AccessibilityService.GLOBAL_ACTION_RECENTS) }
        }
        if (matchesAny(lower, "bildirishnomalar", "notifications", "xabarnomalar", "уведомления")) {
            return performAccessibilityAction(
                title = "Bildirishnomalar",
                successReply = "Bildirishnomalar paneli ochildi."
            ) { AccessibilityBridge.performGlobal(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) }
        }
        if (matchesAny(lower, "tezkor sozlamalar", "quick settings", "parda")) {
            return performAccessibilityAction(
                title = "Tezkor sozlamalar",
                successReply = "Tezkor sozlamalar ochildi."
            ) { AccessibilityBridge.performGlobal(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS) }
        }
        if (matchesAny(lower, "skrinshot", "ekranni rasmga ol", "screenshot", "скриншот")) {
            return performAccessibilityAction(
                title = "Skrinshot",
                successReply = "Skrinshot olindi."
            ) { AccessibilityBridge.takeScreenshot() }
        }
        if (matchesAny(lower, "ekranni qulfla", "lock screen", "qulfla")) {
            return performAccessibilityAction(
                title = "Ekranni qulflash",
                successReply = "Ekran qulflandi."
            ) { AccessibilityBridge.lockScreen() }
        }

        // 4. Scrolling
        if (matchesAny(lower, "pastga", "pastga aylantir", "scroll down", "вниз")) {
            return performAccessibilityAction(
                title = "Pastga aylantirish",
                successReply = "Ekran pastga aylantirildi."
            ) { AccessibilityBridge.scroll(ScrollDirection.DOWN) }
        }
        if (matchesAny(lower, "yuqoriga", "tepaga", "yuqoriga aylantir", "scroll up", "вверх")) {
            return performAccessibilityAction(
                title = "Yuqoriga aylantirish",
                successReply = "Ekran yuqoriga aylantirildi."
            ) { AccessibilityBridge.scroll(ScrollDirection.UP) }
        }

        // 5. Read screen
        if (matchesAny(lower, "ekranni o'qi", "o'qib ber", "read screen", "прочитай экран")) {
            if (!AccessibilityBridge.isAccessibilityEnabledInSystem(context)) {
                return accessibilityRequiredResult("Ekranni o‘qish")
            }
            val screenText = AccessibilityBridge.readVisibleScreenText()
            return if (!screenText.isNullOrBlank()) {
                CommandExecutionResult(true, true, "Ekran matni", screenText)
            } else {
                CommandExecutionResult(true, false, "Ekran matni", "Ekranda o‘qiladigan matn topilmadi.")
            }
        }

        // 6. Tap by text ("tap Settings", "Sozlamalar ni bos", "click Login")
        val tapTextMatch = extractTapTextQuery(text)
        if (tapTextMatch != null) {
            if (!AccessibilityBridge.isAccessibilityEnabledInSystem(context)) {
                return accessibilityRequiredResult("Elementni bosish")
            }
            val (clicked, label) = AccessibilityBridge.clickByText(tapTextMatch)
            return if (clicked) {
                CommandExecutionResult(true, true, "Element bosildi", "«${label ?: tapTextMatch}» bosildi.")
            } else {
                CommandExecutionResult(
                    true,
                    false,
                    "Element topilmadi",
                    "Ekranda «$tapTextMatch» tugmasi topilmadi."
                )
            }
        }

        // 7. Volume & Media controls
        if (matchesAny(lower, "ovozni ko'tar", "ovozni oshir", "balandroq", "volume up", "громче")) {
            return adjustVolume(AudioManager.ADJUST_RAISE, "Ovoz ko‘tarildi.")
        }
        if (matchesAny(lower, "ovozni pasaytir", "sekinroq", "volume down", "тише")) {
            return adjustVolume(AudioManager.ADJUST_LOWER, "Ovoz pasaytirildi.")
        }
        if (matchesAny(lower, "ovozni o'chir", "tovushsiz", "mute", "без звука")) {
            return adjustVolume(AudioManager.ADJUST_MUTE, "Ovoz o‘chirildi.")
        }
        if (matchesAny(lower, "musiqa to'xtat", "pauza", "pause", "play", "davom ettir")) {
            return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Media ijro holati o‘zgartirildi.")
        }
        if (matchesAny(lower, "keyingi qo'shiq", "keyingi trek", "next track", "next song")) {
            return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT, "Keyingi trekka o‘tildi.")
        }
        if (matchesAny(lower, "oldingi qo'shiq", "previous track", "previous song")) {
            return dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Oldingi trekka qaytildi.")
        }

        // 8. Flashlight
        if (matchesAny(lower, "fonar yoq", "chiroqni yoq", "flashlight on", "torch on", "включи фонарик")) {
            return setFlashlight(true)
        }
        if (matchesAny(lower, "fonar o'chir", "chiroqni o'chir", "flashlight off", "torch off", "выключи фонарик")) {
            return setFlashlight(false)
        }

        // 9. System Settings Panels
        if (matchesAny(lower, "wifi sozlamalari", "wi-fi sozlamalari", "wifi", "wi-fi", "vay fay")) {
            return openSettingsPanel(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi sozlamalari ochildi.")
        }
        if (matchesAny(lower, "bluetooth sozlamalari", "bluetooth", "blyutuz")) {
            return openSettingsPanel(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth sozlamalari ochildi.")
        }
        if (matchesAny(lower, "budilnik", "soatlar", "alarm", "alarms")) {
            return openAlarmClock()
        }

        // 10. Web search ("qidir ...", "google ...")
        val searchQuery = extractSearchQuery(text)
        if (searchQuery != null) {
            return performWebSearch(searchQuery)
        }

        // 11. Open installed app ("telegramni och", "open youtube", "instagram", etc.)
        if (looksLikeAppOpenIntent(lower)) {
            return launchAppByName(text)
        }

        // Also check direct exact/alias match if user just spoke the app name (e.g., "Telegram", "YouTube")
        if (lower.split(" ").size <= 2) {
            val directMatch = appResolver.findBestMatchingApp(text)
            if (directMatch != null) {
                val ok = appResolver.launchApp(directMatch)
                return if (ok) {
                    CommandExecutionResult(
                        handled = true,
                        success = true,
                        title = "${directMatch.label} ochildi",
                        replyText = "${directMatch.label} ilovasi ishga tushirildi."
                    )
                } else {
                    CommandExecutionResult(
                        handled = true,
                        success = false,
                        title = "Ochib bo‘lmadi",
                        replyText = "${directMatch.label} ilovasini ochishda xatolik yuz berdi."
                    )
                }
            }
        }

        return CommandExecutionResult(handled = false, success = false, title = "", replyText = "")
    }

    fun executeStructuredAiAction(action: String, target: String?, spokenReply: String): CommandExecutionResult {
        val cleanTarget = target?.trim().orEmpty()
        return when (action.uppercase()) {
            "OPEN_APP" -> {
                if (cleanTarget.isBlank()) {
                    CommandExecutionResult(true, false, "Ilova nomi topilmadi", spokenReply)
                } else {
                    val app = appResolver.findBestMatchingApp(cleanTarget)
                    if (app != null && appResolver.launchApp(app)) {
                        CommandExecutionResult(true, true, "${app.label} ochildi", spokenReply.ifBlank { "${app.label} ochildi." })
                    } else {
                        CommandExecutionResult(
                            handled = true,
                            success = false,
                            title = "Ilova topilmadi",
                            replyText = "Qurilmada «$cleanTarget» ilovasi topilmadi."
                        )
                    }
                }
            }
            "GO_BACK" -> performAccessibilityAction("Orqaga", spokenReply) {
                AccessibilityBridge.performGlobal(AccessibilityService.GLOBAL_ACTION_BACK)
            }
            "GO_HOME" -> performAccessibilityAction("Bosh ekran", spokenReply) {
                AccessibilityBridge.performGlobal(AccessibilityService.GLOBAL_ACTION_HOME)
            }
            "SCROLL_DOWN" -> performAccessibilityAction("Pastga aylantirish", spokenReply) {
                AccessibilityBridge.scroll(ScrollDirection.DOWN)
            }
            "SCROLL_UP" -> performAccessibilityAction("Yuqoriga aylantirish", spokenReply) {
                AccessibilityBridge.scroll(ScrollDirection.UP)
            }
            "OPEN_NOTIFICATIONS" -> performAccessibilityAction("Bildirishnomalar", spokenReply) {
                AccessibilityBridge.performGlobal(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
            }
            "TAKE_SCREENSHOT" -> performAccessibilityAction("Skrinshot", spokenReply) {
                AccessibilityBridge.takeScreenshot()
            }
            "OPEN_WIFI" -> openSettingsPanel(Settings.ACTION_WIFI_SETTINGS, spokenReply)
            "OPEN_BLUETOOTH" -> openSettingsPanel(Settings.ACTION_BLUETOOTH_SETTINGS, spokenReply)
            "OPEN_SETTINGS" -> openSettingsPanel(Settings.ACTION_SETTINGS, spokenReply)
            "VOLUME_UP" -> adjustVolume(AudioManager.ADJUST_RAISE, spokenReply)
            "VOLUME_DOWN" -> adjustVolume(AudioManager.ADJUST_LOWER, spokenReply)
            "MUTE_VOLUME" -> adjustVolume(AudioManager.ADJUST_MUTE, spokenReply)
            "FLASHLIGHT_ON" -> setFlashlight(true)
            "FLASHLIGHT_OFF" -> setFlashlight(false)
            "WEB_SEARCH" -> performWebSearch(cleanTarget.ifBlank { spokenReply })
            else -> CommandExecutionResult(false, false, "", spokenReply)
        }
    }

    fun launchAppByName(rawName: String): CommandExecutionResult {
        val matched = appResolver.findBestMatchingApp(rawName)
        if (matched != null) {
            val launched = appResolver.launchApp(matched)
            return if (launched) {
                CommandExecutionResult(
                    handled = true,
                    success = true,
                    title = "${matched.label} ochildi",
                    replyText = "${matched.label} ilovasi ochildi."
                )
            } else {
                CommandExecutionResult(
                    handled = true,
                    success = false,
                    title = "${matched.label} xatosi",
                    replyText = "${matched.label} ilovasini ochib bo‘lmadi."
                )
            }
        }
        val cleaned = appResolver.cleanAppQuery(rawName)
        return CommandExecutionResult(
            handled = true,
            success = false,
            title = "Ilova topilmadi",
            replyText = "Qurilmada «$cleaned» ilovasi o‘rnatilmagan yoki topilmadi."
        )
    }

    private fun executeNumberTap(number: Int): CommandExecutionResult {
        if (!AccessibilityBridge.isAccessibilityEnabledInSystem(context)) {
            return accessibilityRequiredResult("$number-elementni bosish")
        }
        val (ok, label) = AccessibilityBridge.clickNumber(number)
        return if (ok) {
            CommandExecutionResult(true, true, "#$number bosildi", "«${label ?: number}» bosildi.")
        } else {
            CommandExecutionResult(true, false, "#$number topilmadi", "Ekranda $number-raqamli tugma topilmadi.")
        }
    }

    private fun toggleNumbersOverlay(enable: Boolean): CommandExecutionResult {
        if (!AccessibilityBridge.isAccessibilityEnabledInSystem(context)) {
            return accessibilityRequiredResult("Ekran raqamlari")
        }
        AccessibilityBridge.setNumberedOverlay(enable)
        val msg = if (enable) "Ekran elementlari raqamlandi." else "Ekran raqamlari yopildi."
        return CommandExecutionResult(true, true, "Ekran raqamlari", msg)
    }

    private fun performAccessibilityAction(
        title: String,
        successReply: String,
        block: () -> Boolean
    ): CommandExecutionResult {
        if (!AccessibilityBridge.isAccessibilityEnabledInSystem(context)) {
            return accessibilityRequiredResult(title)
        }
        val ok = block()
        return if (ok) {
            CommandExecutionResult(true, true, title, successReply)
        } else {
            CommandExecutionResult(
                true,
                false,
                title,
                "Amalni bajarib bo‘lmadi (qurilma versiyasi yoki oyna cheklovi)."
            )
        }
    }

    private fun accessibilityRequiredResult(actionTitle: String): CommandExecutionResult {
        return CommandExecutionResult(
            handled = true,
            success = false,
            title = "$actionTitle — ruxsat kerak",
            replyText = "Buning uchun Sozlamalar bo‘limida VoicePilot Maxsus imkoniyatlar (Accessibility) xizmatini yoqing.",
            needsAccessibilitySetup = true
        )
    }

    private fun adjustVolume(direction: Int, reply: String): CommandExecutionResult {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return CommandExecutionResult(true, false, "Ovoz", "Audio xizmati mavjud emas.")
        audioManager.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            direction,
            AudioManager.FLAG_SHOW_UI
        )
        return CommandExecutionResult(true, true, "Ovoz boshqaruvi", reply)
    }

    private fun dispatchMediaKey(keyCode: Int, reply: String): CommandExecutionResult {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return CommandExecutionResult(true, false, "Media", "Audio xizmati mavjud emas.")
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        return CommandExecutionResult(true, true, "Media boshqaruvi", reply)
    }

    private fun setFlashlight(enable: Boolean): CommandExecutionResult {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return CommandExecutionResult(true, false, "Fonar", "Kamera xizmati mavjud emas.")
        return runCatching {
            val torchCameraId = cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (torchCameraId == null) {
                CommandExecutionResult(true, false, "Fonar topilmadi", "Ushbu qurilmada chiroq (flash) mavjud emas.")
            } else {
                cameraManager.setTorchMode(torchCameraId, enable)
                val msg = if (enable) "Chiroq (fonar) yoqildi." else "Chiroq (fonar) o‘chirildi."
                CommandExecutionResult(true, true, "Fonar", msg)
            }
        }.getOrElse {
            CommandExecutionResult(true, false, "Fonar xatosi", "Chiroqni boshqarib bo‘lmadi: ${it.localizedMessage}")
        }
    }

    private fun openSettingsPanel(action: String, reply: String): CommandExecutionResult {
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            CommandExecutionResult(true, true, "Sozlamalar", reply)
        }.getOrElse {
            CommandExecutionResult(true, false, "Sozlamalar", "Sozlamalar oynasini ochib bo‘lmadi.")
        }
    }

    private fun openAlarmClock(): CommandExecutionResult {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            Intent(AlarmClock.ACTION_SHOW_ALARMS)
        } else {
            Intent(Settings.ACTION_DATE_SETTINGS)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            CommandExecutionResult(true, true, "Budilnik", "Budilnik va soatlar ochildi.")
        }.getOrElse {
            CommandExecutionResult(true, false, "Budilnik", "Budilnik ilovasi topilmadi.")
        }
    }

    private fun performWebSearch(query: String): CommandExecutionResult {
        val uri = Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            CommandExecutionResult(true, true, "Internetdan qidiruv", "«$query» bo‘yicha qidiruv ochildi.")
        }.getOrElse {
            CommandExecutionResult(true, false, "Qidiruv xatosi", "Brauzer topilmadi.")
        }
    }

    private fun looksLikeAppOpenIntent(lower: String): Boolean {
        val triggers = listOf(
            "och", "oching", "ochib ber", "ishga tushir", "kir",
            "open ", "launch ", "start ", "открой", "запусти"
        )
        return triggers.any { lower.contains(it) }
    }

    private fun extractTapTextQuery(text: String): String? {
        val lower = text.lowercase()
        return when {
            lower.startsWith("tap ") -> text.substring(4).trim()
            lower.startsWith("click ") -> text.substring(6).trim()
            lower.startsWith("bos ") -> text.substring(4).trim()
            lower.endsWith(" ni bos") -> text.dropLast(7).trim()
            lower.endsWith("ni bos") -> text.dropLast(6).trim()
            else -> null
        }?.takeIf { it.isNotBlank() }
    }

    private fun extractSearchQuery(text: String): String? {
        val lower = text.lowercase()
        return when {
            lower.startsWith("qidir ") -> text.substring(6).trim()
            lower.startsWith("google ") -> text.substring(7).trim()
            lower.startsWith("search ") -> text.substring(7).trim()
            lower.startsWith("internetdan qidir ") -> text.substring(18).trim()
            else -> null
        }?.takeIf { it.isNotBlank() }
    }

    private fun matchesAny(lower: String, vararg phrases: String): Boolean {
        return phrases.any { lower == it || lower.contains(it) }
    }
}
