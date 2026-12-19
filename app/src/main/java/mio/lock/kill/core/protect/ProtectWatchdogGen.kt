package mio.lock.kill.core.protect

import android.util.Base64

/** asset "watchdog_pro.sh" çåå®¹ï¼base64ï¼ï¼é¿åè¿è¡æ¶è¯» asset åºéã */
internal object ProtectWatchdogGen {
    const val ASSET = "watchdog_pro.sh"

    private const val DATA = """
        IyEvc3lzdGVtL2Jpbi9zaAojIE1pb0xvY2tLaWxsIOeci+mXqOeLlyB2NSDigJTigJQg5a6I5oqk
        5LiJ5Liq6ISa5pys77yM5oyC5LqG5omN5ouJ6LW3CiMKIyB2NSDkv67mraPvvIh2NCDnmoTlkK/l
        iqjpo47mmrTmoLnmupDvvInvvJoKIyAgMS4g54us5Y2g6ZSBICsgcGlkIOiHquajgO+8jOe7neS4
        jeWFgeiuuOS4pOS4queci+mXqOeLl+W5tuWtmAojICAyLiDmi4notbflrZDohJrmnKzlkI7lv4Xp
        obsgc2xlZXAg6K6p5a6D5YaZ5a6M6Ieq5bex55qE6ZSB77yM5ZCm5YiZ5LiL5LiA6L2u5Lya6K+v
        5YikIuayoea0uyIKIyAgMy4g5Yik5rS755So6ISa5pys6Ieq5bex55qEIGxvY2svcGlk77yM5LiN
        55SoIHBncmVwIOaooeeziuWMuemFje+8iOS8muWMuemFjeWIsOeci+mXqOeLl+iHquW3se+8iQpB
        UFA9Il9fQVBQX18iClJPT1Q9Il9fUk9PVF9fIgpHVUFSRD0iX19HVUFSRF9fIgpSRVNDVUU9Il9f
        UkVTQ1VFX18iClFVQVI9Il9fUVVBUl9fIgpXREZMQUc9Il9fV0RGTEFHX18iCldEX0xPQ0s9Il9f
        V0RMT0NLX18iCkxPRz0iJFJPT1Qvd2F0Y2hkb2cubG9nIgpQSURGSUxFPSIkUk9PVC93YXRjaGRv
        Zy5waWQiCgpsb2dsaW5lKCkgewogICAgWyAtZiAiJFdERkxBRyIgXSB8fCByZXR1cm4gMAogICAg
        ZWNobyAiWyQoZGF0ZSAnKyVtLSVkICVIOiVNOiVTJyldICQqIiA+PiAiJExPRyIgMj4vZGV2L251
        bGwKfQoKIyAtLS0tLS0tLS0tIOeLrOWNoCAtLS0tLS0tLS0tCmlmIFsgLWYgIiRXRF9MT0NLIiBd
        OyB0aGVuCiAgICBPTEQ9JChjYXQgIiRXRF9MT0NLIiAyPi9kZXYvbnVsbCkKICAgIGlmIFsgLW4g
        IiRPTEQiIF0gJiYga2lsbCAtMCAiJE9MRCIgMj4vZGV2L251bGw7IHRoZW4KICAgICAgICBsb2ds
        aW5lICJhbm90aGVyIHdhdGNoZG9nIGFsaXZlIChwaWQ9JE9MRCksIGV4aXQiCiAgICAgICAgZXhp
        dCAwCiAgICBmaQpmaQplY2hvICQkID4gIiRXRF9MT0NLIiAyPi9kZXYvbnVsbAplY2hvICQkID4g
        IiRQSURGSUxFIiAyPi9kZXYvbnVsbAp0cmFwICdybSAtZiAiJFdEX0xPQ0siIDI+L2Rldi9udWxs
        JyBFWElUIElOVCBURVJNCgpbIC1mICIkV0RGTEFHIiBdIHx8IHsgZWNobyAibm8gd2F0Y2ggZmxh
        ZyIgPj4gIiRMT0ciOyBleGl0IDA7IH0KCiMg5oyJ6ZSB5paH5Lu25Yik5pat6L+b56iL5piv5ZCm
        6L+Y5rS7552A77yI5q+UIHBncmVwIOeyvuehru+8iQphbGl2ZSgpIHsKICAgIEw9IiQxIgogICAg
        WyAtZiAiJEwiIF0gfHwgcmV0dXJuIDEKICAgIFA9JChjYXQgIiRMIiAyPi9kZXYvbnVsbCkKICAg
        IFsgLW4gIiRQIiBdIHx8IHJldHVybiAxCiAgICBraWxsIC0wICIkUCIgMj4vZGV2L251bGwKfQoK
        IyDmi4notbflubbnrYnlroPlu7rlpb3oh6rlt7HnmoTplIEKbGF1bmNoKCkgewogICAgUz0iJDEi
        CiAgICBbIC1mICIkUyIgXSB8fCByZXR1cm4gMQogICAgc2V0c2lkIC9zeXN0ZW0vYmluL3NoICIk
        UyIgPC9kZXYvbnVsbCA+L2Rldi9udWxsIDI+JjEgJgogICAgc2xlZXAgMQp9Cgpsb2dsaW5lICJ3
        YXRjaGRvZyB2NSBzdGFydCBwaWQ9JCQiCgp3aGlsZSA6OyBkbwogICAgWyAtZiAiJFdERkxBRyIg
        XSB8fCB7IGxvZ2xpbmUgImZsYWcgZ29uZSwgZXhpdCI7IGV4aXQgMDsgfQoKICAgICMgZ3VhcmQK
        ICAgIGlmIFsgLWYgIiRST09UL2d1YXJkL2VuYWJsZWQuZmxhZyIgXSAmJiAhIGFsaXZlICIkUk9P
        VC9ndWFyZC9ndWFyZC5waWQiOyB0aGVuCiAgICAgICAgbG9nbGluZSAiZ3VhcmQgZGVhZCAtPiBy
        ZXN0YXJ0IgogICAgICAgIGxhdW5jaCAiJEdVQVJEIgogICAgZmkKCiAgICAjIHJlc2N1ZQogICAg
        aWYgWyAtZiAiJFJPT1QvcmVzY3VlL3Jlc2N1ZS5mbGFnIiBdICYmICEgYWxpdmUgIiRST09UL3Jl
        c2N1ZS9yZXNjdWUucGlkIjsgdGhlbgogICAgICAgIGxvZ2xpbmUgInJlc2N1ZSBkZWFkIC0+IHJl
        c3RhcnQiCiAgICAgICAgbGF1bmNoICIkUkVTQ1VFIgogICAgZmkKCiAgICAjIHF1YXJhbnRpbmXv
        vIjlkI3ljZXkuLrnqbrml7blrojmiqToh6rlt7HkuZ/or6XmtLvnnYDvvIzlj6rmmK/nqbrovazv
        vIkKICAgIGlmIFsgLWYgIiRST09UL3F1YXJhbnRpbmUvcXVhcmFudGluZS5mbGFnIiBdICYmICEg
        YWxpdmUgIiRST09UL3F1YXJhbnRpbmUvcXVhcmFudGluZS5waWQiOyB0aGVuCiAgICAgICAgbG9n
        bGluZSAicXVhcmFudGluZSBkZWFkIC0+IHJlc3RhcnQiCiAgICAgICAgbGF1bmNoICIkUVVBUiIK
        ICAgIGZpCgogICAgIyDoh6rouqvooqvlhrvnu5Pml7bop6PlhrsKICAgIGlmIHBtIGxpc3QgcGFj
        a2FnZXMgLWQgIiRBUFAiIDI+L2Rldi9udWxsIHwgZ3JlcCAtcSAiJEFQUCI7IHRoZW4KICAgICAg
        ICBsb2dsaW5lICJzZWxmIGZyb3plbiAtPiB1bmZyZWV6ZSIKICAgICAgICBwbSBlbmFibGUgLS11
        c2VyIDAgIiRBUFAiID4vZGV2L251bGwgMj4mMQogICAgICAgIHBtIHVuc3VzcGVuZCAtLXVzZXIg
        MCAiJEFQUCIgPi9kZXYvbnVsbCAyPiYxCiAgICBmaQoKICAgIHNsZWVwIDE1CmRvbmUK
        """

    fun raw(): String = String(
        Base64.decode(DATA.replace("\n", "").replace(" ", ""), Base64.NO_WRAP),
        Charsets.UTF_8
    )
}
