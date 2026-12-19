package mio.lock.kill.ui.common.viewmodel.kpm

/**
 * 目录规则校验、掩码定义与 Root 管理器识别。
 *
 * [DANGER_ROOTS] 必须与内核 mio_storage.c 里的 DANGER_TABLE 保持一致。
 * 内核侧会对整棵子树禁止（DANGER）或仅禁止目录本身（ROOT_ONLY），
 * App 侧在这里先做同样的判断，好处是能立刻给出可读的原因，
 * 而不是只丢一个 `err`。
 */
object KpmDirs {

    /** 危险等级：整棵子树禁止 / 只禁止该目录本身 */
    enum class Kind { DANGER, ROOT_ONLY }

    data class DangerousRoot(
        val path: String,
        val kind: Kind,
        val label: String,
        val reason: String
    )

    /**
     * 内核侧同款黑名单（顺序与 DANGER_TABLE 一致）。
     * ROOT_ONLY 的目录本身不能加，但其子目录是用户自己的数据区，允许保护。
     */
    val DANGER_ROOTS: List<DangerousRoot> = listOf(
        DangerousRoot("/", Kind.DANGER, "根目录", "会拦截整个文件系统，开机必定失败"),
        DangerousRoot("/system", Kind.DANGER, "系统分区", "系统分区只读，拦截写入会导致系统服务异常"),
        DangerousRoot("/system_ext", Kind.DANGER, "系统扩展分区", "影响系统组件加载"),
        DangerousRoot("/vendor", Kind.DANGER, "厂商分区", "拦截后 HAL 无法启动"),
        DangerousRoot("/vendor_dlkm", Kind.DANGER, "厂商内核模块", "拦截后第三方内核模块无法加载"),
        DangerousRoot("/odm", Kind.DANGER, "ODM 分区", "影响厂商定制服务"),
        DangerousRoot("/odm_dlkm", Kind.DANGER, "ODM 内核模块", "同 /vendor_dlkm"),
        DangerousRoot("/product", Kind.DANGER, "产品分区", "影响系统应用加载"),
        DangerousRoot("/apex", Kind.DANGER, "APEX 分区", "拦截后系统更新与运行时失效"),
        DangerousRoot("/data", Kind.ROOT_ONLY, "数据分区根目录", "会连同应用数据、模块系统一起拦截，直接导致无法开机"),
        DangerousRoot("/data/adb", Kind.DANGER, "Root 框架目录", "拦截后模块系统、su 授权全部失效"),
        DangerousRoot("/data/app", Kind.DANGER, "应用安装目录", "拦截后无法安装或卸载任何应用"),
        DangerousRoot("/data/dalvik-cache", Kind.DANGER, "运行时缓存", "拦截后所有应用启动失败"),
        DangerousRoot("/data/misc", Kind.DANGER, "系统状态目录", "拦截后 WLAN、蓝牙、锁屏等异常"),
        DangerousRoot("/data/system", Kind.DANGER, "系统状态目录", "拦截后系统设置、账号、锁屏全部失效"),
        DangerousRoot("/data/data", Kind.DANGER, "应用私有数据", "拦截后应用无法写入任何数据"),
        DangerousRoot("/data/user", Kind.DANGER, "应用私有数据", "作用同 /data/data"),
        DangerousRoot("/data/user_de", Kind.DANGER, "应用私有数据（DE）", "作用同 /data/data"),
        DangerousRoot("/data/media/0/Android", Kind.DANGER, "Android 数据目录", "会拦截应用在共享存储下的配置"),
        DangerousRoot("/storage", Kind.ROOT_ONLY, "存储挂载点", "会波及所有存储卷"),
        DangerousRoot("/storage/emulated", Kind.ROOT_ONLY, "内部存储挂载点", "禁止直接保护，请选择具体子目录"),
        DangerousRoot("/storage/emulated/0", Kind.ROOT_ONLY, "内部存储根目录", "拦了整个内部存储将不可写，请选择具体子目录"),
        DangerousRoot("/data/media/0", Kind.ROOT_ONLY, "内部存储物理路径根", "作用同 /storage/emulated/0"),
        DangerousRoot("/sdcard", Kind.ROOT_ONLY, "内部存储根目录", "禁止直接保护，请选择具体子目录"),
        DangerousRoot("/mnt", Kind.DANGER, "挂载点集合", "会拦截系统挂载操作"),
        DangerousRoot("/proc", Kind.DANGER, "内核接口", "拦截后系统完全不可用"),
        DangerousRoot("/sys", Kind.DANGER, "内核接口", "拦截后系统完全不可用"),
        DangerousRoot("/dev", Kind.DANGER, "设备节点", "拦截后设备无法工作"),
        DangerousRoot("/root", Kind.DANGER, "Root 家目录", "影响 su 与 Root 管理器"),
        DangerousRoot("/config", Kind.DANGER, "配置分区", "拦截后 USB、传感器配置失效"),
        DangerousRoot("/cust", Kind.DANGER, "定制分区", "影响系统定制资源"),
        DangerousRoot("/my_product", Kind.DANGER, "定制分区", "影响系统定制资源"),
        DangerousRoot("/my_heytap", Kind.DANGER, "定制分区", "影响系统定制资源"),
        DangerousRoot("/metadata", Kind.DANGER, "元数据分区", "影响系统密钥与安装状态"),
        DangerousRoot("/lost+found", Kind.DANGER, "文件系统目录", "无意义且可能损坏文件系统"),
        DangerousRoot("/acct", Kind.DANGER, "统计目录", "影响系统资源统计"),
        DangerousRoot("/tmp", Kind.DANGER, "临时目录", "拦截后系统临时文件无法写入"),
        DangerousRoot("/bootstrap", Kind.DANGER, "bootstrap 目录", "影响系统启动脚本"),
    )

