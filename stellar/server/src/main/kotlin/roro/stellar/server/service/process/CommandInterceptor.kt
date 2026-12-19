// ===========================================================================
// 来源：游龙安全护盾（YouLong Security Shield）
//   https://github.com/iill392/youlong-security
//   应用包名：com.youlong.hd、com.youlong.tool
//   上游 Stellar 无此模块，系游龙 2026-10-31 新增的自研拦截/策略模块
//
// 本文件为游龙自研代码，按 AGPL-3.0 授权（Copyright (C) 2026 游龙）。
// 完整许可文本见本仓库 LICENSES/AGPL-3.0.txt。
//
// 修改说明（MioLockKill）：
//   - 移植自游龙安全护盾内嵌 Stellar 服务端的拦截/策略模块
//   - 对应游龙版本：9.9.x（该版本缺少后续新增的检测逻辑）
//   - MioLockKill 对原文件仅做包名适配（mio.lock.kill）与少量路径调整
//   - 本仓库未对本案做逐行重构，保留原实现
// ===========================================================================
package roro.stellar.server.service.process

import roro.stellar.server.ServerConstants
import roro.stellar.server.util.Logger

sealed class InterceptDecision {
    object Allow : InterceptDecision()

    data class Block(
        val reason: String,
        val riskKind: String = "critical",
        val riskLevel: String = "critical",
        val analysis: String = ""
    ) : InterceptDecision()

    data class NeedConfirm(
        val reason: String,
        val kind: String = "confirm",
        val riskKind: String = "normal",
        val riskLevel: String = "high",
        val analysis: String = ""
    ) : InterceptDecision()
}

object CommandInterceptor {

    private val LOGGER = Logger("CommandInterceptor")

    // ───────────────────────── 极高风险（硬拦截）─────────────────────────
    private val CRITICAL_PATTERNS = listOf(
        // 关机 / 重启
        Regex("""\b(reboot|shutdown|poweroff|halt)\b"""),
        // 删根 / 系统目录（支持 -r -f 分离）
        Regex("""\brm\s+((-[a-zA-Z]*[rf][a-zA-Z]*\s+)+|(-[rf]\s+){1,2})(/|/\*|/system|/data|/sdcard|/storage|/vendor|/product|/system_root)(\s|$|\*)"""),
        // 格盘 / 写块设备
        Regex("""\b(dd\s+[^\n]*of\s*=\s*/dev/(block|mmcblk|sd[a-z]|nvm)|mkfs(\.\w+)?)\b"""),
        // remount
        Regex("""\bmount\s+[^\n]*remount\b"""),
        // 修改安全设置
        Regex("""\bsettings\s+(put|delete)\s+(secure|global)\b"""),
        // 杀全部
        Regex("""\b(am\s+kill-all|killall|pkill\s+-9\s+.*|kill\s+-9\s+1)\b"""),
        // 擦除 / 恢复出厂
        Regex("""\b(wipe\s+(data|userdata|all)|factory_reset|recovery\s+--wipe)\b"""),
        // 刷机 / 格式化
        Regex("""\b(flash\s+|fastboot\s+|format\s+)"""),
        // 电源键 / 强制重启
        Regex("""\binput\s+keyevent\s+(26|power|reboot)\b"""),
        // 删除本应用（防自毁）
        Regex("""\bpm\s+uninstall\s+(-k\s+)?(--user\s+\d+\s+)?com\.stellar|roro\.stellar"""),
        // 覆盖系统属性
        Regex("""\bsetprop\s+(ro\.|persist\.sys\.|sys\.)"""),
        // 修改 SELinux
        Regex("""\bsetenforce\s+0\b"""),
        // 关闭 adb / 开发者选项
        Regex("""\bsettings\s+put\s+global\s+(adb_enabled|development_settings_enabled)\s+0\b"""),
        // 删除 /system 挂载点
        Regex("""\bumount\s+/(system|data|vendor|product)\b"""),
        // 禁用包管理器
        Regex("""\bpm\s+disable\s+com\.android\.(packageinstaller|permissioncontroller)\b"""),
        // 抹除 efs / 基带
        Regex("""\b(dd\s+[^\n]*of=/dev/block/bootdevice/by-name/(efs|modem|persist|fsg))"""),
        // 直接写 raw 设备
        Regex("""\b(echo|cat)\s+[^\n]*>\s*/dev/(block|mmcblk|sd[a-z])"""),
    )

