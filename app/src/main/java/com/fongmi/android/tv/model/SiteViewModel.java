package com.fongmi.android.tv.model;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.Constant;
import com.fongmi.android.tv.api.SiteApi;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.utils.Notify;
import com.github.catvod.utils.Task;

import java.util.HashMap;
import java.util.List;
import java.util.concurrent.Callable;

public class SiteViewModel extends ViewModel {

    private final MutableLiveData<Result> result;
    private final MutableLiveData<Result> search;
    private final MutableLiveData<Result> action;

    private final ViewModelTaskRunner<TaskType> tasks;
    private final ViewModelSearchRunner searches;

    public SiteViewModel() {
        result = new MutableLiveData<>();
        search = new MutableLiveData<>();
        action = new MutableLiveData<>();
        tasks = new ViewModelTaskRunner<>(TaskType.class);
        searches = new ViewModelSearchRunner();
    }

    public LiveData<Result> getResult() {
        return result;
    }

    public LiveData<Result> getSearch() {
        return search;
    }

    public LiveData<Result> getAction() {
        return action;
    }

    public SiteViewModel init() {
        search.setValue(null);
        result.setValue(null);
        action.setValue(null);
        return this;
    }

    public void homeContent() {
        Site site = VodConfig.get().getHome();
        String key = SiteCache.homeKey(site);
        Result cached = SiteCache.get(key);
        if (cached != null) {
            result.postValue(cached);
            silentRefresh(key, () -> SiteApi.homeContent(VodConfig.get().getHome()));
            return;
        }
        execute(TaskType.RESULT, result, () -> {
            Result fresh = SiteApi.homeContent(VodConfig.get().getHome());
            SiteCache.put(key, fresh);
            return fresh;
        });
    }

    public void categoryContent(String key, String tid, String page, boolean filter, HashMap<String, String> extend) {
        // 只缓存首屏：翻页结果体积大且很少重复命中，重建后回到第 1 页即可。
        String cacheKey = "1".equals(page) ? SiteCache.categoryKey(key, tid, page, extend) : null;
        Result cached = cacheKey == null ? null : SiteCache.get(cacheKey);
        if (cached != null) {
            result.postValue(cached);
            silentRefresh(cacheKey, () -> SiteApi.categoryContent(key, tid, page, filter, extend));
            return;
        }
        execute(TaskType.RESULT, result, () -> {
            Result fresh = SiteApi.categoryContent(key, tid, page, filter, extend);
            if (cacheKey != null) SiteCache.put(cacheKey, fresh);
            return fresh;
        });
    }

    /** 缓存先顶上之后，后台再取一次最新内容；内容和缓存一致就不打扰界面，避免重建后又闪一下。 */
    private void silentRefresh(String key, Callable<Result> callable) {
        Task.submit(new Runnable() {
            @Override
            public void run() {
                try {
                    Result fresh = callable.call();
                    if (fresh == null || SiteCache.sameAs(key, fresh)) return;
                    SiteCache.put(key, fresh);
                    result.postValue(fresh);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    public void action(String key, String act) {
        execute(TaskType.ACTION, action, () -> SiteApi.action(key, act));
    }

    public void detailContent(String key, String id) {
        execute(TaskType.RESULT, result, () -> SiteApi.detailContent(key, id));
    }

    public void searchContent(Site site, String keyword, boolean quick, String page) {
        execute(TaskType.RESULT, result, new SearchTask(site, keyword, quick, page));
    }

    public void searchContent(List<Site> sites, String keyword, boolean quick) {
        searches.start(sites, site -> new SearchTask(site, keyword, quick, "1"), search::postValue);
    }

    private void execute(TaskType type, MutableLiveData<Result> liveData, Callable<Result> callable) {
        tasks.execute(type, Constant.TIMEOUT_VOD, callable, liveData::postValue, error -> handleError(type, liveData, error));
    }

    private void handleError(TaskType type, MutableLiveData<Result> liveData, Throwable error) {
        String message = Notify.getError(error);
        liveData.postValue(message != null ? Result.error(message) : Result.empty());
        if (type == TaskType.RESULT && message != null) App.post(() -> Notify.show(message));
        error.printStackTrace();
    }

    public void stopSearch() {
        searches.stop();
    }

    @Override
    protected void onCleared() {
        stopSearch();
        tasks.cancelAll();
    }

    private record SearchTask(Site site, String keyword, boolean quick, String page) implements Callable<Result> {

        @Override
        public Result call() throws Exception {
            if (quick && !site.isQuickSearch()) return Result.empty();
            return SiteApi.searchContent(site, keyword, quick, page);
        }
    }

    private enum TaskType {RESULT, ACTION}
}
