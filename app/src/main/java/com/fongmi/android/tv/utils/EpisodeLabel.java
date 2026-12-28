package com.fongmi.android.tv.utils;

import androidx.annotation.Nullable;

import com.fongmi.android.tv.bean.Episode;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 剧集 / 下载列表用的「短名字」。
 *
 * <p>站源给的名字常常是「第 1 季 第 03 集 1080P 国语中字」这种长串，而播放页选集是 4 列网格、
 * 下载队列一行只有半屏宽，直接 ellipsize 只会得到「第 1 季…」——真正要看的集号永远看不到。
 * 这里统一压成短标签：<b>带集数就只留「第 N 集」，不带集数就留去掉噪声后的主标题</b>。</p>
 *
 * <p>识别顺序：{@code 第3集 / 第3话 / 第十二回} → {@code 3集 / 03话} → {@code S01E03} →
 * {@code EP03 / E03 / Episode 3} → 整条名字就是 {@code 03}。单位保留原字（话 / 期 / 回 / 章…），
 * 没有单位时补「集」。</p>
 */
public final class EpisodeLabel {

    /** 非集数名字最多保留的正文字数，超出部分交给 TextView 的 ellipsize 收尾。 */
    private static final int MAX_INFO = 12;

    /** 第 3 集 / 第３话 / 第十二回：中文集数，单位必须有，避免把「第1季」当成「第1集」。 */
    private static final Pattern CN_EPISODE = Pattern.compile("第\\s*(\\d{1,4})\\s*([集话話期回章节節课課篇])");
    /** 3集 / 03话：数字在前、单位在后。前一位不能还是数字，否则「20231231期」会被截成「1231期」。 */
    private static final Pattern CN_NUMBER = Pattern.compile("(?<![\\d])(\\d{1,4})\\s*([集话話期])");
    /** S01E03 / S1.E3。 */
    private static final Pattern EN_SEASON = Pattern.compile("(?i)s\\s*\\d{1,2}\\s*[._\\- ]?\\s*e\\s*(\\d{1,4})");
    /** EP03 / E03 / Episode 3。前面不能贴着字母或数字，免得「S01E03」里的 E03 被重复识别。 */
    private static final Pattern EN_EPISODE = Pattern.compile("(?i)(?:^|[^a-z0-9])(?:episode|ep|e)\\s*[._\\- ]?\\s*(\\d{1,4})");
    /** 整条名字就是一个数字，例如站源只给「01」。 */
    private static final Pattern PURE_NUMBER = Pattern.compile("^\\d{1,4}$");

    /** 括号注记：()（）[]【】 里的补充信息在列表里没有价值。 */
    private static final Pattern BRACKETS = Pattern.compile("[\\(（\\[【][^\\)）\\]】]*[\\)）\\]】]");
    /** 清晰度 / 音轨 / 字幕类噪声词，去掉后剩下的才是主标题。 */
    private static final Pattern NOISE = Pattern.compile("(?i)(?:4k|8k|2160p|1080p|720p|480p|fhd|uhd|hd|bluray|web-?dl|hdtv|x264|x265|h ?264|h ?265|aac|国语|粤语|国粤|双语|中字|中文字幕|简繁|繁中|高清|超清|蓝光|完整版|未删减|无删减)");
    /** 主标题首尾残留的分隔符。 */
    private static final Pattern EDGE = Pattern.compile("^[\\s\\-_·|｜/，,。:：+]+|[\\s\\-_·|｜/，,。:：+]+$");
    /** 语言 / 音轨标记：同一集号存在多个版本时靠它区分（国语第1集 / 粤语第1集）。 */
    private static final Pattern LANG = Pattern.compile("国粤|国语|粤语|双语|日语|英语|韩语|泰语|越南语|普通话|原声|中配|台配|港配");
    /** 季标记：第 2 季 第 03 集。 */
    private static final Pattern SEASON_CN = Pattern.compile("第\\s*(\\d{1,2})\\s*季");
    /** S02E03 里的季号；S01E03 的 E03 不能被当成季，所以后面不能紧跟数字。 */
    private static final Pattern SEASON_EN = Pattern.compile("(?i)(?<![a-z0-9])s\\s*(\\d{1,2})(?![\\d])");

    private EpisodeLabel() {
    }

    /** 剧集网格项：desc（多为季标记）与 name 一起看。 */
    public static String of(Episode item) {
        if (item == null) return "";
        return of(item.getDesc(), item.getName());
    }

    /**
     * 同批里短名撞车时用：{@code distinct=true} 给这一条补区分后缀，例如「第1集·国语」「第1集·S2」。
     * 只有调用方确认「同一批里出现了重复短名」才传 true，否则普通剧集一律保持「第N集」的干净写法。
     */
    public static String of(Episode item, boolean distinct) {
        if (item == null) return "";
        return of(item.getDesc(), item.getName(), distinct);
    }

    /** 下载队列 / 播放器副标题这类只有集名的地方，desc 传空字符串。 */
    public static String of(@Nullable String desc, @Nullable String name) {
        String head = normalize(desc);
        String body = normalize(name);
        String text = head + body;
        if (text.isEmpty()) return "";
        String label = episode(text);
        if (label != null) return label;
        return mainInfo(body.isEmpty() ? head : body);
    }