    // ───────────────────────── 高风险（需确认）─────────────────────────
    private val ADMIN_PATTERNS = listOf(
        Regex("""\bdpm\b"""),
        Regex("""\bpm\s+(set-user-restriction|remove-user|create-user|set-max-users)\b"""),
        Regex("""\bam\s+set-user-restriction\b"""),
        Regex("""\bcmd\s+device_policy\b"""),
        Regex("""\bcpm\s+(install|remove)\b"""),
        Regex("""\bcmd\s+user\b"""),
        Regex("""\bpm\s+set-install-location\b"""),
        Regex("""\bcmd\s+role\s+(add|remove)\b"""),
    )

    private val STOP_ALL_PATTERNS = listOf(
        Regex("""\bam\s+kill-all\b"""),
        Regex("""\bpm\s+disable-user\s+--user\s+\d+\s+-a\b"""),
        Regex("""\bpkill\b"""),
        Regex("""\bkillall\b"""),
        Regex("""\bam\s+force-stop\s+["']?\*"""),
        Regex("""\bpm\s+(uninstall|disable-user|disable|force-stop|suspend)\b[^\n|;&]*\s(-a|--all)\b"""),
        Regex("""\bfor\s+\w+\s+in\s+.*pm\s+(uninstall|disable)"""),
    )

    private val ENUMERATE_PACKAGES = Regex("""\bpm\s+list\s+packages\b""")
    private val LOOP_STOP = Regex("""\b(am\s+force-stop|pm\s+disable-user|pm\s+disable|pm\s+suspend|pm\s+hide)\b""")

    private val NEED_CONFIRM_PATTERNS = listOf(
        Regex("""\bpm\s+uninstall\b"""),
        Regex("""\bpm\s+disable-user\b"""),
        Regex("""\bpm\s+disable\b"""),
        Regex("""\bpm\s+suspend\b"""),
        Regex("""\bpm\s+hide\b"""),
        Regex("""\bpm\s+clear\b"""),
        Regex("""\bpm\s+set-user-restriction\b"""),
        Regex("""\bcmd\s+package\s+(uninstall|suspend|disable)\b"""),
        Regex("""\bam\s+force-stop\b"""),
        Regex("""\bam\s+kill\b"""),
        Regex("""\bkill\s+-\d\b"""),
        // 新增：更多高危操作
        Regex("""\bpm\s+(reset-permissions|set-permission-flags)\b"""),
        Regex("""\bcmd\s+appops\s+(set|reset)\b"""),
        Regex("""\bappops\s+set\b"""),
        Regex("""\bcmd\s+netpolicy\s+(set|add)\b"""),
        Regex("""\bsettings\s+put\s+(system|config)\b"""),
        Regex("""\bsettings\s+delete\b"""),
        Regex("""\bcmd\s+deviceidle\s+(force-idle|unforce)\b"""),
        Regex("""\bcmd\s+power\s+(set-mode|reboot)\b"""),
        Regex("""\bcmd\s+uimode\s+night\b"""),
        Regex("""\binput\s+keyevent\s+(3|4|home|back|menu|app_switch)\b"""),
        Regex("""\binput\s+(tap|swipe|text|motionevent|draganddrop)\b"""),
        Regex("""\bam\s+(start|startservice|broadcast|instrument)\b"""),
        Regex("""\bcontent\s+(insert|update|delete|call)\b"""),
        Regex("""\bsvc\s+(wifi|data|power|bluetooth)\b"""),
        Regex("""\bcmd\s+(wifi|connectivity|bluetooth_manager|telephony|location)\b"""),
        Regex("""\bscreencap\b"""),
        Regex("""\bscreenrecord\b"""),
        Regex("""\bchmod\s+[0-7]*[0-7]77\b"""),  // 777/777 权限
        Regex("""\bchown\b"""),
        Regex("""\bmv\b"""),
        Regex("""\brm\s"""),
        Regex("""\bdd\s"""),
        Regex("""\bsetprop\b"""),
        Regex("""\bcmd\s+(overlay|locale|role|jobscheduler|alarm|notification)\b"""),
        Regex("""\bpm\s+install\b"""),
        Regex("""\bpm\s+install-existing\b"""),
        Regex("""\bpm\s+enable\b"""),
        Regex("""\bpm\s+unsuspend\b"""),
        Regex("""\bpm\s+grant\b"""),
        Regex("""\bpm\s+revoke\b"""),
        Regex("""\bcmd\s+package\s+install\b"""),
        Regex("""\bam\s+monitor\b"""),
        Regex("""\bdumpsys\s+[a-z]+\s+(--|dump)"""), // 部分 dump 可能带写入
    )

