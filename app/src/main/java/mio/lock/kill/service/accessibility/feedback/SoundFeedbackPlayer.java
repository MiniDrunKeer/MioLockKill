package mio.lock.kill.service.accessibility.feedback;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.util.Log;

/**
 * 音效播放。
 *
 * 从 assets 加载两个音效：
 *   click/普通模式.mp3
 *   click/全面模式.mp3
 *
 * 对应原 MyAccessibilityService 的 initSoundPool / playNormalModeSound / playFullModeSound / releaseSoundPool。
 */
public class SoundFeedbackPlayer {

    private static final String TAG = "SoundFeedbackPlayer";

    private SoundPool soundPool;
    private int normalSoundId = -1;
    private int fullSoundId = -1;
    private boolean soundsLoaded = false;

    private final Context context;

    public SoundFeedbackPlayer(Context context) {
        this.context = context.getApplicationContext();
    }

    // ============================================================
    // 初始化 / 释放
    // ============================================================

    public void init() {
        if (soundPool != null) return;

        try {
            AudioAttributes audioAttributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();

            soundPool = new SoundPool.Builder()
                    .setMaxStreams(2)
                    .setAudioAttributes(audioAttributes)
                    .build();

            soundPool.setOnLoadCompleteListener((pool, sampleId, status) -> {
                if (status == 0) soundsLoaded = true;
            });

            AssetFileDescriptor afd1 = context.getAssets().openFd("click/普通模式.mp3");
            normalSoundId = soundPool.load(afd1, 1);
            afd1.close();

            AssetFileDescriptor afd2 = context.getAssets().openFd("click/全面模式.mp3");
            fullSoundId = soundPool.load(afd2, 1);
            afd2.close();

            Log.i(TAG, "音效加载完成");
        } catch (Exception e) {
            Log.e(TAG, "音效加载失败: " + e.getMessage());
        }
    }

    public void release() {
        if (soundPool != null) {
            try {
                soundPool.release();
            } catch (Exception ignored) {}
            soundPool = null;
            normalSoundId = -1;
            fullSoundId = -1;
            soundsLoaded = false;
        }
    }

    // ============================================================
    // 播放
    // ============================================================

    public void playNormalMode() {
        play(normalSoundId);
    }

    public void playFullMode() {
        play(fullSoundId);
    }

    private void play(int soundId) {
        if (soundPool == null || soundId == -1 || !soundsLoaded) return;
        try {
            soundPool.play(soundId, 1.0f, 1.0f, 1, 0, 1.0f);
        } catch (Exception e) {
            Log.e(TAG, "播放失败: " + e.getMessage());
        }
    }
}