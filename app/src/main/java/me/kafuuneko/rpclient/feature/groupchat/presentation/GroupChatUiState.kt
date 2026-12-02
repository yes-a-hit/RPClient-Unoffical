package me.kafuuneko.rpclient.feature.groupchat.presentation

import me.kafuuneko.rpclient.feature.groupchat.model.GroupChatGenerationState
import me.kafuuneko.rpclient.feature.groupchat.model.GroupChatAvailableCharacterItem
import me.kafuuneko.rpclient.feature.groupchat.model.GroupChatMemberItem
import me.kafuuneko.rpclient.feature.groupchat.model.GroupChatMessageItem
import me.kafuuneko.rpclient.feature.groupchat.model.GroupChatSceneItem
import me.kafuuneko.rpclient.libs.media.MessageImageState
import me.kafuuneko.rpclient.libs.groupchat.model.GroupChatActivationStrategy
import me.kafuuneko.rpclient.libs.groupchat.model.GroupChatCharacterCardMode
import me.kafuuneko.rpclient.libs.groupchat.model.GroupChatLorebookGroupItem
import me.kafuuneko.rpclient.libs.prompt.model.PromptInspection
import me.kafuuneko.rpclient.ui.widgets.ChatBackgroundUiState

/** 群聊页面状态树，统一承载会话、成员、消息、设置草稿和生成状态。 */
sealed class GroupChatUiState {
    /** 页面尚未完成会话参数解析与首次数据加载。 */
    data object None : GroupChatUiState()

    /**
     * 群聊页面稳定状态。
     *
     * 设置字段以 Draft 形式保留，只有 SaveSettings 意图才写回数据库；
     * [GroupChatConversationState.generationState] 独立描述模型生成，
     * 不与普通保存/删除加载状态混用。
     */
    data class Normal(
        val imageState: MessageImageState = MessageImageState(),
        /** 当前页面数据库或资源操作的加载状态。 */
        val loadState: GroupChatLoadState = GroupChatLoadState.None,
        /** 当前操作关联的会话 ID。 */
        val sessionId: Long,
        /** 供界面展示或持久化的标题。 */
        val title: String,
        /** 当前群聊包含的成员列表。 */
        val members: List<GroupChatMemberItem>,
        /** 本次生成实际采用的世界书激活策略。 */
        val activeActivationStrategy: GroupChatActivationStrategy,
        /** 当前页面正在展示的一级功能区域。 */
        val page: GroupChatPage = GroupChatPage.Conversation,
        /** 单聊消息列表、输入和生成生命周期状态。 */
        val conversationState: GroupChatConversationState,
        /** 当前页面设置区域的可渲染状态。 */
        val settingsState: GroupChatSettingsState,
        /** 当前会话是否存在可供查看的 Prompt 明细。 */
        val hasPromptInspection: Boolean = false,
        /** 当前是否存在可用于生成的模型配置。 */
        val hasAvailableProvider: Boolean = true,
        /** 当前页面互斥展示的对话框状态。 */
        val dialogState: GroupChatDialogState = GroupChatDialogState.None,
        /** 聊天页背景配置，与单聊共用同一份全局背景设置。 */
        val backgroundState: ChatBackgroundUiState = ChatBackgroundUiState(),
        /** 本群聊是否自己设过背景（false 表示跟随全局设置）。 */
        val hasOwnBackground: Boolean = false,
        /** 当前会话可切换的场景列表；空表示这个群没配场景。 */
        val scenes: List<GroupChatSceneItem> = emptyList(),
        /** 当前生效的场景 ID；空表示不限场景，全员在场。 */
        val activeSceneId: String = "",
        /** 图库挑选对话框是否打开。 */
        val galleryPickerVisible: Boolean = false,
        /**
         * 「+」菜单里可以点的场景移动：进哪个场景、或者从当前场景退回全员。
         *
         * 只放动作不放关键字——自然语言里出现地名太容易误判，
         * 进出场景必须是一次明确的点击。
         */
        val sceneMovements: List<me.kafuuneko.rpclient.libs.groupchat.GroupChatScenes.SceneMovement> = emptyList()
    ) : GroupChatUiState()

