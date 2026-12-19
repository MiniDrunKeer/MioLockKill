package mio.lock.kill.core.aianalyze.js

import android.content.Context
import app.cash.quickjs.QuickJs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mio.lock.kill.core.aianalyze.WorkDir
import java.io.File

/**
 * QuickJS 沙箱。
 * 每次执行新建一个 QuickJs 实例，避免状态污染。
 * 预加载 CryptoJS + pako。
 */
object JsSandbox {

    private const val TAG = "JsSandbox"
    private const val TIMEOUT_MS = 5000L

    private var cryptoJsCode: String? = null
    private var pakoCode: String? = null

    fun init(context: Context) {
        if (cryptoJsCode == null) {
            cryptoJsCode = runCatching {
                context.assets.open("crypto-js.min.js").bufferedReader().use { it.readText() }
            }.getOrNull()
        }
        if (pakoCode == null) {
            pakoCode = runCatching {
                context.assets.open("pako.min.js").bufferedReader().use { it.readText() }
            }.getOrNull()
        }
    }

    /**
     * 执行 JS 代码，返回 return 的值（字符串化）。
     * 代码里可以直接用 CryptoJS、pako，以及 App 注入的 bridge 函数。
     */
    suspend fun run(
        code: String,
        bridge: JsBridge,
    ): JsResult = withContext(Dispatchers.IO) {
        val qjs = QuickJs.create()
        try {
            // 1. 注入 bridge
            qjs.evaluate(bridge.buildJsPrelude())

            // 2. 加载库
            cryptoJsCode?.let { qjs.evaluate(it) }
            pakoCode?.let { qjs.evaluate(it) }

            // 3. 包装用户代码
            val wrapped = """
                (function() {
                    $code
                })()
            """.trimIndent()

            // 4. 执行
            val result = qjs.evaluate(wrapped)
            JsResult.Success(stringify(result))
        } catch (e: Throwable) {
            JsResult.Error(e.message ?: e.javaClass.simpleName)
        } finally {
            runCatching { qjs.close() }
        }
    }

    private fun stringify(v: Any?): String = when (v) {
        null -> "null"
        is String -> v
        is ByteArray -> v.joinToString("") { "%02x".format(it) }
        else -> v.toString()
    }
}

sealed interface JsResult {
    data class Success(val value: String) : JsResult
    data class Error(val message: String) : JsResult
}
