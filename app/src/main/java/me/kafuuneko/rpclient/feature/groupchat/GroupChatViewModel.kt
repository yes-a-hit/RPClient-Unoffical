package me.kafuuneko.rpclient.feature.groupchat

import android.content.Context
import android.net.Uri
import android.os.Bundle
import java.io.ByteArrayOutputStream
import androidx.lifecycle.viewModelScope
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import me.kafuuneko.rpclient.feature.main.model.Route
import me.kafuuneko.rpclient.R
import me.kafuuneko.rpclient.feature.ModelSettingsGuideContent
import me.kafuuneko.rpclient.libs.media.DocumentText
import me.kafuuneko.rpclient.libs.media.MessageImageAction
import me.kafuuneko.rpclient.libs.llm.replaceContentKeepingThink
import me.kafuuneko.rpclient.libs.llm.stripThinkBlock
import me.kafuuneko.rpclient.libs.user.pickUserDescription
import me.kafuuneko.rpclient.libs.user.describeUser
import me.kafuuneko.rpclient.libs.user.pickUserName
import me.kafuuneko.rpclient.libs.media.MessageImageCoordinator
import me.kafuuneko.rpclient.feature.groupchat.model.GroupChatAvailableCharacterItem
import me.kafuuneko.rpclient.feature.groupchat.model.GroupChatGenerationState
import me.kafuuneko.rpclient.feature.groupchat.model.GroupChatMemberItem
import me.kafuuneko.rpclient.feature.groupchat.model.GroupChatMessageItem
import me.kafuuneko.rpclient.feature.groupchat.model.GroupChatSceneItem
import me.kafuuneko.rpclient.feature.groupchat.presentation.GroupChatConversationState
import me.kafuuneko.rpclient.feature.groupchat.presentation.GroupChatDialogState
import me.kafuuneko.rpclient.feature.groupchat.presentation.GroupChatLoadState
import me.kafuuneko.rpclient.feature.groupchat.presentation.GroupChatPage
import me.kafuuneko.rpclient.feature.groupchat.presentation.GroupChatSettingsState
import me.kafuuneko.rpclient.feature.groupchat.presentation.GroupChatUiIntent
import me.kafuuneko.rpclient.feature.groupchat.presentation.GroupChatUiState
import me.kafuuneko.rpclient.feature.groupchat.presentation.GroupChatViewEvent
import me.kafuuneko.rpclient.feature.groupchat.presentation.withSettingsDraft
import me.kafuuneko.rpclient.feature.llmproviderlist.LLMProviderListActivity
import me.kafuuneko.rpclient.feature.noProviderModelSettingsGuide
import me.kafuuneko.rpclient.feature.toGenerationFailurePresentation
import me.kafuuneko.rpclient.feature.worldbooklist.WorldBookListActivity
import me.kafuuneko.rpclient.libs.AppModel
import me.kafuuneko.rpclient.feature.main.MainActivity
import me.kafuuneko.rpclient.libs.core.AppViewEvent
import me.kafuuneko.rpclient.libs.core.CoreViewModelWithEvent
import me.kafuuneko.rpclient.libs.core.UiIntentObserver
import me.kafuuneko.rpclient.libs.groupchat.GroupChatGenerationMode
import me.kafuuneko.rpclient.libs.groupchat.GroupChatOutputSanitizer
import me.kafuuneko.rpclient.libs.groupchat.GroupChatPromptBuilder
import me.kafuuneko.rpclient.libs.groupchat.GroupChatPromptContext
import me.kafuuneko.rpclient.libs.groupchat.GroupChatSpeakerHistory
import me.kafuuneko.rpclient.libs.groupchat.GroupChatSpeakerSelector
import me.kafuuneko.rpclient.libs.groupchat.GroupChatSummaryPromptBuilder
import me.kafuuneko.rpclient.libs.groupchat.model.GroupChatActivationStrategy
import me.kafuuneko.rpclient.libs.groupchat.model.GroupChatLorebookEntryItem
import me.kafuuneko.rpclient.libs.groupchat.model.GroupChatLorebookGroupItem
import me.kafuuneko.rpclient.libs.groupchat.model.toEntity
import me.kafuuneko.rpclient.libs.groupchat.model.toGroupChatActivationStrategy
import me.kafuuneko.rpclient.libs.groupchat.model.toGroupChatCharacterCardMode
import me.kafuuneko.rpclient.libs.groupchat.model.toGroupChatMessageSource
import me.kafuuneko.rpclient.libs.llm.GenerationFailure
import me.kafuuneko.rpclient.libs.llm.ImageInputCapabilityResolver
import me.kafuuneko.rpclient.libs.llm.ImageRequestException
import me.kafuuneko.rpclient.libs.llm.ImageRequestFailure
import me.kafuuneko.rpclient.libs.llm.LLMProviderSelectionResolver
import me.kafuuneko.rpclient.libs.llm.classifyGenerationFailure
import me.kafuuneko.rpclient.libs.llm.model.isOutputTokenLimitReached
import me.kafuuneko.rpclient.libs.llm.model.ImageInputSetting
import me.kafuuneko.rpclient.libs.llm.model.LLMGenerationRequest
import me.kafuuneko.rpclient.libs.llm.model.LLMStreamEvent
import me.kafuuneko.rpclient.libs.room.model.MessageImageInput
import me.kafuuneko.rpclient.libs.media.MessageImageRuntime
import me.kafuuneko.rpclient.libs.media.PickedFileReader
import me.kafuuneko.rpclient.libs.poke.PokeAction
import me.kafuuneko.rpclient.libs.poke.PokeActions
import me.kafuuneko.rpclient.libs.prompt.INITIAL_SUMMARY_CANDIDATE_WINDOW_SIZE
import me.kafuuneko.rpclient.libs.prompt.model.PromptInspection
import me.kafuuneko.rpclient.libs.prompt.model.PromptOmissionReason
import me.kafuuneko.rpclient.libs.prompt.nextSummaryCandidateWindowSize
import me.kafuuneko.rpclient.libs.prompt.resolveCharacterUserMacros
import me.kafuuneko.rpclient.libs.prompt.summaryCandidateMessageLimit
import me.kafuuneko.rpclient.libs.prompt.summarySafeContent
import me.kafuuneko.rpclient.feature.groupchat.logic.GroupChatRegexApplier
import me.kafuuneko.rpclient.libs.regex.RegexMessageProcessor
import me.kafuuneko.rpclient.libs.regex.RegexMessageSource
import me.kafuuneko.rpclient.libs.regex.RegexScriptRepository
import me.kafuuneko.rpclient.libs.regex.RegexScriptRuntime
import me.kafuuneko.rpclient.libs.regex.ScopedRegexScript
import me.kafuuneko.rpclient.libs.room.entity.GroupChatMessage
import me.kafuuneko.rpclient.libs.experimental.ExperimentalFeature
import me.kafuuneko.rpclient.libs.experimental.ExperimentalFlags
import me.kafuuneko.rpclient.libs.groupchat.GroupChatScenes
import me.kafuuneko.rpclient.libs.groupchat.GroupChatSceneTransition
import me.kafuuneko.rpclient.libs.groupchat.model.GroupChatScene
import me.kafuuneko.rpclient.libs.groupchat.model.GroupChatSceneCommand
import me.kafuuneko.rpclient.libs.room.entity.GroupChatSession
import me.kafuuneko.rpclient.libs.room.entity.LLMProvider
import me.kafuuneko.rpclient.libs.room.entity.Lorebook
import me.kafuuneko.rpclient.libs.room.entity.LorebookEntry
import me.kafuuneko.rpclient.libs.room.entity.PageBackgroundEntity
import me.kafuuneko.rpclient.ui.widgets.ChatBackgroundUiState
import me.kafuuneko.rpclient.libs.room.entity.toConfig
import me.kafuuneko.rpclient.libs.room.model.MessageWithImages
import me.kafuuneko.rpclient.libs.room.model.SummaryInputSnapshot
import me.kafuuneko.rpclient.libs.room.repository.CharacterRepository
import me.kafuuneko.rpclient.libs.room.repository.FileRepository
import me.kafuuneko.rpclient.libs.room.repository.GroupChatData
import me.kafuuneko.rpclient.libs.room.repository.GroupChatMemberData
import me.kafuuneko.rpclient.libs.room.repository.GroupChatRepository
import me.kafuuneko.rpclient.libs.room.repository.GroupChatSpeakerSelectionData
import me.kafuuneko.rpclient.libs.room.repository.PageBackgroundRepository
import me.kafuuneko.rpclient.libs.room.repository.GroupChatSummaryGenerationData
import me.kafuuneko.rpclient.libs.room.repository.LLMRepository
import me.kafuuneko.rpclient.libs.room.repository.LorebookRepository
import me.kafuuneko.rpclient.model.toMessageContentParts
import me.kafuuneko.rpclient.utils.filterLorebookGroups
import me.kafuuneko.rpclient.utils.formatTimestamp
import me.kafuuneko.rpclient.utils.toMessageCopyText
import me.kafuuneko.rpclient.utils.toggle
import me.kafuuneko.rpclient.utils.toggleAll
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * 多角色群聊页面的 ViewModel（状态持有者与业务控制器）。
 *
 * 核心职责：
 * - 群聊会话管理：初始化加载、多角色成员（Member）管理（增删、静音、排序微调）、群聊设置（设定/提示词覆盖/卡片模式/激活策略）。
 * - 调度与激活策略（Activation Strategy）：
 *   - 手动选择（Manual）：用户点选指定角色发言。
 *   - 自然选择/轮询等自动策略：基于上一轮对话激活文本（Activation Text）与角色匹配规则，自动挑选本轮一位或多位角色顺序发言。
 * - 自动模式（AutoMode）：支持角色自主交谈，单轮生成结束后在延时后继续触发下一位发言者。
 * - 群聊 Prompt 构建与清洗：
 *   - 聚合所有成员角色卡（Join 合并模式或单独模式）、群聊世界书、多成员正则脚本。
 *   - 使用 [GroupChatOutputSanitizer] 清洗大模型可能冒充其他成员发言的多余文本，支持 `trimOtherSpeakers` 截断。
 * - 群聊流式控制与原子持久化：内存更新 UI 状态，收尾时原子写入消息并更新世界书时序快照。
 * - 分段总结（Summary）：自动/手动多角色群聊增量摘要生成与回滚。
 */
