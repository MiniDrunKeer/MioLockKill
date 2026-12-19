package mio.lock.kill.ui.common.viewmodel.setting

import android.content.Context

/** 持久化存取 */
object TriggerConfigStore {
    private const val PREFS = "lock_killer_settings"

    private const val KEY_NORMAL_MODES = "trigger_normal_modes"
    private const val KEY_NORMAL_COUNT = "trigger_normal_count"
    private const val KEY_NORMAL_SHAKE = "trigger_normal_shake"
    private const val KEY_NORMAL_ACTIONS = "trigger_normal_actions"

    private const val KEY_FULL_MODES = "trigger_full_modes"
    private const val KEY_FULL_COUNT = "trigger_full_count"
    private const val KEY_FULL_SHAKE = "trigger_full_shake"
    private const val KEY_FULL_ACTIONS = "trigger_full_actions"

    fun loadNormal(ctx: Context): TriggerConfig = load(ctx, false)
    fun loadFull(ctx: Context): TriggerConfig = load(ctx, true)

    fun saveNormal(ctx: Context, cfg: TriggerConfig) = save(ctx, false, cfg)
    fun saveFull(ctx: Context, cfg: TriggerConfig) = save(ctx, true, cfg)

    private fun load(ctx: Context, full: Boolean): TriggerConfig {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        val modeKeys = p.getStringSet(if (full) KEY_FULL_MODES else KEY_NORMAL_MODES, null)
        val modes: Set<TriggerMode> = if (modeKeys == null) {
            if (full) setOf(TriggerMode.ANY_VOLUME) else setOf(TriggerMode.VOLUME_UP)
        } else {
            modeKeys.mapNotNull { TriggerMode.fromKey(it) }.toSet()
                .ifEmpty { if (full) setOf(TriggerMode.ANY_VOLUME) else setOf(TriggerMode.VOLUME_UP) }
        }

        val defCount = if (full) 5 else 3
        val count = p.getInt(if (full) KEY_FULL_COUNT else KEY_NORMAL_COUNT, defCount)
        val shake = run {
            val k = if (full) KEY_FULL_SHAKE else KEY_NORMAL_SHAKE
            when (val v = p.all[k]) {
                is Float -> v
                is Int -> v.toFloat()
                is Long -> v.toFloat()
                is String -> v.toFloatOrNull() ?: 5f
                else -> 5f
            }
        }

        val actionKeys = p.getStringSet(if (full) KEY_FULL_ACTIONS else KEY_NORMAL_ACTIONS, null)
        val actions = if (actionKeys == null) {
            listOf(TriggerAction.DISABLE)
        } else {
            actionKeys.mapNotNull { TriggerAction.fromKey(it) }.ifEmpty { listOf(TriggerAction.DISABLE) }
        }

        return TriggerConfig(
            modes = modes,
            clickCount = count.coerceIn(1, 10),
            shakeStrength = shake.coerceIn(1f, 10f),
            actions = actions
        ).normalized()
    }

    private fun save(ctx: Context, full: Boolean, cfg: TriggerConfig) {
        val n = cfg.normalized()
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(if (full) KEY_FULL_MODES else KEY_NORMAL_MODES, n.modes.map { it.key }.toSet())
            .putInt(if (full) KEY_FULL_COUNT else KEY_NORMAL_COUNT, n.clickCount)
            .putFloat(if (full) KEY_FULL_SHAKE else KEY_NORMAL_SHAKE, n.shakeStrength)
            .putStringSet(if (full) KEY_FULL_ACTIONS else KEY_NORMAL_ACTIONS, n.actions.map { it.key }.toSet())
            .apply()
    }
}