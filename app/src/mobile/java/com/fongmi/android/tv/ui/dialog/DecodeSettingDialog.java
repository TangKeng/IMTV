package com.fongmi.android.tv.ui.dialog;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.media3.common.DolbyVisionOutputPolicy;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogDecodeSettingBinding;
import com.fongmi.android.tv.databinding.ViewSettingDecodeBinding;
import com.fongmi.android.tv.setting.DecodeSetting;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.utils.ResUtil;

/**
 * 「解码设置」对话框。
 *
 * <p>设置页 → 播放设置 → 解码设置 原先跳整页，返回要按两层；改成底部对话框后与
 * 「播放设置」同层，改完直接完成回上一层。内容与老的整页一致（隧道 / 音频直通 / AAC / DV 输出）。</p>
 */
public final class DecodeSettingDialog extends BaseBottomSheetDialog {

    private static final String TAG = "DecodeSettingDialog";

    private DialogDecodeSettingBinding binding;
    private ViewSettingDecodeBinding content;

    public static void show(Fragment host) {
        if (host == null || !host.isAdded()) return;
        FragmentManager manager = host.getChildFragmentManager();
        if (manager.isStateSaved()) return;
        if (manager.findFragmentByTag(TAG) != null) return;
        new DecodeSettingDialog().show(manager, TAG);
    }

    @Override
    protected int getMaxHeight() {
        return ResUtil.getScreenHeight() / 2;
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        binding = DialogDecodeSettingBinding.inflate(inflater, container, false);
        content = binding.content;
        return binding;
    }

    @Override
    protected void initView() {
        binding.close.setOnClickListener(view -> dismiss());
        refresh();
    }

    @Override
    protected void initEvent() {
        content.aac.setOnClickListener(this::setAAC);
        content.tunnel.setOnClickListener(this::setTunnel);
        content.dolbyVisionOutput.setOnClickListener(this::setDolbyVisionOutput);
        content.audioPassThrough.setOnClickListener(this::setAudioPassThrough);
    }

    private void refresh() {
        content.aacText.setText(Setting.getSwitch(DecodeSetting.isPreferAAC()));
        content.tunnelText.setText(Setting.getSwitch(DecodeSetting.isTunnel()));
        content.dolbyVisionOutputText.setText(ResUtil.getStringArray(R.array.select_dolby_vision_output)[DecodeSetting.getDolbyVisionOutputPolicy()]);
        content.audioPassThroughText.setText(Setting.getSwitch(DecodeSetting.isAudioPassThrough()));
    }

    private void setTunnel(View view) {
        DecodeSetting.putTunnel(!DecodeSetting.isTunnel());
        content.tunnelText.setText(Setting.getSwitch(DecodeSetting.isTunnel()));
    }

    private void setAudioPassThrough(View view) {
        DecodeSetting.putAudioPassThrough(!DecodeSetting.isAudioPassThrough());
        content.audioPassThroughText.setText(Setting.getSwitch(DecodeSetting.isAudioPassThrough()));
    }

    private void setDolbyVisionOutput(View view) {
        int mode = (DecodeSetting.getDolbyVisionOutputPolicy() + 1) % (DolbyVisionOutputPolicy.ASSUME_UNSUPPORTED + 1);
        DecodeSetting.putDolbyVisionOutputPolicy(mode);
        content.dolbyVisionOutputText.setText(ResUtil.getStringArray(R.array.select_dolby_vision_output)[mode]);
    }

    private void setAAC(View view) {
        DecodeSetting.putPreferAAC(!DecodeSetting.isPreferAAC());
        content.aacText.setText(Setting.getSwitch(DecodeSetting.isPreferAAC()));
    }

    @Override
    public void onDestroyView() {
        content = null;
        binding = null;
        super.onDestroyView();
    }
}
