package com.smoothmoves.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GuardrailSourceAuditTest {

    private val appDir: File = locateAppDirectory()
    private val mainJavaDir: File = File(appDir, "src/main/java")
    private val stringsFile: File = File(appDir, "src/main/res/values/strings.xml")

    @Test
    fun C_STR_01_noStringLiteralsInComposablesAndNoHexColorsOrSizesOutsideTheme() {
        val ktFiles = mainJavaDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("Expected Kotlin source files in ${mainJavaDir.path}", ktFiles.isNotEmpty())

        val hexColorRegex = Regex("""Color\(\s*0x[0-9A-Fa-f]+""")
        val sizeLiteralRegex = Regex("""\b\d+(\.\d+)?\.(dp|sp)\b""")
        val textLiteralRegex = Regex("""\bText\s*\(\s*(text\s*=\s*)?"[^"]*"""")

        val violations = mutableListOf<String>()

        ktFiles.forEach { file ->
            val relPath = file.relativeTo(mainJavaDir).invariantSeparatorsPath
            val content = file.readText()
            val isInThemePackage = relPath.startsWith("com/smoothmoves/app/ui/theme/")

            if (!isInThemePackage && hexColorRegex.containsMatchIn(content)) {
                violations += "$relPath contains Color(0x...) outside ui/theme"
            }
            if (!isInThemePackage && sizeLiteralRegex.containsMatchIn(content)) {
                violations += "$relPath contains numeric .dp/.sp literal outside ui/theme"
            }
            if (textLiteralRegex.containsMatchIn(content)) {
                violations += "$relPath contains hardcoded Text(\"...\") string literal"
            }
        }

        assertTrue(
            "Guardrail G25 / C-STR-01 violations:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun C_DEF_01_noDeferredFeatureControlsOrStringsExist() {
        assertTrue("Expected strings.xml at ${stringsFile.path}", stringsFile.exists())
        val stringsContent = stringsFile.readText().lowercase()

        val forbiddenPhrases = listOf(
            "coming soon",
            "box photo",
            "truck map",
            "truck load",
            "receipt photo",
            "scan receipt",
            "guest mode",
            "continue as guest",
            "transfer ownership",
            "export data",
            "import data",
        )

        forbiddenPhrases.forEach { phrase ->
            assertFalse(
                "strings.xml must not contain deferred/placeholder feature '$phrase' (G19, G21)",
                stringsContent.contains(phrase),
            )
        }
    }

    @Test
    fun G01_and_U_DATE_04_noHardcodedDefaultMoveIdOrSystemClockOutsideClock() {
        val ktFiles = mainJavaDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        val clockRegex = Regex("""\b(LocalDate\.now|Instant\.now|System\.currentTimeMillis)\s*\(""")
        val defaultMoveRegex = Regex("""(?i)\bdefault_?move_?id\b|"default[-_]move"""")

        val violations = mutableListOf<String>()
        ktFiles.forEach { file ->
            val relPath = file.relativeTo(mainJavaDir).invariantSeparatorsPath
            val content = file.readText()
            val isClockFile = relPath == "com/smoothmoves/app/core/Clock.kt"

            if (!isClockFile && clockRegex.containsMatchIn(content)) {
                violations += "$relPath reads system clock outside core/Clock.kt (G8)"
            }
            if (defaultMoveRegex.containsMatchIn(content)) {
                violations += "$relPath references a default move id (G1)"
            }
        }

        assertTrue(
            "Clock / Default Move violations:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun G37_firebaseVariantConfigIsolationHolds() {
        val forbiddenSharedConfig = File(appDir, "src/main/google-services.json")
        assertFalse(
            "src/main/google-services.json must never exist (Contract §9, G37)",
            forbiddenSharedConfig.exists(),
        )

        val debugConfig = File(appDir, "src/debug/google-services.json")
        assertTrue("src/debug/google-services.json must exist for emulator builds", debugConfig.exists())
        val debugJson = debugConfig.readText()
        assertTrue(
            "debug google-services.json must target demo-smoothmoves",
            debugJson.contains(""""project_id": "demo-smoothmoves""""),
        )
        assertTrue(
            "debug google-services.json must register com.smoothmoves.app.debug",
            debugJson.contains(""""package_name": "com.smoothmoves.app.debug""""),
        )
    }

    private fun locateAppDirectory(): File {
        val userDir = File(System.getProperty("user.dir") ?: ".")
        return when {
            File(userDir, "src/main/AndroidManifest.xml").exists() -> userDir
            File(userDir, "app/src/main/AndroidManifest.xml").exists() -> File(userDir, "app")
            File(userDir, "android/app/src/main/AndroidManifest.xml").exists() -> File(userDir, "android/app")
            else -> error("Could not locate :app module directory from ${userDir.absolutePath}")
        }
    }
}
