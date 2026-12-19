package mio.lock.kill.service.accessibility.feedback;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import mio.lock.kill.ui.common.effect.BlockEffect;
import mio.lock.kill.ui.common.effect.BlockEffectRegistry;
import mio.lock.kill.ui.common.effect.BlockEffectType;

/**
 * 拦截特效控制器。
 *
 * 对应原 MyAccessibilityService 的 showEffectOverlay(String type) / dismissBlockEffect()。
 *
 * 注意：
 * - showBlockEffect 开关由外部传入（避免直接依赖 SettingsPrefsManager）
 * - showEffectOverlay 有 5 秒自动关闭
 */
public class BlockEffectController {

    private static final String TAG = "BlockEffectController";

    private static final long EFFECT_DISPLAY_DURATION = 5000;

    private final Context context;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private BlockEffect blockEffect;

    public BlockEffectController(Context context) {
        this.context = context.getApplicationContext();
    }

    // ============================================================
    // 显示 / 关闭
    // ============================================================

    /**
     * 显示拦截特效。
     *
     * @param type "delete" / "disable" / "full"
     */
    public void show(String type) {
        handler.post(() -> {
            dismiss();

            BlockEffectType effectType;
            switch (type) {
                case "delete":
                    effectType = BlockEffectType.DELETE;
                    break;
                case "disable":
                    effectType = BlockEffectType.DISABLE;
                    break;
                case "full":
                    effectType = BlockEffectType.FULL;
                    break;
                default:
                    effectType = BlockEffectType.DELETE;
                    break;
            }

            blockEffect = BlockEffectRegistry.INSTANCE.getSelected(context);
            if (blockEffect != null) {
                blockEffect.show(context, effectType, EFFECT_DISPLAY_DURATION);
                Log.i(TAG, "显示特效: " + effectType + " (id=" + blockEffect.getId() + ")");
            } else {
                Log.w(TAG, "没有可用的拦截特效（注册表返回 null）");
            }
        });
    }

    public void dismiss() {
        if (blockEffect != null) {
            try {
                blockEffect.dismiss();
            } catch (Exception e) {
                Log.e(TAG, "dismiss 异常: " + e.getMessage());
            }
            blockEffect = null;
        }
    }
}