    // ───────────────────────── 低风险（也要用户选择）─────────────────────────
    private val LOW_PATTERNS = listOf(
        Regex("""\b(pm\s+list|pm\s+path|pm\s+dump|dumpsys|ps|pidof|getprop|ls|cat|which|id|echo|grep|find|head|tail|wc|sort|uniq|awk|sed|cut|tr|top|free|df|du|uname|uptime|date|whoami)\b"""),
        Regex("""\b(ifconfig|ip\s+addr|ip\s+route|netstat|ss)\b"""),
        Regex("""\b(logcat|dmesg)\b"""),
    )

    private val ENCODED_PATTERNS = listOf(
        Regex("""\bbase64\s+-d\b"""),
        Regex("""\bxxd\s+-r\b"""),
        Regex("""\bprintf\s+['"]\\x"""),
        Regex("""\beval\s"""),
        Regex("""\bopenssl\s+(enc|base64)\b"""),
        Regex("""\bpython\s+-c\b"""),
        Regex("""\bperl\s+-e\b"""),
        Regex("""\bruby\s+-e\b"""),
        Regex("""\bnode\s+-e\b"""),
        Regex("""\bphp\s+-r\b"""),
        Regex("""\bsh\s+-c\s+['"]"""),
        Regex("""\bbash\s+-c\s+['"]"""),
    )

    private val BASE64_BLOB = Regex("""[A-Za-z0-9+/]{80,}={0,2}""")
    private val HEX_BLOB = Regex("""(?:\\x[0-9a-fA-F]{2}){20,}""")

    // 命令分隔符：用来检测多条命令串联
    private val CMD_SEPARATOR = Regex("""(;|&&|\|\||\||`|\$\()""")

    private fun selfPackages(): List<String> {
        val pkg = ServerConstants.MANAGER_APPLICATION_ID
        return if (pkg.isBlank()) emptyList() else listOf(pkg)
    }

    private val CRITICAL_SYSTEM_PACKAGES = listOf(
        "com.android.settings", "com.android.systemui",
        "com.android.packageinstaller", "com.google.android.packageinstaller",
        "com.android.permissioncontroller", "com.google.android.permissioncontroller",
        "com.android.providers.settings", "com.android.shell",
        "com.android.phone", "com.android.server.telecom",
        "com.android.providers.telephony", "com.android.mms",
        "com.android.providers.contacts", "com.android.providers.media",
        "com.android.documentsui", "com.android.vending",
        "com.android.launcher3", "com.android.bluetooth",
        "com.android.nfc", "com.android.wifi",
        "com.android.se", "com.android.networkstack",
        "com.android.inputmethod.latin", "com.android.keychain"
    )

    private val SYSTEM_PACKAGE_PATTERN = Regex(
        "^(android|com\\.android|com\\.google\\.android|com\\.qualcomm|" +
                "com\\.mediatek|com\\.miui|com\\.xiaomi|com\\.huawei|com\\.honor|" +
                "com\\.oppo|com\\.coloros|com\\.vivo|com\\.bbk|com\\.oneplus|" +
                "com\\.oplus|com\\.realme|com\\.meizu|com\\.smartisan|com\\.sony|" +
                "com\\.samsung|com\\.sec|com\\.lg|com\\.htc|com\\.motorola|" +
                "com\\.lenovo|com\\.asus|com\\.nokia|com\\.zte)\\."
    )

