package mio.lock.kill.core.protect

import android.util.Base64

/** asset "guard_pro.sh" çåå®¹ï¼base64ï¼ï¼é¿åè¿è¡æ¶è¯» asset åºéã */
internal object ProtectGuardGen {
    const val ASSET = "guard_pro.sh"

    private const val DATA = """
        IyEvc3lzdGVtL2Jpbi9zaAojIE1pb0xvY2tLaWxsIOaXoOmanOeijeWOi+WItiB2MTEKIwojIOWP
        quWBmuS4gOS7tuS6i++8muaKiiBlbmFibGVkX2FjY2Vzc2liaWxpdHlfc2VydmljZXMg55u05o6l
        6KaG55uW5oiQ5pysIEFwcCDnmoTmnI3liqHjgIIKIwojIOS4uuS7gOS5iOi/meagt+Wkn+eUqO+8
        mgojICAg57O757uf5oyJIGVuYWJsZWRfYWNjZXNzaWJpbGl0eV9zZXJ2aWNlcyDnmoTlhoXlrrnl
        kozpobrluo/lhrPlrprml6Dpmpznoo3mnI3liqHnmoQKIyAgIOeql+WPo+Wxgue6p+OAguWIl+ih
        qOmHjOWPquWJqeacrCBBcHAg5LiA5Liq5pyN5Yqh77yM5YW25a6D5bqU55So55qE5peg6Zqc56KN
        5pyN5Yqh6KKr5riF5o6J77yMCiMgICDlroPku6znmoTmgqzmta7nqpfjgIHplIHmnLrlvLnnqpfn
        q4vliLvlpLHmlYjvvIzkuI3pnIDopoHpop3lpJbliKTmlq3miJbmnYDov5vnqIvjgIIKIwojIOiK
        guWlj+eUsSAkUlVOL3Bpbi5vbiDmjqfliLbvvJoKIyAgIOWtmOWcqCAgIC0+IDAuMyDnp5LkuIDm
        rKHvvIjpnaLmnb/mmL7npLrmnJ/pl7TvvIkKIyAgIOS4jeWtmOWcqCAtPiA1IOenkuS4gOasoe+8
        iOW5s+aXtuWFnOW6le+8iQpQS0c9Il9fUEtHX18iCkExMVk9Il9fQTExWV9fIgpGTEFHPSJfX0ZM
        QUdfXyIKTE9HPSJfX0xPR19fIgpSVU49Il9fUlVOX18iClBJREZJTEU9Il9fUElEX18iCkxPQ0s9
        Il9fTE9DS19fIgoKUElOX0ZMQUc9IiRSVU4vcGluLm9uIgoKbG9nbGluZSgpIHsKICAgIGVjaG8g
        IlskKGRhdGUgJyslbS0lZCAlSDolTTolUycpXSAkKiIgPj4gIiRMT0ciIDI+L2Rldi9udWxsCn0K
        CmlmIFsgLWYgIiRMT0NLIiBdOyB0aGVuCiAgICBPTEQ9JChjYXQgIiRMT0NLIiAyPi9kZXYvbnVs
        bCkKICAgIGlmIFsgLW4gIiRPTEQiIF0gJiYga2lsbCAtMCAiJE9MRCIgMj4vZGV2L251bGw7IHRo
        ZW4KICAgICAgICBsb2dsaW5lICJhbm90aGVyIGluc3RhbmNlIGFsaXZlIChwaWQ9JE9MRCksIGV4
        aXQiCiAgICAgICAgZXhpdCAwCiAgICBmaQpmaQplY2hvICQkID4gIiRMT0NLIiAyPi9kZXYvbnVs
        bAplY2hvICQkID4gIiRQSURGSUxFIiAyPi9kZXYvbnVsbAp0cmFwICdybSAtZiAiJExPQ0siIDI+
        L2Rldi9udWxsJyBFWElUIElOVCBURVJNCgpbIC1mICIkRkxBRyIgXSB8fCB7IGxvZ2xpbmUgIm5v
        IGZsYWcsIGV4aXQiOyBleGl0IDA7IH0KbWtkaXIgLXAgIiRSVU4iIDI+L2Rldi9udWxsCgpsb2ds
        aW5lICJwaW4gdjExIHN0YXJ0IHBpZD0kJCBhMTF5PSRBMTFZIgoKd2hpbGUgWyAtZiAiJEZMQUci
        IF07IGRvCiAgICBDVVI9JChzZXR0aW5ncyBnZXQgc2VjdXJlIGVuYWJsZWRfYWNjZXNzaWJpbGl0
        eV9zZXJ2aWNlcyAyPi9kZXYvbnVsbCkKICAgIFsgIiRDVVIiID0gIm51bGwiIF0gJiYgQ1VSPSIi
        CgogICAgIyDnm67moIflgLzmsLjov5zmmK8i5Y+q5pyJ6Ieq5bexIuOAggogICAgIyDliKvkurrn
        moTml6Dpmpznoo3mnI3liqHlv4XpobvmuIXmjonvvIzlkKbliJnlroPku6zku43og73mjILoh6rl
        t7HnmoTmgqzmta7nqpfjgIIKICAgIGlmIFsgIiRDVVIiICE9ICIkQTExWSIgXTsgdGhlbgogICAg
        ICAgIHNldHRpbmdzIHB1dCBzZWN1cmUgZW5hYmxlZF9hY2Nlc3NpYmlsaXR5X3NlcnZpY2VzICIk
        QTExWSIgMj4vZGV2L251bGwKICAgICAgICBsb2dsaW5lICJvdmVyd3JpdGUgLT4gJEExMVkgICh3
        YXM6ICRDVVIpIgogICAgZmkKCiAgICAjIOaAu+W8gOWFs+WPr+iDveiiq+WFs+aOiQogICAgaWYg
        WyAiJChzZXR0aW5ncyBnZXQgc2VjdXJlIGFjY2Vzc2liaWxpdHlfZW5hYmxlZCAyPi9kZXYvbnVs
        bCkiICE9ICIxIiBdOyB0aGVuCiAgICAgICAgc2V0dGluZ3MgcHV0IHNlY3VyZSBhY2Nlc3NpYmls
        aXR5X2VuYWJsZWQgMSAyPi9kZXYvbnVsbAogICAgICAgIGxvZ2xpbmUgImExMXlfZW5hYmxlZCAt
        PiAxIgogICAgZmkKCiAgICBpZiBbIC1mICIkUElOX0ZMQUciIF07IHRoZW4KICAgICAgICBzbGVl
        cCAwLjMKICAgIGVsc2UKICAgICAgICBzbGVlcCA1CiAgICBmaQpkb25lCgpybSAtZiAiJExPQ0si
        IDI+L2Rldi9udWxsCmxvZ2xpbmUgInBpbiB2MTEgZXhpdCIKcm0gLWYgIiRQSURGSUxFIiAyPi9k
        ZXYvbnVsbApleGl0IDAK
        """

    fun raw(): String = String(
        Base64.decode(DATA.replace("\n", "").replace(" ", ""), Base64.NO_WRAP),
        Charsets.UTF_8
    )
}
