package com.husir.whale.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 首页三态状态机。所有迁移都收敛在这里，UI 只负责渲染与上报事件：
 *
 * - HOME --长按蓝鲸--> EDIT
 * - EDIT --长按编辑框内语音图标--> VOICE（模拟聆听）
 * - VOICE --返回键/点击空白--> EDIT
 * - EDIT --返回键/点击空白--> HOME（若正展示搜索结果，先收起结果）
 *
 * 迁移都是幂等的：重复事件按当前 mode 直接忽略，避免长按抖动导致状态错乱。
 */
class WhaleController(private val scope: CoroutineScope) {

    var state by mutableStateOf(WhaleUiState())
        private set

    private var listenJob: Job? = null

    fun onWhaleLongPress() {
        if (state.mode != WhaleMode.HOME) return
        state = WhaleUiState(mode = WhaleMode.EDIT, previousMode = WhaleMode.HOME)
    }

    fun onMicLongPress() {
        if (state.mode != WhaleMode.EDIT) return
        startListening()
    }

    fun restartListening() {
        if (state.mode != WhaleMode.VOICE) return
        startListening()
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

    /** @return true 表示事件已被消费，false 表示在首页，交给系统结束 Activity。 */
    fun back(): Boolean {
        val current = state
        return when {
            current.mode == WhaleMode.VOICE -> {
                listenJob?.cancel()
                state = current.copy(
                    mode = WhaleMode.EDIT,
                    previousMode = WhaleMode.VOICE,
                    voicePhase = VoicePhase.IDLE,
                    voiceReply = null,
                )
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

            else -> false
        }
    }

    private fun startListening() {
        listenJob?.cancel()
        state = state.copy(
            mode = WhaleMode.VOICE,
            previousMode = WhaleMode.EDIT,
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