    data class Finished(val previous: GroupChatUiState) : GroupChatUiState()

    companion object {
        fun finished(previous: GroupChatUiState): GroupChatUiState {
            if (previous is Finished) return previous
            return Finished(previous)
        }
    }
}

/** 更新未保存的设置草稿，同时保持会话当前正在使用的根状态字段不变。 */
internal fun GroupChatUiState.Normal.withSettingsDraft(
    transform: GroupChatSettingsState.() -> GroupChatSettingsState
): GroupChatUiState.Normal {
    return copy(settingsState = settingsState.transform())
}

/** 群聊消息、成员选择、输入与生成生命周期子状态。 */
data class GroupChatConversationState(
    /** 当前状态或请求包含的消息列表。 */
    val messages: List<GroupChatMessageItem>,
    /** 完整群聊历史中是否存在角色消息，不受当前分页窗口限制。 */
    val hasCharacterMessage: Boolean,
    /** 当前已加载窗口之前是否仍有更早消息。 */
    val canLoadOlderMessages: Boolean = false,
    /** 当前是否正在向列表头部加载更早消息。 */
    val isLoadingOlderMessages: Boolean = false,
    /** 当前手动选中的群聊发言者角色 ID。 */
    val selectedSpeakerId: Long?,
    /** 消息输入框中尚未发送的草稿。 */
    val inputDraft: String = "",
    /** 本轮随消息发出的文档；发送后清空，正文在发送时拼进消息。 */
    val attachedDocuments: List<me.kafuuneko.rpclient.libs.media.AttachedDocument> = emptyList(),
    /** 当前模型生成任务的生命周期状态。 */
    val generationState: GroupChatGenerationState = GroupChatGenerationState.Idle,
    /** 当前已展开显示的推理块 ID 集合。 */
    val expandedThinkBlockIds: Set<String> = emptySet(),
    /** 当前正在编辑的消息 ID；未编辑时为空。 */
    val editingMessageId: Long? = null,
    /** 当前消息编辑器中尚未保存的草稿。 */
    val editingMessageDraft: String = ""
)

/** 群聊设置草稿、候选成员与世界书选择子状态。 */
data class GroupChatSettingsState(
    /** 当前场景采用的世界书激活策略。 */
    val activationStrategy: GroupChatActivationStrategy,
    /** 群聊 Prompt 注入成员角色卡的方式。 */
    val characterCardMode: GroupChatCharacterCardMode = GroupChatCharacterCardMode.Swap,
    /** 群聊轮询时是否允许同一角色连续发言。 */
    val allowSelfResponses: Boolean = false,
    /** 构建群聊 Prompt 时是否包含被禁言成员的角色卡。 */
    val includeMutedCards: Boolean = false,
    /** 群聊是否启用自动选择发言者。 */
    val autoModeEnabled: Boolean = false,
    /** 群聊输出是否移除模型擅自生成的其他成员台词。 */
    val trimOtherSpeakers: Boolean = true,
    /** 群聊场景设定的未保存草稿。 */
    val scenarioDraft: String = "",
    /** 群聊用户备注的未保存草稿。 */
    val userNoteDraft: String = "",
    /** 是否为本群聊单独设置人设；关掉就回到继承全局。 */
    val overridePersona: Boolean = false,
    /** 本群聊里的 user 显示名；空着继承全局。 */
    val userNameDraft: String = "",
    /** 本群聊里的 user 人设；空着继承全局。 */
    val userDescriptionDraft: String = "",
    /** 群聊摘要的未保存草稿。 */
    val summaryDraft: String = "",
    /** 当前会话的自动摘要是否暂停。 */
    val autoSummaryPaused: Boolean = false,
    /** 群聊系统提示词的未保存草稿。 */
    val systemPromptDraft: String = "",
    /** 群聊推进提示词的未保存草稿。 */
    val groupNudgePromptDraft: String = "",
    /** 新建群聊提示词的未保存草稿。 */
    val newGroupChatPromptDraft: String = "",
    /** 群聊标题的未保存草稿。 */
    val titleDraft: String = "",
    /** 当前流程允许选择的角色列表。 */
    val availableCharacters: List<GroupChatAvailableCharacterItem> = emptyList(),
    /** 当前群聊已配置的场景，供设置页编辑。 */
    val scenes: List<GroupChatSceneItem> = emptyList(),
    /** 已保存的动作预设，设置页展示用。 */
    val pokeActions: List<me.kafuuneko.rpclient.libs.poke.PokeAction> = emptyList(),
    /** 动作预设编辑框是否打开。 */
    val pokeActionEditorVisible: Boolean = false,
    /** 动作预设的未保存草稿；打开编辑框时从已保存内容拷一份。 */
    val pokeActionDrafts: List<me.kafuuneko.rpclient.libs.poke.PokeAction> = emptyList(),
    /** 按世界书分组后的条目列表。 */
    val lorebookGroups: List<GroupChatLorebookGroupItem> = emptyList(),
    /** 按搜索条件过滤后实际展示的世界书分组。 */
    val visibleLorebookGroups: List<GroupChatLorebookGroupItem> = lorebookGroups,
    /** 世界书列表当前使用的搜索关键词。 */
    val lorebookQuery: String = ""
)

