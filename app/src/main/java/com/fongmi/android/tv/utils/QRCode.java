package com.fongmi.android.tv.utils;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.text.TextUtils;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.Binarizer;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.EncodeHintType;
import com.google.zxing.LuminanceSource;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.GlobalHistogramBinarizer;
import com.google.zxing.common.HybridBinarizer;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;

public class QRCode {

    private static final int FINDER_MODULES = 7;
    private static final int MIN_MARGIN = 4;
    /** 识别前把大图缩到这个边长内，手机放了几千万像素的照片也不至于算太久。 */
    private static final int DECODE_MAX_SIDE = 1600;

    public static Bitmap getBitmap(String content, int size, int margin) {
        if (size < 0) return null;
        try {
            margin = Math.max(MIN_MARGIN, margin);
            return render(encode(content, margin), ResUtil.dp2px(size), margin);
        } catch (Exception e) {
            return null;
        }
    }

    private static BitMatrix encode(String content, int margin) throws Exception {
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        hints.put(EncodeHintType.MARGIN, margin);
        return new MultiFormatWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints);
    }

    private static Bitmap render(BitMatrix matrix, int size, int margin) {
        int width = Math.max(size, matrix.getWidth());
        int module = width / matrix.getWidth();
        int offset = (width - matrix.getWidth() * module) / 2;
        int modules = matrix.getWidth() - 2 * margin;
        Bitmap bitmap = Bitmap.createBitmap(width, width, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.WHITE);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK);
        drawDataModules(canvas, paint, matrix, margin, modules, offset, module);
        int start = offset + margin * module;
        int end = start + (modules - FINDER_MODULES) * module;
        drawFinder(canvas, paint, start, start, module);
        drawFinder(canvas, paint, end, start, module);
        drawFinder(canvas, paint, start, end, module);
        return bitmap;
    }

    private static void drawDataModules(Canvas canvas, Paint paint, BitMatrix matrix, int margin, int modules, int offset, int module) {
        for (int y = margin; y < margin + modules; y++) {
            for (int x = margin; x < margin + modules; x++) {
                if (!matrix.get(x, y) || isFinderRegion(x - margin, y - margin, modules)) continue;
                canvas.drawCircle(offset + (x + 0.5f) * module, offset + (y + 0.5f) * module, 0.45f * module, paint);
            }
        }
    }

    private static boolean isFinderRegion(int x, int y, int modules) {
        return x < FINDER_MODULES && y < FINDER_MODULES || x >= modules - FINDER_MODULES && y < FINDER_MODULES || x < FINDER_MODULES && y >= modules - FINDER_MODULES;
    }

    private static void drawFinder(Canvas canvas, Paint paint, int left, int top, int module) {
        int right = left + FINDER_MODULES * module;
        int bottom = top + FINDER_MODULES * module;
        paint.setColor(Color.BLACK);
        canvas.drawRoundRect(left, top, right, bottom, 2 * module, 2 * module, paint);
        paint.setColor(Color.WHITE);
        canvas.drawRoundRect(left + module, top + module, right - module, bottom - module, module, module, paint);
        paint.setColor(Color.BLACK);
        canvas.drawRoundRect(left + 2 * module, top + 2 * module, right - 2 * module, bottom - 2 * module, module / 2f, module / 2f, paint);
    }

    /**
     * 识别图片文件里的二维码（相册选图用）。
     *
     * <p>纯本地解码，不联网、不动相机；大图先等比缩到 {@link #DECODE_MAX_SIDE} 以内再算。
     * 耗时操作，调用方应放到后台线程执行。</p>
     *
     * @return 识别到的文本；图片无法解析或没有二维码时返回 null
     */
    public static String decode(String path) {
        if (TextUtils.isEmpty(path)) return null;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, options);
        int side = Math.max(options.outWidth, options.outHeight);
        options.inJustDecodeBounds = false;
        if (side > DECODE_MAX_SIDE) options.inSampleSize = Math.max(1, side / DECODE_MAX_SIDE);
        try {
            return decode(BitmapFactory.decodeFile(path, options));
        } catch (OutOfMemoryError e) {
            return null;
        }
    }

    /**
     * 识别 Bitmap 里的二维码，返回识别到的文本，没有则返回 null。
     *
     * <p>静帧图不像相机那样能等下一帧，所以一次给足机会：先按常规局部二值化解，
     * 再补三种回退 —— 换全局阈值、以及把亮度取反后各试一遍。
     * 深色底上的浅色码（暗色截图、海报反色码）就是靠取反这一轮才认得出来。</p>
     */
    public static String decode(Bitmap bitmap) {
        if (bitmap == null) return null;
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        if (width <= 0 || height <= 0) return null;
        byte[] luminance = toLuminance(bitmap, width, height);
        for (int pass = 0; pass < 4; pass++) {
            String text = decodeOnce(luminance, width, height, (pass & 1) != 0, (pass & 2) != 0);
            if (text != null) return text;
        }
        return null;
    }

    private static String decodeOnce(byte[] luminance, int width, int height, boolean global, boolean invert) {
        byte[] data = invert ? invert(luminance) : luminance;
        LuminanceSource source = new PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false);
        Binarizer binarizer = global ? new GlobalHistogramBinarizer(source) : new HybridBinarizer(source);
        Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
        // 相册图是静帧，值得多花点时间做更细的搜索
        hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        hints.put(DecodeHintType.POSSIBLE_FORMATS, EnumSet.of(BarcodeFormat.QR_CODE));
        try {
            Result result = new MultiFormatReader().decode(new BinaryBitmap(binarizer), hints);
            return result == null ? null : result.getText();
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] invert(byte[] luminance) {
        byte[] result = new byte[luminance.length];
        for (int i = 0; i < luminance.length; i++) result[i] = (byte) (255 - (luminance[i] & 0xff));
        return result;
    }

    private static byte[] toLuminance(Bitmap bitmap, int width, int height) {
        int[] pixels = new int[width * height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        byte[] luminance = new byte[pixels.length];
        for (int i = 0; i < pixels.length; i++) {
            int color = pixels[i];
            int r = (color >> 16) & 0xff;
            int g = (color >> 8) & 0xff;
            int b = color & 0xff;
            // 0.299R + 0.587G + 0.114B，用整数近似省掉浮点
            luminance[i] = (byte) ((r * 306 + g * 601 + b * 117) >> 10);
        }
        return luminance;
    }
}