    // ───────────────────────── 雌小鬼文案 ─────────────────────────
    private fun msgCritical(): Pair<String, String> =
        "呜哇～这个命令超级危险的说！杂鱼主人是想把设备搞坏吗？(＃°Д°)" to
                "这种命令会删系统文件、重启设备、格盘或者改安全设置啦～真的会变砖的哦！笨～蛋～"

    private fun msgEncoded(): Pair<String, String> =
        "诶——这串命令鬼鬼祟祟的，是不是想偷偷干坏事呀？(｡•́︿•̀｡)" to
                "命令经过加密/编码，可能在隐藏真实操作哦～杂鱼才不敢光明正大呢！"

    private fun msgSelf(pkg: String): Pair<String, String> =
        "居然想对本小姐下手？！杂鱼主人也太坏了吧！(╬ Ò﹏Ó)" to
                "命令针对管理端本体的说～这种操作绝对不行哦！"

    private fun msgStopAll(): Pair<String, String> =
        "要一次性干掉所有应用？杂鱼主人疯了吗～(；OдO)" to
                "这会强制关闭所有正在跑的应用哦，没保存的数据会丢的说～真的要来吗？"

    private fun msgAdmin(): Pair<String, String> =
        "设备管理员这种东西，杂鱼主人玩得转吗？(￣▽￣)~*" to
                "改设备管理员/用户策略可能影响设备安全啦～想清楚再点哦～"

    private fun msgHigh(): Pair<String, String> =
        "这个操作有点危险的说……杂鱼主人确定要执行吗？(｡ŏ_ŏ)" to
                "卸载、冻结、清数据之类的操作会让应用出问题哦，数据可能回不来的说～"

    private fun msgSystem(): Pair<String, String> =
        "诶诶诶——这是系统核心组件耶！杂鱼主人真的懂吗？(ﾟДﾟ;)" to
                "操作目标是设置、系统界面之类的东西，搞坏了会开不了机/装不了应用哦～"

    private fun msgBulk(count: Int): Pair<String, String> =
        "哇～一次操作 $count 个应用，杂鱼主人好厉害（贬义）～(￣ω￣;)" to
                "批量操作容易误删的说，数据丢了本小姐可不负责哦～"

    private fun msgMedium(): Pair<String, String> =
        "嗯……中等风险啦，杂鱼主人应该搞得定吧？(￣▽￣)" to
                "会安装应用、改权限、模拟操作之类的哦～确认来源可信再点啦～"

    private fun msgLow(): Pair<String, String> =
        "这种小事也要本小姐确认？杂鱼主人真是的～(￣^￣)" to
                "只是看看信息而已啦，不过为了安全还是问一下～要放行吗？"

    private fun msgSuspect(): Pair<String, String> =
        "这条命令看起来怪怪的……杂鱼主人确定没写错？(・_・;)" to
                "命令里有多条串联/变量展开，可能会执行意想不到的操作哦～"

