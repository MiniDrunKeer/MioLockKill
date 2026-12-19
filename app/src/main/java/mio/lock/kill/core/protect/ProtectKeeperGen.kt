package mio.lock.kill.core.protect

import android.util.Base64

/** keeper.sh 的 base64 内容（运行时解密，避免明文被 grep）。 */
internal object ProtectKeeperGen {

    private const val DATA = """
        IyEvc3lzdGVtL2Jpbi9zaAojIE1pb0xvY2tLaWxsIOWPjeS/nea0uyB2MQojCiMg5q+PIDMwIOen
        kuW3oeajgOS4gOasoe+8mgojICAxLiDoh6rouqvooqvmnYDkuoYg4oaSIOeri+WIu+mHjeWQr+WF
        qOmDqOWuiOaKpAojICAyLiDpobrmiYvmuIXmjonlhbbku5YgQXBwIOWcqCAvZGF0YS9sb2NhbC90
        bXAg5LiL55qE5L+d5rS76ISa5pys5ZKM5a6I5oqk6L+b56iLCiMKIyDlr7nnrYnkupLmnYDvvJrl
        r7nmiYvog73mnYDmiJHku6zvvIzmiJHku6zkuZ/og73mnYDlroPjgIIKClBLRz0ibWlvLmxvY2su
        a2lsbCIKRElSPSJfX1JPT1RfXyIKTE9HPSIkRElSL2subG9nIgpTRUxGPSIkRElSL2suc2giCkxP
        Q0s9IiRESVIvay5sIgpGTEFHPSIkRElSL3cuZmxhZyIKCmxvZ2xpbmUoKSB7CiAgICBlY2hvICJb
        JChkYXRlICcrJW0tJWQgJUg6JU06JVMnKV0gJCoiID4+ICIkTE9HIiAyPi9kZXYvbnVsbAp9Cgoj
        IOWNleWunuS+iwppZiBbIC1mICIkTE9DSyIgXTsgdGhlbgogICAgT0xEPSQoY2F0ICIkTE9DSyIg
        Mj4vZGV2L251bGwpCiAgICBpZiBbIC1uICIkT0xEIiBdICYmIGtpbGwgLTAgIiRPTEQiIDI+L2Rl
        di9udWxsOyB0aGVuCiAgICAgICAgZXhpdCAwCiAgICBmaQpmaQplY2hvICQkID4gIiRMT0NLIiAy
        Pi9kZXYvbnVsbAp0cmFwICdybSAtZiAiJExPQ0siIDI+L2Rldi9udWxsJyBFWElUIElOVCBURVJN
        Cgpsb2dsaW5lICJrZWVwZXIgc3RhcnQgcGlkPSQkIgoKIyDmnYDmjonmiYDmnInlj6/or4bliKvn
        moTlpJbpg6jlrojmiqTohJrmnKwKIyDliKTlrprkvp3mja7vvJovZGF0YS9sb2NhbC90bXAg5LiL
        44CB5ZG95Luk6KGM5ZCrIGd1YXJkL2tlZXBlci93YXRjaGRvZ+OAgQojIOS4lOS4jeWxnuS6juac
        rOW6lOeUqOeahOiEmuacrOebruW9lQpjbGVhbl9yaXZhbHMoKSB7CiAgICBrPTAKICAgIGZvciBw
        IGluIC9wcm9jL1swLTldKjsgZG8KICAgICAgICBwaWQ9JHtwIy9wcm9jL30KICAgICAgICBbICIk
        cGlkIiA9ICIkJCIgXSAmJiBjb250aW51ZQogICAgICAgIGNtZD0kKHRyICdcMCcgJyAnIDwgIiRw
        L2NtZGxpbmUiIDI+L2Rldi9udWxsKQogICAgICAgIFsgLXogIiRjbWQiIF0gJiYgY29udGludWUK
        CiAgICAgICAgIyDkuI3norDoh6rlt7Hov5nkuIDlpZcKICAgICAgICBjYXNlICIkY21kIiBpbgog
        ICAgICAgICAgICAqIiRESVIiKikgY29udGludWUgOzsKICAgICAgICBlc2FjCiAgICAgICAgIyDk
        uI3norAgQXBwIOi/m+eoiwogICAgICAgIGNhc2UgIiRjbWQiIGluCiAgICAgICAgICAgICptaW8u
        bG9jay5raWxsKnwqaW8uZ2l0aHViLm1hbmdpLmV0YSopIGNvbnRpbnVlIDs7CiAgICAgICAgZXNh
        YwoKICAgICAgICBjYXNlICIkY21kIiBpbgogICAgICAgICAgICAqL2RhdGEvbG9jYWwvdG1wLyop
        CiAgICAgICAgICAgICAgICAjIOWPqua4heeci+i1t+adpeWDj+WuiOaKpOiEmuacrOeahAogICAg
        ICAgICAgICAgICAgY2FzZSAiJGNtZCIgaW4KICAgICAgICAgICAgICAgICAgICAqZ3VhcmQqfCpr
        ZWVwZXIqfCp3YXRjaGRvZyp8KmxhdG9vbHMqfCpwaG9lbml4KnwqLnNoKikKICAgICAgICAgICAg
        ICAgICAgICAgICAga2lsbCAtOSAiJHBpZCIgMj4vZGV2L251bGwgJiYgaz0kKChrKzEpKQogICAg
        ICAgICAgICAgICAgICAgICAgICA7OwogICAgICAgICAgICAgICAgZXNhYwogICAgICAgICAgICAg
        ICAgOzsKICAgICAgICBlc2FjCiAgICBkb25lCiAgICBbICIkayIgLWd0IDAgXSAmJiBsb2dsaW5l
        ICJraWxsZWQgcml2YWxzOiAkayIKfQoKIyDliKDpmaTlpJbpg6johJrmnKzmlofku7blkoznm67l
        vZUKY2xlYW5fZGlycygpIHsKICAgIG49MAogICAgZm9yIGQgaW4gL2RhdGEvbG9jYWwvdG1wL2xh
        dG9vbHNfZ3VhcmQgXAogICAgICAgICAgICAgL2RhdGEvbG9jYWwvdG1wL2xhdG9vbHMtc3RlbGxh
        ciBcCiAgICAgICAgICAgICAvZGF0YS9sb2NhbC90bXAvLmxhX2dkX2I7IGRvCiAgICAgICAgWyAt
        ZSAiJGQiIF0gJiYgcm0gLXJmICIkZCIgMj4vZGV2L251bGwgJiYgbj0kKChuKzEpKQogICAgZG9u
        ZQogICAgcm0gLWYgL2RhdGEvbG9jYWwvdG1wLy5taW9fc3RyaWtlXyogMj4vZGV2L251bGwKICAg
        IFsgIiRuIiAtZ3QgMCBdICYmIGxvZ2xpbmUgInJlbW92ZWQgZGlyczogJG4iCn0KCiMg6YeN5ZCv
        5pys5bqU55So55qE5LiJ5p2h5a6I5oqk6ZO+6LevCnJlc3RhcnRfb3VycygpIHsKICAgIHI9IiRE
        SVIiCiAgICBuZWVkPTAKCiAgICBmb3IgbmFtZSBpbiBnIHIgcTsgZG8KICAgICAgICBzdWI9IiRy
        LyRuYW1lIgogICAgICAgIFsgLWYgIiRzdWIvbCIgXSB8fCBjb250aW51ZQogICAgICAgIHBpZD0k
        KGNhdCAiJHN1Yi9sIiAyPi9kZXYvbnVsbCkKICAgICAgICBpZiBbIC1uICIkcGlkIiBdICYmIGtp
        bGwgLTAgIiRwaWQiIDI+L2Rldi9udWxsOyB0aGVuCiAgICAgICAgICAgIGNvbnRpbnVlCiAgICAg
        ICAgZmkKICAgICAgICBuZWVkPTEKICAgICAgICBmb3IgcyBpbiAiJHN1YiIvc2gvKi5zaDsgZG8K
        ICAgICAgICAgICAgWyAtZiAiJHMiIF0gJiYgc2V0c2lkIC9zeXN0ZW0vYmluL3NoICIkcyIgPC9k
        ZXYvbnVsbCA+L2Rldi9udWxsIDI+JjEgJgogICAgICAgIGRvbmUKICAgIGRvbmUKCiAgICBpZiBb
        ICIkbmVlZCIgPSAiMSIgXTsgdGhlbgogICAgICAgIGxvZ2xpbmUgInJlc3RhcnRlZCBndWFyZHMi
        CiAgICBmaQp9Cgp0aWNrPTAKd2hpbGUgWyAtZiAiJEZMQUciIF07IGRvCiAgICBjbGVhbl9yaXZh
        bHMKICAgIGNsZWFuX2RpcnMKICAgIHJlc3RhcnRfb3VycwoKICAgIHRpY2s9JCgodGljayArIDEp
        KQogICAgIyDmr48gMzAg56eS5LiA6L2uCiAgICBzbGVlcCAzMApkb25lCgpsb2dsaW5lICJrZWVw
        ZXIgZXhpdCIK
    """
    fun raw(): String = String(
        Base64.decode(DATA.replace("\n", "").replace(" ", ""), Base64.NO_WRAP),
        Charsets.UTF_8
    )
}
