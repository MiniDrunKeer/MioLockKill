package mio.lock.kill.ui.md3.page.deviceowner

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Bootloader 解锁状态检测。
 *
 * 内核模块（KPM）需要操作内核态内存与函数入口，在未解锁 BL 的设备上
 * 会触发安全启动（AVB/dm-verity）校验失败，后果不可逆。
 *
 * 检测取多个系统属性交叉判断，任一信号指向"已解锁"即视为已解锁：
 *  - ro.boot.verifiedbootstate   green=锁定  orange=已解锁  yellow=自定义密钥
 *  - ro.boot.flash.locked        1=锁定      0=已解锁
 *  - ro.boot.vbmeta.device_state locked / unlocked
 *
 * 若用户使用了属性隐藏模块（常见于支付/银行反检测方案），这些属性可能被改写，
 * 此时检测结果不可靠，界面会提示用户自行确认。
 */
object BootloaderCheck {

    enum class State {
        /** 已解锁 */
        UNLOCKED,

        /** 已锁定 */
        LOCKED,

        /** 无法判定（属性缺失或全部不可读） */
        UNKNOWN
    }

    data class Result(
        val state: State,
        /** 命中的判断依据，用于在界面上展示，便于用户核对 */
        val evidence: List<String>
    ) {
        val needWarn: Boolean get() = state != State.UNLOCKED
    }

    suspend fun check(context: Context): Result = withContext(Dispatchers.IO) {
        val evidence = mutableListOf<String>()
        var unlockedVotes = 0
        var lockedVotes = 0

        fun read(name: String): String =
            runCatching { getProp(name) }.getOrDefault("").trim()

        // ① verifiedbootstate
        val verified = read("ro.boot.verifiedbootstate")
        if (verified.isNotEmpty()) {
            evidence += "verifiedbootstate = $verified"
            when (verified.lowercase()) {
                "orange" -> unlockedVotes++
                "green" -> lockedVotes++
                // yellow：自定义密钥，属于已解锁的自定义签名状态
                "yellow" -> unlockedVotes++
            }
        }

        // ② flash.locked
        val flashLocked = read("ro.boot.flash.locked")
        if (flashLocked.isNotEmpty()) {
            evidence += "flash.locked = $flashLocked"
            when (flashLocked) {
                "0" -> unlockedVotes++
                "1" -> lockedVotes++
            }
        }

        // ③ vbmeta.device_state
        val vbmeta = read("ro.boot.vbmeta.device_state")
        if (vbmeta.isNotEmpty()) {
            evidence += "vbmeta.device_state = $vbmeta"
            when (vbmeta.lowercase()) {
                "unlocked" -> unlockedVotes++
                "locked" -> lockedVotes++
            }
        }

        // ④ 调试构建也视为可自由操作
        val debuggable = read("ro.debuggable")
        if (debuggable == "1") {
            evidence += "ro.debuggable = 1"
            unlockedVotes++
        }

        val state = when {
            evidence.isEmpty() -> State.UNKNOWN
            unlockedVotes > 0 -> State.UNLOCKED
            lockedVotes > 0 -> State.LOCKED
            else -> State.UNKNOWN
        }
        Result(state, evidence)
    }

    /** 读取系统属性。优先走 SystemProperties 反射，失败再退回 getprop 命令 */
    private fun getProp(name: String): String {
        // SystemProperties 是隐藏类，需要反射
        runCatching {
            val cls = Class.forName("android.os.SystemProperties")
            val m = cls.getMethod("get", String::class.java)
            val v = m.invoke(null, name) as? String
            if (!v.isNullOrBlank()) return v
        }
        // 兜底：执行 getprop
        return runCatching {
            val p = Runtime.getRuntime().exec(arrayOf("getprop", name))
            p.inputStream.bufferedReader().use { it.readText() }.trim()
        }.getOrDefault("")
    }
}
