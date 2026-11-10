package me.kafuuneko.rpclient.libs.character

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 用真实交付物回归导入链路。
 *
 * 单测里那两个手写 JSON 只能证明「解析器认得这些字段」，证明不了
 * 「我们自己做出来的包真能导进去」。所以这里直接读 `samples/forge/tingchao/`
 * 下的成品文件：世界书 50 条必须条条有名字、关键词读得回；
 * 珈兰卡的扩展档案必须读得出性经历那两栏。
 */
class RealPackImportTest {

    private val mGson = Gson()
    private val mCodec = LorebookCodec(mGson)
    private val mProfileCodec = CharacterProfileCodec(mGson)

    /** Gradle 单测的工作目录是 app 模块，成品的相对位置从那里往上退一级。 */
    private fun packFile(vararg segments: String): File {
        val candidates = listOf(
            File("..", segments.joinToString(File.separator)),
            File(segments.joinToString(File.separator)),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("找不到测试数据：${candidates.joinToString(" 或 ") { it.absolutePath }}")
    }

    /**
     * 取出一张卡的扩展档案。
     *
     * 自家导出格式把它压成顶层字符串字段 `extensionsJson`；
     * SillyTavern 卡则是 `data.extensions`（或根 `extensions`）对象。两种都认。
     */
    private fun extensionsOf(root: com.google.gson.JsonObject): com.google.gson.JsonObject {
        root.get("extensionsJson")
            ?.takeIf { it.isJsonPrimitive }
            ?.let { return JsonParser.parseString(it.asString).asJsonObject }
        val obj = root.getAsJsonObject("data")?.getAsJsonObject("extensions")
            ?: root.getAsJsonObject("extensions")
        assertNotNull("卡里既没有 extensionsJson 也没有 extensions", obj)
        return obj!!
    }

    @Test
    fun worldBookEntriesAllHaveNames() {
        val json = packFile("samples", "forge", "tingchao", "听潮公寓-世界书.json").readText()
        val imported = mCodec.parseLorebook(json)

        assertEquals("条目数不对", 50, imported.entries.size)
        assertTrue("世界书名不该为空", imported.lorebook.name.isNotBlank())

        val anonymous = imported.entries.filter { it.name.isBlank() }
        assertEquals("这些条目没有名字，导入后在列表里认不出来", emptyList<String>(), anonymous.map { it.id.toString() })

        val names = imported.entries.map { it.name }
        assertEquals("条目名不该重复", names.size, names.toSet().size)
        assertTrue("首条应该是公寓本体，实际是 ${names.first()}", names.contains("听潮公寓"))
        assertTrue("珈兰应该有两条（速览 + 详）", names.count { it.startsWith("珈兰") } == 2)
    }

    @Test
    fun worldBookKeysSurviveAsSillyTavernKey() {
        val json = packFile("samples", "forge", "tingchao", "听潮公寓-世界书.json").readText()
        val imported = mCodec.parseLorebook(json)

        val apartment = imported.entries.first { it.name == "听潮公寓" }
        // LorebookEntry.keywords 存的是 JSON 数组字符串，不是 List
        assertTrue("关键词没读回来：${apartment.keywords}", apartment.keywords.contains("听潮"))
        assertTrue("常驻标记丢了", apartment.constant)
        assertTrue("正文是空的", apartment.content.length > 40)
    }

    @Test
    fun characterProfileReadsSexualHistoryFromRealCard() {
        val json = packFile("samples", "forge", "tingchao", "角色卡", "珈兰.json").readText()
        val root = JsonParser.parseString(json).asJsonObject
        val profile = mProfileCodec.extract(mGson.toJson(extensionsOf(root)))

        assertEquals("性经历标记没读出来", false, profile.hasSexualHistory)
        assertEquals("没有。第一次。", profile.sexualHistory)
        assertEquals("恋爱史标记没读出来", false, profile.hasRomanticHistory)
        assertTrue("年龄丢了", profile.age.isNotBlank())
        assertTrue("职业丢了", profile.occupation.isNotBlank())
        assertTrue("补充设定丢了", profile.extraNotes.isNotBlank())
    }

    @Test
    fun everyDeliveredCardKeepsItsProfile() {
        val dir = packFile("samples", "forge", "tingchao", "角色卡")
        val cards = dir.listFiles { f -> f.isFile && f.extension == "json" }.orEmpty()
        assertTrue("角色卡目录是空的：${dir.absolutePath}", cards.isNotEmpty())

        cards.forEach { card ->
            val root = JsonParser.parseString(card.readText()).asJsonObject
            val profile = mProfileCodec.extract(mGson.toJson(extensionsOf(root)))
            assertTrue("${card.name} 的扩展档案整片是空的，导入后六栏全丢", profile.hasContent)
        }
    }
}
