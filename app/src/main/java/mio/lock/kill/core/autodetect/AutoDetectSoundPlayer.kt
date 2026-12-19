package mio.lock.kill.core.autodetect

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.media.AudioAttributes
import android.media.SoundPool
import mio.lock.kill.ui.common.viewmodel.log.AppLogger

/**
 * 自动防护触发音效。
 *
 * 从 assets/click/腚沟.mp3 加载。
 */
class AutoDetectSoundPlayer(context: Context) {

    private companion object {
        const val TAG = "AutoDetectSoundPlayer"
        const val ASSET_PATH = "click/腚沟.mp3"
    }

    private val appContext = context.applicationContext

    private var soundPool: SoundPool? = null
    private var triggerSoundId = -1
    private var soundsLoaded = false

    fun init() {
        try {
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

            soundPool = SoundPool.Builder()
                .setMaxStreams(2)
                .setAudioAttributes(audioAttributes)
                .build()

            soundPool?.setOnLoadCompleteListener { _, _, status ->
                if (status == 0) soundsLoaded = true
                AppLogger.i(TAG, "音效加载完成: status=$status loaded=$soundsLoaded")
            }

            val afd: AssetFileDescriptor = appContext.assets.openFd(ASSET_PATH)
            triggerSoundId = soundPool?.load(afd, 1) ?: -1
            afd.close()

            AppLogger.i(TAG, "音效加载中: $ASSET_PATH id=$triggerSoundId")
        } catch (e: Exception) {
            AppLogger.e(TAG, "音效加载失败: ${e.message}")
        }
    }

    fun play() {
        try {
            if (soundPool != null && triggerSoundId != -1 && soundsLoaded) {
                soundPool?.play(triggerSoundId, 1.0f, 1.0f, 1, 0, 1.0f)
                AppLogger.i(TAG, "★ 播放触发音效")
            } else {
                AppLogger.w(TAG, "触发音效未就绪: pool=${soundPool != null} id=$triggerSoundId loaded=$soundsLoaded")
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "播放音效失败: ${e.message}")
        }
    }

    fun release() {
        try {
            soundPool?.release()
            soundPool = null
            triggerSoundId = -1
            soundsLoaded = false
        } catch (e: Exception) {}
    }
}