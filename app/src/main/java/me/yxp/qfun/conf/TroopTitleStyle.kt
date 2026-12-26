package me.yxp.qfun.conf

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.yxp.qfun.utils.qq.HostInfo

@Serializable
enum class TroopTitleStyle(val label: String, val asset: String) {
    EARLY("早期", "troop_title_style/early.json"),
    MIDDLE("中期", "troop_title_style/middle.json"),
    MODERN("新版", "troop_title_style/modern.json");

    internal val rawJson: String by lazy {
        val stream = TroopTitleStyle::class.java.getResourceAsStream("/assets/$asset")
            ?: HostInfo.hostContext.assets.open(asset)
        stream.bufferedReader().use { it.readText() }
    }

    internal val palette: TroopTitlePalette by lazy {
        TroopTitlePalette(rawJson)
    }
}

internal class TroopTitlePalette(json: String) {
    private val source = Json.parseToJsonElement(json).jsonObject
    val titles = source.getValue(TITLES).jsonArray.associate {
        it.jsonObject.getValue("titleId").jsonPrimitive.content to it.jsonObject
    }

    companion object {
        const val TITLES = "titleBackgroundColor"
        const val LEVEL = "onlyLevelBackgroundColor"
    }
}