    enum class PathCheck {
        OK,
        EMPTY,
        /** 不是绝对路径 */
        NOT_ABSOLUTE,
        /** 命中危险路径 */
        DANGEROUS,
        /** 重复添加 */
        DUPLICATE,
        /** 规则已满 */
        FULL
    }

    data class ValidationResult(
        val check: PathCheck,
        val dangerous: DangerousRoot? = null,
        /** 校验通过时是归一化后的路径，否则是可读的错误原因 */
        val message: String = ""
    )

    /** 折叠重复的 `/`，去掉末尾多余的 `/` */
    private fun normalize(raw: String): String? {
        var p = raw.trim()
        if (!p.startsWith("/")) return null
        p = p.replace(Regex("/{2,}"), "/")
        while (p.length > 1 && p.endsWith("/")) p = p.dropLast(1)
        return if (p.isEmpty()) null else p
    }

    /** 判断 target 是否等于 root，或位于 root 之下 */
    private fun underRoot(target: String, root: String): Boolean =
        target == root || target.startsWith("$root/")

    /**
     * 校验用户输入的保护目录。
     * @param existing 已有规则列表（用于去重与容量判断）
     */
    fun validate(rawPath: String, existing: List<String>): ValidationResult {
        var path = rawPath.trim()
        if (path.isEmpty()) {
            return ValidationResult(PathCheck.EMPTY, message = "请输入要保护的目录")
        }
        // 常见写法容错：/sdcard/xxx 指向内部存储
        if (path == "/sdcard" || path.startsWith("/sdcard/")) {
            path = path.replaceFirst("/sdcard", "/storage/emulated/0")
        }
        if (!path.startsWith("/")) {
            return ValidationResult(PathCheck.NOT_ABSOLUTE, message = "请填写以 / 开头的绝对路径")
        }
        val normalized = normalize(path)
            ?: return ValidationResult(PathCheck.EMPTY, message = "路径不能只有 /")

        for (root in DANGER_ROOTS) {
            if (!underRoot(normalized, root.path)) continue
            when (root.kind) {
                Kind.DANGER -> return ValidationResult(
                    PathCheck.DANGEROUS,
                    root,
                    "「${root.path}」属于${root.label}，不能加入防护名单：${root.reason}"
                )
                Kind.ROOT_ONLY -> {
                    if (normalized == root.path) {
                        return ValidationResult(
                            PathCheck.DANGEROUS,
                            root,
                            "不能直接保护「${root.path}」（${root.label}）：${root.reason}。请选择它下面的具体文件夹。"
                        )
                    }
                }
            }
        }

        if (existing.any { it.trimEnd('/') == normalized }) {
            return ValidationResult(PathCheck.DUPLICATE, message = "该目录已在保护名单中")
        }
        return ValidationResult(PathCheck.OK, message = normalized)
    }

