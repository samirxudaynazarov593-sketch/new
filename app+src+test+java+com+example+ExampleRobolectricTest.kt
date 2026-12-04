package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.commands.InstalledAppResolver
import com.example.commands.VoiceCommandExecutor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("VoicePilot", appName)
    }

    @Test
    fun `cleanAppQuery normalizes Uzbek and English launch phrases`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val resolver = InstalledAppResolver(context)

        assertEquals("telegram", resolver.cleanAppQuery("Telegramni och"))
        assertEquals("youtube", resolver.cleanAppQuery("YouTube ni ochib ber"))
        assertEquals("instagram", resolver.cleanAppQuery("open Instagram"))
    }

    @Test
    fun `command executor recognizes accessibility and device commands`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val resolver = InstalledAppResolver(context)
        val executor = VoiceCommandExecutor(context, resolver)

        val backResult = executor.tryExecuteLocalCommand("Orqaga")
        assertTrue(backResult.handled)
        assertTrue(backResult.needsAccessibilitySetup)

        val aiQuestionResult = executor.tryExecuteLocalCommand("Amir Temur qachon tug'ilgan?")
        assertFalse(aiQuestionResult.handled)
    }
}
