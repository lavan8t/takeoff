package dev.takeoff.shared

import dev.takeoff.shared.apps.AppMatcher
import dev.takeoff.shared.apps.InstalledApp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppMatcherTest {
    private val sampleApps = listOf(
        InstalledApp("com.android.settings", "com.android.settings.Settings", "Settings"),
        InstalledApp("com.twitter.android", "com.twitter.android.StartActivity", "X"),
        InstalledApp("com.netflix.mediaclient", "com.netflix.mediaclient.UIWebViewActivity", "Netflix"),
        InstalledApp("com.xiaomi.mipicks", "com.xiaomi.mipicks.MainActivity", "GetApps"),
        InstalledApp("com.whatsapp", "com.whatsapp.Main", "WhatsApp"),
        InstalledApp("com.google.android.apps.nbu.paisa.user", "com.google.android.apps.nbu.paisa.user.Main", "GPay"),
        InstalledApp("com.google.android.youtube", "com.google.android.youtube.Home", "YouTube"),
        InstalledApp("com.android.vending", "com.android.vending.AssetBrowserActivity", "Google Play Store"),
        InstalledApp("com.spotify.music", "com.spotify.music.MainActivity", "Spotify"),
        InstalledApp("com.zerodha.kite3", "com.zerodha.kite3.MainActivity", "Kite"),
    )

    @Test
    fun matchesSingleLetterXWithoutFalseMatchingNetflixOrXiaomi() {
        val res = AppMatcher.match("x", sampleApps)
        assertNotNull(res.best)
        assertEquals("com.twitter.android", res.best.packageName)

        val appsWithoutX = sampleApps.filterNot { it.packageName == "com.twitter.android" }
        val missing = AppMatcher.match("x", appsWithoutX)
        assertNull(missing.best)
    }

    @Test
    fun matchesTwitterAliasToXApp() {
        val res = AppMatcher.match("Twitter", sampleApps)
        assertEquals("com.twitter.android", res.best?.packageName)
    }

    @Test
    fun matchesPunctuationSpacedAndFuzzyVoiceTranscriptions() {
        assertEquals("com.whatsapp", AppMatcher.match("what's app", sampleApps).best?.packageName)
        assertEquals("com.whatsapp", AppMatcher.match("open watsap app", sampleApps).best?.packageName)
        assertEquals("com.google.android.apps.nbu.paisa.user", AppMatcher.match("Google Pay", sampleApps).best?.packageName)
        assertEquals("com.android.vending", AppMatcher.match("Play Store", sampleApps).best?.packageName)
        assertEquals("com.spotify.music", AppMatcher.match("spotfy", sampleApps).best?.packageName)
    }

    @Test
    fun matchesExactPackageNameAndFillerStrippedQueries() {
        assertEquals("com.zerodha.kite3", AppMatcher.match("com.zerodha.kite3", sampleApps).best?.packageName)
        assertEquals("com.android.settings", AppMatcher.match("open settings app", sampleApps).best?.packageName)
    }

    @Test
    fun filterNarrowsInstalledAppsList() {
        val filtered = AppMatcher.filter("play", sampleApps)
        assertEquals(1, filtered.size)
        assertEquals("com.android.vending", filtered.first().packageName)
        assertTrue(AppMatcher.filter(null, sampleApps).size == sampleApps.size)
    }
}