    // ───────────────────────── 主判定 ─────────────────────────
    fun inspect(
        cmd: Array<String?>,
        callerPackage: String?,
        isManager: Boolean,
        riskEnabled: Boolean,
        isAlwaysAllow: Boolean
    ): InterceptDecision {
        if (isManager) return InterceptDecision.Allow
        if (!riskEnabled) return InterceptDecision.Allow
        if (isAlwaysAllow) return InterceptDecision.Allow

        if (cmd.size == 1 && cmd[0] == "sh") return InterceptDecision.Allow

        val flat = flatten(cmd)
        if (flat.isEmpty()) return InterceptDecision.Allow

        val who = callerPackage ?: "未知应用"

        // 1) 极高风险硬拦截
        for (pattern in CRITICAL_PATTERNS) {
            if (pattern.containsMatchIn(flat)) {
                LOGGER.w("硬拦截危险命令: caller=%s, cmd=%s", who, flat)
                val (r, a) = msgCritical()
                return InterceptDecision.Block(
                    reason = r,
                    riskKind = "critical",
                    riskLevel = "critical",
                    analysis = a
                )
            }
        }

        // 2) 编码/混淆
        if (looksEncryptedOrEncoded(flat)) {
            LOGGER.w("拦截疑似加密/编码命令: caller=%s, cmd=%s", who, flat)
            val (r, a) = msgEncoded()
            return InterceptDecision.Block(
                reason = r,
                riskKind = "critical",
                riskLevel = "critical",
                analysis = a
            )
        }

        // 3) 针对自家应用
        val self = selfPackages()
        if (self.isNotEmpty() && self.any { flat.contains(it) } && !isReadOnly(flat)) {
            LOGGER.w("拦截针对自家应用的命令: caller=%s, cmd=%s", who, flat)
            val (r, a) = msgSelf(self.first())
            return InterceptDecision.Block(
                reason = r,
                riskKind = "critical",
                riskLevel = "critical",
                analysis = a
            )
        }

        // 4) 批量停止
        if (STOP_ALL_PATTERNS.any { it.containsMatchIn(flat) }
            || (ENUMERATE_PACKAGES.containsMatchIn(flat) && LOOP_STOP.containsMatchIn(flat))
        ) {
            LOGGER.w("拦截批量停止命令: caller=%s, cmd=%s", who, flat)
            val (r, a) = msgStopAll()
            return InterceptDecision.NeedConfirm(
                reason = r, kind = "confirm", riskKind = "bulk",
                riskLevel = "high", analysis = a
            )
        }

        // 5) 管理员/策略
        if (ADMIN_PATTERNS.any { it.containsMatchIn(flat) }) {
            LOGGER.w("设备管理员/策略类命令需用户确认: caller=%s, cmd=%s", who, flat)
            val (r, a) = msgAdmin()
            return InterceptDecision.NeedConfirm(
                reason = r, kind = "confirm", riskKind = "admin",
                riskLevel = "high", analysis = a
            )
        }

        // 6) 高危需确认
        if (NEED_CONFIRM_PATTERNS.any { it.containsMatchIn(flat) }) {
            val isSystem = mentionsSystemPackage(flat)
            val count = affectedPackageCount(flat)
            val riskKind = when {
                isSystem -> "system"
                count >= 3 -> "bulk"
                else -> "normal"
            }
            val (r, a) = when {
                isSystem -> msgSystem()
                count >= 3 -> msgBulk(count)
                else -> msgHigh()
            }
            LOGGER.w("高危命令需用户确认: caller=%s, riskKind=%s, cmd=%s", who, riskKind, flat)
            return InterceptDecision.NeedConfirm(
                reason = r, kind = "confirm", riskKind = riskKind,
                riskLevel = "high", analysis = a
            )
        }

        // 7) 中等风险
        if (MEDIUM_PATTERNS.any { it.containsMatchIn(flat) }) {
            LOGGER.w("中风险命令需用户确认: caller=%s, cmd=%s", who, flat)
            val (r, a) = msgMedium()
            return InterceptDecision.NeedConfirm(
                reason = r, kind = "confirm", riskKind = "medium",
                riskLevel = "medium", analysis = a
            )
        }

        // 8) 串联/变量展开可疑
        if (CMD_SEPARATOR.containsMatchIn(flat) && !isReadOnly(flat)) {
            LOGGER.w("疑似多条串联命令需用户确认: caller=%s, cmd=%s", who, flat)
            val (r, a) = msgSuspect()
            return InterceptDecision.NeedConfirm(
                reason = r, kind = "confirm", riskKind = "suspect",
                riskLevel = "medium", analysis = a
            )
        }

        // 9) 低风险也要用户选择
        if (LOW_PATTERNS.any { it.containsMatchIn(flat) }) {
            LOGGER.i("低风险命令需用户确认: caller=%s, cmd=%s", who, flat)
            val (r, a) = msgLow()
            return InterceptDecision.NeedConfirm(
                reason = r, kind = "confirm", riskKind = "low",
                riskLevel = "low", analysis = a
            )
        }

        // 10) 未知命令：也确认，宁可多问
        LOGGER.i("未知命令需用户确认: caller=%s, cmd=%s", who, flat)
        val (r, a) = msgSuspect()
        return InterceptDecision.NeedConfirm(
            reason = r, kind = "confirm", riskKind = "unknown",
            riskLevel = "low", analysis = a
        )
    }

