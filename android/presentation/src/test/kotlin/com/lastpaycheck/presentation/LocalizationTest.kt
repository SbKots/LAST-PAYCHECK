package com.lastpaycheck.presentation

import com.lastpaycheck.presentation.game.formatGameAmount
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalizationTest {
    private fun resources(locale: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        File(
            "src/main/res/$locale"
        ).listFiles()!!.filter { it.extension == "xml" }.forEach { file ->
            val factory = DocumentBuilderFactory.newInstance()
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            val nodes = factory.newDocumentBuilder().parse(file).documentElement.childNodes
            for (index in 0 until nodes.length) {
                val node = nodes.item(index)
                val name = node.attributes?.getNamedItem("name")?.nodeValue ?: continue
                if (node.nodeName !in listOf("string", "plurals")) continue
                assertTrue("Duplicate resource $name in $locale", name !in result)
                result[name] = node.textContent
            }
        }
        return result
    }

    @Test fun russianAndEnglishHaveTheSameResourceKeysAndFormatArguments() {
        val english = resources("values")
        val russian = resources("values-ru")
        assertEquals(english.keys, russian.keys)
        val argument = Regex("%[0-9]+\\$[a-zA-Z]")
        english.forEach { (name, value) ->
            assertEquals(
                name,
                argument.findAll(value).map { it.value }.toSet(),
                argument.findAll(russian.getValue(name)).map { it.value }.toSet()
            )
        }
    }

    @Test fun moneyFormattingKeepsMinorUnitsAndLocaleSeparators() {
        assertEquals("100.5", formatGameAmount(10_050, Locale.US))
        assertEquals("100,5", formatGameAmount(10_050, Locale.forLanguageTag("ru-RU")))
        assertEquals("-0.01", formatGameAmount(-1, Locale.US))
        assertEquals("0", formatGameAmount(0, Locale.US))
    }
}