    /**
     * 内部存储的 FUSE 路径与物理路径互转。
     * 应用可能用物理路径绕过 FUSE 规则，所以添加规则时要一并补充另一侧。
     */
    fun toPhysicalPath(path: String): String? {
        val p = path.trimEnd('/')
        return when {
            p == "/storage/emulated/0" -> "/data/media/0"
            p.startsWith("/storage/emulated/0/") ->
                "/data/media/0/" + p.removePrefix("/storage/emulated/0/")
            p == "/data/media/0" -> "/storage/emulated/0"
            p.startsWith("/data/media/0/") ->
                "/storage/emulated/0/" + p.removePrefix("/data/media/0/")
            else -> null
        }
    }

    /**
     * 拦截行为掩码。位定义与内核 MIO_MASK_* 一致。
     *
     * 文案面向普通用户：用"改文件""删文件"这类动宾短语代替"写入""unlinkat"，
     * 副标题只说明后果，不复述机制。
     */
    enum class Op(
        val bit: Int,
        val label: String,
        val description: String,
        val logTag: String
    ) {
        WRITE(0x01, "修改文件", "改动或覆盖文件内容", "mod"),
        DELETE_FILE(0x02, "删除文件", "移除受保护文件", "del"),
        DELETE_DIR(0x04, "删除文件夹", "整个文件夹连同内容被移除", "rmdir"),
        RENAME(0x08, "重命名", "改名或移动到别处", "ren"),
        MKDIR(0x10, "新建文件夹", "在受保护目录里创建子文件夹", "mkdir");

        companion object {
            /** 内核默认值：修改、删文件、删文件夹、重命名 */
            const val DEFAULT_MASK = 0x0F
            const val ALL_MASK = 0x1F
            const val NONE_MASK = 0x00

            fun fromMask(mask: Int): List<Op> = entries.filter { mask and it.bit != 0 }
            fun byLogTag(tag: String): Op? = entries.firstOrNull { it.logTag.equals(tag, true) }
        }
    }

    /**
     * 解析 `E:Q` 返回值。
     *
     * 注意：内核输出的是**十六进制字符串**（例如 `f`、`1f`、`0`），
     * 因为掩码位天然按 hex 位定义。原实现里用十进制解析会得到错误结果。
     */
    fun parseMask(raw: String?): Int? {
        val text = raw?.trim().orEmpty()
            .removePrefix("0x").removePrefix("0X")
        if (text.isEmpty()) return null
        if (!text.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        return text.toIntOrNull(16)
    }

    /** 把掩码格式化成内核接受的十六进制（不带 0x） */
    fun formatMask(mask: Int): String = Integer.toHexString(mask and 0xFF)

    // ---------------------------------------------------------- Root 管理器

    private const val KSU = "/data/adb/ksu/bin/ksud"
    private const val KSU_NEXT = "/data/adb/ksunext/bin/ksud"
    private const val APATCH = "/data/adb/ap/bin/apd"
    private const val MAGISK = "/data/adb/magisk/magisk"

    /** 安装失败时的降级保存目录 */
    const val FALLBACK_SAVE_DIR = "/storage/emulated/0/MioLockKill/Kpatch"

    /**
     * 受支持的 Root 管理器。
     * [installCommand] 接收 zip 路径并返回完整 shell 命令。
     */
    data class Manager(
        val id: String,
        val displayName: String,
        val binary: String,
        val installCommand: (String) -> String
    )

    /** 检测顺序即优先级 */
    val MANAGERS: List<Manager> = listOf(
        Manager("ksu", "KernelSU", KSU) { zip -> "$KSU module install \"$zip\"" },
        Manager("ksunext", "KernelSU Next", KSU_NEXT) { zip -> "$KSU_NEXT module install \"$zip\"" },
        Manager("apatch", "APatch", APATCH) { zip -> "$APATCH module install \"$zip\"" },
        Manager("magisk", "Magisk", MAGISK) { zip -> "$MAGISK --install-module \"$zip\"" },
    )

    /** 逐行输出 `1 <path>` 或 `0 <path>`，由解析方过滤 */
    fun detectCommand(): String {
        val binaries = MANAGERS.joinToString(" ") { "\"${it.binary}\"" }
        return "for f in $binaries; do if [ -x \"\$f\" ]; then echo \"1 \$f\"; else echo \"0 \$f\"; fi; done"
    }
}
