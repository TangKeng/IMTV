package com.husir.whale.model

/** 首页三态：蓝鲸待机（可展开菜单）-> 搜索框 -> 语音交互。 */
enum class WhaleMode { HOME, EDIT, VOICE }

/** 语音面板的模拟阶段：首版没有真实语音引擎，只演示聆听 -> 识别的状态流转。 */
enum class VoicePhase { IDLE, LISTENING, RECOGNIZED }

enum class VoiceCommand { SEARCH, SETTINGS }

data class WhaleUiState(
    val mode: WhaleMode = WhaleMode.HOME,
    val previousMode: WhaleMode? = null,
    /** 长按蓝鲸后展开的左右两个圆形入口；展开后常驻，不要求一直按住。 */
    val menuOpen: Boolean = false,
    val query: String = "",
    val results: List<MockVideo>? = null,
    val notice: String? = null,
    val voicePhase: VoicePhase = VoicePhase.IDLE,
    val recognizedText: String = "",
    val voiceReply: String? = null,
)