    /** 同上，但可在短名重复时带区分后缀。 */
    public static String of(@Nullable String desc, @Nullable String name, boolean distinct) {
        String label = of(desc, name);
        if (!distinct || label.isEmpty()) return label;
        String suffix = suffix(normalize(desc) + " " + normalize(name));
        return suffix.isEmpty() ? label : label + suffix;
    }

    /** 同一批剧集里「短名不止一条」的集合；调用方据此决定哪些条目要补后缀。 */
    public static Set<String> duplicates(List<Episode> items) {
        Map<String, Integer> counts = new HashMap<>();
        for (Episode item : items) {
            String label = of(item);
            if (!label.isEmpty()) counts.merge(label, 1, Integer::sum);
        }
        return pickDuplicates(counts);
    }

    /** 下载队列按集名算重复：这些地方只有名字，没有 desc。 */
    public static Set<String> duplicatesOfNames(List<String> names) {
        Map<String, Integer> counts = new HashMap<>();
        for (String name : names) {
            String label = of("", name);
            if (!label.isEmpty()) counts.merge(label, 1, Integer::sum);
        }
        return pickDuplicates(counts);
    }

    private static Set<String> pickDuplicates(Map<String, Integer> counts) {
        Set<String> result = new HashSet<>();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (entry.getValue() > 1) result.add(entry.getKey());
        }
        return result;
    }

    /**
     * 区分后缀：语言/音轨优先（「·国语」），其次季号（「·第2季」）。
     * 只要原文带季标记就给，第 1 季也给——两季撞车时只有两边都标出来才分得清。
     * 都没有就返回空串。
     */
    private static String suffix(String text) {
        Matcher matcher = LANG.matcher(text);
        if (matcher.find()) return "·" + matcher.group();
        int season = season(text);
        return season > 0 ? "·第" + season + "季" : "";
    }

    /** 季号：{@code 第2季 / S02} → 2，没有季标记返回 0。选集按季分组时用。 */
    public static int seasonOf(@Nullable String desc, @Nullable String name) {
        String text = normalize(desc) + " " + normalize(name);
        return text.isEmpty() ? 0 : season(text);
    }

    /** 集号的数字形式：{@code 第12集 → 12}，没有集号返回 0。按季分组时校验组内是否连续递增。 */
    public static int numberOf(@Nullable String desc, @Nullable String name) {
        String text = normalize(desc) + " " + normalize(name);
        if (text.isEmpty()) return 0;
        String label = episode(text);
        if (label == null) return 0;
        try {
            return Integer.parseInt(label.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** 抽取季号；没有季标记时返回 0。 */
    private static int season(String text) {
        Integer value = seasonOf(SEASON_CN.matcher(text));
        if (value == null) value = seasonOf(SEASON_EN.matcher(text));
        return value == null ? 0 : value;
    }

    private static Integer seasonOf(Matcher matcher) {
        if (!matcher.find()) return null;
        try {
            return Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 从一整条名字里抠集号，抠不到返回 null。 */
    private static String episode(String text) {
        Matcher matcher = CN_EPISODE.matcher(text);
        if (matcher.find()) return label(matcher.group(1), matcher.group(2));
        matcher = CN_NUMBER.matcher(text);
        if (matcher.find()) return label(matcher.group(1), matcher.group(2));
        matcher = EN_SEASON.matcher(text);
        if (matcher.find()) return label(matcher.group(1), "");
        matcher = EN_EPISODE.matcher(text);
        if (matcher.find()) return label(matcher.group(1), "");
        String trimmed = text.trim();
        if (PURE_NUMBER.matcher(trimmed).matches()) return label(trimmed, "");
        return null;
    }

    private static String label(String number, @Nullable String unit) {
        int value;
        try {
            value = Integer.parseInt(number);
        } catch (NumberFormatException e) {
            return null;
        }
        String u = unit == null ? "" : unit;
        switch (u) {
            case "話" -> u = "话";
            case "節" -> u = "节";
            case "課" -> u = "课";
            default -> {
            }
        }
        return "第" + value + (u.isEmpty() ? "集" : u);
    }

    /** 没有集数时取主标题：去括号注记、去清晰度/音轨噪声、压空白，超长按字数截断。 */
    private static String mainInfo(String text) {
        if (text.isEmpty()) return "";
        String result = BRACKETS.matcher(text).replaceAll(" ");
        result = NOISE.matcher(result).replaceAll(" ");
        result = result.replaceAll("\\s+", " ").trim();
        result = EDGE.matcher(result).replaceAll("");
        if (result.isEmpty()) result = text.trim();
        return result.length() > MAX_INFO ? result.substring(0, MAX_INFO) : result;
    }

    /** 全角数字与全角空格先归一，站源混用这两种写法很常见。 */
    private static String normalize(@Nullable String text) {
        if (text == null || text.isEmpty()) return "";
        StringBuilder builder = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '０' && c <= '９') c = (char) (c - '０' + '0');
            else if (c == '\u3000') c = ' ';
            builder.append(c);
        }
        return builder.toString().trim();
    }
}
