package com.fongmi.android.tv.setting;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.bean.VodGroup;
import com.github.catvod.utils.Prefers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 点播地址切换管理组的持久化：偏好里一份 JSON 数组，增删改后整体回写。
 *
 * <p>存在 Prefers 而不是 Room：数量少、整体读写，且偏好会自动进入备份/恢复
 * （见 {@code Backup.create()}），无需新增表与数据库迁移。恢复完成后调用
 * {@link #reset()} 丢掉内存副本，下一帧从磁盘重读。</p>
 */
public final class VodGroupSetting {

    private static final String KEY = "vod_switch_groups";
    private static volatile List<VodGroup> cache;

    private VodGroupSetting() {
    }

    public static List<VodGroup> getAll() {
        List<VodGroup> groups = cache;
        if (groups != null) return groups;
        synchronized (VodGroupSetting.class) {
            if (cache != null) return cache;
            cache = VodGroup.arrayFrom(Prefers.getString(KEY, ""));
            return cache;
        }
    }

    /** 返回可安全修改的副本，避免调用方直接改动缓存。 */
    public static List<VodGroup> getMutable() {
        return new ArrayList<>(getAll());
    }

    private static void save(List<VodGroup> groups) {
        cache = groups;
        Prefers.put(KEY, App.gson().toJson(groups));
    }

    public static VodGroup find(String id) {
        if (id == null || id.isEmpty()) return null;
        for (VodGroup group : getAll()) if (group.getId().equals(id)) return group;
        return null;
    }

    /** 新增或按 id 更新；返回保存后的列表。 */
    public static void put(VodGroup group) {
        if (group == null) return;
        List<VodGroup> groups = getMutable();
        boolean replaced = false;
        for (int i = 0; i < groups.size(); i++) {
            if (groups.get(i).getId().equals(group.getId())) {
                groups.set(i, group);
                replaced = true;
                break;
            }
        }
        if (!replaced) groups.add(group);
        save(groups);
    }

    /** 按 id 删除，返回是否确实删掉了一条。 */
    public static boolean remove(String id) {
        List<VodGroup> groups = getMutable();
        boolean removed = groups.removeIf(group -> group.getId().equals(id));
        if (removed) save(groups);
        return removed;
    }

    /** 命名是否重复（编辑时排除自身）。 */
    public static boolean nameExists(String name, String exceptId) {
        if (name == null || name.trim().isEmpty()) return false;
        for (VodGroup group : getAll()) {
            if (group.getId().equals(exceptId)) continue;
            if (group.getName().equalsIgnoreCase(name.trim())) return true;
        }
        return false;
    }

    /** 备份恢复 / 偏好整体替换后调用，重新从磁盘读取。 */
    public static void reset() {
        cache = null;
    }
}
