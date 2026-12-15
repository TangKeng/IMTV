package com.husir.whale.model

/** 首页三态：长按蓝鲸 -> 编辑框 -> 语音交互，返回键逐级回退。 */
enum class WhaleMode { HOME, EDIT, VOICE }

/** 语音面板的模拟阶段：首版没有真实语音引擎，只演示聆听 -> 识别的状态流转。 */
enum class VoicePhase { IDLE, LISTENING, RECOGNIZED }

enum class VoiceCommand { SEARCH, SETTINGS }

data class WhaleUiState(
    val mode: WhaleMode = WhaleMode.HOME,
    val previousMode: WhaleMode? = null,
    val query: String = "",
    val results: List<MockVideo>? = null,
    val notice: String? = null,
    val voicePhase: VoicePhase = VoicePhase.IDLE,
    val recognizedText: String = "",
    val voiceReply: String? = null,
)
