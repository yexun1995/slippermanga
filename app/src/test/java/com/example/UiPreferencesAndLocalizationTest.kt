package com.example

import com.example.data.model.Anime4kMode
import com.example.data.model.AppLanguage
import com.example.data.model.AppPreferences
import com.example.ui.theme.appStringsFor
import com.example.ui.theme.localizedDesc
import com.example.ui.theme.localizedLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiPreferencesAndLocalizationTest {

    @Test
    fun appPreferencesDefaultsKeepConciseModeOffAndChineseLanguage() {
        val prefs = AppPreferences()
        assertFalse(prefs.conciseMode)
        assertEquals(AppLanguage.ZH, prefs.appLanguage)
    }

    @Test
    fun anime4kLabelsAndDescriptionsRemoveTechnicalStageCodes() {
        val forbidden = listOf("A+A", "B+B", "C+A")
        val zh = appStringsFor(AppLanguage.ZH)
        val en = appStringsFor(AppLanguage.EN)

        Anime4kMode.entries.forEach { mode ->
            val fields = listOf(
                mode.label,
                mode.description,
                mode.shortBadge,
                mode.localizedLabel(zh),
                mode.localizedDesc(zh),
                mode.localizedLabel(en),
                mode.localizedDesc(en)
            )
            fields.forEach { text ->
                assertTrue("Text should not be blank for $mode", text.isNotBlank())
                forbidden.forEach { code ->
                    assertFalse("Unexpected technical code $code in '$text'", text.contains(code))
                }
            }
        }
    }

    @Test
    fun appStringsSupportsChineseAndEnglish() {
        val zh = appStringsFor(AppLanguage.ZH)
        val en = appStringsFor(AppLanguage.EN)

        assertEquals(AppLanguage.ZH, zh.language)
        assertEquals(AppLanguage.EN, en.language)
        assertEquals("书架", zh.navLibrary)
        assertEquals("Library", en.navLibrary)
        assertEquals("设置", zh.navSettings)
        assertEquals("Settings", en.navSettings)
        assertTrue(zh.conciseModeTitle.isNotBlank())
        assertTrue(en.conciseModeTitle.isNotBlank())
    }
}
