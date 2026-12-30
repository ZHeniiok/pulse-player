package com.pulse.player.ui.i18n

import org.junit.Assert.*
import org.junit.Test

class CopyTextTest {
    @Test fun playerHeadingUsesSelectedLanguage() {
        assertEquals("NOW PLAYING", CopyText.Playing.text(AppLanguage.EN))
        assertEquals("СЕЙЧАС ИГРАЕТ", CopyText.Playing.text(AppLanguage.RU))
        assertEquals(5, AppLanguage.entries.map { CopyText.Playing.text(it) }.distinct().size)
    }

    @Test fun messagesHaveCleanTranslations() {
        for (language in AppLanguage.entries) for (key in CopyText.entries) {
            val value = key.text(language)
            assertTrue(value.isNotBlank())
            assertFalse(value.any { it in "ÐÑ�" })
            if (language != AppLanguage.RU) assertFalse(value.any { it in 'А'..'я' })
        }
    }
}
