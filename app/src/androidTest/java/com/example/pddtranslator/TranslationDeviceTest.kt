package com.example.pddtranslator

import android.app.UiAutomation
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TranslationDeviceTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private fun <T> onMain(block: () -> T): T {
        val value = AtomicReference<T>()
        inst.runOnMainSync { value.set(block()) }
        return value.get()
    }
    private fun until(timeout: Long = 8000, condition: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + timeout
        while (!condition()) {
            if (SystemClock.elapsedRealtime() > end) throw AssertionError("Timed out waiting for a visible frame")
            SystemClock.sleep(25)
        }
    }
    @Test fun translationTracksTheActivePageAndStopsWhenRevoked() {
        val context = inst.targetContext
        val automation = inst.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        fun shell(cmd: String) = android.os.ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(cmd))
            .bufferedReader().use { it.readText().trim() }
        val prefs = context.getSharedPreferences("cfg", Context.MODE_PRIVATE)
        val previous = shell("settings get secure enabled_accessibility_services")
        val enabled = shell("settings get secure accessibility_enabled")
        val service = ComponentName(context, TranslatorService::class.java).flattenToString()
        val start = Intent(context, FixtureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val page = inst.startActivitySync(start) as FixtureActivity
        fun labels() = onMain { TranslatorService.instance?.visibleForCheck().orEmpty() }
        try {
            prefs.edit().putBoolean("instrumented_fixture", true).remove(TranslatorService.CONSENT).commit()
            shell("settings put secure enabled_accessibility_services $service")
            shell("settings put secure accessibility_enabled 1")
            until { TranslatorService.instance != null }
            assertTrue(labels().isEmpty())
            onMain {
                prefs.edit().putBoolean(TranslatorService.CONSENT, true).commit()
                TranslatorService.instance!!.updateConsent()
            }
            until { "满100减20" in labels() }
            assertFalse("测试隐私地址" in labels())
            repeat(6) {
                onMain { page.action.performClick() }
                repeat(6) { assertTrue("A normal click blanked the page", "满100减20" in labels()); SystemClock.sleep(15) }
            }
            repeat(100) { i ->
                val next = i % 2 == 0
                val current = if (next) "48小时发货，不支持退货" else "满100减20"
                val old = if (next) "满100减20" else "48小时发货，不支持退货"
                onMain { page.select(next) }
                until(4500) {
                    val frame = labels()
                    assertFalse("A frame contained both pages", current in frame && old in frame)
                    current in frame
                }
            }
            onMain { TranslatorService.instance!!.toggleReader() }
            until { onMain { TranslatorService.instance!!.readerForCheck() } }
            onMain { TranslatorService.instance!!.toggleReader() }
            until { !onMain { TranslatorService.instance!!.readerForCheck() } }
            onMain {
                prefs.edit().remove(TranslatorService.CONSENT).commit()
                TranslatorService.instance!!.updateConsent()
            }
            assertTrue(labels().isEmpty())
        } finally {
            shell(if (previous.isBlank() || previous == "null") "settings delete secure enabled_accessibility_services"
                else "settings put secure enabled_accessibility_services $previous")
            shell(if (enabled == "null") "settings delete secure accessibility_enabled" else "settings put secure accessibility_enabled $enabled")
            prefs.edit().remove("instrumented_fixture").remove(TranslatorService.CONSENT).commit()
            onMain { page.finish() }
        }
    }
}
