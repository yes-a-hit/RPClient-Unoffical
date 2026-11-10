package me.kafuuneko.rpclient.libs.character

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class CharacterProfileCodecTest {
    private val codec = CharacterProfileCodec(Gson())

    private fun extensions(profileBody: String): String =
        """{"rpclient_profile":{$profileBody}}"""

    @Test
    fun camelCaseProfileFieldsAreRead() {
        // 按字段名直译生成的第三方卡常写成 camelCase，旧实现只认 snake_case 会全读空
        val profile = codec.extract(
            extensions(
                """
                "age":"22",
                "relationshipStatus":"single",
                "hasSexualHistory":false,
                "sexualHistory":"没有。第一次。",
                "extraNotes":"备注"
                """.trimIndent()
            )
        )

        assertEquals("22", profile.age)
        assertEquals(RelationshipStatus.Single, profile.relationshipStatus)
        assertEquals(false, profile.hasSexualHistory)
        assertEquals("没有。第一次。", profile.sexualHistory)
        assertEquals("备注", profile.extraNotes)
    }

    @Test
    fun snakeCaseProfileFieldsAreRead() {
        val profile = codec.extract(
            extensions(
                """
                "relationship_status":"married",
                "has_romantic_history":true,
                "romantic_history":"有过一段",
                "has_sexual_history":true,
                "sexual_history":"有过",
                "extra_notes":"旧格式"
                """.trimIndent()
            )
        )

        assertEquals(RelationshipStatus.Married, profile.relationshipStatus)
        assertEquals(true, profile.hasRomanticHistory)
        assertEquals("有过一段", profile.romanticHistory)
        assertEquals(true, profile.hasSexualHistory)
        assertEquals("有过", profile.sexualHistory)
        assertEquals("旧格式", profile.extraNotes)
    }

    @Test
    fun relationshipStatusAcceptsChineseAndAnyCase() {
        assertEquals(
            RelationshipStatus.Single,
            RelationshipStatus.fromPersistedValue("单身")
        )
        assertEquals(
            RelationshipStatus.Married,
            RelationshipStatus.fromPersistedValue(" MARRIED ")
        )
        assertEquals(
            RelationshipStatus.Widowed,
            RelationshipStatus.fromPersistedValue("丧偶")
        )
        assertEquals(
            RelationshipStatus.Unspecified,
            RelationshipStatus.fromPersistedValue(null)
        )
    }

    @Test
    fun explicitFalseIsKeptInsteadOfBecomingNull() {
        val profile = codec.extract(extensions("\"has_sexual_history\":false"))

        assertFalse(profile.hasSexualHistory!!)
    }

    @Test
    fun missingNamespaceFallsBackToEmptyProfile() {
        val profile = codec.extract("""{"other_extension":{"a":1}}""")

        assertEquals("", profile.age)
        assertEquals(RelationshipStatus.Unspecified, profile.relationshipStatus)
        assertNull(profile.hasSexualHistory)
    }
}
