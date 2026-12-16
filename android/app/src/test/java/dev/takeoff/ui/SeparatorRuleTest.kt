package dev.takeoff.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SeparatorRuleTest {
    private val prohibited = listOf('•', '·', '—', '–', '→')

    private fun appRoot(): File {
        val candidates = listOf(
            File("src/main"),
            File("app/src/main"),
            File("android/app/src/main"),
        )
        return candidates.first { it.exists() }
    }

    @Test
    fun noProhibitedSeparatorsInUiCode() {
        val uiDir = File(appRoot(), "java/dev/takeoff/ui")
        val offenders = mutableListOf<String>()
        uiDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                file.readLines().forEachIndexed { idx, line ->
                    val trimmed = line.trim()
                    if (!trimmed.startsWith("//") && !trimmed.startsWith("*")) {
                        if (prohibited.any { it in line }) {
                            offenders += "${file.path}:${idx + 1}"
                        }
                    }
                }
            }
        assertTrue("Prohibited separator characters in UI code: $offenders", offenders.isEmpty())
    }

    @Test
    fun noProhibitedSeparatorsInStringsXml() {
        val strings = File(appRoot(), "res/values/strings.xml")
        if (!strings.exists()) return
        val content = strings.readText()
        assertTrue(
            "Prohibited separator characters in strings.xml",
            prohibited.none { it in content },
        )
    }
}
