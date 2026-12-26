package me.yxp.qfun.conf

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.yxp.qfun.utils.qq.HostInfo

@Serializable
enum class TroopTitleStyle(val label: String, val asset: String) {
    EARLY("早期", "troop_title_style/early.json"),
    MIDDLE("中期", "troop_title_style/middle.json"),
    MODERN("新版", "troop_title_style/modern.json");

    internal val palette: TroopTitlePalette by lazy {
        val stream = TroopTitleStyle::class.java.getResourceAsStream("/assets/$asset")
            ?: HostInfo.hostContext.assets.open(asset)
        TroopTitlePalette(stream.bufferedReader().use { it.readText() })
    }
}

internal class TroopTitlePalette(json: String) {
    private val source = Json.parseToJsonElement(json).jsonObject
    val titles = source.getValue(TITLES).jsonArray.associate {
        it.jsonObject.getValue("titleId").jsonPrimitive.content to it.jsonObject
    }
    private val level = source.getValue(LEVEL).jsonObject

    fun applyTo(input: String): String {
        val config = Json.parseToJsonElement(input) as? JsonObject ?: return input
        val entries = config[TITLES] as? JsonArray ?: return input
        val levelColors = config[LEVEL] as? JsonObject ?: return input
        val colors = entries.map { entry ->
            val original = entry as? JsonObject ?: return@map entry
            val id = (original["titleId"] as? JsonPrimitive)?.content
            val replacement = titles[id] ?: return@map original
            original.withColors(replacement)
        }
        return JsonObject(config.toMutableMap().apply {
            put(TITLES, JsonArray(colors))
            put(LEVEL, levelColors.withColors(level))
            if ("vasTitle" in this) put("vasTitle", JsonPrimitive(""))
            if ("vasTroopHonor" in this) put("vasTroopHonor", JsonObject(emptyMap()))
        }).toString()
    }

    private fun JsonObject.withColors(palette: JsonObject) = JsonObject(
        (this - COLOR_KEYS) + palette.filterKeys { it in COLOR_KEYS }
    )

    companion object {
        const val TITLES = "titleBackgroundColor"
        const val LEVEL = "onlyLevelBackgroundColor"
        private val COLOR_KEYS = setOf("start", "end", "darkStart", "darkEnd", "textColor", "darkTextColor")
    }
}
