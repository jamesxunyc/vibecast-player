package com.cartune.player.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class AppLanguageTest {

    @Test
    fun fromLanguageTagMapsAllSupportedLocalesAndVariants() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromLanguageTag(""))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromLanguageTag(null))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromLanguageTag("de-DE"))

        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromLanguageTag("en"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromLanguageTag("en-US"))

        assertEquals(AppLanguage.CHINESE_SIMPLIFIED, AppLanguage.fromLanguageTag("zh-CN"))
        assertEquals(AppLanguage.CHINESE_SIMPLIFIED, AppLanguage.fromLanguageTag("zh-Hans-CN"))
        assertEquals(AppLanguage.CHINESE_SIMPLIFIED, AppLanguage.fromLanguageTag("zh_SG"))

        assertEquals(AppLanguage.CHINESE_TRADITIONAL, AppLanguage.fromLanguageTag("zh-TW"))
        assertEquals(AppLanguage.CHINESE_TRADITIONAL, AppLanguage.fromLanguageTag("zh-Hant-TW"))
        assertEquals(AppLanguage.CHINESE_TRADITIONAL, AppLanguage.fromLanguageTag("zh-HK"))
        assertEquals(AppLanguage.CHINESE_TRADITIONAL, AppLanguage.fromLanguageTag("zh_MO"))

        assertEquals(AppLanguage.JAPANESE, AppLanguage.fromLanguageTag("ja-JP"))
        assertEquals(AppLanguage.KOREAN, AppLanguage.fromLanguageTag("ko-KR"))
        assertEquals(AppLanguage.FRENCH, AppLanguage.fromLanguageTag("fr-CA"))
        assertEquals(AppLanguage.SPANISH, AppLanguage.fromLanguageTag("es-MX"))
    }

    @Test
    fun allLocaleStringFilesContainEveryDefaultKey() {
        val resDir = listOf(File("src/main/res"), File("app/src/main/res"))
            .firstOrNull { it.isDirectory }
            ?: error("Could not locate src/main/res")

        val defaultKeys = parseStringKeys(File(resDir, "values/strings.xml"))
        assertTrue("Expected default strings.xml keys", defaultKeys.size > 100)

        val localeDirs = listOf(
            "values-zh-rCN",
            "values-zh-rTW",
            "values-ja",
            "values-ko",
            "values-fr",
            "values-es"
        )
        localeDirs.forEach { dir ->
            val file = File(resDir, "$dir/strings.xml")
            assertTrue("Missing $dir/strings.xml", file.exists())
            val keys = parseStringKeys(file)
            val missing = defaultKeys - keys
            assertTrue("Missing keys in $dir: $missing", missing.isEmpty())
            val extra = keys - defaultKeys
            assertTrue("Unexpected extra keys in $dir: $extra", extra.isEmpty())
        }
    }

    private fun parseStringKeys(file: File): Set<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val keys = mutableSetOf<String>()
        for (i in 0 until nodes.length) {
            val name = nodes.item(i).attributes?.getNamedItem("name")?.nodeValue
            if (!name.isNullOrBlank()) {
                keys.add(name)
            }
        }
        return keys
    }
}
