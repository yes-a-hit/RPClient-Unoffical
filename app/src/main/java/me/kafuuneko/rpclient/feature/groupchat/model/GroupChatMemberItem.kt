package me.kafuuneko.rpclient.feature.groupchat.model

import androidx.compose.ui.graphics.ImageBitmap

/** 群聊成员列表的 UI 模型；[muted] 只控制发言资格，不代表移除角色卡。 */
data class GroupChatMemberItem(
    /** 当前记录或列表项的唯一标识。 */
    val id: Long,
    /** 供界面展示和业务识别的名称。 */
    val name: String,
    /** 用于说明当前对象的描述文本。 */
    val description: String,
    /** 当前群聊成员是否被禁言。 */
    val muted: Boolean,
    /**
     * 是否在当前场景的场子里。
     *
     * 和 [muted] 分开：禁言是「人在场但不出声」，不在场是「人压根在别处」。
     * 两者在提示词里该说的话不一样，界面上也不该长得一样。
     */
    val inScene: Boolean = true,
    /**
     * 本场出现概率（0–100），默认 100。
     *
     * 低于 100 表示这一场他「可能来」：界面标出百分比，
     * 但 [inScene] 仍按场景名单算，否则用户会以为他根本没被配置进来。
     */
    val appearanceChance: Int = 100,
    /** 已解码的角色头像；为空时界面回退为名称首字头像。 */
    val avatarImage: ImageBitmap? = null
)
