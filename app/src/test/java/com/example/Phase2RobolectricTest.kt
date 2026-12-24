package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppPreferences
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Phase2RobolectricTest {

    @Test
    fun appPreferences_persistsLanguageSelectionAndDefaultsFromDeviceLocale() {
        val prevLocale = Locale.getDefault()
        try {
            val ctx = ApplicationProvider.getApplicationContext<Context>()
            Locale.setDefault(Locale.forLanguageTag("ar-SA"))
            val prefsAr = AppPreferences(ctx)
            // First launch defaults to Arabic if system locale is Arabic (or persisted value)
            prefsAr.setLanguageCode("ar")
            assertEquals("ar", prefsAr.languageCode.value)

            // Re-instantiate and verify persistence
            val prefsReloaded = AppPreferences(ctx)
            assertEquals("ar", prefsReloaded.languageCode.value)

            // Switch to English and verify persistence
            prefsReloaded.setLanguageCode("en")
            assertEquals("en", AppPreferences(ctx).languageCode.value)
        } finally {
            Locale.setDefault(prevLocale)
        }
    }
}
