package com.fongmi.android.tv.ui.fragment;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentStatePagerAdapter;
import androidx.lifecycle.ViewModelProvider;
import androidx.viewbinding.ViewBinding;
import androidx.viewpager.widget.ViewPager;
import androidx.viewpager2.widget.ViewPager2;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Class;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.bean.Value;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.bean.VodGroup;
import com.fongmi.android.tv.databinding.FragmentVodBinding;
import com.fongmi.android.tv.event.CastEvent;
import com.fongmi.android.tv.event.ConfigEvent;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.event.StateEvent;
import com.fongmi.android.tv.impl.Callback;
import com.fongmi.android.tv.impl.FilterListener;
import com.fongmi.android.tv.impl.SiteListener;
import com.fongmi.android.tv.setting.ThemeStyle;
import com.fongmi.android.tv.setting.VodGroupSetting;
import com.fongmi.android.tv.model.SiteViewModel;
import com.fongmi.android.tv.ui.activity.HistoryActivity;
import com.fongmi.android.tv.ui.activity.HomeActivity;
import com.fongmi.android.tv.ui.activity.KeepActivity;
import com.fongmi.android.tv.ui.activity.SearchActivity;
import com.fongmi.android.tv.ui.adapter.HeroAdapter;
import com.fongmi.android.tv.ui.adapter.TypeAdapter;
import com.fongmi.android.tv.ui.activity.VideoActivity;
import com.fongmi.android.tv.ui.base.BaseFragment;
import com.fongmi.android.tv.ui.dialog.FilterDialog;
import com.fongmi.android.tv.ui.dialog.LinkDialog;
import com.fongmi.android.tv.ui.dialog.ReceiveDialog;
import com.fongmi.android.tv.ui.dialog.SiteDialog;
import com.fongmi.android.tv.utils.ArtSource;
import com.fongmi.android.tv.utils.ImgUtil;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.PermissionUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class VodFragment extends BaseFragment implements SiteListener, FilterListener, TypeAdapter.OnClickListener {

    /** Hero 横滑最多展示多少条：首页前 5 条够翻，再多会喧宾夺主。 */
    private static final int HERO_MAX = 5;
    private static final String STATE_CATEGORY = "category_position";

    /**
     * 「订阅已在内存、但不会再有 RefreshEvent.home()」时的一次性首屏标记。
     * 由 {@code HomeActivity.initConfig()} 在跳过读盘的分支里置位，Fragment 建好视图后消费。
     */
    public static boolean pendingHome;

    private FragmentVodBinding mBinding;
    private SiteViewModel mViewModel;
    private TypeAdapter mAdapter;
    private HeroAdapter mHeroAdapter;
    /** 各分类首页数据的缓存：position -> 该分类首屏 Result，用来在切分类时立刻换 Hero。 */
    private final Map<Integer, Result> mHeroResults = new HashMap<>();
    private Result mResult;
    private final ArtSource.Listener mArtListener = this::onArtChanged;
    /** 重建（如换主题风格）前所在的分类，数据到位后回到原位。 */
    private int restorePosition = -1;

    public static VodFragment newInstance() {
        return new VodFragment();
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) restorePosition = savedInstanceState.getInt(STATE_CATEGORY, -1);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mBinding != null) outState.putInt(STATE_CATEGORY, mBinding.pager.getCurrentItem());
    }

    /** 当前分类页；分类页还没建（换配置后先置空再重建的那一小段）时返回 null，调用方需自行判空。 */
    private FolderFragment getFragment() {
        if (mBinding.pager.getAdapter() == null || mBinding.pager.getAdapter().getCount() == 0) return null;
        int position = mBinding.pager.getCurrentItem();
        if (position < 0 || position >= mBinding.pager.getAdapter().getCount()) return null;
        Object item = mBinding.pager.getAdapter().instantiateItem(mBinding.pager, position);
        return item instanceof FolderFragment fragment ? fragment : null;
    }

    private Site getHome() {
        return VodConfig.get().getHome();
    }

    private Config getConfig() {
        return VodConfig.get().getConfig();
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        mBinding = FragmentVodBinding.inflate(inflater, container, false);
        return mBinding;
    }

    @Override
    protected void initView() {
        EventBus.getDefault().register(this);
        ArtSource.register(mArtListener);
        mBinding.title.setSelected(true);
        setHeroPager();
        setRecyclerView();
        setViewModel();
        showProgress();
        setTitle();
        setLogo();
        // 订阅已在内存里（换风格重建）：HomeActivity 跳过读盘也就不会再有 ConfigEvent → RefreshEvent.home()，
        // 由这里一次性补上首屏请求。用标记而不是 isReady()，避免冷启动时「load 已完成 + ConfigEvent 随后到达」
        // 两条路径同时触发，重复 addAll 出两个「推荐」、并让分类页被重建后丢掉数据。
        if (pendingHome) {
            pendingHome = false;
            homeContent();
        }
    }

    @Override
    protected void initEvent() {
        mBinding.top.setOnClickListener(this::onTop);
        mBinding.logo.setOnClickListener(this::onLogo);
        mBinding.title.setOnClickListener(this::onSite);
        mBinding.filter.setOnClickListener(this::onFilter);
        mBinding.filter.setOnLongClickListener(this::onLink);
        mBinding.toolbar.setOnMenuItemClickListener(this::onMenuItemClick);
        // 分类栏上距固定为布局中的 12dp，不再随 AppBar 折叠动态改变。
        mBinding.pager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
            @Override
            public void onPageSelected(int position) {
                mBinding.type.smoothScrollToPosition(position);
                mAdapter.setSelected(position);
                setFabVisible(position);
                setHeroFor(position);
            }
        });
    }

    private void setRecyclerView() {
        mBinding.type.setHasFixedSize(true);
        mBinding.type.setItemAnimator(null);
        mBinding.type.setAdapter(mAdapter = new TypeAdapter(this));
        mBinding.pager.setAdapter(new PageAdapter(getChildFragmentManager()));
    }

    private void setViewModel() {
        mViewModel = new ViewModelProvider(this).get(SiteViewModel.class);
        mViewModel.getResult().observe(getViewLifecycleOwner(), this::setAdapter);
    }

    private void setAdapter(Result result) {
        mResult = result;
        mAdapter.addAll(result);
        mHeroResults.put(0, result);
        // 分类页要等数据到位再建：先建页会让「推荐」页读到空的 mResult 且之后不再刷新，
        // 表现就是换风格回来后分类条正常、网格却是空的。页数没变时只通知刷新，避免重复请求。
        if (mBinding.pager.getAdapter() == null || mBinding.pager.getAdapter().getCount() != mAdapter.getItemCount()) {
            mBinding.pager.setAdapter(new PageAdapter(getChildFragmentManager()));
        } else {
            mBinding.pager.getAdapter().notifyDataSetChanged();
        }
        restoreCategory();
        // 「推荐」页可能在建页时还没拿到父级结果（先建页后到数据），这里用最新结果重铺一次
        FolderFragment fragment = getFragment();
        if (fragment != null) fragment.refreshHome();
        if (mBinding.pager.getCurrentItem() == 0) setHeroOrHide(result);
        setFabVisible(mBinding.pager.getCurrentItem());
        hideProgress();
        showContent();
    }

    /** 重建后回到原来的分类；数据里的分类数量可能变化，越界时退回第 0 个。 */
    private void restoreCategory() {
        if (restorePosition <= 0 || mBinding.pager.getAdapter() == null) return;
        int position = Math.min(restorePosition, mBinding.pager.getAdapter().getCount() - 1);
        restorePosition = -1;
        if (position <= 0) return;
        mBinding.pager.setCurrentItem(position, false);
        mAdapter.setSelected(position);
        setFabVisible(position);
        setHeroFor(position);
    }

    /** Hero 横滑容器：1 页 1 部影片，指示点跟随翻页；多条影片时无限循环。 */
    private void setHeroPager() {
        mHeroAdapter = new HeroAdapter(item -> VideoActivity.start(requireActivity(), getHome().getKey(), item, null));
        mBinding.heroPager.setAdapter(mHeroAdapter);
        mBinding.heroPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                setHeroDots(mHeroAdapter.index(position));
            }
        });
    }

    /** 用某个分类的首页结果刷新 Hero；没有可用条目时不改动当前 Hero（返回 false）。 */
    private boolean setHero(Result result) {
        List<Vod> items = new ArrayList<>();
        for (Vod item : result == null ? Collections.<Vod>emptyList() : result.getList()) {
            if (items.size() >= HERO_MAX) break;
            if (item == null || item.isAction() || item.isFolder() || TextUtils.isEmpty(item.getName())) continue;
            items.add(item);
        }
        if (items.isEmpty()) return false;
        // 无限循环时页位置在十亿量级，条目降到 1 条会让计数从 MAX_VALUE 掉到 1：先回到第 0 页再换数据，
        // 否则 ViewPager2 会拿旧位置去取条目，直接越界崩溃。
        if (mHeroAdapter.isLoop() && items.size() <= 1) mBinding.heroPager.setCurrentItem(0, false);
        mHeroAdapter.setItems(items);
        mBinding.hero.setVisibility(View.VISIBLE);
        // 无限循环：落到中段对齐第 1 部，左右都能继续滑，不会在首尾撞墙
        mBinding.heroPager.setCurrentItem(mHeroAdapter.getStartPosition(), false);
        setHeroDots(0);
        // Hero 大图优先用横版剧照：先把这几部的横版补齐，落库后由 mArtListener 就地刷新。
        List<String> titles = new ArrayList<>();
        for (Vod item : items) titles.add(item.getName());
        ArtSource.enqueue(titles);
        return true;
    }

    /** 首屏数据：有片单就展示 Hero，确实空的时候才收起。 */
    private void setHeroOrHide(Result result) {
        if (setHero(result)) return;
        // 同 setHero：循环态下把位置收回 0，再让条目清空，避免计数从 MAX_VALUE 直接归零。
        if (mHeroAdapter.isLoop()) mBinding.heroPager.setCurrentItem(0, false);
        mHeroAdapter.setItems(Collections.emptyList());
        mBinding.hero.setVisibility(View.GONE);
    }

    /** 指示块：正方形，略大于常见圆点，选中用主题朱砂渐变；只有一条时不显示。 */
    private void setHeroDots(int selected) {
        mBinding.heroDots.setDots(mHeroAdapter.size(), selected);
    }

    /** 切到某个分类：有缓存就立刻换 Hero；没有则保持当前 Hero 不动，等该分类数据回来再换，避免中间态。 */
    private void setHeroFor(int position) {
        Result cached = mHeroResults.get(position);
        if (cached != null) setHero(cached);
    }

    /** 分类页首屏数据到达（由 TypeFragment 回调）：缓存并按需即时刷新 Hero，空结果不覆盖当前 Hero。 */
    void onCategoryResult(int position, Result result) {
        mHeroResults.put(position, result);
        if (mBinding != null && mBinding.pager.getCurrentItem() == position) setHero(result);
    }

    private void onArtChanged() {
        if (mHeroAdapter != null) mHeroAdapter.notifyArtChanged();
    }

    private void setFabVisible(int position) {
        int count = mAdapter.getItemCount();
        if (count == 0 || position < 0 || position >= count) {
            mBinding.top.setVisibility(View.INVISIBLE);
            mBinding.filter.setVisibility(View.GONE);
        } else if (!mAdapter.get(position).getFilters().isEmpty()) {
            mBinding.top.setVisibility(View.INVISIBLE);
            mBinding.filter.show();
        } else {
            mBinding.top.setVisibility(View.INVISIBLE);
            mBinding.filter.setVisibility(View.GONE);
        }
    }

    private void setTitle() {
        List<String> items = Arrays.asList(getHome().getName(), getConfig().getName(), getString(R.string.app_name));
        Optional<String> optional = items.stream().filter(s -> !TextUtils.isEmpty(s)).findFirst();
        optional.ifPresent(s -> mBinding.title.setText(s));
    }

    private void onTop(View view) {
        FolderFragment fragment = getFragment();
        if (fragment != null) fragment.scrollToTop();
        mBinding.top.setVisibility(View.INVISIBLE);
        if (mBinding.filter.getVisibility() == View.INVISIBLE) mBinding.filter.show();
    }

    private boolean onLink(View view) {
        LinkDialog.show(this);
        return true;
    }

    /** 还没有任何点播地址在用：把用户送到设置页并高亮「点播地址」。 */
    private boolean needConfig() {
        return TextUtils.isEmpty(VodConfig.getUrl());
    }

    private void onNeedConfig() {
        if (!(requireActivity() instanceof HomeActivity home)) return;
        SettingFragment.requestGuide();
        home.change(1);
    }

    private void onLogo(View view) {
        if (needConfig()) {
            onNeedConfig();
            return;
        }
        List<VodGroup> groups = VodGroupSetting.getAll();
        if (groups.isEmpty()) {
            onNeedConfig();
            return;
        }
        String[] names = new String[groups.size()];
        for (int i = 0; i < groups.size(); i++) names[i] = groups.get(i).getDesc();
        String current = VodConfig.getUrl();
        int checked = -1;
        for (int i = 0; i < groups.size(); i++) if (groups.get(i).getUrl().equals(current)) checked = i;
        new MaterialAlertDialogBuilder(requireActivity())
                .setTitle(R.string.vod_group_switch_title)
                .setSingleChoiceItems(names, checked, (dialog, which) -> {
                    dialog.dismiss();
                    applyGroup(groups.get(which));
                })
                .setNegativeButton(R.string.dialog_negative, null)
                .show();
    }

    private void applyGroup(VodGroup group) {
        Config config = Config.find(group.getUrl(), group.getName(), Config.VOD);
        config.setHome(group.getHome());
        config.setParse(group.getParse());
        config.save();
        if (group.getUrl().startsWith("file")) PermissionUtil.requestFile(this, granted -> {
            if (granted) loadConfig(config);
        });
        else loadConfig(config);
    }

    private void loadConfig(Config config) {
        VodConfig.load(config, new Callback() {
            @Override
            public void start() {
                showProgress();
                hideContent();
                setTitle();
                setLogo();
            }

            @Override
            public void error(String msg) {
                Notify.dismiss();
                Notify.show(msg);
                showContent();
            }
        });
    }

    private void onSite(View view) {
        if (needConfig()) {
            onNeedConfig();
            return;
        }
        SiteDialog.create().change().show(this);
    }

    private void onFilter(View view) {
        FolderFragment fragment = getFragment();
        if (fragment != null) FilterDialog.create().filter(fragment.getFilters()).show(this);
    }

    private boolean onMenuItemClick(MenuItem item) {
        if (item.getItemId() == R.id.keep) KeepActivity.start(requireActivity());
        else if (item.getItemId() == R.id.search) SearchActivity.start(requireActivity());
        else if (item.getItemId() == R.id.history) HistoryActivity.start(requireActivity());
        return true;
    }

    private void showProgress() {
        mBinding.progress.getRoot().setVisibility(View.VISIBLE);
    }

    private void hideProgress() {
        mBinding.progress.getRoot().setVisibility(View.GONE);
    }

    private void hideContent() {
        mBinding.type.setVisibility(View.INVISIBLE);
        mBinding.pager.setVisibility(View.INVISIBLE);
        mBinding.hero.setVisibility(View.GONE);
    }

    private void showContent() {
        mBinding.type.setVisibility(View.VISIBLE);
        mBinding.pager.setVisibility(View.VISIBLE);
        if (mHeroAdapter.getItemCount() > 0) mBinding.hero.setVisibility(View.VISIBLE);
    }

    private void homeContent() {
        showProgress();
        setFabVisible(0);
        // 先把分类页从 pager 上摘掉，再清分类数据。顺序反了的话 pager 仍挂着旧页，
        // 它的 getCount() 会先变成 0，视图层按旧位置回取条目就会越界（换点播地址时的老问题）。
        mBinding.pager.setAdapter(null);
        mAdapter.clear();
        mHeroResults.clear();
        mViewModel.homeContent();
    }

    public Result getResult() {
        return mResult == null ? new Result() : mResult;
    }

    private void setLogo() {
        // 品牌位图标同样跟随主题风格：站点 logo 缺失时用当前风格的首页图标兜底
        int icon = ThemeStyle.drawable(requireContext(), R.attr.theme_icon_vod);
        ImgUtil.logo(mBinding.logo, icon == 0 ? R.drawable.ic_nav_homepage : icon);
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onConfigEvent(ConfigEvent event) {
        if (event.type() == ConfigEvent.Type.VOD) setLogo();
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onRefreshEvent(RefreshEvent event) {
        switch (event.getType()) {
            case HOME:
                setTitle();
            case SIZE:
                homeContent();
                break;
            case CATEGORY:
                FolderFragment fragment = getFragment();
                if (fragment != null) fragment.onRefresh();
                break;
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onStateEvent(StateEvent event) {
        switch (event.type()) {
            case EMPTY:
                hideProgress();
                break;
            case PROGRESS:
                showProgress();
                break;
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onCastEvent(CastEvent event) {
        ReceiveDialog.create().event(event).show(this);
    }

    @Override
    public void setSite(Site item) {
        VodConfig.get().setHome(item);
    }

    @Override
    public void onItemClick(int position, Class item) {
        mBinding.pager.setCurrentItem(position);
        mAdapter.setSelected(position);
    }

    @Override
    public void setFilter(String key, Value value) {
        FolderFragment fragment = getFragment();
        if (fragment != null) fragment.setFilter(key, value);
    }

    @Override
    public boolean canBack() {
        FolderFragment fragment = getFragment();
        if (fragment == null) return true;
        if (!fragment.canBack()) return true;
        fragment.goBack();
        return false;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        EventBus.getDefault().unregister(this);
        ArtSource.unregister(mArtListener);
    }

    class PageAdapter extends FragmentStatePagerAdapter {

        public PageAdapter(@NonNull FragmentManager fm) {
            super(fm);
        }

        @NonNull
        @Override
        public Fragment getItem(int position) {
            // 分类数量随配置切换会变，pager 偶尔会按旧位置回取条目：越界时夹到最后一个有效分类，
            // 不直接 mAdapter.get(position)，避免 IndexOutOfBounds 把进程带走。
            int count = mAdapter.getItemCount();
            // 还没有分类（换配置后数据未到）时给空页占位，数据一到整个 PageAdapter 会被重建。
            if (count == 0) return new Fragment();
            Class type = mAdapter.get(Math.min(Math.max(position, 0), count - 1));
            return FolderFragment.newInstance(getHome().getKey(), type, 4, position);
        }

        @Override
        public int getCount() {
            return mAdapter.getItemCount();
        }

        @Override
        public void destroyItem(@NonNull ViewGroup container, int position, @NonNull Object object) {
        }
    }
}
