package me.yxp.qfun.hook.troop

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import me.yxp.qfun.conf.TroopTitlePalette
import me.yxp.qfun.conf.TroopTitleStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TroopTitleAppearanceTest {
    private val host = """
        {
          "configVersion": 9999,
          "troopMemberLevelMap": [{"rankid": 7, "rankname": "自定义"}],
          "titleName": [{"titleId": 300, "titleName": "队长"}],
          "titleBackgroundColor": [
            {"titleId": 999, "start": "extra", "end": "extra"},
            {"titleId": 300, "start": "old", "end": "old", "textColor": "old",
             "darkStart": "old", "darkEnd": "old", "darkTextColor": "old", "future": true}
          ],
          "onlyLevelBackgroundColor": {"start": "old", "end": "old", "future": 1},
          "vasTroopHonor": {"svipDay": {}},
          "vasTitle": "animation"
        }
    """.trimIndent()

    private fun palette(style: TroopTitleStyle) =
        TroopTitlePalette(File("src/main/assets", style.asset).readText())

    private fun String.config() = Json.parseToJsonElement(this).jsonObject

    @Test
    fun onlyThreePersistedStyles() {
        assertEquals(listOf("早期", "中期", "新版"), TroopTitleStyle.entries.map { it.label })
        val serializer = TroopTitleStyle.serializer()
        for (style in TroopTitleStyle.entries) {
            assertEquals(style, Json.decodeFromString(serializer, Json.encodeToString(serializer, style)))
        }
    }

    @Test
    fun mergesByRoleWithoutReplacingHostRulesOrAddingRoles() {
        val original = host.config()
        for (style in TroopTitleStyle.entries) {
            val palette = palette(style)
            val updated = palette.applyTo(host).config()
            for (key in listOf("configVersion", "troopMemberLevelMap", "titleName")) {
                assertEquals(original[key], updated[key])
            }
            val titles = updated.getValue("titleBackgroundColor").jsonArray
            assertEquals(2, titles.size)
            assertEquals(original.getValue("titleBackgroundColor").jsonArray.first(), titles.first())
            assertEquals(palette.titles["300"], JsonObject(titles.last().jsonObject - "future"))
            assertTrue("future" in titles.last().jsonObject)
            assertTrue("future" in updated.getValue("onlyLevelBackgroundColor").jsonObject)
            assertEquals(original["vasTitle"], updated["vasTitle"])
            assertEquals(original["vasTroopHonor"], updated["vasTroopHonor"])
            assertEquals(updated, palette.applyTo(updated.toString()).config())
        }
    }

    @Test
    fun olderStylesDoNotInheritNewerTextOrNightColors() {
        val modern = palette(TroopTitleStyle.MODERN).applyTo(host)
        val middle = palette(TroopTitleStyle.MIDDLE).applyTo(modern)
        val early = palette(TroopTitleStyle.EARLY).applyTo(middle)
        fun owner(source: String) = source.config().getValue("titleBackgroundColor").jsonArray.last().jsonObject
        assertFalse("textColor" in owner(modern))
        assertTrue("darkStart" in owner(modern))
        assertTrue("textColor" in owner(middle) && "darkTextColor" in owner(middle))
        assertFalse("textColor" in owner(early) || "darkStart" in owner(early))
        assertTrue(owner(early)["start"] != owner(early)["end"])
    }

    @Test
    fun unrecognizedInputIsLeftAlone() {
        val palette = palette(TroopTitleStyle.EARLY)
        for (input in listOf("{}", "[]", """{"titleBackgroundColor":{}}""")) {
            assertSame(input, palette.applyTo(input))
        }
    }
}
