package com.fongmi.android.tv.ui.dialog;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentActivity;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.offline.Download;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogCompletedEpisodeBinding;
import com.fongmi.android.tv.download.VodDownload;
import com.fongmi.android.tv.ui.activity.VideoActivity;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.tabs.TabLayout;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 已下载页「列表」入口：以剧集数字格子展示某部剧已完成的集，点击离线播放。 */
@UnstableApi
public class CompletedEpisodeDialog extends BaseBottomSheetDialog {

    private static final int PAGE_SIZE = 30;

    private DialogCompletedEpisodeBinding binding;
    private VodDownload.Group group;
    private final List<Download> done = new ArrayList<>();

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
        binding.recycler.setLayoutManager(new GridLayoutManager(requireContext(), 6));
        binding.recycler.setAdapter(new Adapter());
        binding.count.setText(String.valueOf(done.size()));
        String name = group.title.isEmpty() ? getString(R.string.download_episodes_total, group.episodeTotal()) : group.title;
        setTabs(name);
    }

    private void setTabs(String name) {
        int pages = Math.max(1, (int) Math.ceil(done.size() * 1f / PAGE_SIZE));
        for (int i = 0; i < pages; i++) {
            int start = i * PAGE_SIZE + 1;
            int end = Math.min((i + 1) * PAGE_SIZE, done.size());
            binding.tabs.addTab(binding.tabs.newTab().setText(getString(R.string.episode_range, start, end)));
        }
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
    }

    @Override
    protected void initEvent() {
        binding.collapse.setOnClickListener(v -> dismiss());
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
            holder.itemView.setOnClickListener(v -> play(item));
        }

        @Override
        public int getItemCount() {
            return done.size();
        }

        class Holder extends androidx.recyclerview.widget.RecyclerView.ViewHolder {
            final com.google.android.material.textview.MaterialTextView text;

            Holder(@NonNull View itemView) {
                super(itemView);
                text = itemView.findViewById(R.id.text);
            }
        }
    }
}
