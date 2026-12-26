package me.yxp.qfun.hook.troop

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.yxp.qfun.conf.TroopTitleStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TroopTitleAppearanceTest {
    private fun config(style: TroopTitleStyle): JsonObject =
        Json.parseToJsonElement(File("src/main/assets", style.asset).readText()).jsonObject

    @Test
    fun onlyThreePersistedStyles() {
        assertEquals(listOf("早期", "中期", "新版"), TroopTitleStyle.entries.map { it.label })
        val serializer = TroopTitleStyle.serializer()
        for (style in TroopTitleStyle.entries) {
            assertEquals(style, Json.decodeFromString(serializer, Json.encodeToString(serializer, style)))
        }
    }

    @Test
    fun earlyKeepsGradientAndHasNoDynamicAssets() {
        val early = config(TroopTitleStyle.EARLY)
        val titles = early.getValue("titleBackgroundColor").jsonArray
        assertEquals(6, titles.size)
        assertFalse("configVersion" in early)
        assertFalse("vasTroopHonor" in early)
        assertFalse("vasTitle" in early)
        val owner = titles.first().jsonObject
        assertTrue(owner.getValue("start").jsonPrimitive.content != owner.getValue("end").jsonPrimitive.content)
    }

    @Test
    fun eachVersionCarriesItsOwnDynamicAssets() {
        val middle = config(TroopTitleStyle.MIDDLE)
        val modern = config(TroopTitleStyle.MODERN)
        assertEquals(9215, middle.getValue("configVersion").jsonPrimitive.content.toInt())
        assertEquals(9335, modern.getValue("configVersion").jsonPrimitive.content.toInt())
        assertTrue(middle.getValue("vasTroopHonor").jsonObject.isNotEmpty())
        assertTrue(modern.getValue("vasTroopHonor").jsonObject.isNotEmpty())
        assertTrue(middle.getValue("vasTitle").jsonPrimitive.content.isNotBlank())
        assertTrue(modern.getValue("vasTitle").jsonPrimitive.content.isNotBlank())
        assertTrue(middle.getValue("vasTitle").jsonPrimitive.content != modern.getValue("vasTitle").jsonPrimitive.content)
    }
}
