package dev.takeoff.shared.apps

import kotlin.math.max
import kotlin.math.min

data class InstalledApp(
    val packageName: String,
    val activityName: String = "",
    val label: String,
)

data class AppMatchResult(
    val best: InstalledApp?,
    val score: Int,
    val suggestions: List<InstalledApp>,
)

object AppMatcher {
    private const val ACCEPT_THRESHOLD = 450

    private data class AppAlias(
        val keys: Set<String>,
        val packageHints: Set<String>,
        val labelHints: Set<String>,
    )

    private val FILLER_PREFIXES = setOf("open", "launch", "start", "run", "the", "app")
    private val FILLER_SUFFIXES = setOf("app", "application")

    private val ALIASES = listOf(
        AppAlias(
            keys = setOf("x", "twitter", "x twitter", "twitter x"),
            packageHints = setOf("com.twitter.android"),
            labelHints = setOf("x", "twitter"),
        ),
        AppAlias(
            keys = setOf("gpay", "google pay", "tez"),
            packageHints = setOf("com.google.android.apps.nbu.paisa.user"),
            labelHints = setOf("gpay", "google pay"),
        ),
        AppAlias(
            keys = setOf("whatsapp", "whats app", "watsap", "watsapp", "wa"),
            packageHints = setOf("com.whatsapp", "com.whatsapp.w4b"),
            labelHints = setOf("whatsapp", "whatsapp business"),
        ),
        AppAlias(
            keys = setOf("youtube", "yt"),
            packageHints = setOf("com.google.android.youtube"),
            labelHints = setOf("youtube"),
        ),
        AppAlias(
            keys = setOf("youtube music", "yt music"),
            packageHints = setOf("com.google.android.apps.youtube.music"),
            labelHints = setOf("yt music", "youtube music"),
        ),
        AppAlias(
            keys = setOf("play store", "playstore", "google play", "google play store"),
            packageHints = setOf("com.android.vending"),
            labelHints = setOf("google play store", "play store"),
        ),
        AppAlias(
            keys = setOf("gmail", "mail", "email"),
            packageHints = setOf("com.google.android.gm"),
            labelHints = setOf("gmail", "mail"),
        ),
        AppAlias(
            keys = setOf("maps", "google maps", "navigation"),
            packageHints = setOf("com.google.android.apps.maps"),
            labelHints = setOf("maps", "google maps"),
        ),
        AppAlias(
            keys = setOf("photos", "google photos", "gallery"),
            packageHints = setOf(
                "com.google.android.apps.photos",
                "com.miui.gallery",
                "com.sec.android.gallery3d",
                "com.coloros.gallery3d",
                "com.oneplus.gallery",
            ),
            labelHints = setOf("photos", "gallery"),
        ),
        AppAlias(
            keys = setOf("camera", "cam"),
            packageHints = setOf(
                "com.android.camera",
                "com.google.android.GoogleCamera",
                "com.sec.android.app.camera",
                "com.oplus.camera",
            ),
            labelHints = setOf("camera", "pixel camera"),
        ),
        AppAlias(
            keys = setOf("messages", "sms", "messaging", "text messages"),
            packageHints = setOf(
                "com.google.android.apps.messaging",
                "com.android.mms",
                "com.samsung.android.messaging",
            ),
            labelHints = setOf("messages", "messaging"),
        ),
        AppAlias(
            keys = setOf("phone", "dialer", "calls"),
            packageHints = setOf(
                "com.google.android.dialer",
                "com.android.dialer",
                "com.samsung.android.dialer",
                "com.android.contacts",
            ),
            labelHints = setOf("phone", "dialer"),
        ),
        AppAlias(
            keys = setOf("contacts"),
            packageHints = setOf("com.google.android.contacts", "com.android.contacts"),
            labelHints = setOf("contacts"),
        ),
        AppAlias(
            keys = setOf("files", "file manager", "my files", "explorer"),
            packageHints = setOf(
                "com.google.android.apps.nbu.files",
                "com.android.documentsui",
                "com.mi.android.globalFileexplorer",
                "com.sec.android.app.myfiles",
            ),
            labelHints = setOf("files", "file manager", "my files"),
        ),
        AppAlias(
            keys = setOf("settings", "system settings"),
            packageHints = setOf("com.android.settings"),
            labelHints = setOf("settings"),
        ),
        AppAlias(
            keys = setOf("clock", "alarm", "timer", "stopwatch"),
            packageHints = setOf(
                "com.google.android.deskclock",
                "com.android.deskclock",
                "com.sec.android.app.clockpackage",
            ),
            labelHints = setOf("clock"),
        ),
        AppAlias(
            keys = setOf("calculator", "calc"),
            packageHints = setOf(
                "com.google.android.calculator",
                "com.miui.calculator",
                "com.sec.android.app.popupcalculator",
            ),
            labelHints = setOf("calculator"),
        ),
        AppAlias(
            keys = setOf("calendar"),
            packageHints = setOf(
                "com.google.android.calendar",
                "com.android.calendar",
                "com.samsung.android.calendar",
            ),
            labelHints = setOf("calendar"),
        ),
        AppAlias(
            keys = setOf("chrome", "browser", "web browser"),
            packageHints = setOf(
                "com.android.chrome",
                "com.sec.android.app.sbrowser",
                "com.mi.globalbrowser",
            ),
            labelHints = setOf("chrome", "browser", "mi browser", "samsung internet"),
        ),
        AppAlias(
            keys = setOf("instagram", "insta", "ig"),
            packageHints = setOf("com.instagram.android"),
            labelHints = setOf("instagram"),
        ),
        AppAlias(
            keys = setOf("facebook", "fb"),
            packageHints = setOf("com.facebook.katana", "com.facebook.lite"),
            labelHints = setOf("facebook"),
        ),
        AppAlias(
            keys = setOf("telegram", "tg"),
            packageHints = setOf("org.telegram.messenger", "org.telegram.plus"),
            labelHints = setOf("telegram"),
        ),
        AppAlias(
            keys = setOf("spotify"),
            packageHints = setOf("com.spotify.music"),
            labelHints = setOf("spotify"),
        ),
        AppAlias(
            keys = setOf("netflix"),
            packageHints = setOf("com.netflix.mediaclient"),
            labelHints = setOf("netflix"),
        ),
        AppAlias(
            keys = setOf("phonepe", "phone pe"),
            packageHints = setOf("com.phonepe.app"),
            labelHints = setOf("phonepe"),
        ),
        AppAlias(
            keys = setOf("paytm"),
            packageHints = setOf("net.one97.paytm"),
            labelHints = setOf("paytm"),
        ),
        AppAlias(
            keys = setOf("swiggy"),
            packageHints = setOf("in.swiggy.android"),
            labelHints = setOf("swiggy"),
        ),
        AppAlias(
            keys = setOf("zomato"),
            packageHints = setOf("com.application.zomato"),
            labelHints = setOf("zomato"),
        ),
        AppAlias(
            keys = setOf("amazon", "amazon shopping"),
            packageHints = setOf(
                "in.amazon.mShop.android.shopping",
                "com.amazon.mShop.android.shopping",
            ),
            labelHints = setOf("amazon", "amazon shopping"),
        ),
        AppAlias(
            keys = setOf("flipkart"),
            packageHints = setOf("com.flipkart.android"),
            labelHints = setOf("flipkart"),
        ),
        AppAlias(
            keys = setOf("chatgpt", "chat gpt"),
            packageHints = setOf("com.openai.chatgpt"),
            labelHints = setOf("chatgpt"),
        ),
        AppAlias(
            keys = setOf("gemini", "google gemini"),
            packageHints = setOf("com.google.android.apps.bard"),
            labelHints = setOf("gemini"),
        ),
        AppAlias(
            keys = setOf("uber"),
            packageHints = setOf("com.ubercab"),
            labelHints = setOf("uber"),
        ),
    )

