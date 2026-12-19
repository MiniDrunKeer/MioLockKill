package mio.lock.kill.service.accessibility.config;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 一组触发配置。
 *
 * 对应原 MyAccessibilityService 里的：
 *   normalModes / normalCount / normalShake / normalActions
 *   fullModes   / fullCount   / fullShake   / fullActions
 */
public class TriggerConfig {

    public final Set<String> modes;
    public final int clickCount;
    public final float shakeStrength;
    public final List<String> actions;

    public TriggerConfig(Set<String> modes, int clickCount, float shakeStrength, List<String> actions) {
        this.modes = modes != null ? modes : new HashSet<>();
        this.clickCount = clickCount;
        this.shakeStrength = shakeStrength;
        this.actions = actions != null ? actions : new ArrayList<>();
    }

    public boolean hasMode(String mode) {
        return modes.contains(mode);
    }

    /** 深拷贝，防止外部改动污染 */
    public TriggerConfig copy() {
        return new TriggerConfig(
                new HashSet<>(modes),
                clickCount,
                shakeStrength,
                new ArrayList<>(actions)
        );
    }

    @Override
    public String toString() {
        return "TriggerConfig{modes=" + modes
                + ", count=" + clickCount
                + ", shake=" + shakeStrength
                + ", actions=" + actions + "}";
    }
}