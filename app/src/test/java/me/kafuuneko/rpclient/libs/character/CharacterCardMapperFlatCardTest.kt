/*
 * 导入器旧格式分支的回归测试。
 *
 * 背景：扁平卡（顶层没有 data 节点）在没有 `extensions` 对象时，扩展档案会被
 * 落成 Character 的默认值 "{}"，导致关系状态显示「未设定」、恋爱史与性经历为空。
 * 这里锁死三种形态都能取到档案，同时确认真 V2 卡的行为没被改坏。
 */
package me.kafuuneko.rpclient.libs.character

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CharacterCardMapperFlatCardTest {

    private val mapper = CharacterCardMapper(Gson())
    private val codec = CharacterProfileCodec(Gson())

    @Test
    fun flatCardKeepsTopLevelExtensionsJson() {
        val json = """
            {
              "name": "小满",
              "description": "深海观测站的值班员",
              "extensionsJson": "{\"rpclient_profile\":{\"relationshipStatus\":\"single\",\"hasSexualHistory\":false,\"sexualHistory\":\"没有。第一次。\"}}"
            }
        """.trimIndent()

        val character = mapper.parseCharacter(json).character
        val profile = codec.extract(character.extensionsJson)

        assertEquals(RelationshipStatus.Single, profile.relationshipStatus)
        assertEquals("没有。第一次。", profile.sexualHistory)
        assertTrue(profile.hasContent)
    }

    @Test
    fun flatCardAcceptsTopLevelExtensionsObject() {
        val json = """
            {
              "name": "阿夜",
              "description": "测试角色",
              "extensions": {
                "rpclient_profile": {
                  "relationship_status": "dating",
                  "romantic_history": "认识了两年才在一起。"
                }
              }
            }
        """.trimIndent()

        val character = mapper.parseCharacter(json).character
        val profile = codec.extract(character.extensionsJson)

        assertEquals(RelationshipStatus.Dating, profile.relationshipStatus)
        assertEquals("认识了两年才在一起。", profile.romanticHistory)
    }

    @Test
    fun v2CardStillReadsDataExtensions() {
        val json = """
            {
              "spec": "chara_card_v2",
              "data": {
                "name": "苏见微",
                "description": "公寓管理员",
                "extensions": {
                  "rpclient_profile": {
                    "relationship_status": "single",
                    "extra_notes": "每周三中午在二食堂占两个位子。"
                  }
                }
              }
            }
        """.trimIndent()

        val character = mapper.parseCharacter(json).character
        val profile = codec.extract(character.extensionsJson)

        assertEquals(RelationshipStatus.Single, profile.relationshipStatus)
        assertEquals("每周三中午在二食堂占两个位子。", profile.extraNotes)
    }

    @Test
    fun malformedExtensionsJsonFallsBackToEmptyProfile() {
        val json = """
            {
              "name": "坏卡",
              "extensionsJson": "这不是 JSON"
            }
        """.trimIndent()

        val character = mapper.parseCharacter(json).character
        val profile = codec.extract(character.extensionsJson)

        assertEquals("{}", character.extensionsJson)
        assertEquals(RelationshipStatus.Unspecified, profile.relationshipStatus)
        assertTrue(!profile.hasContent)
    }
}