    fun match(rawQuery: String, apps: List<InstalledApp>): AppMatchResult {
        val rawLower = rawQuery.trim().lowercase()
        val normalizedQuery = stripQueryNoise(normalizeAppText(rawQuery))
        if (normalizedQuery.isEmpty() || apps.isEmpty()) {
            return AppMatchResult(best = null, score = 0, suggestions = apps.take(8))
        }

        val collapsedQuery = normalizedQuery.replace(" ", "")
        val queryTokens = normalizedQuery.split(" ").filter { it.isNotEmpty() }
        val matchingAliases = ALIASES.filter { alias ->
            normalizedQuery in alias.keys || collapsedQuery in alias.keys
        }

        val scored = apps.map { app ->
            val score = scoreApp(
                rawLower = rawLower,
                normalizedQuery = normalizedQuery,
                collapsedQuery = collapsedQuery,
                queryTokens = queryTokens,
                matchingAliases = matchingAliases,
                app = app,
            )
            app to score
        }.sortedWith(
            compareByDescending<Pair<InstalledApp, Int>> { it.second }
                .thenBy { it.first.label.length }
                .thenBy { it.first.label.lowercase() },
        )

        val top = scored.firstOrNull()
        val best = if (top != null && top.second >= ACCEPT_THRESHOLD) top.first else null
        val suggestions = scored
            .filter { it.second > 0 }
            .map { it.first }
            .ifEmpty { apps }
            .take(8)

        return AppMatchResult(
            best = best,
            score = top?.second ?: 0,
            suggestions = suggestions,
        )
    }

