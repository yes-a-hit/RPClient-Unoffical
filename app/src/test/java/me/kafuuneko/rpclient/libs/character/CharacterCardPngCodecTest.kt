package me.kafuuneko.rpclient.libs.character

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

/** PNG 角色卡元数据的读写口径。 */
class CharacterCardPngCodecTest {

    @Test
    fun `V3 卡片写出 ccv3 并补齐群聊开场白`() {
        val json = """
            {"spec":"chara_card_v2","spec_version":"2.0",
             "data":{"name":"阿鲸","description":"鲸鱼娘"}}
        """.trimIndent()

        val bytes = CharacterCardPngCodec.writeCharacterJson(minimalPng(), json)
        val written = CharacterCardPngCodec.readCharacterJson(bytes)
        val v3 = JsonParser.parseString(written).asJsonObject

        assertEquals("chara_card_v3", v3.get("spec").asString)
        val greetings = v3.getAsJsonObject("data").get("group_only_greetings")
        assertTrue(greetings.isJsonArray)
        assertTrue(greetings.asJsonArray.isEmpty)
    }

    @Test
    fun `已有群聊开场白时原样保留`() {
        val json = """
            {"format":"v3","data":{"name":"阿鲸",
             "group_only_greetings":["早啊"]}}
        """.trimIndent()

        val bytes = CharacterCardPngCodec.writeCharacterJson(minimalPng(), json)
        val v3 = JsonParser.parseString(CharacterCardPngCodec.readCharacterJson(bytes)).asJsonObject

        assertEquals(1, v3.getAsJsonObject("data").getAsJsonArray("group_only_greetings").size())
    }

    @Test
    fun `扁平卡不写畸形的 ccv3 块`() {
        // 没有 data 对象时硬写 spec 会产生一张读取方解不开的“V3”卡，
        // 这时只保留 chara，让读取方回落到 V2 结构
        val json = """{"name":"阿鲸","description":"鲸鱼娘"}"""

        val bytes = CharacterCardPngCodec.writeCharacterJson(minimalPng(), json)
        val asText = String(bytes, Charsets.ISO_8859_1)

        assertFalse(asText.contains("ccv3"))
        assertEquals(json, CharacterCardPngCodec.readCharacterJson(bytes))
    }

    private fun minimalPng(): ByteArray {
        val image = BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB)
        return ByteArrayOutputStream().use { output ->
            ImageIO.write(image, "png", output)
            output.toByteArray()
        }
    }
}