/** 群聊数据库操作和摘要操作的页面级加载状态。 */
sealed class GroupChatLoadState {
    data object None : GroupChatLoadState()
    data object Loading : GroupChatLoadState()
    data object Deleting : GroupChatLoadState()
    data object Saving : GroupChatLoadState()
    data object Summarizing : GroupChatLoadState()
}

/** 群聊页面互斥显示的业务对话框。 */
sealed class GroupChatDialogState {
    /** 清空上下文的确认框。 */
    data object ConfirmClearContext : GroupChatDialogState()

    /** 摘要被输出额度截断，等待用户前往全局设置调整。 */
    data object SummaryTokenLimit : GroupChatDialogState()

    data object None : GroupChatDialogState()
    data class SessionLorebook(
        val query: String,
        val visibleGroups: List<GroupChatLorebookGroupItem>,
        val enabledEntryIds: Set<Long>
    ) : GroupChatDialogState()
    data class ModelSettingsGuide(
        val title: String,
        val message: String
    ) : GroupChatDialogState()
    data class PromptInspector(val inspection: PromptInspection) : GroupChatDialogState()
    data class DeleteMessageConfirm(val messageId: Long) : GroupChatDialogState()
    data class DeleteSessionConfirm(val title: String) : GroupChatDialogState()

    /**
     * 场景编辑对话框。
     *
     * [sceneId] 为 null 表示新建；[memberIds] 为空表示全员在场——
     * 与运行时口径一致，空集合不是「没人」。
     */
    data class SceneEditor(
        val sceneId: String? = null,
        val name: String = "",
        val memberIds: Set<Long> = emptySet(),
        /**
         * 各成员的出现概率（0–100），只对已勾选的成员有意义。
         *
         * 缺省值是 100：没调过的人保持「勾了就在场」的旧行为。
         */
        val memberChances: Map<Long, Int> = emptyMap(),
        val description: String = "",
        /**
         * 本场只启用这些世界书条目。
         *
         * 空集合同样不是「一条都不用」，而是「这一场不做限制」——
         * 与 [memberIds] 的约定保持一致，否则一个没配过的场景
         * 会顺手把整本书关掉。
         */
        val lorebookEntryIds: Set<Long> = emptySet(),
        /** 这次移动别人看不看得见。 */
        val visibility: me.kafuuneko.rpclient.libs.groupchat.model.SceneVisibility =
            me.kafuuneko.rpclient.libs.groupchat.model.SceneVisibility.Open,
        /** 本场专用背景图（文件 uuid）；空表示沿用会话背景。 */
        val backgroundUuid: String = "",
        /**
         * 说到这些词就自动走进这一场。
         *
         * 只有打开实验性模块「关键字自动换场」时才会被用到；
         * 关着的时候它们只是躺在剧本数据里，不影响任何行为。
         */
        val keywords: List<String> = emptyList(),
        /** 关键词输入框里还没提交的那半个词。 */
        val keywordDraft: String = "",
    ) : GroupChatDialogState()
}

/** 群聊页面当前展示的一级页面。 */
enum class GroupChatPage {
    Conversation,
    Settings
}
