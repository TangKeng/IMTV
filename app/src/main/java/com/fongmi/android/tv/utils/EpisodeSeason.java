package com.fongmi.android.tv.utils;

import com.fongmi.android.tv.bean.Episode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 把同一条线路里的剧集按「季」切段，供选集上方的季标签行使用。
 *
 * <p>很多站源会把第 1~4 季全塞进一条线路，集号每季重新从第 1 集开始，短名于是全部撞车
 * （「第1集」出现四次）。按季切成几段后，标签行点哪季只看哪季，集号天然就是该季的集号，
 * 不用再给每一格加「·第1季」这种后缀。</p>
 *
 * <p>只在<b>能可靠切开</b>时才返回分组，否则返回空列表、调用方退回原来的整表显示：</p>
 * <ul>
 *   <li>每条剧集都要能解析出季号（{@code 第2季 / S02}）；</li>
 *   <li>同一季的剧集必须连成一段，季号按出现顺序单调（正序递增，倒序递减）；</li>
 *   <li>同一段内集号必须单调（正序递增，倒序递减），季内集号重置或乱序说明站源的季标记只是零星标注，切开会缺集。</li>
 * </ul>
 */
public final class EpisodeSeason {

    private EpisodeSeason() {
    }

    /** 一段（一季）：{@code start} 是在整表里的起始下标，{@code count} 是这段的条数。 */
    public static final class Group {

        private final int season;
        private final int start;
        private final int count;

        Group(int season, int start, int count) {
            this.season = season;
            this.start = start;
            this.count = count;
        }

        public String label() {
            return "第" + season + "季";
        }

        public int getStart() {
            return start;
        }

        public int getEnd() {
            return start + count;
        }

        public boolean contains(int position) {
            return position >= start && position < getEnd();
        }
    }

    /** 切段；切不干净就返回空列表。 */
    public static List<Group> split(List<Episode> items) {
        if (items == null || items.size() < 2) return Collections.emptyList();
        List<Group> groups = new ArrayList<>();
        int index = 0;
        // 0 表示方向未定：列表可能正序（第1集往上）也可能倒序（站点开了「最新集在前」）
        int dir = 0;
        int lastSeason = -1;
        while (index < items.size()) {
            Episode first = items.get(index);
            int season = EpisodeLabel.seasonOf(first.getDesc(), first.getName());
            int from = EpisodeLabel.numberOf(first.getDesc(), first.getName());
            if (season <= 0 || from <= 0) return Collections.emptyList();
            if (lastSeason > 0) {
                int step = season > lastSeason ? 1 : season < lastSeason ? -1 : 0;
                if (step == 0) return Collections.emptyList();
                if (dir == 0) dir = step;
                else if (step != dir) return Collections.emptyList();
            }
            int end = index + 1;
            int previous = from;
            while (end < items.size()) {
                Episode next = items.get(end);
                int nextSeason = EpisodeLabel.seasonOf(next.getDesc(), next.getName());
                if (nextSeason != season) break;
                int number = EpisodeLabel.numberOf(next.getDesc(), next.getName());
                if (number <= 0) return Collections.emptyList();
                int step = number > previous ? 1 : number < previous ? -1 : 0;
                // 季内集号必须一直朝同一个方向走，重置或乱序说明这段季标记不可靠
                if (step == 0) return Collections.emptyList();
                if (dir == 0) dir = step;
                else if (step != dir) return Collections.emptyList();
                previous = number;
                end++;
            }
            groups.add(new Group(season, index, end - index));
            lastSeason = season;
            index = end;
        }
        return groups.size() < 2 ? Collections.emptyList() : groups;
    }

    /** 整表下标落在第几段；找不到返回 -1。 */
    public static int groupOf(List<Group> groups, int position) {
        for (int i = 0; i < groups.size(); i++) if (groups.get(i).contains(position)) return i;
        return -1;
    }
}