    fun filter(rawFilter: String?, apps: List<InstalledApp>, limit: Int = 80): List<InstalledApp> {
        val cleaned = rawFilter?.trim().orEmpty()
        if (cleaned.isEmpty()) {
            return apps.take(limit)
        }
        val normalized = stripQueryNoise(normalizeAppText(cleaned))
        val collapsed = normalized.replace(" ", "")
        val rawLow = cleaned.lowercase()
        return apps.mapNotNull { app ->
            val appNorm = normalizeAppText(app.label)
            val appCollapsed = appNorm.replace(" ", "")
            val pkgLow = app.packageName.lowercase()
            val matches = appNorm.contains(normalized) ||
                (collapsed.length >= 2 && appCollapsed.contains(collapsed)) ||
                pkgLow.contains(rawLow)
            if (matches) app else null
        }.take(limit)
    }

    private fun scoreApp(
        rawLower: String,
        normalizedQuery: String,
        collapsedQuery: String,
        queryTokens: List<String>,
        matchingAliases: List<AppAlias>,
        app: InstalledApp,
    ): Int {
        val pkgLow = app.packageName.lowercase()
        val labelNorm = normalizeAppText(app.label)
        val labelCollapsed = labelNorm.replace(" ", "")
        val labelTokens = labelNorm.split(" ").filter { it.isNotEmpty() }
        val pkgSegments = pkgLow.split('.').filter { it.isNotEmpty() }

        if (labelNorm == normalizedQuery) return 1000
        if (labelCollapsed.isNotEmpty() && labelCollapsed == collapsedQuery) return 960
        if (pkgLow == rawLower || pkgLow == collapsedQuery) return 950

        for (alias in matchingAliases) {
            if (pkgLow in alias.packageHints) return 920
        }
        for (alias in matchingAliases) {
            if (labelNorm in alias.labelHints || labelCollapsed in alias.labelHints) return 890
        }

        if (normalizedQuery.length >= 2 && labelTokens.any { it == normalizedQuery }) {
            return 830
        }
        if (normalizedQuery.length >= 2 && labelNorm.startsWith(normalizedQuery)) {
            return 790
        }
        if (collapsedQuery.length >= 2 && labelTokens.size >= 2) {
            val acronym = labelTokens.joinToString("") { it.first().toString() }
            if (acronym == collapsedQuery) return 750
        }
        if (collapsedQuery.length >= 3 && labelCollapsed.contains(collapsedQuery)) {
            return 690
        }
        if (normalizedQuery.length >= 2 && pkgSegments.any { it == collapsedQuery || it == normalizedQuery }) {
            return 650
        }
        if (queryTokens.size >= 2 && queryTokens.all { qt -> labelTokens.any { lt -> lt.startsWith(qt) } }) {
            return 620
        }
        if (collapsedQuery.length >= 4 && pkgLow.contains(collapsedQuery)) {
            return 540
        }

        if (collapsedQuery.length >= 4 && labelCollapsed.isNotEmpty()) {
            val wholeSim = similarity(collapsedQuery, labelCollapsed)
            val bestTokenSim = labelTokens.maxOfOrNull { similarity(collapsedQuery, it) } ?: 0.0
            val bestSim = max(wholeSim, bestTokenSim)
            if (bestSim >= 0.72) {
                return 400 + (bestSim * 150).toInt()
            }
        }

        // Mild partial score for suggestion ranking only (below ACCEPT_THRESHOLD)
        if (collapsedQuery.length >= 3) {
            val sim = similarity(collapsedQuery, labelCollapsed)
            if (sim >= 0.45) return (sim * 300).toInt()
        }
        return 0
    }

    internal fun normalizeAppText(raw: String): String {
        val noApostrophe = raw.lowercase()
            .replace("'", "")
            .replace("’", "")
            .replace("&", " and ")
        val cleaned = buildString(noApostrophe.length) {
            for (ch in noApostrophe) {
                if (ch.isLetterOrDigit()) {
                    append(ch)
                } else {
                    append(' ')
                }
            }
        }
        return cleaned.trim().replace(Regex("\\s+"), " ")
    }

    internal fun stripQueryNoise(normalized: String): String {
        if (normalized.isEmpty()) return ""
        val tokens = normalized.split(" ").toMutableList()
        while (tokens.size > 1 && tokens.first() in FILLER_PREFIXES) {
            tokens.removeAt(0)
        }
        while (tokens.size > 1 && tokens.last() in FILLER_SUFFIXES) {
            tokens.removeAt(tokens.lastIndex)
        }
        return tokens.joinToString(" ")
    }

    private fun similarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        val maxLen = max(a.length, b.length)
        val dist = levenshtein(a, b)
        return 1.0 - (dist.toDouble() / maxLen.toDouble())
    }

    private fun levenshtein(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost,
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }
}
