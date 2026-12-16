package dev.takeoff.ui.icons

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IconStyleRuleTest {
    private fun appJavaRoot(): File {
        val candidates = listOf(
            File("src/main/java"),
            File("app/src/main/java"),
            File("android/app/src/main/java"),
        )
        return candidates.first { it.exists() }
    }

    @Test
    fun noMaterialIconsPackageUsed() {
        val root = appJavaRoot()
        val offenders = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { it.readText().contains("androidx.compose.material.icons") }
            .map { it.path }
            .toList()
        assertTrue("Prohibited androidx.compose.material.icons in: $offenders", offenders.isEmpty())
    }

    @Test
    fun imageVectorBuildersOnlyInIconsPackage() {
        val root = appJavaRoot()
        val offenders = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { !it.path.contains("/ui/icons/") && !it.path.contains("\\ui\\icons\\") }
            .filter { it.readText().contains("ImageVector.Builder") }
            .map { it.path }
            .toList()
        assertTrue("ImageVector.Builder must live in ui/icons: $offenders", offenders.isEmpty())
    }

    @Test
    fun symbolsFollowsMaterialSymbolsRounded700Spec() {
        val symbolsFile = File(appJavaRoot(), "dev/takeoff/ui/icons/Symbols.kt")
        assertTrue("Symbols.kt must exist", symbolsFile.exists())
        val content = symbolsFile.readText()
        assertTrue(content.contains("Material+Symbols+Rounded"))
        assertTrue(content.contains("@40,700,1,0,50"))
        assertTrue(content.contains("viewportWidth = 40f"))
        assertFalse(content.contains("Icons.Filled"))
    }
}
