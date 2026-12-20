package com.timewall.live;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.service.wallpaper.WallpaperService;
import android.view.SurfaceHolder;
import java.util.Calendar;

public class TimeWallService extends WallpaperService {
    @Override
    public Engine onCreateEngine() {
        return new TimeWallEngine();
    }

    private class TimeWallEngine extends Engine {
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Runnable drawTask = this::drawFrame;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        private boolean visible = false;
        private int cachedPrevHour = -1;
        private int cachedNextHour = -1;
        private Bitmap prevBitmap = null;
        private Bitmap nextBitmap = null;
        private final float transitionMinutes = 60.0f;

        @Override
        public void onVisibilityChanged(boolean visible) {
            this.visible = visible;
            if (visible) {
                drawFrame();
            } else {
                handler.removeCallbacks(drawTask);
            }
        }

        @Override
        public void onSurfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            super.onSurfaceChanged(holder, format, width, height);
            if (visible) drawFrame();
        }

        @Override
        public void onDestroy() {
            super.onDestroy();
            handler.removeCallbacks(drawTask);
            if (prevBitmap != null) { prevBitmap.recycle(); prevBitmap = null; }
            if (nextBitmap != null) { nextBitmap.recycle(); nextBitmap = null; }
        }

        private Bitmap loadWall(int hour) {
            String name = String.format("wall_%02d", hour % 24);
            int resId = getResources().getIdentifier(name, "drawable", getPackageName());
            if (resId == 0) return null;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeResource(getResources(), resId, opts);
        }

        private void drawCenterCrop(Canvas canvas, Bitmap bmp, int alpha) {
            if (bmp == null || alpha <= 0) return;
            float cw = canvas.getWidth();
            float ch = canvas.getHeight();
            float bw = bmp.getWidth();
            float bh = bmp.getHeight();
            float scale = Math.max(cw / bw, ch / bh);
            float dw = bw * scale;
            float dh = bh * scale;
            float left = (cw - dw) / 2f;
            float top = (ch - dh) / 2f;
            Rect dst = new Rect((int) left, (int) top, (int) (left + dw), (int) (top + dh));
            paint.setAlpha(Math.max(0, Math.min(255, alpha)));
            canvas.drawBitmap(bmp, null, dst, paint);
        }

        private void drawFrame() {
            SurfaceHolder holder = getSurfaceHolder();
            Canvas canvas = null;
            try {
                canvas = holder.lockCanvas();
                if (canvas != null) {
                    Calendar cal = Calendar.getInstance();
                    int hour = cal.get(Calendar.HOUR_OF_DAY);
                    int minute = cal.get(Calendar.MINUTE);
                    int second = cal.get(Calendar.SECOND);
                    int nextHour = (hour + 1) % 24;

                    if (cachedPrevHour != hour || prevBitmap == null) {
                        if (prevBitmap != null) prevBitmap.recycle();
                        prevBitmap = loadWall(hour);
                        cachedPrevHour = hour;
                    }
                    if (cachedNextHour != nextHour || nextBitmap == null) {
                        if (nextBitmap != null) nextBitmap.recycle();
                        nextBitmap = loadWall(nextHour);
                        cachedNextHour = nextHour;
                    }

                    float elapsedMin = minute + (second / 60f);
                    float progress = Math.max(0f, Math.min(1f, elapsedMin / transitionMinutes));
                    int alphaPrev = (int) ((1f - progress) * 255f);
                    int alphaNext = (int) (progress * 255f);

                    // Nen den #000000
                    canvas.drawColor(Color.BLACK);
                    drawCenterCrop(canvas, prevBitmap, alphaPrev);
                    drawCenterCrop(canvas, nextBitmap, alphaNext);
                }
            } finally {
                if (canvas != null) {
                    try { holder.unlockCanvasAndPost(canvas); } catch (IllegalArgumentException ignored) {}
                }
            }
            handler.removeCallbacks(drawTask);
            if (visible) {
                handler.postDelayed(drawTask, 30000L);
            }
        }
    }
}
