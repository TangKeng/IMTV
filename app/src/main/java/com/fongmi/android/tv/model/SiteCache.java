package com.fongmi.android.tv.model;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.bean.Vod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 站点内容的内存会话缓存：首页精选与分类首屏各留一份，只活在当前进程里。
 *
 * <p>目的：换主题风格会让 Activity 重建一次，若每次都重新请求站点接口，会出现转圈、内容回顶。
 * 有了这层缓存，重建时先把上次的结果直接铺出来，再后台静默刷新，内容真的有变化才更新界面。
 *
 * <p>有效期 5 分钟；条目数量封顶，按最近最少使用淘汰。切换点播地址时通过 {@link #clear()} 整体失效。
 */
public final class SiteCache {

    /** 条目有效期：5 分钟。过期后下一次进入会正常联网取新数据。 */
    private static final long TTL = 5L * 60 * 1000;
    private static final int MAX = 24;

    private static final Map<String, Item> CACHE = new LinkedHashMap<String, Item>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Item> eldest) {
            return size() > MAX;
        }
    };

    private SiteCache() {
    }

    /** 首页精选的缓存键，带上是哪个点播地址，换地址后不会串数据。 */
    public static String homeKey(Site site) {
        String key = site == null ? "" : site.getKey();
        return "home|" + VodConfig.getCid() + "|" + key;
    }

    /** 分类首屏的缓存键：站点 + 分类 + 页码 + 筛选条件。 */
    public static String categoryKey(String key, String tid, String page, Map<String, String> extend) {
        StringBuilder sb = new StringBuilder("cat|").append(VodConfig.getCid()).append('|').append(key).append('|').append(tid).append('|').append(page).append('|');
        if (extend != null && !extend.isEmpty()) {
            List<String> keys = new ArrayList<>(extend.keySet());
            Collections.sort(keys);
            for (String k : keys) sb.append(k).append('=').append(extend.get(k)).append(';');
        }
        return sb.toString();
    }

    /** 取未过期缓存；没有或已过期返回 null。返回的是副本，调用方清空列表不会污染缓存。 */
    public static synchronized Result get(String key) {
        Item entry = CACHE.get(key);
        if (entry == null) return null;
        if (System.currentTimeMillis() - entry.time > TTL) {
            CACHE.remove(key);
            return null;
        }
        return copy(entry.result);
    }

    public static synchronized void put(String key, Result result) {
        if (key == null || result == null) return;
        CACHE.put(key, new Item(copy(result), signature(result)));
    }

    /** 新结果与缓存里的内容是否一致（只比条目与分页，不比对简介之类的易变字段）。 */
    public static synchronized boolean sameAs(String key, Result result) {
        Item entry = CACHE.get(key);
        return entry != null && entry.signature.equals(signature(result));
    }

    /** 切换点播地址时整体作废。 */
    public static synchronized void clear() {
        CACHE.clear();
    }

    /**
     * 结果副本：{@link Result#getList()} 会被列表适配器就地 clear，缓存里若放同一个实例，
     * 第二次取出来就是空列表（换风格后分类页空白正是这个原因）。走一遍 Gson 复制字段最省事。
     */
    private static Result copy(Result source) {
        if (source == null) return null;
        try {
            Result copied = App.gson().fromJson(App.gson().toJson(source), Result.class);
            return copied == null ? source : copied;
        } catch (Exception e) {
            return source;
        }
    }

    /** 内容指纹：页码 + 条目 id，用来判断静默刷新拿到的结果是否真的变了。 */
    private static String signature(Result result) {
        if (result == null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append(result.getPageCount()).append('|');
        List<Vod> list = result.getList();
        if (list != null) for (Vod vod : list) sb.append(vod == null ? "" : vod.getId()).append(',');
        return sb.toString();
    }

    private static final class Item {

        private final Result result;
        private final String signature;
        private final long time;

        private Item(Result result, String signature) {
            this.result = result;
            this.signature = signature;
            this.time = System.currentTimeMillis();
        }
    }
}