    // 保留 MEDIUM_PATTERNS 供第 7 步使用
    private val MEDIUM_PATTERNS = listOf(
        Regex("""\bpm\s+install\b"""),
        Regex("""\bpm\s+install-existing\b"""),
        Regex("""\bpm\s+enable\b"""),
        Regex("""\bpm\s+unsuspend\b"""),
        Regex("""\bpm\s+grant\b"""),
        Regex("""\bpm\s+revoke\b"""),
        Regex("""\bcmd\s+appops\s+set\b"""),
        Regex("""\bcmd\s+package\s+install\b"""),
        Regex("""\bsettings\s+put\s+(system|config)\b"""),
        Regex("""\bsettings\s+delete\b"""),
        Regex("""\bsetprop\b"""),
        Regex("""\bsvc\s+(wifi|data|power)\b"""),
        Regex("""\bcmd\s+(wifi|connectivity|bluetooth_manager|telephony)\b"""),
        Regex("""\binput\s+(keyevent|tap|swipe|text|motionevent)\b"""),
        Regex("""\bam\s+(start|startservice|broadcast)\b"""),
        Regex("""\bcontent\s+(insert|update|delete|call)\b"""),
        Regex("""\bcmd\s+(notification|uimode|overlay|locale|role|deviceidle|jobscheduler|alarm)\b"""),
        Regex("""\bscreencap\b"""),
        Regex("""\bscreenrecord\b"""),
        Regex("""\bchmod\b"""),
        Regex("""\bchown\b"""),
        Regex("""\bmv\b"""),
        Regex("""\brm\s"""),
    )

    private fun flatten(cmd: Array<String?>): String =
        cmd.filterNotNull().joinToString(" ").replace(Regex("""\s+"""), " ").trim()

    private fun isReadOnly(flat: String): Boolean {
        val writeOps = Regex(
            """\b(uninstall|disable-user|disable|suspend|hide|clear|force-stop|kill|kill-all|pkill|killall|rm|mv|chmod|chown|setprop|svc|reboot|grant|revoke|settings\s+(put|delete))\b"""
        )
        if (writeOps.containsMatchIn(flat)) return false
        val readOps = Regex("""\b(pm\s+list|pm\s+path|dumpsys|ps|pidof|getprop|ls|cat|which|id|echo|grep)\b""")
        return readOps.containsMatchIn(flat)
    }

    private fun looksEncryptedOrEncoded(flat: String): Boolean {
        if (ENCODED_PATTERNS.any { it.containsMatchIn(flat) }) return true
        if (BASE64_BLOB.containsMatchIn(flat)) return true
        if (HEX_BLOB.containsMatchIn(flat)) return true
        return false
    }

    private fun mentionsSystemPackage(flat: String): Boolean {
        if (CRITICAL_SYSTEM_PACKAGES.any { flat.contains(it) }) return true
        return extractPackages(flat).any { SYSTEM_PACKAGE_PATTERN.containsMatchIn(it) }
    }

    private fun affectedPackageCount(flat: String): Int = extractPackages(flat).size

    private fun extractPackages(flat: String): List<String> {
        val pkgRegex = Regex("""\b([a-zA-Z][a-zA-Z0-9_]*(?:\.[a-zA-Z0-9_]+){2,})\b""")
        return pkgRegex.findAll(flat)
            .map { it.groupValues[1] }
            .filter {
                !it.startsWith("android.") &&
                        !it.startsWith("java.") &&
                        !it.startsWith("com.android.internal")
            }
            .distinct()
            .take(8)
            .toList()
    }
}