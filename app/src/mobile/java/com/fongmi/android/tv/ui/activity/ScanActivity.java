package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ActivityScanBinding;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.FileChooser;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.QRCode;
import com.fongmi.android.tv.utils.Util;
import com.github.catvod.utils.Task;
import com.google.zxing.BarcodeFormat;
import com.journeyapps.barcodescanner.BarcodeCallback;
import com.journeyapps.barcodescanner.BarcodeResult;
import com.journeyapps.barcodescanner.CaptureManager;
import com.journeyapps.barcodescanner.DefaultDecoderFactory;

import java.util.List;

public class ScanActivity extends BaseActivity implements BarcodeCallback {

    /** 输入框回填用的原始文本 extra（与 leanback 端同名）。 */
    public static final String EXTRA_CONTENT = "content";
    /** 设备绑定场景沿用原有 extra。 */
    private static final String EXTRA_ADDRESS = "address";
    /** 启动参数：true = 不过滤内容、回传原始文本；false = 原设备绑定逻辑。 */
    private static final String EXTRA_RAW = "raw";

    private ActivityScanBinding mBinding;
    private CaptureManager mCapture;
    /** 相册选图识别：相机拍不到的截图、别人发来的码走这里。 */
    private final ActivityResultLauncher<Intent> galleryLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), this::onGallery);

    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, ScanActivity.class));
    }

    /** 供配置输入框用 ActivityResultLauncher 启动：回传扫码得到的原始文本。 */
    public static Intent create(Context context) {
        return new Intent(context, ScanActivity.class).putExtra(EXTRA_RAW, true);
    }

    @Override
    protected ViewBinding getBinding() {
        return mBinding = ActivityScanBinding.inflate(getLayoutInflater());
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Util.hideSystemUI(this);
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        mCapture = new CaptureManager(this, mBinding.scanner);
        mBinding.scanner.getBarcodeView().setDecoderFactory(new DefaultDecoderFactory(List.of(BarcodeFormat.QR_CODE)));
        mBinding.gallery.setOnClickListener(view -> pickImage());
        mBinding.back.setOnClickListener(view -> getOnBackPressedDispatcher().onBackPressed());
    }

    private void pickImage() {
        FileChooser.from(galleryLauncher).show("image/*", new String[]{"image/*"});
    }

    private void onGallery(ActivityResult result) {
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) return;
        // 一定要走「复制到缓存」而不是 DATA 路径：scoped storage 下拿到的路径可能打不开，
        // 解码只会得到 null，表现就是「图片明明有码却识别不到」。
        FileChooser.getCopyUri(result.getData().getData(), this::decodeImage, () -> Notify.show(R.string.scan_gallery_unreadable));
    }

    /** 解码放后台线程：大图二值化要几百毫秒，主线程上会卡住预览。 */
    private void decodeImage(Uri uri) {
        Task.execute(() -> {
            String text = QRCode.decode(uri.getPath());
            App.post(() -> {
                if (TextUtils.isEmpty(text)) Notify.show(R.string.scan_gallery_none);
                else onResult(text);
            });
        });
    }

    @Override
    public void barcodeResult(BarcodeResult result) {
        onResult(result.getText());
    }

    private void onResult(String text) {
        if (TextUtils.isEmpty(text)) return;
        Intent data;
        if (getIntent().getBooleanExtra(EXTRA_RAW, false)) {
            // 配置回填：TMDB 密钥、订阅地址等都可能是非 http 文本，交给调用方自行处理。
            data = new Intent().putExtra(EXTRA_CONTENT, text);
        } else {
            // 设备绑定：沿用原有的 http 过滤与 extra，避免影响已有配对流程。
            if (!text.startsWith("http")) return;
            data = new Intent().putExtra(EXTRA_ADDRESS, text);
        }
        setResult(RESULT_OK, data);
        finish();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        mCapture.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        Util.hideSystemUI(this);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) Util.hideSystemUI(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        mCapture.onResume();
        mBinding.scanner.decodeSingle(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        mCapture.onPause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mCapture.onDestroy();
    }
}
