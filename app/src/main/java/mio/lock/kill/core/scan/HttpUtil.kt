package mio.lock.kill.core.scan

/**
 * 空壳兼容文件。
 *
 * HttpUtil 已迁移到:
 *   mio.lock.kill.core.net.HttpUtil
 *
 * 保留本文件仅为避免旧引用编译失败。
 * 所有新代码请直接使用 mio.lock.kill.core.net.HttpUtil，
 * 待全项目引用清理完毕后可删除本文件。
 */
@Deprecated(
    message = "HttpUtil 已迁移到 mio.lock.kill.core.net",
    replaceWith = ReplaceWith("HttpUtil", "mio.lock.kill.core.net.HttpUtil"),
    level = DeprecationLevel.WARNING
)
typealias HttpUtil = mio.lock.kill.core.net.HttpUtil
