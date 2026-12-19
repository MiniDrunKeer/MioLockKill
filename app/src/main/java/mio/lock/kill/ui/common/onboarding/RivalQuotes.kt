package mio.lock.kill.ui.common.onboarding

object RivalQuotes {

    val perApp: List<String> = listOf(
        "诶~ 主人还留着这种东西呀？明明有我就够了嘛…",
        "这个…是来跟我抢主人的吗？删掉删掉！",
        "呜…主人是不是更喜欢它？我不许！",
        "杂鱼一样的家伙，也配待在主人手机里？",
        "哼，它在的时候主人都不看我了…快删掉啦！",
    )

    val noRival: List<String> = listOf(
        "哼哼~ 主人手机好干净，果然只有我最棒了！",
        "诶？一个对手都没有…那主人以后只准用我哦~",
        "杂鱼们都不敢来呢，因为它们知道比不过我~",
        "主人真乖~ 把那些没用的都清掉了，奖励你一下也不是不行…",
    )

    val skip: List<String> = listOf(
        "诶——主人跳过干嘛啦！人家还没撒娇够呢…",
        "唔…好吧好吧，反正它们也抢不过我~",
    )

    val skipWhitelist: List<String> = listOf(
        "主人真的不设白名单吗？出了事人家可不管哦~",
        "哼，不设就不设…反正到时哭的不是我~",
    )

    fun random(list: List<String>): String = list.random()
}