class GroupChatViewModel :
    CoreViewModelWithEvent<GroupChatUiIntent, GroupChatUiState>(
        GroupChatUiState.None
    ), KoinComponent {
    // 数据仓库与服务依赖注入
    private val mFileRepository by inject<FileRepository>()
    private val mPageBackgroundRepository by inject<PageBackgroundRepository>()
    /** 只保存失败批次尚未完成的角色，模式与触发消息作为同一快照更新。 */
    private data class ReplyRetryContext(
        val sessionId: Long,
        val speakers: List<GroupChatMemberData>,
        val generationMode: GroupChatGenerationMode,
        val triggerUserMessageId: Long?,
        /** 本批次共用的在场抽样结果；重试沿用同一份，否则角色会在重试前后换人。 */
        val presentCharacterIds: Set<Long>? = null
    )

    private var mReplyRetryContext: ReplyRetryContext? = null

    /** 从失败角色恢复剩余轮次，已完成回复及用户图片继续保留。 */
    @UiIntentObserver(GroupChatUiIntent.RetryImageReply::class)
    private suspend fun onRetryImageReply() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        if ((uiState.conversationState.generationState as? GroupChatGenerationState.Failed)?.canRetryReply != true) return
        if (mGenerationJob?.isCompleted == false) return
        val retry = mReplyRetryContext ?: return
        // 目标在按钮显示后被删除时，移除入口并给出受控提示。
        val trigger = retry.triggerUserMessageId?.let { mGroupChatRepository.getMessageById(it) }
        if (retry.sessionId != uiState.sessionId ||
            (retry.triggerUserMessageId != null && trigger?.sessionId != uiState.sessionId)) {
            clearReplyRetry()
            refreshState(generationState = GroupChatGenerationState.Failed(mContext.getString(R.string.message_deleted)))
            return
        }
        launchGeneration(
            retry.sessionId,
            retry.speakers,
            retry.generationMode,
            retry.triggerUserMessageId,
            retry.presentCharacterIds
        )
    }

    /** 丢弃旧恢复目标，同时撤下仍显示在失败状态中的重试入口。 */
    private fun clearReplyRetry() {
        mReplyRetryContext = null
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val failed = uiState.conversationState.generationState as? GroupChatGenerationState.Failed ?: return
        uiState.copy(conversationState = uiState.conversationState.copy(
            generationState = failed.copy(canRetryReply = false)
        )).setup()
    }

    /** 结束页面时释放本 ViewModel 拥有的未提交图片。 */
    override fun onCleared() {
        clearReplyRetry()
        super.onCleared()
        CoroutineScope(Dispatchers.IO).launch { mImageCoordinator.releaseDrafts() }
    }

    private val mImageCapabilities by inject<ImageInputCapabilityResolver>()
    private val mImageRuntime by inject<MessageImageRuntime>()
    private val mDocumentStore by inject<me.kafuuneko.rpclient.libs.media.DocumentStore>()
    private val mImageCoordinator by lazy { MessageImageCoordinator(mImageRuntime, mFileRepository) { state ->
        getOrNull<GroupChatUiState.Normal>()?.copy(imageState = state)?.setup()
    } }

    /**
     * 图片选择、编辑与查看共用一套状态；生成过程中禁止修改待发送附件。
     *
     * @param intent 包含用户图片操作的页面意图。
     */
    @UiIntentObserver(GroupChatUiIntent.ImageAction::class)
    private suspend fun onImageAction(intent: GroupChatUiIntent.ImageAction) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val action = intent.action
        if (mImageCoordinator.state.processing && (action is MessageImageAction.Choose ||
                action is MessageImageAction.Remove || action is MessageImageAction.Move)) return
        if (mGenerationJob?.isCompleted == false && action !is MessageImageAction.Load &&
            action !is MessageImageAction.RegisterDisplay && action !is MessageImageAction.ReleaseDisplay &&
            action !is MessageImageAction.Preview && action != MessageImageAction.ClosePreview &&
            action != MessageImageAction.Save && action !is MessageImageAction.SaveResult) return
        // 复制任务独立于串行 Intent 收集，取消按钮才能及时结束云端读取。
        when (action) {
            is MessageImageAction.Picked -> {
                if (mImageCoordinator.state.processing) return
                viewModelScope.launch { mImageCoordinator.handle(action) }
            }
            MessageImageAction.CancelProcessing -> mImageCoordinator.cancelProcessing()

            is MessageImageAction.Choose -> {
                mImageCoordinator.choose(action.editing)
                GroupChatViewEvent.PickImages.tryEmit()
            }
            MessageImageAction.Save -> mImageCoordinator.beginSave()?.let { metadata ->
                GroupChatViewEvent.SaveImage(metadata).tryEmit()
            }
            else -> mImageCoordinator.handle(action)
        }
    }

    /** 打开系统文件选择器，读取文本文件内容填入输入框。 */
    @UiIntentObserver(GroupChatUiIntent.OpenFilePicker::class)
    private fun onOpenFilePicker() {
        GroupChatViewEvent.OpenFilePicker.tryEmit()
    }

    /** 打开图库挑选对话框：从已导入的图片里挑，不经过系统相册。 */
    @UiIntentObserver(GroupChatUiIntent.OpenGalleryPicker::class)
    private fun onOpenGalleryPicker() {
        getOrNull<GroupChatUiState.Normal>()?.copy(galleryPickerVisible = true)?.setup()
    }

    @UiIntentObserver(GroupChatUiIntent.CloseGalleryPicker::class)
    private fun onCloseGalleryPicker() {
        getOrNull<GroupChatUiState.Normal>()?.copy(galleryPickerVisible = false)?.setup()
    }

    /**
     * 把图库挑中的图片加进待发草稿。
     *
     * 这些图早就在应用文件库里了，只登记 UUID，不再复制一遍。
     */
    @UiIntentObserver(GroupChatUiIntent.AttachGalleryImages::class)
    private suspend fun onAttachGalleryImages(intent: GroupChatUiIntent.AttachGalleryImages) {
        getOrNull<GroupChatUiState.Normal>()?.copy(galleryPickerVisible = false)?.setup()
        mImageCoordinator.attachExisting(intent.uuids)
    }

    @UiIntentObserver(GroupChatUiIntent.FilesPicked::class)
    private suspend fun onFilesPicked(intent: GroupChatUiIntent.FilesPicked) {
        if (getOrNull<GroupChatUiState.Normal>() == null) return
        // 文件选择器不限类型，用户可能顺手选了图；先分出来走图片，别当文本读。
        // 分流与读正文都在 PickedFileReader 里，与单聊同一份实现。
        val picked = mFileReader.read(intent.uris)
        if (picked.hasImages) {
            // 与单聊同因：附加文件这条路没有走过「登记选择目标」，不补这一步
            // 图片回来时会被判成无主结果，一律报图片无法处理。
            mImageCoordinator.choose(editing = false)
            mImageCoordinator.handle(MessageImageAction.Picked(picked.images))
        }
        if (!picked.hasDocuments) {
            // 群聊这边原来什么回执都没有，用户只能看到「点了没反应」
            android.util.Log.w(
                "ChatDoc",
                "群聊附加文件没有产生文档：选中=" + picked.pickedCount + " 图片=" + picked.imageCount
            )
            val reason = if (picked.hasImages) {
                "选了 " + picked.pickedCount + " 个，没有可当文档读的（图片 " + picked.imageCount + " 个）"
            } else {
                mContext.getString(R.string.attach_file_unsupported) +
                    "（选中 " + picked.pickedCount + " 个，都读不出正文）"
            }
            AppViewEvent.PopupToastMessage(reason).tryEmit()
            return
        }
        // 文档不塞输入框：几万字正文贴进去既看不清也改不动，
        // 只存文件名与正文，UI 显示成一条可删的附件，发送时再拼进消息。
        val read = picked.documents
        // 正文先落盘：消息体里只留引用，气泡才不会被几万字撑开。
        // 落盘失败不能连累整条链路，否则表现成「点了没反应」。
        val saved = withContext(Dispatchers.IO) {
            read.mapNotNull { document ->
                runCatching { mDocumentStore.save(document) }
                    .onFailure { android.util.Log.w("ChatDoc", "文档落盘失败：" + document.name, it) }
                    .getOrNull()
            }
        }
        if (saved.isEmpty()) {
            AppViewEvent.PopupToastMessage(
                mContext.getString(R.string.attach_file_unsupported)
            ).tryEmit()
            return
        }
        // 与单聊同理：中途有两次 withContext(IO)，onResume 的刷新随时可能插进来，
        // 拿开头那份快照写回会把附件盖掉，表现成「提示成功但界面上什么都没有」。
        attachDocuments(saved)
    }

    /** 撤掉一份文档附件。 */
    @UiIntentObserver(GroupChatUiIntent.RemoveAttachedDocument::class)
    private suspend fun onRemoveAttachedDocument(intent: GroupChatUiIntent.RemoveAttachedDocument) {
        updateState { state ->
            val normal = state as? GroupChatUiState.Normal ?: return@updateState state
            val remaining = normal.conversationState.attachedDocuments
                .filterIndexed { index, _ -> index != intent.index }
            normal.copy(
                conversationState = normal.conversationState.copy(attachedDocuments = remaining)
            )
        }
    }

    /** 把新读到的文档挂到输入区；每次都基于最新状态追加。 */
    private fun attachDocuments(
        added: List<me.kafuuneko.rpclient.libs.media.AttachedDocument>
    ) {
        if (added.isEmpty()) return
        updateState { state ->
            val normal = state as? GroupChatUiState.Normal ?: return@updateState state
            normal.copy(
                conversationState = normal.conversationState.copy(
                    attachedDocuments = normal.conversationState.attachedDocuments + added
                )
            )
        }
        android.util.Log.d(
            "ChatDoc",
            "群聊挂载后当前附件数=" +
                getOrNull<GroupChatUiState.Normal>()?.conversationState?.attachedDocuments?.size
        )
    }

    /**
     * 文件选择器回来的一批 URI 的分流与读正文。
     *
     * 与单聊共用 `libs/media/PickedFileReader.kt` 同一份实现——
     * 两份代码各修过一次 bug 之后就会分叉，所以提取出来。
     */
    private val mFileReader by inject<PickedFileReader>()

    private val mGroupChatRepository by inject<GroupChatRepository>()

    /** 头像缓存：同一角色在一轮渲染里只解码一次。 */
    private val mAvatarImageCache = HashMap<String, androidx.compose.ui.graphics.ImageBitmap?>()

    /** 背景解码缓存：记录上次解析的图片 UUID 与位图，避免每次刷新重解大图。 */
    private var mBackgroundImageCache: Pair<String, androidx.compose.ui.graphics.ImageBitmap?>? = null

    /** 头像缓存：同一角色在一轮渲染里只解码一次。 */
    private val mCharacterRepository by inject<CharacterRepository>()
    private val mLLMRepository by inject<LLMRepository>()
    private val mProviderSelectionResolver by inject<LLMProviderSelectionResolver>()
    private val mPromptBuilder by inject<GroupChatPromptBuilder>()
    private val mSpeakerSelector by inject<GroupChatSpeakerSelector>()
    private val mSummaryPromptBuilder by inject<GroupChatSummaryPromptBuilder>()
    private val mOutputSanitizer by inject<GroupChatOutputSanitizer>()
    private val mLorebookRepository by inject<LorebookRepository>()
    private val mRegexRepository by inject<RegexScriptRepository>()
    private val mRegexApplier by inject<GroupChatRegexApplier>()
    private val mRegexProcessor by inject<RegexMessageProcessor>()
    private val mContext by inject<Context>()

    /** 当前页面绑定的群聊会话 ID。 */
    private var mSessionId: Long? = null
    /** 当前正在运行的模型生成任务协程 Job，用于停止生成并防止并发请求。 */
    private var mGenerationJob: Job? = null
    /** 当前流式生成在数据库中创建的占位消息 ID。 */
    private var mStreamingMessageId: Long? = null
    /** 当前流式生成已累计接收到的原始文本内容。 */
    private var mStreamingContent: String = ""
    /** 本次生成固定绑定的正则脚本列表快照。 */
    private var mStreamingRegexScripts: List<ScopedRegexScript> = emptyList()
    /** 本次生成固定绑定的正则宏快照（包含群聊成员名单等宏）。 */
    private var mStreamingRegexMacros: Map<String, String> = emptyMap()
    /** 标记最终持久化的 Source 正则是否已执行，防止在收尾阶段重复执行。 */
    private var mStreamingRegexApplied: Boolean = false
    /** 最近一次实际发送给模型请求的 Prompt 检查报告。 */
    private var mLastPromptInspection: PromptInspection? = null
    /** 一次成员拖动的原始顺序与等待持久化的最终顺序。 */
    private var mPendingMemberOrder: PendingMemberOrder? = null
    /** 当前消息窗口最早记录的稳定分页游标。 */
    private var mOldestLoadedMessageCursor: GroupChatMessageCursor? = null
    /** 分页消息执行 Display Regex 所需的不含消息正文的群聊聚合快照。 */
    private var mMessageDisplayContext: GroupChatData? = null

    /**
     * 初始化群聊会话。
     *
     * @param intent 包含 sessionId 的初始化意图
     */
    @UiIntentObserver(GroupChatUiIntent.Init::class)
    private suspend fun onInit(intent: GroupChatUiIntent.Init) {
        if (!isStateOf<GroupChatUiState.None>()) return
        // 解析会话 ID
        val sessionId = intent.sessionId?.toLongOrNull()
        if (sessionId == null) {
            finishWithToast(R.string.invalid_session_id)
            return
        }
        mSessionId = sessionId
        // 异步从数据库加载群聊聚合状态
        val state = withContext(Dispatchers.IO) {
            loadState(sessionId, inputDraft = "")
        }
        if (state == null) {
            finishWithToast(R.string.group_chat_not_found)
            return
        }
        // 应用并展示正常群聊 UI 状态
        state.setup()
    }

    /**
     * 页面从后台恢复时的刷新处理，保持当前草稿、选中发言人、生成状态与对话框。
     */
    @UiIntentObserver(GroupChatUiIntent.Resume::class)
    private suspend fun onResume() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        refreshState(
            inputDraft = uiState.conversationState.inputDraft,
            selectedSpeakerId = uiState.conversationState.selectedSpeakerId,
            generationState = uiState.conversationState.generationState,
            editingMessageId = uiState.conversationState.editingMessageId,
            editingMessageDraft = uiState.conversationState.editingMessageDraft,
            dialogState = uiState.dialogState
        )
    }

    /**
     * 用户滚动到群聊消息窗口顶部时向前加载一页历史消息。
     *
     * - 使用创建时间和消息 ID 组成的稳定游标处理同时间消息。
     * - 生成与摘要继续读取完整持久化历史，不依赖当前 UI 消息窗口。
     * - 合并时保留加载期间可能发生的尾部状态更新。
     */
    @UiIntentObserver(GroupChatUiIntent.LoadOlderMessages::class)
    private suspend fun onLoadOlderMessages() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val sessionId = mSessionId ?: return
        val cursor = mOldestLoadedMessageCursor ?: return
        val displayContext = mMessageDisplayContext ?: return
        if (!uiState.conversationState.canLoadOlderMessages ||
            uiState.conversationState.isLoadingOlderMessages
        ) return

        // 先发布加载标记，阻止列表顶部连续发出相同请求
        uiState.copy(
            conversationState = uiState.conversationState.copy(
                isLoadingOlderMessages = true
            )
        ).setup()
        val loadedPage = try {
            withContext(Dispatchers.IO) {
                val page = mGroupChatRepository.getMessagePageBefore(
                    sessionId = sessionId,
                    beforeCreateTime = cursor.createTime,
                    beforeMessageId = cursor.messageId,
                    pageSize = MESSAGE_PAGE_SIZE
                )
                LoadedGroupChatMessagePage(
                    items = displayContext.copy(messages = page.messages).toMessageItems(
                        newerMessageCount = uiState.conversationState.messages.size,
                        messageImages = page.messageImages
                    ),
                    cursor = page.messages.firstOrNull()?.toGroupChatMessageCursor(),
                    canLoadOlderMessages = page.canLoadOlderMessages
                )
            }
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            val currentState = getOrNull<GroupChatUiState.Normal>() ?: return
            currentState.copy(
                conversationState = currentState.conversationState.copy(
                    isLoadingOlderMessages = false
                )
            ).setup()
            return
        }

        // 使用最新状态合并页面，避免覆盖流式生成的末尾消息内容
        val currentState = getOrNull<GroupChatUiState.Normal>() ?: return
        val existingIds = currentState.conversationState.messages.mapTo(mutableSetOf()) { it.id }
        val olderItems = loadedPage.items.filterNot { it.id in existingIds }
        mOldestLoadedMessageCursor = loadedPage.cursor ?: cursor
        currentState.copy(
            conversationState = currentState.conversationState.copy(
                messages = olderItems + currentState.conversationState.messages,
                canLoadOlderMessages = loadedPage.canLoadOlderMessages,
                isLoadingOlderMessages = false
            )
        ).setup()
    }

    /**
     * 处理返回事件。
     *
     * 设置页切回对话页；若正在生成则取消任务、落库已生成内容并退出页面。
     */
    @UiIntentObserver(GroupChatUiIntent.Back::class)
    private suspend fun onBack() {
        val uiState = getOrNull<GroupChatUiState.Normal>()
        if (uiState?.page == GroupChatPage.Settings) {
            refreshState(page = GroupChatPage.Conversation)
            return
        }
        mGenerationJob?.cancelAndJoin()
        clearReplyRetry()
        persistOrDeleteStreamingMessage()
        clearReplyRetry()
        GroupChatUiState.finished(uiStateFlow.value).setup()
    }

    /**
     * 打开群聊设置页面（[GroupChatPage.Settings]）。
     */
    @UiIntentObserver(GroupChatUiIntent.OpenSettings::class)
    private fun onOpenSettings() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        if (mGenerationJob?.isCompleted == false) return
        uiState.copy(page = GroupChatPage.Settings).setup()
    }

    /** 打开当前群聊会话的世界书快捷管理对话框。 */
    @UiIntentObserver(GroupChatUiIntent.ShowSessionLoreDialog::class)
    private fun onShowSessionLoreDialog() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val groups = uiState.settingsState.lorebookGroups
        val enabledEntryIds = groups.flatMap { it.entries }
            .filter { it.enabled }
            .mapTo(mutableSetOf()) { it.id }
        uiState.copy(
            dialogState = GroupChatDialogState.SessionLorebook(
                query = "",
                visibleGroups = groups,
                enabledEntryIds = enabledEntryIds
            )
        ).setup()
    }

    /** 更新群聊快捷管理对话框中的世界书搜索词与过滤结果。 */
    @UiIntentObserver(GroupChatUiIntent.ChangeSessionLorebookDialogQuery::class)
    private fun onChangeSessionLorebookDialogQuery(
        intent: GroupChatUiIntent.ChangeSessionLorebookDialogQuery
    ) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val dialogState = uiState.dialogState as? GroupChatDialogState.SessionLorebook ?: return
        uiState.copy(
            dialogState = dialogState.copy(
                query = intent.value,
                visibleGroups = uiState.settingsState.lorebookGroups.filterForQuery(intent.value)
            )
        ).setup()
    }

    /** 切换群聊快捷管理对话框草稿中的单个条目。 */
    @UiIntentObserver(GroupChatUiIntent.ToggleSessionLorebookDialogEntry::class)
    private fun onToggleSessionLorebookDialogEntry(
        intent: GroupChatUiIntent.ToggleSessionLorebookDialogEntry
    ) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val dialogState = uiState.dialogState as? GroupChatDialogState.SessionLorebook ?: return
        val entryExists = uiState.settingsState.lorebookGroups.any { group ->
            group.entries.any { it.id == intent.entryId }
        }
        if (!entryExists) return
        uiState.copy(
            dialogState = dialogState.copy(
                enabledEntryIds = dialogState.enabledEntryIds.toggle(intent.entryId)
            )
        ).setup()
    }

    /** 切换群聊快捷管理对话框草稿中的整个世界书分组。 */
    @UiIntentObserver(GroupChatUiIntent.ToggleSessionLorebookDialogGroup::class)
    private fun onToggleSessionLorebookDialogGroup(
        intent: GroupChatUiIntent.ToggleSessionLorebookDialogGroup
    ) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val dialogState = uiState.dialogState as? GroupChatDialogState.SessionLorebook ?: return
        // 分组开关始终作用于完整分组，不受当前搜索结果裁剪影响。
        val entryIds = uiState.settingsState.lorebookGroups
            .firstOrNull { it.lorebookId == intent.lorebookId }
            ?.entries
            ?.mapTo(mutableSetOf()) { it.id }
            .orEmpty()
        if (entryIds.isEmpty()) return
        uiState.copy(
            dialogState = dialogState.copy(
                enabledEntryIds = dialogState.enabledEntryIds.toggleAll(entryIds)
            )
        ).setup()
    }

    /** 跳转至全局世界书管理界面，并关闭当前快捷管理对话框。 */
    @UiIntentObserver(GroupChatUiIntent.OpenWorldBookManager::class)
    private fun onOpenWorldBookManager() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        uiState.copy(dialogState = GroupChatDialogState.None).setup()
        AppViewEvent.StartActivity(WorldBookListActivity::class.java).tryEmit()
    }

    /** 关闭摘要额度提示并打开全局设置，返回后可重新发起摘要。 */
    @UiIntentObserver(GroupChatUiIntent.OpenSummarySettings::class)
    private fun onOpenSummarySettings() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        if (uiState.dialogState != GroupChatDialogState.SummaryTokenLimit) return
        uiState.copy(dialogState = GroupChatDialogState.None).setup()
        AppViewEvent.StartActivity(
            MainActivity::class.java,
            extras = Bundle().apply { putString(MainActivity.EXTRA_ROUTE, Route.Setting.name) }
        ).tryEmit()
    }

    /**
     * 打开全局模型服务配置管理界面。
     */
    @UiIntentObserver(GroupChatUiIntent.OpenProviderSettings::class)
    private fun onOpenProviderSettings() {
        val uiState = getOrNull<GroupChatUiState.Normal>()
        uiState?.copy(dialogState = GroupChatDialogState.None)?.setup()
        AppViewEvent.StartActivity(LLMProviderListActivity::class.java).tryEmit()
    }

    /**
     * 打开 Prompt 检查器对话框，展示群聊最近一次请求的 Prompt 组成结构。
     */
    @UiIntentObserver(GroupChatUiIntent.OpenPromptInspector::class)
    private fun onOpenPromptInspector() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val inspection = mLastPromptInspection
        if (inspection == null) {
            AppViewEvent.PopupToastMessageByResId(R.string.prompt_inspector_unavailable).tryEmit()
            return
        }
        uiState.copy(
            dialogState = GroupChatDialogState.PromptInspector(inspection)
        ).setup()
    }

    /**
     * 复制 Prompt 检查器中的指定文本项到剪贴板。
     *
     * @param intent 包含文本内容的意图
     */
    @UiIntentObserver(GroupChatUiIntent.CopyPromptItem::class)
    private fun onCopyPromptItem(intent: GroupChatUiIntent.CopyPromptItem) {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        GroupChatViewEvent.CopyText(intent.text).tryEmit()
    }

    /**
     * 关闭群聊设置页面，切回对话主页面。
     */
    @UiIntentObserver(GroupChatUiIntent.CloseSettings::class)
    private suspend fun onCloseSettings() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        refreshState(
            page = GroupChatPage.Conversation,
            inputDraft = uiState.conversationState.inputDraft,
            selectedSpeakerId = uiState.conversationState.selectedSpeakerId
        )
    }

    /**
     * 修改群聊输入框草稿文本。
     *
     * @param intent 包含草稿文本的意图
     */
    @UiIntentObserver(GroupChatUiIntent.ChangeInputDraft::class)
    private fun onChangeInputDraft(intent: GroupChatUiIntent.ChangeInputDraft) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        uiState.copy(
            conversationState = uiState.conversationState.copy(inputDraft = intent.value)
        ).setup()
    }

    /**
     * 用户点击选择群聊发言者。
     *
     * 行为分发：
     * - 手动模式（Manual）：在 UI 上高亮选中该角色作为下次发送时的发言者。
     * - 自动/其他策略模式：点击头像视为“强制立即触发该成员发言一轮”。
     *
     * @param intent 包含目标角色 ID 的意图
     */
    /**
     * 执行一条场景指令。
     *
     * 除了改 activeSceneId，还会补一条系统旁白说明「谁走了、谁到了」。
     * 不写这条的话，界面是瞬移——上一条还在客厅里说话的人，
     * 下一条就凭空消失了，看着像被静音而不是「人在别处」。
     */
    /**
     * 执行一次场景切换。
     *
     * 场景切换不是换个标题——它是「玩家挪了地方」，对每个人意味不同：
     * 有人跟着走，有人被留下，有人本来就在那儿等着。所以这里做三件事：
     *
     * 1. 算出三拨人（[GroupChatSceneTransition.plan]）
     * 2. 按公开/隐蔽写出旁白，把「谁被留下了」这个事实留在历史里，
     *    后面任何人发言时模型都看得见——吃醋、追问全靠这条
     * 3. 让新场景里的人在切完之后说一句话
     *
     * 第 3 步是必须的：只写旁白不生成的话，界面是一句灰色小字之后什么都没有，
     * 玩家会以为是操作失败。
     */
    private suspend fun applySceneCommand(
        sessionId: Long,
        command: GroupChatSceneCommand
    ) {
        val data = withContext(Dispatchers.IO) {
            mGroupChatRepository.getGroupChatData(sessionId)
        } ?: return
        val session = data.session
        val scenes = GroupChatScenes.decode(session.scenesJson)
        val previous = GroupChatScenes.active(scenes, session.activeSceneId)
        val allIds = data.members.map { it.character.id }
        val nameOf: (Long) -> String = { id ->
            data.members.firstOrNull { it.character.id == id }?.character?.name.orEmpty()
        }

        val target: GroupChatScene? = when (command) {
            GroupChatSceneCommand.NotACommand -> return
            GroupChatSceneCommand.Clear -> null
            is GroupChatSceneCommand.SwitchTo -> {
                val found = GroupChatScenes.findByName(scenes, command.sceneName)
                if (found == null) {
                    AppViewEvent.PopupToastMessage(
                        mContext.getString(R.string.group_chat_scene_not_found, command.sceneName)
                    ).tryEmit()
                    return
                }
                found
            }
        }

        // 原地不动就没必要刷一条旁白，也不该多生成一轮
        if (previous?.id == target?.id) {
            refreshState(inputDraft = "")
            return
        }

        // 目标场景这一轮谁真在，先掷一次骰：旁白、提示词、发言人必须是同一份名单
        val targetPresentIds = GroupChatScenes.presentCharacterIds(target, allIds)
        val plan = GroupChatSceneTransition.plan(
            from = previous,
            to = target,
            allMemberIds = allIds,
            toPresentIds = targetPresentIds,
        )
        val narration = GroupChatSceneTransition.narration(plan, nameOf)
            .map { narrationText(it) }
            .filter { it.isNotBlank() }
            .joinToString("\n")

        withContext(Dispatchers.IO) {
            mGroupChatRepository.updateSession(session.copy(activeSceneId = target?.id.orEmpty()))
            if (narration.isNotBlank()) appendSceneNarration(sessionId, narration)
        }

        AppViewEvent.PopupToastMessage(
            if (target == null) {
                mContext.getString(R.string.group_chat_scene_cleared)
            } else {
                mContext.getString(R.string.group_chat_scene_switched, target.name)
            }
        ).tryEmit()

        refreshState(inputDraft = "")

        // 新场景里得有人应一声：走进空房间也是一件事，该让在场的人表示一下
        val presentIds = (plan.companions + plan.alreadyThere).toSet()
        val speakers = if (presentIds.isEmpty()) {
            val allowed = GroupChatScenes.allowedCharacterIds(target)
            data.members.filter { member ->
                val inScene = targetPresentIds?.let { member.character.id in it } ?: true
                inScene && (allowed == null || member.character.id in allowed)
            }.take(1)
        } else {
            data.members.filter { it.character.id in presentIds }.take(1)
        }
        if (speakers.isNotEmpty() && ensureProviderConfigured()) {
            launchGeneration(
                sessionId = sessionId,
                speakers = speakers,
                presentCharacterIds = targetPresentIds
            )
        }
    }

    /** 把一段旁白片段翻成当前语言的文本。 */
    private fun narrationText(part: GroupChatSceneTransition.Part): String = when (part) {
        is GroupChatSceneTransition.Part.LeaveToEveryone ->
            mContext.getString(R.string.group_chat_scene_back_to_all, part.from)
        is GroupChatSceneTransition.Part.EnterAlone ->
            mContext.getString(R.string.group_chat_scene_enter_alone, part.to)
        is GroupChatSceneTransition.Part.EnterWith ->
            mContext.getString(R.string.group_chat_scene_enter_with, part.companions, part.to)
        is GroupChatSceneTransition.Part.MoveAlone ->
            mContext.getString(R.string.group_chat_scene_move_alone, part.from, part.to)
        is GroupChatSceneTransition.Part.MoveWith ->
            mContext.getString(
                R.string.group_chat_scene_move_with, part.companions, part.from, part.to
            )
        is GroupChatSceneTransition.Part.SlipAway ->
            mContext.getString(R.string.group_chat_scene_slip_away, part.from, part.to)
        is GroupChatSceneTransition.Part.SlipAwayWith ->
            mContext.getString(
                R.string.group_chat_scene_slip_away_with, part.companions, part.from, part.to
            )
        is GroupChatSceneTransition.Part.LeftBehind ->
            mContext.getString(R.string.group_chat_scene_left_behind, part.names, part.from)
        is GroupChatSceneTransition.Part.AlreadyThere ->
            mContext.getString(R.string.group_chat_scene_already_there, part.names)
    }

    /** 写一条场景旁白。放进历史里，下一轮模型顺着它接。 */
    private suspend fun appendSceneNarration(sessionId: Long, text: String) {
        mGroupChatRepository.createMessage(
            sessionId = sessionId,
            source = GroupChatMessage.Source.System,
            content = text,
            speakerCharacterId = null,
            speakerNameSnapshot = ""
        )
    }

    /** 点场景标签切换；传 null 回到不限场景。 */    @UiIntentObserver(GroupChatUiIntent.SwitchScene::class)
    private suspend fun onSwitchScene(intent: GroupChatUiIntent.SwitchScene) {
        val sessionId = mSessionId ?: return
        val target = intent.sceneId
        if (target.isNullOrBlank()) {
            applySceneCommand(sessionId, GroupChatSceneCommand.Clear)
        } else {
            val session = withContext(Dispatchers.IO) {
                mGroupChatRepository.getGroupChatData(sessionId)?.session
            } ?: return
            val scene = GroupChatScenes.decode(session.scenesJson)
                .firstOrNull { it.id == target } ?: return
            applySceneCommand(sessionId, GroupChatSceneCommand.SwitchTo(scene.name))
        }
    }

    @UiIntentObserver(GroupChatUiIntent.SelectSpeaker::class)
    private suspend fun onSelectSpeaker(intent: GroupChatUiIntent.SelectSpeaker) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val member = uiState.members
            .firstOrNull { it.id == intent.characterId } ?: return
        // 手动模式下仅切换 UI 选中的发言人
        if (uiState.activeActivationStrategy == GroupChatActivationStrategy.Manual) {
            if (member.muted) return
            uiState.copy(
                conversationState = uiState.conversationState.copy(
                    selectedSpeakerId = intent.characterId
                )
            ).setup()
            return
        }
        // 自动或其他策略模式下，点击头像视为强制触发该角色立即生成一轮回复
        if (mGenerationJob?.isCompleted == false) return
        val members = withContext(Dispatchers.IO) {
            mGroupChatRepository.getMembers(uiState.sessionId)
        }
        val forcedSpeaker = members.firstOrNull {
            it.character.id == intent.characterId
        } ?: return
        launchGeneration(uiState.sessionId, listOf(forcedSpeaker))
    }

    /**
     * 切换群聊成员的静音（禁言）状态。
     *
     * 保护规则：群聊中必须至少保留一个非静音的活跃成员。
     *
     * @param intent 包含目标角色 ID 的意图
     */
    @UiIntentObserver(GroupChatUiIntent.ToggleMemberMuted::class)
    private suspend fun onToggleMemberMuted(intent: GroupChatUiIntent.ToggleMemberMuted) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        if (mGenerationJob?.isCompleted == false) return
        val member = uiState.members
            .firstOrNull { it.id == intent.characterId } ?: return
        // 保护规则：群聊中必须至少保留一位活跃（未禁言）成员
        if (!member.muted && uiState.members.count { !it.muted } <= 1) {
            AppViewEvent.PopupToastMessageByResId(
                R.string.group_chat_keep_one_active_member
            ).tryEmit()
            return
        }
        // 异步写库更新静音状态
        withContext(Dispatchers.IO) {
            mGroupChatRepository.updateMemberMuted(
                sessionId = uiState.sessionId,
                characterId = member.id,
                muted = !member.muted
            )
        }
        // 刷新状态并清除非法的已选发言人
        refreshState(
            inputDraft = uiState.conversationState.inputDraft,
            selectedSpeakerId = uiState.conversationState.selectedSpeakerId
                ?.takeIf { it != member.id || member.muted }
        )
    }

    /**
     * 校验群聊当前是否存在可用模型服务；若无可用服务则唤起引导弹窗。
     *
     * @return true 表示已就绪，false 表示已拦截并弹出引导
     */
    private suspend fun ensureProviderConfigured(): Boolean {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return false
        if (!uiState.hasAvailableProvider) {
            val guide = noProviderModelSettingsGuide(mContext)
            refreshState(dialogState = guide.toGroupChatDialogState())
            return false
        }
        return true
    }

    /**
     * 发送群聊消息并启动多角色发言流程。
     *
     * 业务流程：
     * - 提取输入并执行用户 Source 正则；
     * - 计算激活文本（若用户有输入则使用用户输入，否则取上一条非系统消息作为激活参考）；
     * - 由 [GroupChatSpeakerSelector] 依激活策略选取本轮发言角色列表（可能为 1 人或多人）；
     * - 若有非空用户输入，持久化用户消息；
     * - 启动 [launchGeneration] 执行多角色发言循环。
     */

    /**
     * 扮演自己：让模型顺着用户人设写一句玩家发言，填进输入框。
     *
     * 只填草稿不落库——用户可能想改，也可能直接弃用。
     * 走非流式：一句话的长度不值得为它铺一套流式状态。
     *
     * 关键在 generationMode = Impersonate：builder 会据此换成
     * impersonationPrompt，并用群聊自身的 userDescription 作为人设，
     * 而不是拿某个成员的卡去写角色台词。
     */
    @UiIntentObserver(GroupChatUiIntent.ImpersonateUser::class)
    private suspend fun onImpersonateUser() {
        val sessionId = mSessionId ?: return
        if (!isStateOf<GroupChatUiState.Normal>()) return
        if (mGenerationJob?.isCompleted == false) {
            AppViewEvent.PopupToastMessageByResId(R.string.generation_already_running).tryEmit()
            return
        }
        mGenerationJob = viewModelScope.launch {
            runCatching {
                val promptData = withContext(Dispatchers.IO) {
                    mGroupChatRepository.getGroupChatPromptData(
                        sessionId = sessionId,
                        maxHistoryMessages = AppModel.maxPromptHistoryMessages.coerceAtLeast(0)
                    )
                } ?: error(mContext.getString(R.string.group_chat_not_found))
                val data = promptData.data
                // 冒名发言不针对某个成员，用第一个成员承载 provider 选择
                val anchor = data.members.firstOrNull()
                    ?: error(mContext.getString(R.string.group_chat_not_found))
                val provider = withContext(Dispatchers.IO) {
                    mProviderSelectionResolver.requireCharacterProvider(anchor.character)
                }
                val lorebookContext = withContext(Dispatchers.IO) {
                    loadLorebookContext(data, anchor)
                }
                val imageReferences = mImageRuntime.prepareCandidates(promptData.messageImages)
                // 附带文件正文：消息里只有引用标记，读盘在这里做完，builder 保持无 IO
                val documentExcerpts = withContext(Dispatchers.IO) {
                    val references = data.messages
                        .flatMap { me.kafuuneko.rpclient.libs.media.DocumentReferencePattern.referencesOf(it.content) }
                        .distinctBy { it.id }
                    mDocumentStore.promptExcerpts(references)
                }
                val buildResult = withContext(Dispatchers.Default) {
                    mPromptBuilder.buildWithMetadata(
                        GroupChatPromptContext(
                            // 人设回落在这里做完：builder 只读 context，
                    // 它不该知道全局设置的存在，否则测试跑不起来
                    session = data.session.copy(
                        userName = pickUserName(
                            data.session.userName,
                            AppModel.resolvedUserName
                        ),
                        userDescription = describeUser(
                            pickUserDescription(
                                data.session.userDescription,
                                AppModel.userDescription
                            ),
                            AppModel.userGender,
                            AppModel.userImageMeaning
                        )
                    ),
                            members = data.members,
                            speaker = anchor.character,
                            messages = data.messages,
                            messageImages = imageReferences.references,
                            unavailableImages = imageReferences.unavailable,
                            protectedUserMessageId = null,
                            totalMessageCount = promptData.totalMessageCount,
                            summary = data.summary?.content.orEmpty(),
                            candidateLorebookEntries = lorebookContext.entries,
                            candidateLorebooks = lorebookContext.lorebooks,
                            recursiveScanningLorebookIds = lorebookContext.recursiveLorebookIds,
                            provider = provider,
                            generationMode = GroupChatGenerationMode.Impersonate,
                            documents = documentExcerpts,
                            regexScripts = mRegexRepository.activeScripts(
                                data.members.map { it.character }
                            )
                        )
                    )
                }
                recordPromptInspection(buildResult.inspection)
                val response = withContext(Dispatchers.IO) {
                    mLLMRepository.generateWithProvider(
                        provider = provider,
                        request = buildResult.request,
                        routingSessionKey = "group-chat-impersonate:$sessionId"
                    )
                }
                val draft = response.content.trim()
                refreshState(
                    inputDraft = if (draft.isBlank()) {
                        getOrNull<GroupChatUiState.Normal>()?.conversationState?.inputDraft.orEmpty()
                    } else {
                        draft
                    },
                    generationState = GroupChatGenerationState.Idle
                )
            }.onFailure { throwable ->
                AppViewEvent.PopupToastMessage(
                    throwable.message ?: mContext.getString(R.string.impersonation_failed)
                ).tryEmit()
            }
        }
    }

    /**
     * 戳一戳。
     *
     * 复用发送链路：把这句话填进草稿再发一遍，
     * 正则、发言人选、上下文都走原有逻辑，不用另开一条路。
     */
    @UiIntentObserver(GroupChatUiIntent.PokeMember::class)
    private suspend fun onPokeMember(intent: GroupChatUiIntent.PokeMember) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        if (!canPoke(uiState)) return
        val actions = loadPokeActions()
        val action = intent.actionId.takeIf { it.isNotBlank() }
            ?.let { id -> actions.firstOrNull { it.id == id } }
            ?: actions.first()
        val poke = PokeActions.render(action, intent.memberName)
        val reaction = AppModel.pokeReaction.trim()
        val text = if (reaction.isBlank()) poke else "$poke\n$reaction"
        // 戳是用户动作，写进草稿后照常发送
        uiState.copy(
            conversationState = uiState.conversationState.copy(inputDraft = text)
        ).setup()
        onSendMessage()
    }

    /**
     * 当前可用的动作列表。
     *
     * `pokePrompt` 是动作系统上线前的老配置，只覆盖「戳一戳」这一条的措辞：
     * 用户当年填过就继续生效，不用逼他按新格式重填一遍。
     */
    /**
     * 做一个不指向任何人的动作。
     *
     * 和戳一戳同一条发送链路，区别只在于模板里没有 `{name}`——
     * 群聊里「对谁做」没有明确对象，所以只放这类自主动作。
     */
    @UiIntentObserver(GroupChatUiIntent.PerformSelfAction::class)
    private suspend fun onPerformSelfAction(intent: GroupChatUiIntent.PerformSelfAction) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        if (!canPoke(uiState)) return
        val action = loadPokeActions().firstOrNull { it.id == intent.actionId } ?: return
        // 带 {name} 的动作在群聊里没有落点，静默忽略比随便挑一个人安全
        if (action.template.contains("{name}")) return
        val reaction = AppModel.pokeReaction.trim()
        val text = if (reaction.isBlank()) action.template else action.template + "\n" + reaction
        uiState.copy(
            conversationState = uiState.conversationState.copy(inputDraft = text)
        ).setup()
        onSendMessage()
    }

    /**
     * 打开系统选图，挑一张当本群聊的背景。
     *
     * 只取一张：背景是铺满整页的底图，多选没有意义。
     */
    @UiIntentObserver(GroupChatUiIntent.PickSessionBackground::class)
    private suspend fun onPickSessionBackground() {
        GroupChatViewEvent.PickBackgroundImage.tryEmit()
    }

    /** 选图回来，落库后只刷新背景相关的两个字段，避免整页重载。 */
    @UiIntentObserver(GroupChatUiIntent.SessionBackgroundPicked::class)
    private suspend fun onSessionBackgroundPicked(intent: GroupChatUiIntent.SessionBackgroundPicked) {
        val sessionId = mSessionId ?: return
        val stored = mPageBackgroundRepository.setImageFromUri(
            page = PageBackgroundEntity.groupPage(sessionId),
            uri = intent.uri
        )
        if (stored == null) {
            AppViewEvent.PopupToastMessageByResId(R.string.image_prepare_failed).tryEmit()
            return
        }
        refreshBackgroundOnly(sessionId, hasOwn = true)
    }

    /** 丢掉本群聊的背景，回到跟全局一致。 */
    @UiIntentObserver(GroupChatUiIntent.ClearSessionBackground::class)
    private suspend fun onClearSessionBackground() {
        val sessionId = mSessionId ?: return
        mPageBackgroundRepository.clearImage(PageBackgroundEntity.groupPage(sessionId))
        refreshBackgroundOnly(sessionId, hasOwn = false)
    }

    /** 只更新背景相关的两个字段，其它状态原样保留。 */
    private suspend fun refreshBackgroundOnly(sessionId: Long, hasOwn: Boolean) {
        val backgroundState = resolveBackgroundState(sessionId)
        updateState { state ->
            if (state is GroupChatUiState.Normal) {
                state.copy(backgroundState = backgroundState, hasOwnBackground = hasOwn)
            } else {
                state
            }
        }
    }

    private fun loadPokeActions(): List<PokeAction> {
        val stored = PokeActions.parse(AppModel.pokeActions)
        val legacy = AppModel.pokePrompt.trim()
        if (legacy.isEmpty()) return stored
        return stored.map { action ->
            if (action.id == PokeActions.KEY_POKE) action.copy(template = legacy) else action
        }
    }

    /** 生成中或没配模型时不能戳，免得点了没反应还看不出原因。 */
    private fun canPoke(uiState: GroupChatUiState.Normal): Boolean {
        if (mGenerationJob?.isCompleted == false) {
            AppViewEvent.PopupToastMessageByResId(R.string.generation_already_running).tryEmit()
            return false
        }
        if (mImageCoordinator.state.processing) return false
        return true
    }

    @UiIntentObserver(GroupChatUiIntent.OpenPokeActionEditor::class)
    private suspend fun onOpenPokeActionEditor() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        uiState.updateSettings {
            it.copy(
                pokeActions = loadPokeActions(),
                pokeActionDrafts = loadPokeActions(),
                pokeActionEditorVisible = true
            )
        }
    }

    @UiIntentObserver(GroupChatUiIntent.ClosePokeActionEditor::class)
    private suspend fun onClosePokeActionEditor() {
        getOrNull<GroupChatUiState.Normal>()?.updateSettings {
            it.copy(pokeActionEditorVisible = false, pokeActionDrafts = emptyList())
        }
    }

    @UiIntentObserver(GroupChatUiIntent.ChangePokeAction::class)
    private suspend fun onChangePokeAction(intent: GroupChatUiIntent.ChangePokeAction) {
        getOrNull<GroupChatUiState.Normal>()?.updateSettings { settings ->
            settings.copy(
                pokeActionDrafts = settings.pokeActionDrafts.map { action ->
                    if (action.id == intent.id) {
                        action.copy(label = intent.label, template = intent.template)
                    } else {
                        action
                    }
                }
            )
        }
    }

    @UiIntentObserver(GroupChatUiIntent.AddPokeAction::class)
    private suspend fun onAddPokeAction() {
        getOrNull<GroupChatUiState.Normal>()?.updateSettings { settings ->
            // id 只用于内部对应，用户看不到；用递增序号保证不和现有条目撞
            val nextId = "custom_" + (settings.pokeActionDrafts.size + 1)
            settings.copy(
                pokeActionDrafts = settings.pokeActionDrafts +
                    PokeAction(id = nextId, label = "", template = "（{name}）")
            )
        }
    }

    @UiIntentObserver(GroupChatUiIntent.RemovePokeAction::class)
    private suspend fun onRemovePokeAction(intent: GroupChatUiIntent.RemovePokeAction) {
        getOrNull<GroupChatUiState.Normal>()?.updateSettings { settings ->
            settings.copy(
                pokeActionDrafts = settings.pokeActionDrafts.filterNot { it.id == intent.id }
            )
        }
    }

    @UiIntentObserver(GroupChatUiIntent.SavePokeActions::class)
    private suspend fun onSavePokeActions() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val drafts = uiState.settingsState.pokeActionDrafts
            .filter { it.label.isNotBlank() || it.template.isNotBlank() }
        if (drafts.isEmpty()) {
            AppViewEvent.PopupToastMessage(mContext.getString(R.string.poke_actions_need_one)).tryEmit()
            return
        }
        AppModel.pokeActions = PokeActions.serialize(drafts)
        uiState.updateSettings {
            it.copy(
                pokeActions = drafts,
                pokeActionDrafts = emptyList(),
                pokeActionEditorVisible = false
            )
        }
    }

    /** 设置子状态统一走这里改，避免每处都手写整树 copy。 */
    private fun GroupChatUiState.Normal.updateSettings(
        transform: (GroupChatSettingsState) -> GroupChatSettingsState
    ) {
        copy(settingsState = transform(settingsState)).setup()
    }

    @UiIntentObserver(GroupChatUiIntent.SendMessage::class)
    private suspend fun onSendMessage() {
        try {
            val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
            if (!ensureProviderConfigured()) return
            // 并发拦截
            if (mGenerationJob?.isCompleted == false) {
                AppViewEvent.PopupToastMessageByResId(
                    R.string.generation_already_running
                ).tryEmit()
                return
            }
            val sessionId = mSessionId ?: return
            if (mImageCoordinator.state.processing) return
            clearReplyRetry()
            val images = mImageCoordinator.draftInputs()
            val rawInput = uiState.conversationState.inputDraft.trim()
            // 场景指令不进模型：它是给系统看的命令，喂给 LLM 只会被当成一句台词念出来
            val sceneCommand = GroupChatScenes.parseCommand(rawInput)
            if (sceneCommand !is GroupChatSceneCommand.NotACommand) {
                applySceneCommand(sessionId, sceneCommand)
                return
            }
            // 实验性：关键字换场。默认关闭，开了也只在明确命中场景关键词时才动，
            // 否则一句「厨房里好像有动静」会把整场搬走
            if (ExperimentalFlags.isEnabled(ExperimentalFeature.SceneKeywordSwitch) &&
                rawInput.isNotBlank()
            ) {
                val session = withContext(Dispatchers.IO) {
                    mGroupChatRepository.getGroupChatData(sessionId)
                }?.session
                if (session != null) {
                    val matched = GroupChatScenes.matchByKeyword(
                        scenes = GroupChatScenes.decode(session.scenesJson),
                        text = rawInput,
                        activeSceneId = session.activeSceneId,
                    )
                    if (matched != null) {
                        applySceneCommand(
                            sessionId,
                            GroupChatSceneCommand.SwitchTo(matched.name)
                        )
                        return
                    }
                }
            }
            val selectionData = withContext(Dispatchers.IO) {
                mGroupChatRepository.getSpeakerSelectionData(
                    sessionId = sessionId,
                    includeSpeakerPool = rawInput.isBlank() && images.isEmpty()
                )
            } ?: return
            // 本轮在场名单只掷一次：提示词、发言人选择共用同一份结果。
            // 每轮独立抽样，角色才会像在「活动」而不是永远钉在原地。
            val presentCharacterIds = GroupChatScenes.presentCharacterIds(
                GroupChatScenes.active(
                    GroupChatScenes.decode(selectionData.session.scenesJson),
                    selectionData.session.activeSceneId
                ),
                selectionData.members.map { it.character.id }
            )
            val initialData = GroupChatData(
                session = selectionData.session,
                // 只有在场的人参与本轮发言与角色卡注入，不在场的连名字都不该进 Prompt
                members = presentCharacterIds?.let { ids ->
                    selectionData.members.filter { it.character.id in ids }
                } ?: selectionData.members,
                messages = emptyList(),
                summary = null
            )
            // 执行用户输入端 Source 正则
            val attachments = uiState.conversationState.attachedDocuments
            // 附件进了发送流程就从输入区摘掉，避免下一次又被拼一遍
            if (attachments.isNotEmpty()) {
                updateState { state ->
                    val normal = state as? GroupChatUiState.Normal ?: return@updateState state
                    normal.copy(
                        conversationState = normal.conversationState.copy(
                            attachedDocuments = emptyList()
                        )
                    )
                }
            }
            // 文档正文只拼在落库的消息上，不参与场景指令解析与发言者选择——
            // 那两步看的是「用户说了什么」，不是「文件里写了什么」。
            val input = applyUserRegex(initialData, rawInput) +
                if (attachments.isEmpty()) "" else
                    "\n\n" + attachments.joinToString("\n\n") { it.renderForMessage() }
            val isUserInput = rawInput.isNotBlank() || images.isNotEmpty() || attachments.isNotEmpty()
            // 确定激活文本（若有用户输入使用用户输入，否则使用上一条消息）
            val activationText = if (isUserInput) {
                input
            } else {
                selectionData.latestNonSystemContent
            }
            // 由调度策略选择器选出本轮发言角色列表
            val speakers = mSpeakerSelector.select(
                session = initialData.session,
                members = initialData.members,
                history = selectionData.toSpeakerHistory(),
                activationText = activationText,
                isUserInput = isUserInput,
                manualCharacterId = uiState.conversationState.selectedSpeakerId
            )
            if (speakers.isEmpty()) {
                AppViewEvent.PopupToastMessageByResId(
                    R.string.group_chat_select_speaker
                ).tryEmit()
                return
            }
            if (images.isNotEmpty()) {
                val unsupported = speakers.any {
                    mImageCapabilities.resolve(mProviderSelectionResolver.requireCharacterProvider(it.character).toConfig()) ==
                        ImageInputSetting.Unsupported
                }
                if (unsupported) {
                    AppViewEvent.PopupToastMessageByResId(R.string.image_error_unsupported).tryEmit()
                    return
                }
            }
            // 若有用户输入则持久化一条 User 消息；保护只属于本次选出的角色。
            val triggerUserMessageId = if (isUserInput && (input.isNotBlank() || images.isNotEmpty())) {
                mImageCoordinator.submit { finalInputs ->
                    mGroupChatRepository.createUserMessageWithImages(
                        sessionId = sessionId,
                        content = input,
                        // 草稿里的图有两种来路：本轮处理的（Prepared）和直接从图库挑的
                        // （Existing，文件早已入库）。两者都要落进消息附件。
                        images = finalInputs,
                        speakerNameSnapshot = initialData.session.userName
                    ).key.messageId
                }
            } else null
            // 切换 UI 为生成中状态并启动多角色生成循环
            refreshState(
                inputDraft = "",
                selectedSpeakerId = uiState.conversationState.selectedSpeakerId,
                generationState = GroupChatGenerationState.Generating(
                    speakerName = speakers.first().character.name,
                    current = 1,
                    total = speakers.size
                )
            )
            launchGeneration(
                sessionId,
                speakers,
                triggerUserMessageId = triggerUserMessageId,
                presentCharacterIds = presentCharacterIds
            )
        } catch (error: Exception) {
            currentCoroutineContext().ensureActive()
            val failure = error.toGenerationFailurePresentation(mContext, R.string.image_error_invalid)
            failure?.let { AppViewEvent.PopupToastMessage(it.message).tryEmit() }
        }
    }

    /**
     * 停止当前的群聊生成任务。
     *
     * 取消协程、执行 Source 正则、落库已生成部分内容，并恢复 UI 空闲状态。
     */
    @UiIntentObserver(GroupChatUiIntent.StopGeneration::class)
    private suspend fun onStopGeneration() {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        clearReplyRetry()
        val job = mGenerationJob ?: return
        if (job.isCompleted) return
        job.cancelAndJoin()
        clearReplyRetry()
        applyStreamingAiRegex()
        persistOrDeleteStreamingMessage()
        refreshState(generationState = GroupChatGenerationState.Idle)
    }

    /**
     * 手动触发立即总结群聊历史。
     */
    @UiIntentObserver(GroupChatUiIntent.SummarizeNow::class)
    private suspend fun onSummarizeNow() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        if (mGenerationJob?.isCompleted == false) return
        if (!ensureProviderConfigured()) return
        uiState.copy(loadState = GroupChatLoadState.Summarizing).setup()
        summarizeSession(uiState.sessionId, showToast = true)
        refreshState(
            page = uiState.page,
            generationState = GroupChatGenerationState.Idle
        )
    }

    /**
     * 恢复/回滚至上一版群聊摘要。
     */
    @UiIntentObserver(GroupChatUiIntent.RestorePreviousSummary::class)
    private suspend fun onRestorePreviousSummary() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        if (mGenerationJob?.isCompleted == false) return
        val restored = withContext(Dispatchers.IO) {
            mGroupChatRepository.restorePreviousSummary(uiState.sessionId)
        }
        AppViewEvent.PopupToastMessageByResId(
            if (restored) R.string.summary_restored else R.string.no_previous_summary
        ).tryEmit()
        refreshState(page = GroupChatPage.Settings)
    }

    /**
     * 修改群聊标题草稿。
     *
     * @param intent 包含新标题文本的意图
     */
    @UiIntentObserver(GroupChatUiIntent.ChangeTitle::class)
    private fun onChangeTitle(intent: GroupChatUiIntent.ChangeTitle) {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        updateSettingsState { copy(titleDraft = intent.value) }
    }

    /**
     * 修改群聊场景设定（Scenario）草稿。
     *
     * @param intent 包含场景设定文本的意图
     */
    @UiIntentObserver(GroupChatUiIntent.ChangeScenario::class)
    private fun onChangeScenario(intent: GroupChatUiIntent.ChangeScenario) {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        updateSettingsState { copy(scenarioDraft = intent.value) }
    }

    /**
     * 修改群聊用户备注（User Note）草稿。
     *
     * @param intent 包含用户备注文本的意图
     */
    @UiIntentObserver(GroupChatUiIntent.ToggleOverridePersona::class)
    private fun onToggleOverridePersona(intent: GroupChatUiIntent.ToggleOverridePersona) {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        updateSettingsState {
            if (intent.enabled) {
                // 打开时预填全局值，省得从空白开始重写
                copy(
                    overridePersona = true,
                    userNameDraft = AppModel.resolvedUserName,
                    userDescriptionDraft = AppModel.userDescription
                )
            } else {
                // 关掉就清空，真回到继承
                copy(
                    overridePersona = false,
                    userNameDraft = "",
                    userDescriptionDraft = ""
                )
            }
        }
    }

    /** 改本群聊的 user 显示名；清空即继承全局。 */
    @UiIntentObserver(GroupChatUiIntent.ChangeUserName::class)
    private fun onChangeUserName(intent: GroupChatUiIntent.ChangeUserName) {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        updateSettingsState { copy(userNameDraft = intent.value) }
    }

    /** 改本群聊的 user 人设；清空即继承全局。 */
    @UiIntentObserver(GroupChatUiIntent.ChangeUserDescription::class)
    private fun onChangeUserDescription(intent: GroupChatUiIntent.ChangeUserDescription) {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        updateSettingsState { copy(userDescriptionDraft = intent.value) }
    }

    @UiIntentObserver(GroupChatUiIntent.ChangeUserNote::class)
    private fun onChangeUserNote(intent: GroupChatUiIntent.ChangeUserNote) {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        updateSettingsState { copy(userNoteDraft = intent.value) }
    }

    /**
     * 修改群聊摘要正文草稿。
     *
     * @param intent 包含摘要文本的意图
     */
    @UiIntentObserver(GroupChatUiIntent.ChangeSummary::class)
    private fun onChangeSummary(intent: GroupChatUiIntent.ChangeSummary) {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        updateSettingsState { copy(summaryDraft = intent.value) }
    }

    /**
     * 切换群聊自动总结是否暂停。
     *
     * @param intent 包含暂停标志的意图
     */
    @UiIntentObserver(GroupChatUiIntent.ToggleAutoSummaryPaused::class)
    private fun onToggleAutoSummaryPaused(
        intent: GroupChatUiIntent.ToggleAutoSummaryPaused
    ) {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        updateSettingsState { copy(autoSummaryPaused = intent.paused) }
    }

    /**
     * 修改群聊系统提示词覆盖（System Prompt Override）草稿。
     *
     * @param intent 包含系统提示词文本的意图
     */
    @UiIntentObserver(GroupChatUiIntent.ChangeSystemPrompt::class)
    private fun onChangeSystemPrompt(intent: GroupChatUiIntent.ChangeSystemPrompt) {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        updateSettingsState { copy(systemPromptDraft = intent.value) }
    }

    /**
     * 修改群聊推进提示词（Group Nudge Prompt）草稿。
     *
     * @param intent 包含推进提示词文本的意图
     */
    @UiIntentObserver(GroupChatUiIntent.ChangeGroupNudgePrompt::class)
    private fun onChangeGroupNudgePrompt(
        intent: GroupChatUiIntent.ChangeGroupNudgePrompt
    ) {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        updateSettingsState { copy(groupNudgePromptDraft = intent.value) }
    }

    /**
     * 修改新群聊提示词覆盖（New Group Chat Prompt）草稿。
     *
     * @param intent 包含新群聊提示词文本的意图
     */
    @UiIntentObserver(GroupChatUiIntent.ChangeNewGroupChatPrompt::class)
    private fun onChangeNewGroupChatPrompt(
        intent: GroupChatUiIntent.ChangeNewGroupChatPrompt
    ) {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        updateSettingsState { copy(newGroupChatPromptDraft = intent.value) }
    }

    /**
     * 选择群聊成员激活/发言策略（如 Manual, Natural, RoundRobin 等）。
     *
     * @param intent 包含所选激活策略的意图
     */
    @UiIntentObserver(GroupChatUiIntent.SelectActivationStrategy::class)
    private fun onSelectActivationStrategy(
        intent: GroupChatUiIntent.SelectActivationStrategy
    ) {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        updateSettingsState { copy(activationStrategy = intent.strategy) }
    }

    /**
     * 选择角色卡注入模式（单独注入当前发言者卡 vs 合并注入所有成员角色卡）。
     *
     * @param intent 包含所选角色卡模式的意图
     */
    @UiIntentObserver(GroupChatUiIntent.SelectCharacterCardMode::class)
    private fun onSelectCharacterCardMode(
        intent: GroupChatUiIntent.SelectCharacterCardMode
    ) {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        updateSettingsState { copy(characterCardMode = intent.mode) }
    }

    /**
     * 切换合并卡模式下是否包含被禁言/静音成员的角色卡。
     *
     * @param intent 包含开关标志的意图
     */
    @UiIntentObserver(GroupChatUiIntent.ToggleIncludeMutedCards::class)
    private fun onToggleIncludeMutedCards(
        intent: GroupChatUiIntent.ToggleIncludeMutedCards
    ) {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        updateSettingsState { copy(includeMutedCards = intent.enabled) }
    }

    /**
     * 切换群聊自动模式（AutoMode）。
     *
     * 开启后，在非手动模式下，单轮角色生成完成后将在短暂延时后自动触发下一位角色发言，形成自主群聊。
     *
     * @param intent 包含自动模式开关的意图
     */
    @UiIntentObserver(GroupChatUiIntent.ToggleAutoMode::class)
    private fun onToggleAutoMode(intent: GroupChatUiIntent.ToggleAutoMode) {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        updateSettingsState { copy(autoModeEnabled = intent.enabled) }
    }

    /**
     * 切换是否在生成结果中裁剪其他角色的冒充发言内容。
     *
     * @param intent 包含开关标志的意图
     */
    @UiIntentObserver(GroupChatUiIntent.ToggleTrimOtherSpeakers::class)
    private fun onToggleTrimOtherSpeakers(
        intent: GroupChatUiIntent.ToggleTrimOtherSpeakers
    ) {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        updateSettingsState { copy(trimOtherSpeakers = intent.enabled) }
    }

    /**
     * 切换是否允许同一角色连续多轮发言（Self-Responses）。
     *
     * @param intent 包含开关标志的意图
     */
    @UiIntentObserver(GroupChatUiIntent.ToggleAllowSelfResponses::class)
    private fun onToggleAllowSelfResponses(
        intent: GroupChatUiIntent.ToggleAllowSelfResponses
    ) {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        updateSettingsState { copy(allowSelfResponses = intent.enabled) }
    }

    /**
     * 搜索过滤群聊设置页中的世界书条目列表。
     *
     * @param intent 包含搜索关键字的意图
     */
    @UiIntentObserver(GroupChatUiIntent.ChangeLorebookQuery::class)
    private fun onChangeLorebookQuery(intent: GroupChatUiIntent.ChangeLorebookQuery) {
        if (!isStateOf<GroupChatUiState.Normal>()) return
        updateSettingsState {
            copy(
                lorebookQuery = intent.value,
                visibleLorebookGroups = lorebookGroups.filterForQuery(intent.value)
            )
        }
    }

    /**
     * 保存群聊设置到数据库。
     *
     * 仅在摘要正文确有变动时才调用 updateCurrentSummary 更新覆盖边界，避免重复写入。
     */
    @UiIntentObserver(GroupChatUiIntent.SaveSettings::class)
    private suspend fun onSaveSettings() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        uiState.copy(loadState = GroupChatLoadState.Saving).setup()
        // 异步将设置页表单修改持久化至群聊会话记录
        withContext(Dispatchers.IO) {
            val session = mGroupChatRepository.getSessionById(uiState.sessionId)
                ?: return@withContext
            mGroupChatRepository.updateSession(
                session.copy(
                    title = uiState.settingsState.titleDraft.trim().ifBlank { session.title },
                    scenario = uiState.settingsState.scenarioDraft.trim(),
                    userNote = uiState.settingsState.userNoteDraft.trim(),
                    userName = uiState.settingsState.userNameDraft.trim(),
                    userDescription = uiState.settingsState.userDescriptionDraft.trim(),
                    activationStrategy = uiState.settingsState.activationStrategy.toEntity(),
                    allowSelfResponses = uiState.settingsState.allowSelfResponses,
                    characterCardMode = uiState.settingsState.characterCardMode.toEntity(),
                    includeMutedCards = uiState.settingsState.includeMutedCards,
                    autoModeEnabled = uiState.settingsState.autoModeEnabled,
                    trimOtherSpeakers = uiState.settingsState.trimOtherSpeakers,
                    autoSummaryPaused = uiState.settingsState.autoSummaryPaused,
                    systemPromptOverride = uiState.settingsState.systemPromptDraft.trim(),
                    groupNudgePromptOverride = uiState.settingsState.groupNudgePromptDraft.trim(),
                    newGroupChatPromptOverride = uiState.settingsState.newGroupChatPromptDraft.trim()
                )
            )
            // 若摘要草稿有变更，更新当前摘要正文
            if (uiState.settingsState.summaryDraft != uiState.settingsState.summaryDraft.trim()) {
                mGroupChatRepository.updateCurrentSummary(
                    uiState.sessionId,
                    uiState.settingsState.summaryDraft.trim()
                )
            } else {
                val currentSummary = mGroupChatRepository
                    .getGroupChatData(uiState.sessionId)
                    ?.summary
                    ?.content
                    .orEmpty()
                if (currentSummary != uiState.settingsState.summaryDraft) {
                    mGroupChatRepository.updateCurrentSummary(
                        uiState.sessionId,
                        uiState.settingsState.summaryDraft
                    )
                }
            }
        }
        // 保存完成后重载会话数据并返回群聊对话页
        refreshState(page = GroupChatPage.Conversation)
    }

    /**
     * 切换群聊会话中单个世界书条目的启用/禁用状态。
     *
     * @param intent 包含条目 ID 的意图
     */
    @UiIntentObserver(GroupChatUiIntent.ToggleLorebookEntry::class)
    private suspend fun onToggleLorebookEntry(
        intent: GroupChatUiIntent.ToggleLorebookEntry
    ) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        // 计算切换后的启用条目集合
        val enabledIds = uiState.settingsState.lorebookGroups
            .flatMap { it.entries }
            .filter { it.enabled }
            .map { it.id }
            .toMutableSet()
        if (!enabledIds.add(intent.entryId)) enabledIds.remove(intent.entryId)
        // 异步保存条目配置至数据库
        withContext(Dispatchers.IO) {
            mGroupChatRepository.updateSessionLorebookEntryIds(
                uiState.sessionId,
                enabledIds.toList()
            )
        }
        // 刷新当前页面
        refreshState(page = uiState.page)
    }

    /**
     * 批量切换群聊会话中指定世界书的所有条目启用/禁用状态。
     *
     * @param intent 包含世界书 ID 的意图
     */
    @UiIntentObserver(GroupChatUiIntent.ToggleLorebook::class)
    private suspend fun onToggleLorebook(intent: GroupChatUiIntent.ToggleLorebook) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val entryIds = uiState.settingsState.lorebookGroups
            .firstOrNull { it.lorebookId == intent.lorebookId }
            ?.entries
            ?.mapTo(mutableSetOf()) { it.id }
            .orEmpty()
        if (entryIds.isEmpty()) return
        // 批量反转目标世界书下全部条目的勾选状态
        val enabledIds = uiState.settingsState.lorebookGroups
            .flatMap { it.entries }
            .filter { it.enabled }
            .mapTo(mutableSetOf()) { it.id }
            .toggleAll(entryIds)
        // 异步保存至数据库
        withContext(Dispatchers.IO) {
            mGroupChatRepository.updateSessionLorebookEntryIds(
                uiState.sessionId,
                enabledIds.toList()
            )
        }
        // 刷新页面
        refreshState(page = uiState.page)
    }

    /**
     * 确认并保存快捷管理对话框中的世界书条目选择。
     */
    @UiIntentObserver(GroupChatUiIntent.ConfirmSessionLorebookSelection::class)
    private suspend fun onConfirmSessionLorebookSelection() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val dialogState = uiState.dialogState as? GroupChatDialogState.SessionLorebook ?: return
        // 提交前剔除已经被删除的条目 ID，再一次性覆盖群聊会话配置。
        val validEntryIds = uiState.settingsState.lorebookGroups
            .flatMap { it.entries }
            .mapTo(mutableSetOf()) { it.id }
        val enabledEntryIds = dialogState.enabledEntryIds.intersect(validEntryIds)
        withContext(Dispatchers.IO) {
            mGroupChatRepository.updateSessionLorebookEntryIds(
                uiState.sessionId,
                enabledEntryIds.toList()
            )
        }
        refreshState(
            page = uiState.page,
            dialogState = GroupChatDialogState.None
        )
    }

    /**
     * 向群聊中添加新成员角色。
     *
     * @param intent 包含待添加角色 ID 的意图
     */
    @UiIntentObserver(GroupChatUiIntent.AddMember::class)
    private suspend fun onAddMember(intent: GroupChatUiIntent.AddMember) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        withContext(Dispatchers.IO) {
            mGroupChatRepository.addMember(uiState.sessionId, intent.characterId)
        }
        refreshState(page = uiState.page)
    }

    /**
     * 从群聊中移除成员角色。
     *
     * 约束：群聊至少需要保留 2 位成员。
     *
     * @param intent 包含待移除角色 ID 的意图
     */
    @UiIntentObserver(GroupChatUiIntent.RemoveMember::class)
    private suspend fun onRemoveMember(intent: GroupChatUiIntent.RemoveMember) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        runCatching {
            withContext(Dispatchers.IO) {
                mGroupChatRepository.removeMember(uiState.sessionId, intent.characterId)
            }
        }.onFailure {
            AppViewEvent.PopupToastMessageByResId(R.string.group_chat_select_two_characters).tryEmit()
        }
        refreshState(page = uiState.page)
    }

    /**
     * 调整群聊成员在列表中的顺序位置。
     *
     * @param intent 包含角色 ID 和相对位移 offset 的意图
     */
    @UiIntentObserver(GroupChatUiIntent.MoveMember::class)
    private suspend fun onMoveMember(intent: GroupChatUiIntent.MoveMember) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        withContext(Dispatchers.IO) {
            mGroupChatRepository.moveMember(
                uiState.sessionId,
                intent.characterId,
                intent.offset
            )
        }
        refreshState(page = uiState.page)
    }

    /** 在内存中即时重排群聊成员，为长按拖动提供连续反馈。 */
    @UiIntentObserver(GroupChatUiIntent.ReorderMember::class)
    private fun onReorderMember(intent: GroupChatUiIntent.ReorderMember) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        if (uiState.page != GroupChatPage.Settings) return
        val fromIndex = uiState.members.indexOfFirst { it.id == intent.fromCharacterId }
        val toIndex = uiState.members.indexOfFirst { it.id == intent.toCharacterId }
        if (fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) return
        val originalIds = mPendingMemberOrder?.originalCharacterIds
            ?: uiState.members.map { it.id }
        // 拖动期间只更新页面状态，避免每次跨越成员都触发数据库刷新
        val reordered = uiState.members.toMutableList().apply {
            add(toIndex, removeAt(fromIndex))
        }
        mPendingMemberOrder = PendingMemberOrder(
            originalCharacterIds = originalIds,
            orderedCharacterIds = reordered.map { it.id }
        )
        uiState.copy(members = reordered).setup()
    }

    /** 拖动结束后以一次数据库事务提交成员最终顺序。 */
    @UiIntentObserver(GroupChatUiIntent.CommitMemberOrder::class)
    private suspend fun onCommitMemberOrder() {
        val pendingOrder = mPendingMemberOrder ?: return
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        if (uiState.page != GroupChatPage.Settings) return
        mPendingMemberOrder = null
        val committed = runCatching {
            withContext(Dispatchers.IO) {
                mGroupChatRepository.reorderMembers(
                    sessionId = uiState.sessionId,
                    orderedCharacterIds = pendingOrder.orderedCharacterIds
                )
            }
        }.getOrDefault(false)
        if (committed) return
        // 写入失败时恢复手势开始前的顺序，不影响设置页的其他未保存草稿
        val memberById = uiState.members.associateBy { it.id }
        val restored = pendingOrder.originalCharacterIds.mapNotNull(memberById::get)
        if (restored.size == uiState.members.size) {
            uiState.copy(members = restored).setup()
        }
    }

    /**
     * 开始编辑指定的群聊历史消息。
     *
     * @param intent 包含待编辑消息 ID 的意图
     */
    @UiIntentObserver(GroupChatUiIntent.StartEditMessage::class)
    private suspend fun onStartEditMessage(intent: GroupChatUiIntent.StartEditMessage) {
        if (mImageCoordinator.state.submitting) return
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        if (mGenerationJob?.isCompleted == false) return
        val message = uiState.conversationState.messages
            .firstOrNull { it.id == intent.messageId } ?: return
        // 异步从数据库读取未经 Display 正则修改的原始文本
        val rawContent = withContext(Dispatchers.IO) {
            mGroupChatRepository.getMessageById(intent.messageId)
                ?.takeIf { it.sessionId == uiState.sessionId }
                ?.content
        } ?: return
        mImageCoordinator.startEditing(message.imageUuids)
        // 将 UI 切换为编辑模式并填入草稿
        uiState.copy(
            imageState = mImageCoordinator.state,
            conversationState = uiState.conversationState.copy(
                editingMessageId = message.id,
                // 编辑框只放正文，思维链不进来
                editingMessageDraft = stripThinkBlock(rawContent)
            )
        ).setup()
    }

    /**
     * 复制群聊消息的展示内容到剪贴板。
     *
     * 全局设置不允许思考块进入上下文时，复制同样排除已保存的思考内容。
     *
     * @param intent 包含目标消息 ID 的意图
     */
    @UiIntentObserver(GroupChatUiIntent.CopyMessage::class)
    private suspend fun onCopyMessage(intent: GroupChatUiIntent.CopyMessage) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val message = uiState.conversationState.messages
            .firstOrNull { it.id == intent.messageId } ?: return
        val copyText = message.content.toMessageCopyText(
            includeThinkBlocks = AppModel.includeThinkInContext
        )
        if (copyText.isBlank()) return
        GroupChatViewEvent.CopyText(copyText).emit()
    }

    /**
     * 展开/折叠消息中的思考过程块。
     *
     * @param intent 包含思考块 ID 的意图
     */
    @UiIntentObserver(GroupChatUiIntent.ToggleThinkBlock::class)
    private fun onToggleThinkBlock(intent: GroupChatUiIntent.ToggleThinkBlock) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val ids = uiState.conversationState.expandedThinkBlockIds
        uiState.copy(
            conversationState = uiState.conversationState.copy(
                expandedThinkBlockIds = if (intent.blockId in ids) {
                    ids - intent.blockId
                } else {
                    ids + intent.blockId
                }
            )
        ).setup()
    }

    /**
     * 更新正在编辑的群聊消息草稿。
     *
     * @param intent 包含草稿文本的意图
     */
    @UiIntentObserver(GroupChatUiIntent.ChangeEditingMessageDraft::class)
    private fun onChangeEditingMessageDraft(
        intent: GroupChatUiIntent.ChangeEditingMessageDraft
    ) {
        if (mImageCoordinator.state.submitting) return
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        if (uiState.conversationState.editingMessageId == null) return
        uiState.copy(
            conversationState = uiState.conversationState.copy(
                editingMessageDraft = intent.value
            )
        ).setup()
    }

    /**
     * 保存对单条群聊消息的编辑。
     *
     * 根据消息来源分别应用 User 或 Character 的 Source 正则后持久化写库。
     */
    @UiIntentObserver(GroupChatUiIntent.SaveEditingMessage::class)
    private suspend fun onSaveEditingMessage() {
        if (mImageCoordinator.state.processing) return
        try {
            val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
            val messageId = uiState.conversationState.editingMessageId ?: return
            if (mImageCoordinator.state.processing || (uiState.conversationState.editingMessageDraft.isBlank() && mImageCoordinator.state.editing.isEmpty())) return
            val data = mMessageDisplayContext ?: return
            val message = mGroupChatRepository.getMessageById(messageId)
                ?.takeIf { it.sessionId == uiState.sessionId } ?: return
            mImageCoordinator.submit(editing = true) { finalInputs ->
                // 新增附件在提交前处理，保留项直接沿用原来的仓库文件。
                val content = withContext(Dispatchers.IO) {
                    when (message.source) {
                        GroupChatMessage.Source.User -> applyUserRegex(
                            data, uiState.conversationState.editingMessageDraft.trim(), isEdit = true
                        )
                        GroupChatMessage.Source.Character -> applyAiRegex(
                            data, uiState.conversationState.editingMessageDraft.trim(),
                            message.speakerNameSnapshot, isEdit = true
                        )
                        GroupChatMessage.Source.System -> uiState.conversationState.editingMessageDraft.trim()
                    }
                    // 正则动的只是正文，思维链按原文接回去
                    .let { edited ->
                        replaceContentKeepingThink(message.content, edited)
                    }
                }
                mGroupChatRepository.editMessageWithImages(uiState.sessionId, messageId, content, finalInputs)
            }
            // 退出编辑状态并刷新 UI
            refreshState(editingMessageId = null, editingMessageDraft = "")
        } catch (error: Exception) {
            currentCoroutineContext().ensureActive()
            val failure = error.toGenerationFailurePresentation(mContext, R.string.image_error_invalid)
            failure?.let { AppViewEvent.PopupToastMessage(it.message).tryEmit() }
        }
    }

    /**
     * 取消编辑消息，重置草稿与状态。
     */
    @UiIntentObserver(GroupChatUiIntent.CancelEditingMessage::class)
    private suspend fun onCancelEditingMessage() {
        if (mImageCoordinator.state.submitting) return
        mImageCoordinator.cancelProcessing()
        mImageCoordinator.cancelEditing()
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        uiState.copy(
            conversationState = uiState.conversationState.copy(
                editingMessageId = null,
                editingMessageDraft = ""
            )
        ).setup()
    }

    /**
     * 点击删除单条群聊消息，弹出确认删除对话框。
     *
     * @param intent 包含待删除消息 ID 的意图
     */
    @UiIntentObserver(GroupChatUiIntent.DeleteMessageClick::class)
    private fun onDeleteMessageClick(intent: GroupChatUiIntent.DeleteMessageClick) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        if (mGenerationJob?.isCompleted == false) return
        if (uiState.conversationState.messages.none { it.id == intent.messageId }) return
        uiState.copy(
            dialogState = GroupChatDialogState.DeleteMessageConfirm(intent.messageId)
        ).setup()
    }

    /**
     * 确认删除单条群聊消息。
     */
    @UiIntentObserver(GroupChatUiIntent.ConfirmDeleteMessage::class)
    private suspend fun onConfirmDeleteMessage() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val dialog = uiState.dialogState as? GroupChatDialogState.DeleteMessageConfirm ?: return
        if (mGenerationJob?.isCompleted == false) return
        withContext(Dispatchers.IO) {
            mGroupChatRepository.deleteMessage(dialog.messageId)
        }
        if (mReplyRetryContext?.triggerUserMessageId == dialog.messageId) clearReplyRetry()
        refreshState(
            editingMessageId = null,
            editingMessageDraft = "",
            dialogState = GroupChatDialogState.None
        )
    }

    /**
     * 从指定角色消息处重生成。
     *
     * 删除从该消息开始的所有后续消息，并由该消息的原发言角色重新生成一条回复。
     *
     * @param intent 包含待重生成消息 ID 的意图
     */
    @UiIntentObserver(GroupChatUiIntent.RegenerateMessage::class)
    private suspend fun onRegenerateMessage(intent: GroupChatUiIntent.RegenerateMessage) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        if (mGenerationJob?.isCompleted == false) return
        if (!ensureProviderConfigured()) return
        val message = withContext(Dispatchers.IO) {
            mGroupChatRepository.getMessageById(intent.messageId)
        }?.takeIf { it.sessionId == uiState.sessionId } ?: return
        if (message.source != GroupChatMessage.Source.Character) return
        val members = withContext(Dispatchers.IO) {
            mGroupChatRepository.getMembers(uiState.sessionId)
        }
        val speaker = members.firstOrNull {
            it.character.id == message.speakerCharacterId
        } ?: return
        // 从数据库中截断删除从该消息开始的所有后续历史记录
        withContext(Dispatchers.IO) {
            mGroupChatRepository.deleteMessagesFrom(message.id)
        }
        // 切换 UI 为生成中状态
        refreshState(
            editingMessageId = null,
            editingMessageDraft = "",
            generationState = GroupChatGenerationState.Generating(
                speakerName = speaker.character.name,
                current = 1,
                total = 1
            )
        )
        // 重新以 Regenerate 模式触发该角色的生成流程
        launchGeneration(
            sessionId = uiState.sessionId,
            speakers = listOf(speaker),
            generationMode = GroupChatGenerationMode.Regenerate
        )
    }

    /**
     * 由最后一条角色消息的原发言者续写下一条回复。
     *
     * 业务流程：
     * - 查找最后一条角色消息及其发言者（Speaker）；
     * - 以 [GroupChatGenerationMode.Continue] 模式调用大模型；
     * - 续写结果依然作为一条新消息保存，避免直接破坏已存在的历史记录。
     */
    @UiIntentObserver(GroupChatUiIntent.ContinueLast::class)
    private suspend fun onContinueLast() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        if (mGenerationJob?.isCompleted == false) return
        if (!ensureProviderConfigured()) return
        val last = withContext(Dispatchers.IO) {
            mGroupChatRepository.getLatestCharacterMessage(uiState.sessionId)
        } ?: return
        val members = withContext(Dispatchers.IO) {
            mGroupChatRepository.getMembers(uiState.sessionId)
        }
        // 提取最后一条角色消息及对应角色发言者
        val speaker = members.firstOrNull {
            it.character.id == last.speakerCharacterId
        } ?: return
        launchGeneration(
            sessionId = uiState.sessionId,
            speakers = listOf(speaker),
            generationMode = GroupChatGenerationMode.Continue
        )
    }

    /**
     * 点击删除当前群聊会话，弹出二次确认对话框。
     */
    @UiIntentObserver(GroupChatUiIntent.DeleteSessionClick::class)
    private fun onDeleteSessionClick() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        if (mGenerationJob?.isCompleted == false) return
        uiState.copy(
            dialogState = GroupChatDialogState.DeleteSessionConfirm(uiState.title)
        ).setup()
    }

    /**
     * 确认删除当前群聊会话，从数据库删除并关闭退出当前页面。
     */

    @UiIntentObserver(GroupChatUiIntent.ClearConversationContextClick::class)
    private fun onClearConversationContextClick() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        uiState.copy(dialogState = GroupChatDialogState.ConfirmClearContext).setup()
    }

    /**
     * 清空上下文重来。
     *
     * 消息与摘要一起清——只删消息的话模型还会从摘要里带着上一轮的结论。
     * 群聊条目、成员与所有会话级设置保留。
     */
    @UiIntentObserver(GroupChatUiIntent.ConfirmClearConversationContext::class)
    private suspend fun onConfirmClearContext() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val sessionId = mSessionId ?: return
        if (mGenerationJob?.isCompleted == false) {
            AppViewEvent.PopupToastMessageByResId(R.string.stop_generation_before_deleting).tryEmit()
            uiState.copy(dialogState = GroupChatDialogState.None).setup()
            return
        }
        uiState.copy(dialogState = GroupChatDialogState.None).setup()
        withContext(Dispatchers.IO) {
            mGroupChatRepository.clearMessages(sessionId)
        }
        refreshState()
    }

    @UiIntentObserver(GroupChatUiIntent.ConfirmDeleteSession::class)
    private suspend fun onConfirmDeleteSession() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        if (uiState.dialogState !is GroupChatDialogState.DeleteSessionConfirm) return
        if (mGenerationJob?.isCompleted == false) return
        uiState.copy(
            loadState = GroupChatLoadState.Deleting,
            dialogState = GroupChatDialogState.None
        ).setup()
        withContext(Dispatchers.IO) {
            mGroupChatRepository.deleteSession(uiState.sessionId)
            // 会话没了，它专用的背景也没有主人了；不清会一直占着一张图
            mPageBackgroundRepository.clearByPrefix(PageBackgroundEntity.groupPage(uiState.sessionId))
        }
        clearReplyRetry()
        GroupChatUiState.finished(uiStateFlow.value).setup()
    }

    /**
     * 关闭当前展示的弹窗对话框。
     */
    @UiIntentObserver(GroupChatUiIntent.DismissDialog::class)
    private fun onDismissDialog() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        uiState.copy(dialogState = GroupChatDialogState.None).setup()
    }

    @UiIntentObserver(GroupChatUiIntent.OpenSceneEditor::class)
    private suspend fun onOpenSceneEditor(intent: GroupChatUiIntent.OpenSceneEditor) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val session = withContext(Dispatchers.IO) {
            mGroupChatRepository.getGroupChatData(uiState.sessionId)?.session
        } ?: return
        val target = intent.sceneId?.let { id ->
            GroupChatScenes.decode(session.scenesJson).firstOrNull { it.id == id }
        }
        // 「全员」第一次被打开时还没有配置，用一个默认名让它能直接保存
        val isDefaultScene = intent.sceneId == GroupChatScenes.DEFAULT_SCENE_ID
        uiState.copy(
            dialogState = GroupChatDialogState.SceneEditor(
                sceneId = intent.sceneId,
                name = target?.name
                    ?: if (isDefaultScene) mContext.getString(R.string.group_chat_scene_all) else "",
                memberIds = target?.characterIds?.toSet().orEmpty(),
                memberChances = target?.memberChances.orEmpty(),
                description = target?.description.orEmpty(),
                lorebookEntryIds = target?.lorebookEntryIds?.toSet().orEmpty(),
                visibility = target?.visibility
                    ?: me.kafuuneko.rpclient.libs.groupchat.model.SceneVisibility.Open,
                backgroundUuid = target?.backgroundUuid.orEmpty(),
                keywords = target?.keywords.orEmpty(),
            )
        ).setup()
    }

    @UiIntentObserver(GroupChatUiIntent.ChangeSceneEditorName::class)
    private fun onChangeSceneEditorName(intent: GroupChatUiIntent.ChangeSceneEditorName) {
        updateSceneEditor { it.copy(name = intent.value) }
    }

    @UiIntentObserver(GroupChatUiIntent.ChangeSceneEditorDescription::class)
    private fun onChangeSceneEditorDescription(
        intent: GroupChatUiIntent.ChangeSceneEditorDescription
    ) {
        updateSceneEditor { it.copy(description = intent.value) }
    }

    @UiIntentObserver(GroupChatUiIntent.ToggleSceneEditorMember::class)
    private fun onToggleSceneEditorMember(intent: GroupChatUiIntent.ToggleSceneEditorMember) {
        updateSceneEditor { editor ->
            val next = editor.memberIds.toMutableSet()
            if (!next.add(intent.characterId)) next.remove(intent.characterId)
            // 取消勾选时顺手清掉概率：留着只会让下次重新勾选时莫名其妙带着旧值
            editor.copy(
                memberIds = next,
                memberChances = editor.memberChances.filterKeys { it in next }
            )
        }
    }

    @UiIntentObserver(GroupChatUiIntent.ChangeSceneEditorMemberChance::class)
    private fun onChangeSceneEditorMemberChance(
        intent: GroupChatUiIntent.ChangeSceneEditorMemberChance
    ) {
        updateSceneEditor { editor ->
            editor.copy(
                memberChances = editor.memberChances + (intent.characterId to intent.chance.coerceIn(0, 100))
            )
        }
    }

    @UiIntentObserver(GroupChatUiIntent.ToggleSceneEditorLorebookEntry::class)
    private fun onToggleSceneEditorLorebookEntry(
        intent: GroupChatUiIntent.ToggleSceneEditorLorebookEntry
    ) {
        updateSceneEditor { editor ->
            val next = editor.lorebookEntryIds.toMutableSet()
            if (!next.add(intent.entryId)) next.remove(intent.entryId)
            editor.copy(lorebookEntryIds = next)
        }
    }

    private fun updateSceneEditor(transform: (GroupChatDialogState.SceneEditor) -> GroupChatDialogState.SceneEditor) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val editor = uiState.dialogState as? GroupChatDialogState.SceneEditor ?: return
        uiState.copy(dialogState = transform(editor)).setup()
    }

    @UiIntentObserver(GroupChatUiIntent.ChangeSceneEditorVisibility::class)
    private fun onChangeSceneEditorVisibility(
        intent: GroupChatUiIntent.ChangeSceneEditorVisibility
    ) {
        updateSceneEditor { it.copy(visibility = intent.value) }
    }

    @UiIntentObserver(GroupChatUiIntent.ChangeSceneEditorKeywordDraft::class)
    private fun onChangeSceneEditorKeywordDraft(
        intent: GroupChatUiIntent.ChangeSceneEditorKeywordDraft
    ) {
        updateSceneEditor { it.copy(keywordDraft = intent.value) }
    }

    /**
     * 把输入框里的词收进关键词表。
     *
     * 允许多个词用逗号或顿号一次粘进来：主人抄剧本设定时通常是
     * 一整串「厨房、灶台、做饭」，逼他一格一个太折腾。
     */
    @UiIntentObserver(GroupChatUiIntent.AddSceneEditorKeyword::class)
    private fun onAddSceneEditorKeyword() {
        updateSceneEditor { editor ->
            val incoming = editor.keywordDraft
                .split(',', '，', '、', ';', '；')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (incoming.isEmpty()) {
                editor.copy(keywordDraft = "")
            } else {
                editor.copy(
                    keywords = (editor.keywords + incoming).distinct(),
                    keywordDraft = ""
                )
            }
        }
    }

    @UiIntentObserver(GroupChatUiIntent.RemoveSceneEditorKeyword::class)
    private fun onRemoveSceneEditorKeyword(
        intent: GroupChatUiIntent.RemoveSceneEditorKeyword
    ) {
        updateSceneEditor { it.copy(keywords = it.keywords.filterNot { k -> k == intent.keyword }) }
    }

    @UiIntentObserver(GroupChatUiIntent.PickSceneBackground::class)
    private fun onPickSceneBackground() {
        GroupChatViewEvent.PickSceneBackgroundImage.tryEmit()
    }

    /**
     * 场景背景先存成文件再记 uuid，和会话背景走同一条存储链路。
     *
     * 编辑器还没保存时也要能挑图——这时 uuid 先挂在草稿上，
     * 点保存才落进场景；取消的话文件留着，下次能选回来。
     */
    @UiIntentObserver(GroupChatUiIntent.SceneBackgroundPicked::class)
    private suspend fun onSceneBackgroundPicked(intent: GroupChatUiIntent.SceneBackgroundPicked) {
        val uuid = runCatching {
            withContext(Dispatchers.IO) { mFileRepository.saveFile(intent.uri) }
        }.getOrNull()
        if (uuid.isNullOrBlank()) {
            AppViewEvent.PopupToastMessageByResId(R.string.image_prepare_failed).tryEmit()
            return
        }
        updateSceneEditor { it.copy(backgroundUuid = uuid) }
    }

    @UiIntentObserver(GroupChatUiIntent.ClearSceneBackground::class)
    private fun onClearSceneBackground() {
        updateSceneEditor { it.copy(backgroundUuid = "") }
    }

    @UiIntentObserver(GroupChatUiIntent.SaveSceneEditor::class)
    private suspend fun onSaveSceneEditor() {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val editor = uiState.dialogState as? GroupChatDialogState.SceneEditor ?: return
        val name = editor.name.trim()
        // 无名场景在标签行里无法点选，等于建了一个点不动的死条目
        if (name.isEmpty()) return
        val session = withContext(Dispatchers.IO) {
            mGroupChatRepository.getGroupChatData(uiState.sessionId)?.session
        } ?: return
        val existing = GroupChatScenes.decode(session.scenesJson)
        val sceneId = editor.sceneId ?: UUID.randomUUID().toString()
        val scene = GroupChatScene(
            id = sceneId,
            name = name,
            description = editor.description.trim(),
            characterIds = editor.memberIds.toList(),
            // 只存真正调过的人：100% 是默认值，写进 JSON 只会让配置看起来更乱
            memberChances = editor.memberChances
                .filterKeys { it in editor.memberIds }
                .filterValues { it in 0..99 },
            lorebookEntryIds = editor.lorebookEntryIds.toList(),
            visibility = editor.visibility,
            backgroundUuid = editor.backgroundUuid,
            keywords = editor.keywords,
        )
        val updated = if (existing.any { it.id == sceneId }) {
            existing.map { if (it.id == sceneId) scene else it }
        } else {
            existing + scene
        }
        withContext(Dispatchers.IO) {
            mGroupChatRepository.updateSession(
                session.copy(scenesJson = GroupChatScenes.encode(updated))
            )
        }
        uiState.copy(dialogState = GroupChatDialogState.None).setup()
        refreshState()
    }

    @UiIntentObserver(GroupChatUiIntent.DeleteScene::class)
    private suspend fun onDeleteScene(intent: GroupChatUiIntent.DeleteScene) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val session = withContext(Dispatchers.IO) {
            mGroupChatRepository.getGroupChatData(uiState.sessionId)?.session
        } ?: return
        val remaining = GroupChatScenes.decode(session.scenesJson)
            .filterNot { it.id == intent.sceneId }
        // 删掉的正好是当前场景时必须一起清空，否则发言者过滤会指向一个不存在的场景
        val activeId = if (session.activeSceneId == intent.sceneId) "" else session.activeSceneId
        withContext(Dispatchers.IO) {
            mGroupChatRepository.updateSession(
                session.copy(
                    scenesJson = GroupChatScenes.encode(remaining),
                    activeSceneId = activeId
                )
            )
        }
        uiState.copy(dialogState = GroupChatDialogState.None).setup()
        refreshState()
    }

    /**
     * 启动一轮或自动多轮的群聊多角色生成循环。
     *
     * 调度架构：
     * - 批次标识（batchId）：本次触发选出的多位角色共享同一个生成批次 ID。
     * - 顺序生成：按选定顺序依次调用 [generateSpeakerReply] 生成回复。
     * - 自动模式循环（AutoMode Loop）：
     *   - 单轮结束后，若开启了 `autoModeEnabled` 且激活策略非手动（Manual），则延迟 [AUTO_MODE_DELAY_MS]（500ms）；
     *   - 从数据库重新加载最新群聊快照，依据上一轮的最后消息重新计算下一轮发言者列表，实现连续交谈；
     *   - 直至无发言者被激活或用户手动停止。
     * - 自动总结监测：普通生成结束后触发 [maybeAutoSummarize]；续写保留原有单次生成行为。
     *
     * @param sessionId 会话 ID
     * @param speakers 本轮被选中的发言成员列表
     * @param generationMode 生成模式（Normal, Regenerate, Continue 等）
     * @param triggerUserMessageId 仅本批次保护的已提交用户消息，无新输入时为空
     */
    private fun launchGeneration(
        sessionId: Long,
        speakers: List<GroupChatMemberData>,
        generationMode: GroupChatGenerationMode = GroupChatGenerationMode.Normal,
        triggerUserMessageId: Long? = null,
        /** 本轮在场抽样结果；同一批次内所有角色共用，避免提示词与选人各抽一次。 */
        presentCharacterIds: Set<Long>? = null
    ) {
        clearReplyRetry()
        mGenerationJob = viewModelScope.launch {
            runCatching {
                var pendingSpeakers = speakers
                var nextGenerationMode = generationMode
                var batchTriggerMessageId = triggerUserMessageId
                // 调用方没给抽样结果时在这里补一次：手动点某个角色、
                // 失败重试这些入口不该各自漏掉概率过滤
                var batchPresentIds = presentCharacterIds ?: withContext(Dispatchers.IO) {
                    val data = mGroupChatRepository.getGroupChatData(sessionId)
                    if (data == null) {
                        null
                    } else {
                        GroupChatScenes.presentCharacterIds(
                            GroupChatScenes.active(
                                GroupChatScenes.decode(data.session.scenesJson),
                                data.session.activeSceneId
                            ),
                            data.members.map { it.character.id }
                        )
                    }
                }
                // 循环处理待发言角色列表（支持单批次及 AutoMode 自动追加的多轮批次）
                while (pendingSpeakers.isNotEmpty()) {
                    // 被选中的发言人一定在场：否则提示词会写「他不在这一场」却让他说话
                    if (batchPresentIds != null) {
                        batchPresentIds = batchPresentIds!! + pendingSpeakers.map { it.character.id }
                    }
                    generateReplyBatch(
                        ReplyRetryContext(
                            sessionId = sessionId,
                            speakers = pendingSpeakers,
                            generationMode = nextGenerationMode,
                            triggerUserMessageId = batchTriggerMessageId,
                            presentCharacterIds = batchPresentIds
                        )
                    )
                    // 用户触发批次已完成，AutoMode 下一轮恢复普通历史窗口和生成模式。
                    batchTriggerMessageId = null
                    nextGenerationMode = GroupChatGenerationMode.Normal
                    // 加载最新群聊快照
                    val nextData = withContext(Dispatchers.IO) {
                        mGroupChatRepository.getSpeakerSelectionData(sessionId)
                    } ?: break
                    // 自动模式下重新选出下一轮发言角色
                    pendingSpeakers = if (
                        generationMode != GroupChatGenerationMode.Continue &&
                        nextData.session.autoModeEnabled &&
                        nextData.session.activationStrategy !=
                        GroupChatSession.ActivationStrategy.Manual
                    ) {
                        delay(AUTO_MODE_DELAY_MS.milliseconds)
                        // 每一轮重新掷骰：角色是按「这一刻在不在场」说话的，
                        // 不能整场沿用开场的名单
                        val scene = GroupChatScenes.active(
                            GroupChatScenes.decode(nextData.session.scenesJson),
                            nextData.session.activeSceneId
                        )
                        batchPresentIds = GroupChatScenes.presentCharacterIds(
                            scene,
                            nextData.members.map { it.character.id }
                        )
                        val sceneMembers = batchPresentIds?.let { ids ->
                            nextData.members.filter { it.character.id in ids }
                        } ?: nextData.members
                        mSpeakerSelector.select(
                            session = nextData.session,
                            members = sceneMembers,
                            history = nextData.toSpeakerHistory(),
                            activationText = nextData.latestNonSystemContent,
                            isUserInput = false,
                            manualCharacterId = null
                        )
                    } else {
                        batchPresentIds = null
                        emptyList()
                    }
                }
                // 续写仅追加一条回复，保持原入口不自动总结的语义。
                if (generationMode != GroupChatGenerationMode.Continue) maybeAutoSummarize(sessionId)
                // 恢复 UI 为空闲状态
                refreshState(generationState = GroupChatGenerationState.Idle)
            }.onFailure { throwable ->
                // 异常处理：收尾当前流式消息并更新失败状态
                val failure = throwable.toGenerationFailurePresentation(
                    mContext,
                    if (generationMode == GroupChatGenerationMode.Continue) R.string.continue_generation_failed
                    else R.string.generation_failed
                ) ?: return@onFailure
                val guideDialog = failure.modelSettingsGuide?.toGroupChatDialogState()
                persistOrDeleteStreamingMessage()
                refreshState(
                    generationState = GroupChatGenerationState.Failed(failure.message),
                    dialogState = guideDialog ?: GroupChatDialogState.None
                )
                if (guideDialog == null) {
                    AppViewEvent.PopupToastMessage(failure.message).tryEmit()
                }
            }
        }
    }

    /** 顺序执行同一用户触发的发言批次，每完成一个角色就推进恢复快照。 */
    private suspend fun generateReplyBatch(batch: ReplyRetryContext) {
        val batchId = UUID.randomUUID().toString()
        var mode = batch.generationMode
        mReplyRetryContext = batch
        preflightImageSpeakers(batch.sessionId, batch.speakers, batch.triggerUserMessageId)
        // 特殊模式只属于首位角色，恢复快照始终描述下一次实际要执行的操作。
        batch.speakers.forEachIndexed { index, speaker ->
            currentCoroutineContext().ensureActive()
            generateSpeakerReply(
                sessionId = batch.sessionId,
                speaker = speaker,
                batchId = batchId,
                current = index + 1,
                total = batch.speakers.size,
                generationMode = mode,
                triggerUserMessageId = batch.triggerUserMessageId,
                presentCharacterIds = batch.presentCharacterIds
            )
            mode = GroupChatGenerationMode.Normal
            mReplyRetryContext = batch.speakers.drop(index + 1).takeIf { it.isNotEmpty() }?.let {
                batch.copy(speakers = it, generationMode = mode)
            }
        }
        // 必须在 AutoMode 选取下一批之前解除保护，不能等整个 Job 结束。
        clearReplyRetry()
    }

    /** 用户触发图片受保护，预检所有角色；普通历史由各角色裁剪后的请求执行能力检查。 */
    private suspend fun preflightImageSpeakers(
        sessionId: Long,
        speakers: List<GroupChatMemberData>,
        triggerUserMessageId: Long?
    ) {
        val triggerId = triggerUserMessageId ?: return
        val message = mGroupChatRepository.getMessageById(triggerId)
        if (message?.sessionId != sessionId) throw ImageRequestException(ImageRequestFailure.Missing)
        val attachments = mGroupChatRepository.getMessagesWithImages(listOf(triggerId))
        if (attachments.none { it.images.isNotEmpty() }) return
        for (speaker in speakers) {
            val provider = mProviderSelectionResolver.requireCharacterProvider(speaker.character)
            mImageCapabilities.requireImages(provider.toConfig())
        }
    }

    /**
     * 为群聊中指定的单个成员生成回复。
     *
     * 处理时序与安全策略：
     * - 组装上下文：读取群聊聚合数据，加载该角色关联的世界书上下文；
     * - 构建 Prompt：调用 [GroupChatPromptBuilder] 组装多角色 Prompt 请求与预算分配；
     * - 占位与流式生成：在数据库创建占位记录，根据流式开关分发调用模型；
     * - 冒名发言清洗：使用 [GroupChatOutputSanitizer.sanitize] 清洗可能出现的其他成员冒名对话，并应用 `trimOtherSpeakers` 截断；
     * - Source 正则与持久化：执行 AI 正则并提交最终文本，同时原子更新世界书时序快照。
     *
     * @param sessionId 会话 ID
     * @param speaker 当前轮到的发言角色
     * @param batchId 当前生成批次 ID
     * @param current 当前为本批次第几个发言者（1-indexed）
     * @param total 本批次总发言人数
     * @param generationMode 生成模式
     * @param triggerUserMessageId 本批次触发消息，用于有限历史查询
     */
    private suspend fun generateSpeakerReply(
        sessionId: Long,
        speaker: GroupChatMemberData,
        batchId: String,
        current: Int,
        total: Int,
        generationMode: GroupChatGenerationMode = GroupChatGenerationMode.Normal,
        triggerUserMessageId: Long? = null,
        /** 本批次共用的在场抽样结果；null 表示按场景名单的旧口径。 */
        presentCharacterIds: Set<Long>? = null
    ) {
        // 加载群聊快照、模型提供商与世界书上下文
        val promptData = withContext(Dispatchers.IO) {
            mGroupChatRepository.getGroupChatPromptData(
                sessionId = sessionId,
                maxHistoryMessages = AppModel.maxPromptHistoryMessages.coerceAtLeast(0),
                protectedUserMessageId = triggerUserMessageId
            )
        } ?: error(mContext.getString(R.string.group_chat_not_found))
        val data = promptData.data
        val provider = withContext(Dispatchers.IO) {
            mProviderSelectionResolver.requireCharacterProvider(speaker.character)
        }
        val lorebookContext = withContext(Dispatchers.IO) {
            loadLorebookContext(data, speaker)
        }
        val imageReferences = mImageRuntime.prepareCandidates(promptData.messageImages)
        // 附带文件正文：消息里只有引用标记，读盘在这里做完，builder 保持无 IO
        val documentExcerpts = withContext(Dispatchers.IO) {
            val references = data.messages
                .flatMap { me.kafuuneko.rpclient.libs.media.DocumentReferencePattern.referencesOf(it.content) }
                .distinctBy { it.id }
            mDocumentStore.promptExcerpts(references)
        }
        // 构建多角色群聊 Prompt 请求
        val buildResult = withContext(Dispatchers.Default) {
            mPromptBuilder.buildWithMetadata(
                GroupChatPromptContext(
                    session = data.session,
                    members = data.members,
                    speaker = speaker.character,
                    messages = data.messages,
                    messageImages = imageReferences.references,
                    unavailableImages = imageReferences.unavailable,
                    protectedUserMessageId = triggerUserMessageId,
                    presentCharacterIds = presentCharacterIds,
                    totalMessageCount = promptData.totalMessageCount,
                    summary = data.summary?.content.orEmpty(),
                    candidateLorebookEntries = lorebookContext.entries,
                    candidateLorebooks = lorebookContext.lorebooks,
                    recursiveScanningLorebookIds = lorebookContext.recursiveLorebookIds,
                    provider = provider,
                    generationMode = generationMode,
                    documents = documentExcerpts,
                    regexScripts = mRegexRepository.activeScripts(
                        data.members.map { it.character }
                    )
                )
            )
        }
        recordPromptInspection(buildResult.inspection)
        val request = buildResult.request
        // 在数据库中创建本条角色回复的占位记录
        mStreamingMessageId = withContext(Dispatchers.IO) {
            mGroupChatRepository.createMessage(
                sessionId = sessionId,
                source = GroupChatMessage.Source.Character,
                content = "",
                speakerCharacterId = speaker.character.id,
                speakerNameSnapshot = speaker.character.name,
                generationBatchId = batchId
            )
        }
        mStreamingContent = ""
        mStreamingRegexScripts = mRegexRepository.activeScripts(
            data.members.map { it.character }
        )
        mStreamingRegexMacros = groupRegexMacros(data, speaker.character.name)
        mStreamingRegexApplied = false
        // 更新 UI 为当前角色的生成中状态
        refreshState(
            generationState = GroupChatGenerationState.Generating(
                speakerName = speaker.character.name,
                current = current,
                total = total
            )
        )
        // 分发执行流式或非流式大模型调用
        if (AppModel.streamEnabled) {
            collectStreamingResponse(sessionId, provider, request)
        } else {
            val response = withContext(Dispatchers.IO) {
                mLLMRepository.generateWithProvider(
                    provider = provider,
                    request = request,
                    routingSessionKey = "group-chat:$sessionId"
                )
            }
            mStreamingContent = response.content
        }
        // 清洗模型可能冒充其他成员发言的内容并应用截断策略
        val sanitizedPart = mOutputSanitizer.sanitize(
            content = mStreamingContent,
            currentSpeakerName = speaker.character.name,
            otherSpeakerNames = data.members
                .map { it.character.name }
                .filterNot { it == speaker.character.name },
            trimOtherSpeakers = data.session.trimOtherSpeakers
        )
        // 执行持久化前的 Source 阶段正则
        val regexedPart = mRegexProcessor.applyAiResponse(
            input = sanitizedPart,
            scripts = mStreamingRegexScripts,
            macros = mStreamingRegexMacros
        )
        mStreamingContent = regexedPart
        mStreamingRegexApplied = true
        // 持久化最终内容并更新世界书激活快照
        val persisted = persistOrDeleteStreamingMessage()
        if (persisted && regexedPart.isNotBlank()) {
            withContext(Dispatchers.IO) {
                mGroupChatRepository.updateWorldInfoState(
                    sessionId,
                    buildResult.worldInfoStateJson
                )
            }
        }
        // 刷新 UI
        refreshState(
            generationState = GroupChatGenerationState.Generating(
                speakerName = speaker.character.name,
                current = current,
                total = total
            )
        )
    }

    /**
     * 收集大模型流式增量事件并实时更新内存中的群聊 UI 消息。
     *
     * @param sessionId 会话 ID
     * @param provider 模型服务配置
     * @param request 请求参数体
     */
    private suspend fun collectStreamingResponse(
        sessionId: Long,
        provider: LLMProvider,
        request: LLMGenerationRequest
    ) {
        mLLMRepository.streamGenerateWithProvider(
            provider = provider,
            request = request,
            routingSessionKey = "group-chat:$sessionId"
        ).collect { event ->
            currentCoroutineContext().ensureActive()
            if (event is LLMStreamEvent.Delta) {
                mStreamingContent += event.content
                updateStreamingState(mStreamingContent)
            }
        }
    }

    /**
     * 仅在内存 UI 状态中更新流式文本与 Markdown Display 正则渲染，避免高频写入数据库。
     *
     * @param content 当前累积的原始生成文本
     */
    private fun updateStreamingState(content: String) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        val messageId = mStreamingMessageId ?: return
        val displayContent = mRegexProcessor.applyDisplay(
            input = content,
            source = RegexMessageSource.Character,
            scripts = mStreamingRegexScripts,
            macros = mStreamingRegexMacros
        )
        uiState.copy(
            conversationState = uiState.conversationState.copy(
                messages = uiState.conversationState.messages.map {
                    if (it.id == messageId) {
                        it.copy(
                            content = displayContent,
                            parts = displayContent.toMessageContentParts(it.id.toString()),
                            isStreaming = true
                        )
                    } else {
                        it
                    }
                }
            )
        ).setup()
    }

    /**
     * 在生成结束、取消或出错时进行安全收尾与持久化。
     *
     * 若生成内容非空，则将最终内容更新到数据库；若为空（如尚未收到首字就取消），则删除占位记录。
     *
     * @return 是否成功持久化了非空消息
     */
    private suspend fun persistOrDeleteStreamingMessage(): Boolean {
        val messageId = mStreamingMessageId ?: return false
        // 确保已执行 Source 阶段正则
        applyStreamingAiRegex()
        val content = mStreamingContent
        val persisted = content.isNotBlank()
        // 异步写库：若内容非空则更新正文，否则删除空占位记录
        withContext(Dispatchers.IO) {
            if (!persisted) {
                mGroupChatRepository.deleteMessage(messageId)
            } else {
                mGroupChatRepository.updateMessageContent(messageId, content)
            }
        }
        // 重置流式状态字段
        mStreamingMessageId = null
        mStreamingContent = ""
        mStreamingRegexScripts = emptyList()
        mStreamingRegexMacros = emptyMap()
        mStreamingRegexApplied = false
        return persisted
    }

    /**
     * 检查是否达到群聊自动总结的触发条件，并在满足时执行自动总结。
     *
     * @param sessionId 会话 ID
     */
    private suspend fun maybeAutoSummarize(sessionId: Long) {
        if (!AppModel.autoSummaryEnabled) return
        val shouldSummarize = withContext(Dispatchers.IO) {
            val session = mGroupChatRepository.getSessionById(sessionId) ?: return@withContext false
            if (session.autoSummaryPaused) return@withContext false
            mGroupChatRepository.getUnsummarizedMessageCount(sessionId) >=
                AppModel.summaryTriggerMessageCount
        }
        if (!shouldSummarize) return
        summarizeSession(sessionId, showToast = false)
    }

    /**
     * 生成群聊增量摘要并持久化。
     *
     * 摘要尚未覆盖的历史消息，并推进覆盖边界（coveredMessageId）到构建器实际选中的最后一条消息。
     *
     * @param sessionId 会话 ID
     * @param showToast 是否显示 Toast 提示信息
     */
    private suspend fun summarizeSession(sessionId: Long, showToast: Boolean) {
        runCatching {
            // 先解析模型预算，再按小窗口读取最早的未总结消息
            val provider = withContext(Dispatchers.IO) {
                mProviderSelectionResolver.requireSummaryProvider()
            }
            val maximumCandidates = summaryCandidateMessageLimit(
                maxContextTokens = provider.contextTokens,
                responseTokens = AppModel.summaryResponseTokens,
                configuredMaxMessages = AppModel.summaryMaxMessagesPerRequest
            )
            val initialWindowSize = minOf(
                INITIAL_SUMMARY_CANDIDATE_WINDOW_SIZE,
                maximumCandidates
            )
            val initialData = withContext(Dispatchers.IO) {
                mGroupChatRepository.getGroupChatSummaryData(
                    sessionId = sessionId,
                    maxCandidateMessages = initialWindowSize
                )
            } ?: return
            // 格式化与 Token 统计在后台线程按需扩展，主线程只负责状态调度
            val prepared = buildGroupSummaryRequest(
                sessionId = sessionId,
                provider = provider,
                initialData = initialData,
                initialWindowSize = initialWindowSize,
                maximumCandidates = maximumCandidates
            ) ?: return
            currentCoroutineContext().ensureActive()
            val response = withContext(Dispatchers.IO) {
                mLLMRepository.generateWithProvider(
                    provider = provider,
                    request = prepared.request,
                    routingSessionKey = "group-chat:$sessionId"
                )
            }
            // 截断的摘要不能覆盖已有记忆；思考耗尽额度时正文也可能为空。
            if (response.isOutputTokenLimitReached()) {
                val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
                uiState.copy(dialogState = GroupChatDialogState.SummaryTokenLimit).setup()
                return
            }
            val summaryContent = response.content.summarySafeContent()
            if (summaryContent.isBlank()) {
                error(mContext.getString(R.string.summary_failed))
            }
            // 持久化新摘要与覆盖边界消息 ID
            withContext(Dispatchers.IO) {
                mGroupChatRepository.saveSummary(
                    sessionId = sessionId,
                    content = summaryContent,
                    coveredMessageId = prepared.coveredMessageId,
                    expectedSnapshot = prepared.inputSnapshot
                )
            }
            if (showToast) {
                AppViewEvent.PopupToastMessageByResId(R.string.summary_updated).tryEmit()
            }
        }.onFailure { throwable ->
            val cause = classifyGenerationFailure(throwable)
            // Repository 会先拦截空正文，因此额度提示还必须覆盖异常路径。
            if (cause is GenerationFailure.EmptyResponse && cause.outputTokenLimitReached) {
                val uiState = getOrNull<GroupChatUiState.Normal>() ?: return@onFailure
                uiState.copy(dialogState = GroupChatDialogState.SummaryTokenLimit).setup()
                return@onFailure
            }
            val imageFailure = cause is GenerationFailure.Image
            if (!showToast && imageFailure) {
                mGroupChatRepository.updateAutoSummaryPaused(sessionId, true)
                AppViewEvent.PopupToastMessageByResId(R.string.image_summary_paused).tryEmit()
            }
            val failure = throwable.toGenerationFailurePresentation(
                mContext,
                R.string.summary_failed
            ) ?: throw throwable
            val guideDialog = failure.modelSettingsGuide?.toGroupChatDialogState()
            if (guideDialog != null) {
                val uiState = getOrNull<GroupChatUiState.Normal>() ?: return@onFailure
                uiState.copy(dialogState = guideDialog).setup()
            } else if (showToast) {
                AppViewEvent.PopupToastMessage(failure.message).tryEmit()
            }
        }
    }

    /**
     * 按需扩展群聊摘要候选窗口，并在后台计算线程完成 Prompt 构建。
     *
     * 仅当当前窗口全部符合预算且数据库仍有候选消息时继续扩大；最终请求的消息顺序、
     * 最新消息排除规则和摘要覆盖边界与完整历史构建保持一致。
     */
    private suspend fun buildGroupSummaryRequest(
        sessionId: Long,
        provider: LLMProvider,
        initialData: GroupChatSummaryGenerationData,
        initialWindowSize: Int,
        maximumCandidates: Int
    ): PreparedGroupSummaryRequest? {
        var windowSize = initialWindowSize
        var generationData = initialData
        while (true) {
            currentCoroutineContext().ensureActive()
            val data = generationData.data
            val inputSnapshot = mGroupChatRepository.getSummaryInputSnapshot(sessionId, data.messages.map { it.id })
            require(mGroupChatRepository.getGroupChatSummaryData(sessionId, windowSize) == generationData) {
                "Summary input changed, retry"
            }
            val summaryImages = mImageRuntime.prepareCandidates(mGroupChatRepository.getMessagesWithImages(data.messages.map { it.id }))
            // 群聊历史格式化和 BPE 统计不得阻塞 Compose 所在的主线程
            val built = withContext(Dispatchers.Default) {
                mSummaryPromptBuilder.buildWithSelection(
                    session = data.session,
                    memberNames = data.members.map { it.character.name },
                    existingSummary = data.summary?.content.orEmpty(),
                    messages = data.messages,
                    messageImages = summaryImages.references,
                    unavailableImages = summaryImages.unavailable,
                    provider = provider
                )
            }
            val candidateCount = (data.messages.size - 1).coerceAtLeast(0)
            val shouldExpand = built.selectedMessages.size == candidateCount &&
                generationData.hasMoreCandidateMessages &&
                windowSize < maximumCandidates
            if (!shouldExpand) {
                val coveredMessageId = built.selectedMessages.lastOrNull()?.id ?: return null
                return PreparedGroupSummaryRequest(built.request, coveredMessageId, inputSnapshot)
            }
            // 扩展仍从同一摘要边界读取，探测过程不会改变持久化覆盖位置
            windowSize = nextSummaryCandidateWindowSize(windowSize, maximumCandidates)
            generationData = withContext(Dispatchers.IO) {
                mGroupChatRepository.getGroupChatSummaryData(
                    sessionId = sessionId,
                    maxCandidateMessages = windowSize
                )
            } ?: return null
        }
    }

    /**
     * 聚合群聊本轮生成所需的世界书上下文。
     *
     * 规则策略：
     * - 提取当前群聊会话中手动勾选启用的条目 ID；
     * - 依据角色卡模式（Join 合并卡模式提取所有未静音角色的世界书，Single 模式仅提取当前发言者的世界书）；
     * - 收集所有相关世界书及其条目，并计算支持递归扫描的世界书 ID 集合。
     *
     * @param data 群聊聚合数据快照
     * @param speaker 当前发言角色
     * @return 组装完成的世界书上下文 [GroupLorebookContext]
     */
    private suspend fun loadLorebookContext(
        data: GroupChatData,
        speaker: GroupChatMemberData
    ): GroupLorebookContext {
        // 提取会话勾选的条目 ID
        val sessionEntryIds = mGroupChatRepository
            .getSessionLorebookEntryIds(data.session)
            .toSet()
        // 场景勾了条目就以场景为准：进厨房只带厨房的设定，客厅那套先收起来
        val activeScene = GroupChatScenes.active(
            GroupChatScenes.decode(data.session.scenesJson),
            data.session.activeSceneId
        )
        val selectedEntryIds = GroupChatScenes
            .effectiveLorebookEntryIds(activeScene, sessionEntryIds)
        // 根据角色卡模式确定参与世界书匹配的成员集合
        val allowedCharacterIds = GroupChatScenes.allowedCharacterIds(activeScene)
        val cardMembers = if (
            data.session.characterCardMode == GroupChatSession.CharacterCardMode.Join
        ) {
            data.members.filter {
                (data.session.includeMutedCards || !it.relation.muted) &&
                    (allowedCharacterIds == null || it.character.id in allowedCharacterIds)
            }
        } else {
            listOf(speaker)
        }
        // 场景限定了条目时，角色卡自带的世界书也要让位，否则等于没关
        val characterLorebookIds = if (activeScene?.restrictsLorebook == true) {
            emptySet()
        } else {
            cardMembers
                .map { it.character.characterLorebookId }
                .filter { it > 0L }
                .toSet()
        }
        // 批量读取全部世界书及条目，再过滤当前会话需要的资源。
        val lorebooksWithEntries = mLorebookRepository.getAllLorebooksWithEntries()
        val lorebooks = lorebooksWithEntries.map { it.lorebook }
        val allEntries = lorebooksWithEntries.flatMap { it.entries }
        val entries = allEntries.filter {
            it.id in selectedEntryIds || it.lorebookId in characterLorebookIds
        }
        val activeLorebookIds = entries.map { it.lorebookId }.toSet()
        val activeLorebooks = lorebooks
            .filter { it.id in activeLorebookIds }
            .associateBy { it.id }
        // 组装返回上下文
        return GroupLorebookContext(
            entries = entries,
            lorebooks = activeLorebooks,
            recursiveLorebookIds = activeLorebooks.values
                .filter { it.recursiveScanning }
                .map { it.id }
                .toSet()
        )
    }

    /**
     * 辅助刷新群聊 UI 状态函数，自动从当前状态获取默认值并从数据层重载最新状态。
     */
    private suspend fun refreshState(
        page: GroupChatPage =
            getOrNull<GroupChatUiState.Normal>()?.page ?: GroupChatPage.Conversation,
        inputDraft: String =
            getOrNull<GroupChatUiState.Normal>()?.conversationState?.inputDraft.orEmpty(),
        selectedSpeakerId: Long? =
            getOrNull<GroupChatUiState.Normal>()?.conversationState?.selectedSpeakerId,
        lorebookQuery: String =
            getOrNull<GroupChatUiState.Normal>()?.settingsState?.lorebookQuery.orEmpty(),
        generationState: GroupChatGenerationState =
            getOrNull<GroupChatUiState.Normal>()?.conversationState?.generationState
                ?: GroupChatGenerationState.Idle,
        expandedThinkBlockIds: Set<String> =
            getOrNull<GroupChatUiState.Normal>()?.conversationState?.expandedThinkBlockIds
                ?: emptySet(),
        editingMessageId: Long? =
            getOrNull<GroupChatUiState.Normal>()?.conversationState?.editingMessageId,
        editingMessageDraft: String =
            getOrNull<GroupChatUiState.Normal>()?.conversationState?.editingMessageDraft.orEmpty(),
        dialogState: GroupChatDialogState =
            getOrNull<GroupChatUiState.Normal>()?.dialogState ?: GroupChatDialogState.None,
        attachedDocuments: List<me.kafuuneko.rpclient.libs.media.AttachedDocument> =
            getOrNull<GroupChatUiState.Normal>()?.conversationState?.attachedDocuments.orEmpty(),
        messageLimit: Int = getOrNull<GroupChatUiState.Normal>()
            ?.conversationState?.messages?.size
            ?.coerceAtLeast(MESSAGE_PAGE_SIZE)
            ?: MESSAGE_PAGE_SIZE
    ) {
        val sessionId = mSessionId ?: return
        val next = withContext(Dispatchers.IO) {
            loadState(
                sessionId = sessionId,
                page = page,
                inputDraft = inputDraft,
                selectedSpeakerId = selectedSpeakerId,
                lorebookQuery = lorebookQuery,
                generationState = generationState,
                expandedThinkBlockIds = expandedThinkBlockIds,
                editingMessageId = editingMessageId,
                editingMessageDraft = editingMessageDraft,
                dialogState = dialogState,
                attachedDocuments = attachedDocuments,
                messageLimit = messageLimit
            )
        } ?: return
        mPendingMemberOrder = null
        // 重建期间的附件要补回来：从系统文件选择器回来时，onResume 的刷新
        // 与文件回调几乎同时发生，数据库投影管不到附件，会被这次 setup 抹掉。
        // 草稿不动——发送后清空草稿依赖调用方显式传空串，这里覆盖会把它吃掉。
        val latest = getOrNull<GroupChatUiState.Normal>()
        val merged = if (latest == null) {
            next
        } else {
            next.copy(
                conversationState = next.conversationState.copy(
                    attachedDocuments = latest.conversationState.attachedDocuments
                )
            )
        }
        merged.setup()
    }

    /**
     * 从持久化数据层加载并构建完整的群聊页面 [GroupChatUiState.Normal] 状态。
     *
     * 关键组装逻辑：
     * - 成员与可用角色列表映射；
     * - 有效发言人计算：依据当前激活策略计算选中的发言人 ID；
     * - 消息列表转换与 Display 正则渲染；
     * - 设置页草稿与世界书条目列表构建。
     *
     * @param sessionId 群聊会话 ID
     * @param messageLimit 从会话末尾保留的消息窗口大小
     * @return 组装好的 [GroupChatUiState.Normal]，若群聊不存在返回 null
     */
    private suspend fun loadState(
        sessionId: Long,
        page: GroupChatPage = GroupChatPage.Conversation,
        inputDraft: String = "",
        selectedSpeakerId: Long? = null,
        lorebookQuery: String = "",
        generationState: GroupChatGenerationState = GroupChatGenerationState.Idle,
        expandedThinkBlockIds: Set<String> = emptySet(),
        editingMessageId: Long? = null,
        editingMessageDraft: String = "",
        dialogState: GroupChatDialogState = GroupChatDialogState.None,
        // 同单聊：默认沿用输入区当前那份，漏传不该让刚附加的文件消失；
        // 要清空必须显式传 emptyList()
        attachedDocuments: List<me.kafuuneko.rpclient.libs.media.AttachedDocument> =
            getOrNull<GroupChatUiState.Normal>()?.conversationState?.attachedDocuments.orEmpty(),
        messageLimit: Int = MESSAGE_PAGE_SIZE
    ): GroupChatUiState.Normal? {
        // 查询群聊会话、成员与最近消息窗口
        val pageData = mGroupChatRepository.getGroupChatPageData(
            sessionId = sessionId,
            pageSize = messageLimit
        ) ?: return null
        val data = pageData.data
        mMessageDisplayContext = data.copy(messages = emptyList())
        mOldestLoadedMessageCursor = data.messages.firstOrNull()?.toGroupChatMessageCursor()
        // 顶栏与成员列表需要真实头像：loadState 在 IO 线程执行，直接同步解码并复用缓存
        val avatarByCharacterId = HashMap<Long, ImageBitmap?>()
        for (member in data.members) {
            avatarByCharacterId[member.character.id] = loadAvatarImage(member.character.avatar)
        }
        // 当前场景决定谁在场：不在场的角色自动闭麦，界面上也要看得出来
        val activeSceneForList = GroupChatScenes.active(
            GroupChatScenes.decode(data.session.scenesJson),
            data.session.activeSceneId
        )
        val allowedIds = GroupChatScenes.allowedCharacterIds(activeSceneForList)
        val members = data.members.map {
            GroupChatMemberItem(
                id = it.character.id,
                name = it.character.name,
                description = resolveCharacterUserMacros(
                    template = it.character.description,
                    characterName = it.character.name,
                    userName = data.session.userName
                ),
                muted = it.relation.muted,
                inScene = allowedIds == null || it.character.id in allowedIds,
                appearanceChance = activeSceneForList?.memberChances
                    ?.get(it.character.id)?.coerceIn(0, 100) ?: 100,
                avatarImage = avatarByCharacterId[it.character.id]
            )
        }
        // 计算当前激活策略下的有效选中发言人；不在场的人先排掉，
        // 否则自动策略会把话筒递给一个「这一场根本不在」的角色
        val speakable = members.filter { !it.muted && it.inScene }
        val validSelectedSpeakerId = selectedSpeakerId
            ?.takeIf { id -> speakable.any { it.id == id } }
        val effectiveSpeakerId = if (
            data.session.activationStrategy ==
            GroupChatSession.ActivationStrategy.Manual
        ) {
            validSelectedSpeakerId
        } else {
            validSelectedSpeakerId ?: speakable.firstOrNull()?.id
        }
        // 组装可用添加角色列表
        val memberIds = members.map { it.id }.toSet()
        val availableCharacters = mCharacterRepository.getAllCharacters().map {
            GroupChatAvailableCharacterItem(
                id = it.id,
                name = it.name,
                alreadyMember = it.id in memberIds
            )
        }
        // 组装世界书分组与条目启用状态
        val enabledEntryIds = mGroupChatRepository
            .getSessionLorebookEntryIds(data.session)
            .toSet()
        val lorebooksWithEntries = mLorebookRepository.getAllLorebooksWithEntries()
        val lorebookGroups = lorebooksWithEntries.map { lorebookWithEntries ->
            val lorebook = lorebookWithEntries.lorebook
            GroupChatLorebookGroupItem(
                lorebookId = lorebook.id,
                lorebookName = lorebook.name,
                entries = lorebookWithEntries.entries.map {
                    GroupChatLorebookEntryItem(
                        id = it.id,
                        lorebookId = lorebook.id,
                        lorebookName = lorebook.name,
                        name = it.name,
                        content = it.content,
                        keywords = it.getKeywordList(),
                        secondaryKeywords = it.getSecondaryKeywordList(),
                        constant = it.constant,
                        order = it.order,
                        depth = it.depth,
                        enabled = it.id in enabledEntryIds
                    )
                }
            )
        }.filter { it.entries.isNotEmpty() }
        // 检查全局或关联成员是否存在可用的模型服务配置
        val hasAvailableProvider = mLLMRepository.getSelectedProvider() != null || data.members.any {
            mProviderSelectionResolver.getCharacterProviderOrNull(it.character) != null
        }
        // 场景标签要能直接看出「这一场有谁」，所以把角色 ID 换成名字
        val nameById = data.members.associate { it.character.id to it.character.name }
        val sceneList = GroupChatScenes.decode(data.session.scenesJson)
        // 当前场景自己的背景优先于会话背景，换场景时页面才会跟着换视野；
        // 没设场景时落到「全员」那份配置上，所以默认场景也能有自己的背景
        val activeSceneBackgroundUuid = GroupChatScenes
            .activeForDisplay(sceneList, data.session.activeSceneId)
            ?.backgroundUuid
            .orEmpty()
        val sceneItems = sceneList.map { scene ->
            GroupChatSceneItem(
                id = scene.id,
                name = scene.name,
                memberNames = scene.characterIds.mapNotNull { nameById[it] },
                restrictMembers = scene.restrictsMembers,
                lorebookEntryIds = scene.lorebookEntryIds,
                isSecret = scene.visibility ==
                    me.kafuuneko.rpclient.libs.groupchat.model.SceneVisibility.Secret,
                hasOwnBackground = scene.backgroundUuid.isNotBlank(),
            )
        }
        // 构建并返回群聊完整 UI 状态
        return GroupChatUiState.Normal(
            imageState = mImageCoordinator.state,
            sessionId = sessionId,
            backgroundState = resolveBackgroundState(sessionId, activeSceneBackgroundUuid),
            // 主键查一次很便宜，比让 resolveBackgroundState 返回复合结构更直观
            hasOwnBackground = runCatching {
                mPageBackgroundRepository.imageUuid(PageBackgroundEntity.groupPage(sessionId))
            }.getOrNull() != null,
            title = data.session.title,
            members = members,
            activeActivationStrategy = data.session.activationStrategy
                .toGroupChatActivationStrategy(),
            page = page,
            conversationState = GroupChatConversationState(
                messages = data.toMessageItems(messageImages = pageData.messageImages),
                hasCharacterMessage = pageData.hasCharacterMessage,
                canLoadOlderMessages = pageData.canLoadOlderMessages,
                selectedSpeakerId = effectiveSpeakerId,
                inputDraft = inputDraft,
                generationState = if (generationState is GroupChatGenerationState.Failed) {
                    generationState.copy(canRetryReply = mReplyRetryContext?.sessionId == sessionId)
                } else generationState,
                expandedThinkBlockIds = expandedThinkBlockIds,
                editingMessageId = editingMessageId,
                editingMessageDraft = editingMessageDraft,
                // 附件跟着输入区一起走，状态重建不能把它丢掉
                attachedDocuments = attachedDocuments
            ),
            settingsState = GroupChatSettingsState(
                activationStrategy = data.session.activationStrategy
                    .toGroupChatActivationStrategy(),
                characterCardMode = data.session.characterCardMode
                    .toGroupChatCharacterCardMode(),
                allowSelfResponses = data.session.allowSelfResponses,
                includeMutedCards = data.session.includeMutedCards,
                autoModeEnabled = data.session.autoModeEnabled,
                trimOtherSpeakers = data.session.trimOtherSpeakers,
                scenarioDraft = data.session.scenario,
                userNoteDraft = data.session.userNote,
                // 有值才认为这个群聊单独设过，否则回到继承全局
                overridePersona = data.session.userName.isNotBlank() ||
                    data.session.userDescription.isNotBlank(),
                userNameDraft = data.session.userName,
                userDescriptionDraft = data.session.userDescription,
                summaryDraft = data.summary?.content.orEmpty(),
                autoSummaryPaused = data.session.autoSummaryPaused,
                systemPromptDraft = data.session.systemPromptOverride,
                groupNudgePromptDraft = data.session.groupNudgePromptOverride,
                newGroupChatPromptDraft = data.session.newGroupChatPromptOverride,
                titleDraft = data.session.title,
                availableCharacters = availableCharacters,
                scenes = sceneItems,
                lorebookGroups = lorebookGroups,
                visibleLorebookGroups = lorebookGroups.filterForQuery(lorebookQuery),
                lorebookQuery = lorebookQuery
            ),
            hasPromptInspection = mLastPromptInspection != null,
            hasAvailableProvider = hasAvailableProvider,
            dialogState = dialogState,
            scenes = sceneItems,
            activeSceneId = data.session.activeSceneId,
            sceneMovements = GroupChatScenes.movements(
                scenes = GroupChatScenes.decode(data.session.scenesJson),
                activeSceneId = data.session.activeSceneId
            )
        )
    }

    /**
     * 记录 Prompt 检查详情，并在发生世界书预算超限或上下文裁剪时弹出 Toast 告警。
     *
     * @param inspection Prompt 检查报告
     */
    private fun recordPromptInspection(inspection: PromptInspection) {
        mLastPromptInspection = inspection
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        uiState.copy(hasPromptInspection = true).setup()
        val hasWorldInfoOverflow = inspection.omittedItems.any {
            it.reason == PromptOmissionReason.WorldInfoBudget
        }
        val hasContextTrimming = inspection.omittedItems.any {
            it.reason == PromptOmissionReason.ContextBudget
        }
        when {
            AppModel.worldInfoOverflowAlert && hasWorldInfoOverflow -> {
                AppViewEvent.PopupToastMessageByResId(
                    R.string.world_info_budget_overflow_warning
                ).tryEmit()
            }
            AppModel.contextTrimmingAlert && hasContextTrimming -> {
                AppViewEvent.PopupToastMessageByResId(R.string.prompt_trimmed_warning).tryEmit()
            }
        }
    }

    /**
     * 将数据库群聊消息转换为 UI 渲染模型，并执行 Display 阶段正则。
     *
     * @receiver 群聊聚合数据快照
     * @param newerMessageCount 当前片段之后已经加载的消息数量
     * @return 转换并正则渲染后的 [GroupChatMessageItem] 列表
     */
    private suspend fun GroupChatData.toMessageItems(
        messageImages: List<MessageWithImages>,
        newerMessageCount: Int = 0
    ): List<GroupChatMessageItem> {
        val scripts = mRegexRepository.activeScripts(members.map { it.character })
        val imageMap = messageImages.associate { snapshot ->
            snapshot.key.messageId to snapshot.images.map { it.image.imageUuid }
        }
        // 成员头像按 UUID 解码一次，后续消息直接用
        val avatarByName = members.associate { member ->
            member.character.name to loadAvatarImage(member.character.avatar)
        }
        // 遍历消息并执行针对该消息发言角色的 Display 阶段正则
        return messages.mapIndexed { index, message ->
            val characterName = if (message.source == GroupChatMessage.Source.Character) {
                message.speakerNameSnapshot
            } else {
                members.firstOrNull()?.character?.name.orEmpty()
            }
            val macros = groupRegexMacros(this, characterName)
            val depth = newerMessageCount + messages.lastIndex - index
            val displayContent = when (message.source) {
                GroupChatMessage.Source.User -> mRegexProcessor.applyDisplay(
                    input = message.content,
                    source = RegexMessageSource.User,
                    scripts = scripts,
                    macros = macros,
                    depth = depth
                )
                GroupChatMessage.Source.Character -> mRegexProcessor.applyDisplay(
                    input = message.content,
                    source = RegexMessageSource.Character,
                    scripts = scripts,
                    macros = macros,
                    depth = depth
                )
                GroupChatMessage.Source.System -> message.content
            }
            GroupChatMessageItem(
                id = message.id,
                source = message.source.toGroupChatMessageSource(),
                speakerName = message.speakerNameSnapshot,
                content = displayContent,
                parts = displayContent.toMessageContentParts(message.id.toString()),
                time = message.createTime.formatTimestamp("HH:mm"),
                imageUuids = imageMap[message.id].orEmpty(),
                isStreaming = message.id == mStreamingMessageId,
                avatarImage = avatarByName[message.speakerNameSnapshot]
            )
        }
    }

    /**
     * 对群聊用户输入文本执行 Source 阶段正则替换。
     *
     * @param data 群聊数据快照
     * @param input 用户原始输入
     * @param isEdit 是否为编辑已有消息
     * @return 正则替换后文本
     */
    private suspend fun applyUserRegex(
        data: GroupChatData,
        input: String,
        isEdit: Boolean = false
    ): String {
        val prepared = mRegexApplier.prepare(
            characters = data.members.map { it.character },
            session = data.session,
            memberNames = data.members.map { it.character.name }
        )
        return mRegexApplier.applyUserInput(prepared, input, isEdit)
    }

    /**
     * 对群聊 AI 角色生成文本执行 Source 阶段正则替换。
     *
     * @param data 群聊数据快照
     * @param input AI 原始生成文本
     * @param characterName 发言角色名称
     * @param isEdit 是否为编辑已有消息
     * @return 正则替换后文本
     */
    private suspend fun applyAiRegex(
        data: GroupChatData,
        input: String,
        characterName: String,
        isEdit: Boolean = false
    ): String {
        val prepared = mRegexApplier.prepare(
            characters = data.members.map { it.character },
            session = data.session,
            memberNames = data.members.map { it.character.name }
        )
        return mRegexApplier.applyAiResponse(prepared, characterName, input, isEdit)
    }

    /**
     * 对流式生成的累计文本执行最终 Source 正则替换，防止重复执行。
     */
    private fun applyStreamingAiRegex() {
        if (mStreamingRegexApplied || mStreamingContent.isBlank()) return
        val processed = mRegexProcessor.applyAiResponse(
            input = mStreamingContent,
            scripts = mStreamingRegexScripts,
            macros = mStreamingRegexMacros
        )
        mStreamingContent = processed
        mStreamingRegexApplied = true
    }

    /**
     * 生成群聊专用的正则宏字典。
     *
     * 注入变量包括：`{{user}}`, `{{char}}`, `{{description}}`, `{{scenario}}`, `{{group}}`（所有群成员名称列表）。
     *
     * @param data 群聊聚合数据
     * @param characterName 当前角色的名称
     * @return 宏映射 Map
     */
    private fun groupRegexMacros(
        data: GroupChatData,
        characterName: String
    ): Map<String, String> = GroupChatRegexApplier.macros(
        context = GroupChatRegexApplier.Context(
            userName = data.session.userName,
            userDescription = data.session.userDescription,
            scenario = data.session.scenario,
            memberNames = data.members.map { it.character.name }
        ),
        speakerName = characterName
    )

    /**
     * 弹出 Toast 提示并退出当前群聊页面。
     *
     * @param messageResId 字符串资源 ID
     */
    private fun finishWithToast(messageResId: Int) {
        AppViewEvent.PopupToastMessageByResId(messageResId).tryEmit()
        clearReplyRetry()
        GroupChatUiState.finished(uiStateFlow.value).setup()
    }

    /** 将持久化群聊消息转换为向前分页使用的稳定游标。 */
    private fun GroupChatMessage.toGroupChatMessageCursor(): GroupChatMessageCursor {
        return GroupChatMessageCursor(createTime = createTime, messageId = id)
    }

    /**
     * 仅在设置页更新表单草稿，保持页面状态边界明确。
     *
     * @param transform 表单草稿转换逻辑
     */
    private fun updateSettingsState(
        transform: GroupChatSettingsState.() -> GroupChatSettingsState
    ) {
        val uiState = getOrNull<GroupChatUiState.Normal>() ?: return
        if (uiState.page != GroupChatPage.Settings) return
        uiState.withSettingsDraft(transform).setup()
    }

    /**
     * 依据搜索词过滤世界书分组及条目列表。
     *
     * @param query 搜索关键词
     * @return 过滤后的世界书分组列表
     */
    private fun List<GroupChatLorebookGroupItem>.filterForQuery(
        query: String
    ): List<GroupChatLorebookGroupItem> = filterLorebookGroups(
        query = query,
        groupName = { it.lorebookName },
        entries = { it.entries },
        entrySearchFields = { entry ->
            sequenceOf(entry.lorebookName, entry.name, entry.content) +
                entry.keywords.asSequence() +
                entry.secondaryKeywords.asSequence()
        },
        copyWithEntries = { group, entries -> group.copy(entries = entries) }
    )

    /**
     * 群聊世界书上下文数据模型。
     *
     * @property entries 候选世界书条目列表
     * @property lorebooks 关联的世界书实体映射
     * @property recursiveLorebookIds 开启了递归扫描的世界书 ID 集合
     */
    private data class GroupLorebookContext(
        /** 当前分组、请求或结果包含的条目列表。 */
        val entries: List<LorebookEntry>,
        /** 当前页面或流程可使用的世界书列表。 */
        val lorebooks: Map<Long, Lorebook>,
        /** 本轮实际参与递归扫描的世界书 ID 集合。 */
        val recursiveLorebookIds: Set<Long>
    )

    /** 一次成员拖动的原始顺序与最终顺序快照。 */
    private data class PendingMemberOrder(
        /** 应用排序或筛选前的角色 ID 顺序。 */
        val originalCharacterIds: List<Long>,
        /** 应用业务规则后得到的角色 ID 顺序。 */
        val orderedCharacterIds: List<Long>
    )

    /** 群聊消息由创建时间与 ID 组成的稳定分页游标。 */
    private data class GroupChatMessageCursor(
        val createTime: Long,
        val messageId: Long
    )

    /** 已完成展示转换、可直接合并进 UiState 的一页群聊消息。 */
    private data class LoadedGroupChatMessagePage(
        val items: List<GroupChatMessageItem>,
        val cursor: GroupChatMessageCursor?,
        val canLoadOlderMessages: Boolean
    )

    /** 已完成预算选择、可以直接发送并写回覆盖边界的群聊摘要请求。 */
    private data class PreparedGroupSummaryRequest(
        val request: LLMGenerationRequest,
        val coveredMessageId: Long,
        val inputSnapshot: SummaryInputSnapshot
    )

    /**
     * 解析群聊页背景。
     *
     * 顺序：「当前场景自己挑的 → 这个群聊设过的 → 全局设置 → 纯色」。
     * 场景排在最前是因为换场景本来就该换视野，背景不跟着换等于只换了名单。
     */
    private suspend fun resolveBackgroundState(
        sessionId: Long,
        sceneBackgroundUuid: String = ""
    ): ChatBackgroundUiState {
        val dimPercent = AppModel.chatBackgroundDim
        val sessionUuid = runCatching {
            mPageBackgroundRepository.imageUuid(PageBackgroundEntity.groupPage(sessionId))
        }.getOrNull()
        val imageUuid = sceneBackgroundUuid.takeIf { it.isNotBlank() }
            ?: sessionUuid
            ?: AppModel.chatBackgroundImage.takeIf { it.isNotBlank() }
        if (imageUuid.isNullOrBlank()) return ChatBackgroundUiState(dimPercent = dimPercent)
        mBackgroundImageCache?.let { (cachedUuid, cachedImage) ->
            if (cachedUuid == imageUuid) {
                return ChatBackgroundUiState(image = cachedImage, dimPercent = dimPercent)
            }
        }
        // 与单聊同一组采样尺寸，避免两边解码策略不一致导致内存表现不同
        val image = withContext(Dispatchers.IO) {
            mFileRepository.loadSampledBitmap(
                uuid = imageUuid,
                requestedWidthPx = BACKGROUND_SAMPLE_WIDTH,
                requestedHeightPx = BACKGROUND_SAMPLE_HEIGHT
            )?.asImageBitmap()
        }
        mBackgroundImageCache = imageUuid to image
        return ChatBackgroundUiState(image = image, dimPercent = dimPercent)
    }

    /**
     * 按文件 UUID 解码头像，带缓存。
     *
     * 群聊一屏可能有十几条消息，每条都去解码会明显卡顿，
     * 所以按 UUID 缓存，同一个角色只算一次。
     */
    private suspend fun loadAvatarImage(avatarUuid: String): ImageBitmap? {
        if (avatarUuid.isBlank()) return null
        synchronized(mAvatarImageCache) {
            if (mAvatarImageCache.containsKey(avatarUuid)) {
                return mAvatarImageCache[avatarUuid]
            }
        }
        val image = runCatching {
            withContext(Dispatchers.IO) {
                mFileRepository.loadSampledBitmap(avatarUuid, 128, 128)?.asImageBitmap()
            }
        }.getOrNull()
        synchronized(mAvatarImageCache) { mAvatarImageCache[avatarUuid] = image }
        return image
    }

    private companion object {
        /** 自动群聊模式下，两轮生成之间的短暂缓冲延时（毫秒）。 */
        const val AUTO_MODE_DELAY_MS = 500L

    /** 群聊页面首次和后续向前加载的单页消息数量。 */
        const val MESSAGE_PAGE_SIZE = 50

        /** 背景图解码目标尺寸，与单聊保持一致。 */
        const val BACKGROUND_SAMPLE_WIDTH = 1080
        const val BACKGROUND_SAMPLE_HEIGHT = 2400
    }
}

/** 将公共模型配置引导转换为群聊页面的对话框状态。 */
private fun ModelSettingsGuideContent.toGroupChatDialogState(): GroupChatDialogState.ModelSettingsGuide {
    return GroupChatDialogState.ModelSettingsGuide(title = title, message = message)
}

/** 将数据库最小投影转换为发言者选择领域上下文。 */
private fun GroupChatSpeakerSelectionData.toSpeakerHistory(): GroupChatSpeakerHistory {
    return GroupChatSpeakerHistory(
        spokenCharacterIdsSinceLastUserMessage = spokenCharacterIdsSinceLastUserMessage,
        lastCharacterSpeakerId = lastCharacterSpeakerId
    )
}
