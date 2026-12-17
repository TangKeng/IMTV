package com.fongmi.android.tv.setting;

import static androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL;
import static androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT;
import static androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM;

import com.github.catvod.utils.Prefers;

public class PlayerSetting {

    public static final int RENDER_SURFACE = 0;
    public static final int RENDER_TEXTURE = 1;
    public static final int MIN_SCALE = 0;
    public static final int MAX_SCALE = 2;
    /** mobile 端「图片尺寸」首次安装默认档位：特大(3)；leanback 仍取 {@link #getSize()} 的中(1)。 */
    public static final int SIZE_MOBILE = 3;
    private static final int MIN_SIZE = 0;
    private static final int MAX_SIZE = 3;
    private static final int MIN_BUFFER = 1;
    private static final int MAX_BUFFER = 10;
    private static final int MIN_BACKGROUND = 0;
    private static final int MAX_BACKGROUND = 2;
    private static final int DEFAULT_BUFFER = 3;
    /** 剧集列表每行列数默认值：面板按两列开，长剧集不必逐条滚动。 */
    public static final int DEFAULT_EPISODE_COLUMN = 2;
    /** 下载列表每行列数默认值：格子只放集数，五列既好点又不浪费宽度。 */
    public static final int DEFAULT_DOWNLOAD_COLUMN = 5;
    /** 列数下限，1 列即单列列表。 */
    private static final int MIN_COLUMN = 1;
    /** 剧集列表列数上限：格子还要塞「第 X 季 第 Y 集」，再多会截断，超过按上限算。 */
    public static final int MAX_EPISODE_COLUMN = 5;
    /** 下载列表列数上限：格子只放集数，超过会让点击区域过窄，超过按上限算。 */
    public static final int MAX_DOWNLOAD_COLUMN = 8;

    public static boolean isDebug() {
        return Prefers.getBoolean("player_debug");
    }

    public static void putDebug(boolean debug) {
        Prefers.put("player_debug", debug);
    }

    public static boolean isLibass() {
        return Prefers.getBoolean("player_libass", true);
    }

    public static void putLibass(boolean libass) {
        Prefers.put("player_libass", libass);
    }

    /** 打开剧集详情后是否自动起播；仅作用于在线流播，离线/本地播放始终自动播放。默认开启。 */
    public static boolean isAutoPlay() {
        return Prefers.getBoolean("player_auto_play", true);
    }

    public static void putAutoPlay(boolean autoPlay) {
        Prefers.put("player_auto_play", autoPlay);
    }

    public static int getRender() {
        return Math.clamp(Prefers.getInt("render", RENDER_SURFACE), RENDER_SURFACE, RENDER_TEXTURE);
    }

    public static void putRender(int render) {
        Prefers.put("render", Math.clamp(render, RENDER_SURFACE, RENDER_TEXTURE));
        if (DecodeSetting.isTunnel() && getRender() == RENDER_TEXTURE) DecodeSetting.putTunnel(false);
    }

    /**
     * 海报尺寸档位（0=小 / 1=中 / 2=大 / 3=特大）。
     *
     * <p>默认取「中」(1)。这里只改<b>默认值</b>、不写回偏好：已装机但未手动改过尺寸的用户
     * 没有 {@code size} 键，读到的就是新默认值「中」；手动设置过的用户键已存在，保持其选择。</p>
     */
    public static int getSize() {
        return getSize(1);
    }

    /**
     * 指定首次安装默认档位。mobile 端传 {@link #SIZE_MOBILE}（特大），leanback 端沿用
     * {@link #getSize()} 的「中」(1)。已保存过偏好的用户不受影响。
     */
    public static int getSize(int fallback) {
        return Math.clamp(Prefers.getInt("size", fallback), MIN_SIZE, MAX_SIZE);
    }

    public static void putSize(int size) {
        Prefers.put("size", Math.clamp(size, MIN_SIZE, MAX_SIZE));
    }

    public static int getScaleMode(int index) {
        return index == 1 ? RESIZE_MODE_FILL : index == 2 ? RESIZE_MODE_ZOOM : RESIZE_MODE_FIT;
    }

    public static int getBackground() {
        return Math.clamp(Prefers.getInt("background", MIN_BACKGROUND), MIN_BACKGROUND, MAX_BACKGROUND);
    }

    public static void putBackground(int background) {
        Prefers.put("background", Math.clamp(background, MIN_BACKGROUND, MAX_BACKGROUND));
    }

    public static boolean isBackgroundOff() {
        return getBackground() == 0;
    }

    public static boolean isBackgroundOn() {
        return getBackground() == 1 || getBackground() == 2;
    }

    public static boolean isBackgroundPiP() {
        return getBackground() == 2;
    }

    public static int getBuffer() {
        return Math.clamp(Prefers.getInt("buffer", DEFAULT_BUFFER), MIN_BUFFER, MAX_BUFFER);
    }

    public static void putBuffer(int buffer) {
        Prefers.put("buffer", Math.clamp(buffer, MIN_BUFFER, MAX_BUFFER));
    }

    /**
     * 剧集列表一行至少显示几项。设置项留空时存 0，这里回落默认值
     * {@link #DEFAULT_EPISODE_COLUMN}，并压到 {@link #MAX_EPISODE_COLUMN} 以内，
     * 保证不留空也不会出现 0 列或挤到放不下集名。
     */
    public static int getEpisodeColumn() {
        int column = Prefers.getInt("episode_column", 0);
        return column <= 0 ? DEFAULT_EPISODE_COLUMN : Math.clamp(column, MIN_COLUMN, MAX_EPISODE_COLUMN);
    }

    public static void putEpisodeColumn(int column) {
        Prefers.put("episode_column", Math.clamp(column, 0, MAX_EPISODE_COLUMN));
    }

    /** 下载列表一行至少显示几项，留空同样回落 {@link #DEFAULT_DOWNLOAD_COLUMN}，上限 {@link #MAX_DOWNLOAD_COLUMN}。 */
    public static int getDownloadColumn() {
        int column = Prefers.getInt("download_column", 0);
        return column <= 0 ? DEFAULT_DOWNLOAD_COLUMN : Math.clamp(column, MIN_COLUMN, MAX_DOWNLOAD_COLUMN);
    }

    public static void putDownloadColumn(int column) {
        Prefers.put("download_column", Math.clamp(column, 0, MAX_DOWNLOAD_COLUMN));
    }

    /** 列数设置项回显：没填过（或存 0）返回空串，输入框就露出默认值占位；旧值超上限的按上限显示。 */
    public static String getColumnText(String key, int max) {
        int column = Prefers.getInt(key, 0);
        return column > 0 ? String.valueOf(Math.min(column, max)) : "";
    }

    /**
     * 输入框文本写回偏好：空串与非法内容都按 0（用默认）处理，超出上限按上限存。
     *
     * @return 实际存下的值（0 表示用默认），供界面把超限输入回填成上限
     */
    public static int putColumnText(String key, String text, int max) {
        int column = 0;
        if (text != null && !text.trim().isEmpty()) {
            try {
                column = Integer.parseInt(text.trim());
            } catch (NumberFormatException e) {
                column = 0;
            }
        }
        column = Math.clamp(column, 0, max);
        Prefers.put(key, column);
        return column;
    }
}
