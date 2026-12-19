package mio.lock.kill.ui.common.data

data class QQGroup(
    val name: String,
    val number: String
)

/**
 * 所有官方 QQ 群。
 * 新增群：往这里加一条即可。
 */
object QQGroups {
    val ALL = listOf(
        QQGroup("主群", "742113162"),
        QQGroup("2 群", "423261631"),  // TODO: 填群号
        QQGroup("3 群", "1203020425"),  // TODO: 填群号
        QQGroup("4 群", "1087753731"),  // TODO: 填群号
    )

    /** 获取第一个有群号的群（用于旧代码兼容） */
    val primary: QQGroup
        get() = ALL.firstOrNull { it.number.isNotEmpty() }
            ?: QQGroup("主群", "742113162")
}