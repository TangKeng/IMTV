package com.husir.whale.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 首页状态机。所有迁移都收敛在这里，UI 只负责渲染与上报事件：
 *
 * - HOME --长按蓝鲸--> HOME + 菜单展开（蓝鲸跳跃，左右弹出 搜索 / 语音 两个圆形入口，常驻显示）
 * - 菜单 --焦点/点击左入口或向左滑动--> EDIT（蓝鲸变形为搜索框）
 * - 菜单 --焦点/点击右入口或向右滑动--> VOICE（蓝鲸变形为聆听形态）
 * - EDIT 内长按语音图标 --> VOICE（保留的快捷语音入口）
 * - 返回键/点击空白 --> 回到蓝鲸待机（EDIT 有搜索结果时先收起结果）
 *
 * 迁移都是幂等的：重复事件按当前状态直接忽略，避免长按抖动、焦点抖动导致状态错乱。
 */
class WhaleController(private val scope: CoroutineScope) {

    var state by mutableStateOf(WhaleUiState())
        private set

    private var listenJob: Job? = null

    fun onWhaleLongPress() {
        if (state.mode != WhaleMode.HOME || state.menuOpen) return
        // 菜单展开后不自动进入任何一态，焦点仍留在蓝鲸上。
        state = WhaleUiState(menuOpen = true)
    }

    /** 左侧入口：进入搜索框。 */
    fun onSearchEntry() {
        if (state.mode != WhaleMode.HOME || !state.menuOpen) return
        state = WhaleUiState(mode = WhaleMode.EDIT, previousMode = WhaleMode.HOME)
    }

    /** 右侧入口：进入语音聆听形态。 */
    fun onVoiceEntry() {
        if (state.mode != WhaleMode.HOME || !state.menuOpen) return
        startListening(fromEdit = false)
    }

    /** 搜索框内保留的快捷语音入口。 */
    fun onMicLongPress() {
        if (state.mode != WhaleMode.EDIT) return
        startListening(fromEdit = true)
    }

    fun restartListening() {
        if (state.mode != WhaleMode.VOICE) return
        startListening(fromEdit = state.previousMode == WhaleMode.EDIT)
    }

    fun onQueryChange(text: String) {
        state = state.copy(query = text, notice = null)
    }

    fun submitSearch() {
        if (state.mode != WhaleMode.EDIT) return
        val keyword = state.query.trim()
        if (keyword.isEmpty()) {
            state = state.copy(notice = "先输入关键词，或长按语音图标说一句")
            return
        }
        val hits = MockCatalog.search(keyword)
        state = state.copy(
            results = hits,
            notice = if (hits.isEmpty()) {
                "本地 mock 数据里没有「$keyword」，换个词试试"
            } else {
                "本地 mock 数据 · 「$keyword」命中 ${hits.size} 条"
            },
        )
    }

    fun onPick(video: MockVideo) {
        state = state.copy(notice = "《${video.title}》· 播放链路将在下一阶段接入（mock）")
    }

    fun onVoiceCommand(command: VoiceCommand) {
        if (state.mode != WhaleMode.VOICE) return
        when (command) {
            VoiceCommand.SEARCH -> {
                listenJob?.cancel()
                val keyword = MockCatalog.voiceSearchKeyword()
                state = state.copy(
                    mode = WhaleMode.EDIT,
                    previousMode = WhaleMode.VOICE,
                    query = keyword,
                    results = MockCatalog.search(keyword),
                    notice = "语音指令「搜索」（mock 识别）· 关键词：$keyword",
                    voicePhase = VoicePhase.IDLE,
                    voiceReply = null,
                )
            }

            VoiceCommand.SETTINGS -> {
                state = state.copy(
                    voiceReply = "设置指令已识别（mock）：画质、解码、语音引擎、内容源等配置将在下一阶段接入，当前不落盘。",
                )
            }
        }
    }

    /** @return true 表示事件已被消费，false 表示已在蓝鲸待机，交给系统结束 Activity。 */
    fun back(): Boolean {
        val current = state
        return when {
            current.mode == WhaleMode.VOICE -> {
                listenJob?.cancel()
                state = if (current.previousMode == WhaleMode.EDIT) {
                    // 从搜索框的快捷语音进来，退回搜索框，保留关键词与结果。
                    current.copy(
                        mode = WhaleMode.EDIT,
                        previousMode = WhaleMode.VOICE,
                        voicePhase = VoicePhase.IDLE,
                        voiceReply = null,
                    )
                } else {
                    WhaleUiState()
                }
                true
            }

            current.mode == WhaleMode.EDIT && current.results != null -> {
                state = current.copy(results = null, notice = null)
                true
            }

            current.mode == WhaleMode.EDIT -> {
                state = WhaleUiState()
                true
            }

            current.mode == WhaleMode.HOME && current.menuOpen -> {
                state = WhaleUiState()
                true
            }

            else -> false
        }
    }

    private fun startListening(fromEdit: Boolean) {
        listenJob?.cancel()
        state = state.copy(
            mode = WhaleMode.VOICE,
            previousMode = if (fromEdit) WhaleMode.EDIT else WhaleMode.HOME,
            menuOpen = false,
            voicePhase = VoicePhase.LISTENING,
            recognizedText = "",
            voiceReply = null,
            notice = null,
        )
        listenJob = scope.launch {
            delay(LISTEN_DURATION_MS)
            state = state.copy(
                voicePhase = VoicePhase.RECOGNIZED,
                recognizedText = MockCatalog.voicePhrases.random(),
            )
        }
    }

    private companion object {
        const val LISTEN_DURATION_MS = 1400L
    }
}
