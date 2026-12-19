package mio.lock.kill.randomizer

import java.util.Random

/**
 * 随机名生成
 */
object RandomNames {

    private val random = Random()

    private fun letters(len: Int): String = buildString(len) {
        repeat(len) { append('a' + random.nextInt(26)) }
    }

    /** 随机包名 com.abcd.efghi */
    fun packageName(): String =
        "com.${letters(5 + random.nextInt(4))}.${letters(5 + random.nextInt(4))}"

    /** 随机应用名 首字母大写 */
    fun appName(): String {
        val len = 4 + random.nextInt(4)
        return buildString(len) {
            append('A' + random.nextInt(26))
            repeat(len - 1) { append('a' + random.nextInt(26)) }
        }
    }
}
