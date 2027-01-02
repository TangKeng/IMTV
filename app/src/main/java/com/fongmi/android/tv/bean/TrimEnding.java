package com.fongmi.android.tv.bean;

/**
 * 「片尾」的时长换算：存「离结尾还有多久」，用时按当前集时长换成时间轴位置。
 *
 * <p>纯 long 运算、零依赖，可以脱离 Android 单独跑（自证脚本直接 javac 这个文件即可）。
 * 编码规则只在这里定义一次，{@link History} 只是把字段代理给它：</p>
 * <ul>
 *   <li>{@code > 0}：旧版本存的绝对位置（毫秒），继续兼容；</li>
 *   <li>{@code < -1}：剩余时长取负，如 -300000 表示「结尾前 5 分钟」；</li>
 *   <li>{@code -1}（{@link #AUTO_SKIP}）、{@link #TIME_UNSET}：未设置。</li>
 * </ul>
 */
public final class TrimEnding {

    /** 与 media3 {@code C.TIME_UNSET} 同值（Long.MIN_VALUE + 1）。 */
    public static final long TIME_UNSET = Long.MIN_VALUE + 1;

    public static final long AUTO_SKIP = -1L;

    /** 小于 1 秒的片尾没有意义，直接当「未设置」。 */
    private static final long MIN_REMAINING = 1000L;

    private TrimEnding() {
    }

    public static boolean isSet(long raw) {
        return raw != TIME_UNSET && raw != AUTO_SKIP && (raw > 0 || raw < -1);
    }

    /** 剩余时长 → 落库值；不足 1 秒（含 0，即取消片尾）记为未设置。 */
    public static long encode(long remainingMs) {
        return remainingMs >= MIN_REMAINING ? -remainingMs : AUTO_SKIP;
    }

    /** 落库值 → 本集时间轴上的结束位置；未设置或时长未知返回 {@link #TIME_UNSET}。 */
    public static long endAt(long raw, long durationMs) {
        if (!isSet(raw)) return TIME_UNSET;
        if (raw > 0) return raw;
        return durationMs > 0 ? durationMs + raw : TIME_UNSET;
    }

    /** 落库值 → 剩余时长（毫秒），面板与文案用；未设置返回 0。 */
    public static long remaining(long raw, long durationMs) {
        long at = endAt(raw, durationMs);
        if (at == TIME_UNSET || durationMs <= 0) return 0;
        return Math.max(0, durationMs - at);
    }

    /**
     * 旧数据自愈：把「绝对位置」改写成「剩余时长」，返回新的落库值（无需改写时原样返回）。
     * 只有在本集真实时长已知且确实长于那个绝对点、且剩余超过 1 秒时才改写。
     */
    public static long normalize(long raw, long durationMs) {
        if (raw <= 0 || durationMs <= raw) return raw;
        long remaining = durationMs - raw;
        return remaining >= MIN_REMAINING ? -remaining : raw;
    }
}
