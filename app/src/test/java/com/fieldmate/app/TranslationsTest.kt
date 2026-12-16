package com.fieldmate.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Every translation file is readable and covers the app's texts. */
class TranslationsTest {
    @Test
    fun translationFilesAreComplete() {
        val dir = listOf(File("src/main/assets/i18n"), File("app/src/main/assets/i18n")).first { it.isDirectory }
        val files = dir.listFiles { f -> f.name.endsWith(".tsv") }!!.toList()
        assertTrue("expected 17 translations", files.size >= 17)
        files.forEach { f ->
            val pairs = f.readLines().filter { it.isNotBlank() && !it.startsWith("#") }
            pairs.forEach { line ->
                val parts = line.split('\t')
                assertTrue("${f.name}: bad line '$line'", parts.size == 2 && parts[0].isNotEmpty() && parts[1].isNotBlank())
            }
            assertTrue("${f.name} has only ${pairs.size} texts", pairs.size >= 330)
        }
    }
}
