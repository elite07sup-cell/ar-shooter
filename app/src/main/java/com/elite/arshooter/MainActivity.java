package com.elite.arshooter;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.media.*;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.*;
import android.widget.FrameLayout;
import androidx.activity.ComponentActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.Random;

public class MainActivity extends ComponentActivity {
    private PreviewView preview;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root = new FrameLayout(this);
        preview = new PreviewView(this);
        root.addView(preview);
        root.addView(new Hud(this));
        setContentView(root);
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
            startCamera();
        else requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] result) {
        super.onRequestPermissionsResult(code, p, result);
        if (result.length > 0 && result[0] == PackageManager.PERMISSION_GRANTED) startCamera();
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                Preview p = new Preview.Builder().build();
                p.setSurfaceProvider(preview.getSurfaceProvider());
                future.get().bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, p);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    static class Hud extends View {
        final String[] NAME = {"PISTOL", "RIFLE", "SHOTGUN"};
        final int[] MAG = {12, 30, 6}, GAP = {300, 110, 850}, RELOAD = {1200, 2000, 2500};
        final int[] COLOR = {0xFFBFBFCC, 0xFF3399E6, 0xFFF2B333};
        final float[] LEN = {.20f, .32f, .38f}, PITCH = {1.4f, 1f, .6f};
        final int[] ammo = {12, 30, 6};
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        AudioTrack sound;
        int gun = 1, firePointer = -1;
        boolean shotThisPress;
        long nextShot, reloadEnd, flashEnd;

        Hud(Context c) {
            super(c);
            short[] data = new short[8000];
            Random r = new Random();
            for (int i = 0; i < data.length; i++)
                data[i] = (short) ((r.nextFloat() * 2 - 1) * Math.exp(-i / 1200.0) * 20000);
            sound = new AudioTrack(AudioManager.STREAM_MUSIC, 44100,
                    AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    data.length * 2, AudioTrack.MODE_STATIC);
            sound.write(data, 0, data.length);
        }

        void reload() {
            if (reloadEnd == 0 && ammo[gun] < MAG[gun])
                reloadEnd = SystemClock.uptimeMillis() + RELOAD[gun];
        }

        void update() {
            long now = SystemClock.uptimeMillis();
            if (reloadEnd > 0 && now >= reloadEnd) {
                ammo[gun] = MAG[gun];
                reloadEnd = 0;
            }
            if (firePointer < 0 || reloadEnd > 0 || now < nextShot) return;
            if (gun != 1 && shotThisPress) return;
            if (ammo[gun] == 0) { reload(); return; }
            ammo[gun]--;
            shotThisPress = true;
            nextShot = now + GAP[gun];
            flashEnd = now + 60;
            sound.stop();
            sound.reloadStaticData();
            sound.setPlaybackRate((int) (44100 * PITCH[gun]));
            sound.play();
        }

        void box(Canvas c, float x, float y, float w, float h, int color) {
            paint.setColor(color);
            c.drawRoundRect(x, y, x + w, y + h, 12, 12, paint);
        }

        void text(Canvas c, String s, float x, float y, float size) {
            paint.setColor(Color.WHITE);
            paint.setTextSize(size);
            paint.setTextAlign(Paint.Align.CENTER);
            c.drawText(s, x, y, paint);
        }

        @Override
        protected void onDraw(Canvas c) {
            update();
            float w = getWidth(), h = getHeight(), u = h / 100;
            boolean flash = SystemClock.uptimeMillis() < flashEnd;

            float x = w * .62f, len = h * LEN[gun];
            float y = h - len - h * .12f + (flash ? 4 * u : 0) + (reloadEnd > 0 ? 18 * u : 0);
            box(c, x, y, 9 * u, len, COLOR[gun]);
            box(c, x + 3 * u, y - 4 * u, 3 * u, 4 * u, Color.BLACK);
            box(c, x - 3 * u, y + len, 15 * u, 20 * u, 0xFF444455);
            if (flash) {
                paint.setColor(Color.YELLOW);
                c.drawCircle(x + 4.5f * u, y - 8 * u, 5 * u, paint);
            }

            box(c, w / 2 - 3 * u, h / 2 - 2, 6 * u, 4, Color.WHITE);
            box(c, w / 2 - 2, h / 2 - 3 * u, 4, 6 * u, Color.WHITE);

            for (int i = 0; i < 3; i++) {
                box(c, (4 + i * 24) * u, 4 * u, 22 * u, 10 * u, i == gun ? 0xDD000000 : 0x77000000);
                text(c, NAME[i], (15 + i * 24) * u, 10.5f * u, 4 * u);
            }
            text(c, reloadEnd > 0 ? "RELOADING..." : ammo[gun] + " / " + MAG[gun],
                    w - 24 * u, 11 * u, 6 * u);
            box(c, 8 * u, h - 24 * u, 24 * u, 16 * u, 0x99000000);
            text(c, "RELOAD", 20 * u, h - 14.5f * u, 4.5f * u);
            paint.setColor(0xCCDD3333);
            c.drawCircle(w - 18 * u, h - 24 * u, 13 * u, paint);
            text(c, "FIRE", w - 18 * u, h - 22 * u, 5 * u);

            postInvalidateOnAnimation();
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int action = e.getActionMasked(), i = e.getActionIndex();
            float x = e.getX(i), y = e.getY(i), w = getWidth(), h = getHeight(), u = h / 100;
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                if (Math.hypot(x - (w - 18 * u), y - (h - 24 * u)) < 15 * u) {
                    firePointer = e.getPointerId(i);
                    shotThisPress = false;
                    update();
                } else if (x < 34 * u && y > h - 26 * u) {
                    reload();
                } else if (y < 16 * u && x > 4 * u && x < 74 * u) {
                    gun = Math.min(2, (int) ((x - 4 * u) / (24 * u)));
                    reloadEnd = 0;
                }
            } else if (action == MotionEvent.ACTION_CANCEL
                    || ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP)
                    && e.getPointerId(i) == firePointer)) {
                firePointer = -1;
            }
            return true;
        }
    }
}
