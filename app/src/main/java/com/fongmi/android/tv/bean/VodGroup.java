package com.fongmi.android.tv.bean;

import android.text.TextUtils;

import com.fongmi.android.tv.App;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * 点播地址切换管理组：一条命名记录，保存点播地址以及切换时一起应用的首页站点与解析。
 *
 * <p>与 {@link Config} 的关系：Config 是「地址历史」，由加载流程按 url 自动写入；
 * VodGroup 是用户主动命名的「切换方案」，两者刻意分开存储，互不污染历史列表。
 * 应用一个组时，把这里的 url/home/parse 组装成 {@code Config} 交给 VodConfig 加载，
 * 首页站点与解析即可随地址一起生效。</p>
 *
 * <p>字段名即持久化到偏好 JSON 的字段名，改名需同步兼容处理。</p>
 */
public class VodGroup {

    @SerializedName("id")
    private String id;
    @SerializedName("name")
    private String name;
    @SerializedName("url")
    private String url;
    /** 首页站点的 key，为空表示用目标配置的默认站点。 */
    @SerializedName("home")
    private String home;
    /** 解析的名称，为空表示用目标配置的默认解析。 */
    @SerializedName("parse")
    private String parse;

    public VodGroup() {
    }

    public static VodGroup create() {
        VodGroup group = new VodGroup();
        group.setId(UUID.randomUUID().toString());
        return group;
    }

    public static List<VodGroup> arrayFrom(String json) {
        if (TextUtils.isEmpty(json)) return new ArrayList<>();
        Type type = TypeToken.getParameterized(List.class, VodGroup.class).getType();
        List<VodGroup> items = App.gson().fromJson(json, type);
        return items == null ? new ArrayList<>() : items;
    }

    public String getId() {
        return id == null ? "" : id;
    }

    public void setId(String id) {
        this.id = id == null ? "" : id.trim();
    }

    public String getName() {
        return name == null ? "" : name.trim();
    }

    public void setName(String name) {
        this.name = name == null ? "" : name.trim();
    }

    public String getUrl() {
        return url == null ? "" : url.trim();
    }

    public void setUrl(String url) {
        this.url = url == null ? "" : url.trim();
    }

    public String getHome() {
        return home == null ? "" : home.trim();
    }

    public void setHome(String home) {
        this.home = home == null ? "" : home.trim();
    }

    public String getParse() {
        return parse == null ? "" : parse.trim();
    }

    public void setParse(String parse) {
        this.parse = parse == null ? "" : parse.trim();
    }

    /** 列表展示名：命名优先，缺省退回地址。 */
    public String getDesc() {
        return TextUtils.isEmpty(getName()) ? getUrl() : getName();
    }

    /** 表单校验：名称与地址必填，地址需带协议头。 */
    public boolean isValid() {
        if (TextUtils.isEmpty(getName()) || TextUtils.isEmpty(getUrl())) return false;
        String value = getUrl().toLowerCase();
        return value.startsWith("http://") || value.startsWith("https://") || value.startsWith("file://") || value.startsWith("assets://");
    }

    public VodGroup copy() {
        VodGroup group = new VodGroup();
        // 保留 id：编辑保存时按 id 覆盖原记录，不能生成新 id 变成重复新增。
        group.setId(getId());
        group.setName(getName());
        group.setUrl(getUrl());
        group.setHome(getHome());
        group.setParse(getParse());
        return group;
    }

    @Override
    public String toString() {
        return App.gson().toJson(this);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof VodGroup other)) return false;
        return getId().equals(other.getId());
    }

    @Override
    public int hashCode() {
        return getId().hashCode();
    }
}
