package com.fongmi.android.tv.ui.dialog;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatImageButton;
import androidx.fragment.app.FragmentActivity;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.offline.Download;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogCompletedEpisodeBinding;
import com.fongmi.android.tv.download.VodDownload;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.ui.activity.VideoActivity;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** 已下载页「列表」入口：以剧集数字格子展示某部剧已完成的集，点击离线播放。 */
@UnstableApi
public class CompletedEpisodeDialog extends BaseBottomSheetDialog {

    private static final int PAGE_SIZE = 30;

    private DialogCompletedEpisodeBinding binding;
    private VodDownload.Group group;
    private final List<Download> done = new ArrayList<>();
    private boolean editing;

    public static CompletedEpisodeDialog create(VodDownload.Group group) {
        CompletedEpisodeDialog dialog = new CompletedEpisodeDialog();
        dialog.group = group;
        return dialog;
    }

    public void show(FragmentActivity activity) {
        show(activity.getSupportFragmentManager(), "completed_episode");
    }

    @Override
    protected int getMaxHeight() {
        return (int) (ResUtil.getScreenHeight() * 0.9f);
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return binding = DialogCompletedEpisodeBinding.inflate(inflater, container, false);
    }

    @Override
    protected void initView() {
        for (Download item : group.items) if (item.state == Download.STATE_COMPLETED) done.add(item);
        done.sort(Comparator.comparingInt(a -> number(VodDownload.meta(a.request.data).episodeName)));
        binding.recycler.setLayoutManager(new GridLayoutManager(requireContext(), PlayerSetting.getDownloadColumn()));
        binding.recycler.setAdapter(new Adapter());
        binding.count.setText(String.valueOf(done.size()));
        binding.tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                ((GridLayoutManager) binding.recycler.getLayoutManager()).scrollToPositionWithOffset(tab.getPosition() * PAGE_SIZE, 0);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });
        rebuildTabs();
    }

    /** 按当前已完成集数重建分页标签；删除集数后需重新计算页码范围。 */
    private void rebuildTabs() {
        binding.tabs.removeAllTabs();
        int pages = Math.max(1, (int) Math.ceil(done.size() * 1f / PAGE_SIZE));
        for (int i = 0; i < pages; i++) {
            int start = i * PAGE_SIZE + 1;
            int end = Math.min((i + 1) * PAGE_SIZE, done.size());
            binding.tabs.addTab(binding.tabs.newTab().setText(getString(R.string.episode_range, start, end)));
        }
    }

    @Override
    protected void initEvent() {
        binding.collapse.setOnClickListener(v -> dismiss());
        binding.edit.setOnClickListener(v -> toggleEdit());
    }

    private void toggleEdit() {
        editing = !editing;
        binding.edit.setText(editing ? R.string.download_done : R.string.download_edit);
        binding.recycler.getAdapter().notifyDataSetChanged();
    }

    /** 编辑态下单集删除：复用全局删除确认文案，删除后同步内存列表、分页与计数。 */
    private void confirmDelete(Download item) {
        String name = VodDownload.meta(item.request.data).episodeName;
        new MaterialAlertDialogBuilder(requireContext())
                .setMessage(getString(R.string.download_delete_one_confirm, name))
                .setNegativeButton(R.string.dialog_negative, null)
                .setPositiveButton(R.string.dialog_positive, (dialog, which) -> {
                    VodDownload.get().remove(item.request.id);
                    done.remove(item);
                    // 这一集是该剧最后一份缓存时，最近观看里那条也一起清掉
                    VodDownload.clearHistoryIfEmpty(group, Collections.singletonList(item.request.id));
                    binding.count.setText(String.valueOf(done.size()));
                    binding.recycler.getAdapter().notifyDataSetChanged();
                    rebuildTabs();
                    if (done.isEmpty()) dismiss();
                }).show();
    }

    private int number(String episodeName) {
        String digits = episodeName == null ? "" : episodeName.replaceAll("\\D+", "");
        try {
            return digits.isEmpty() ? Integer.MAX_VALUE : Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    private void play(Download item) {
        VodDownload.Meta meta = VodDownload.meta(item.request.data);
        String name = meta.episodeName.isEmpty() ? group.title : meta.episodeName;
        dismiss();
        VideoActivity.startOfflinePortrait(requireActivity(), item.request.uri.toString(), name, group.pic, meta.headers, meta.format);
    }

    private class Adapter extends androidx.recyclerview.widget.RecyclerView.Adapter<Adapter.Holder> {

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.adapter_completed_episode, parent, false);
            return new Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            Download item = done.get(position);
            String episodeName = VodDownload.meta(item.request.data).episodeName;
            holder.text.setText(String.valueOf(number(episodeName) == Integer.MAX_VALUE ? position + 1 : number(episodeName)));
            holder.delete.setVisibility(editing ? View.VISIBLE : View.GONE);
            holder.delete.setOnClickListener(v -> confirmDelete(item));
            holder.itemView.setOnClickListener(v -> {
                if (!editing) play(item);
            });
        }

        @Override
        public int getItemCount() {
            return done.size();
        }

        class Holder extends androidx.recyclerview.widget.RecyclerView.ViewHolder {
            final com.google.android.material.textview.MaterialTextView text;
            final AppCompatImageButton delete;

            Holder(@NonNull View itemView) {
                super(itemView);
                text = itemView.findViewById(R.id.text);
                delete = itemView.findViewById(R.id.delete);
            }
        }
    }
}
