package mio.lock.kill.ui.common.effect.impl

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import mio.lock.kill.ui.common.effect.BaseBlockEffect
import mio.lock.kill.ui.common.effect.BlockEffectType

/**
 * 终末神明 —— HTML 粒子 · 五角星 · 澪御。
 *
 * 用 WebView 加载 assets/effect/Terminus.html。
 */
class TerminusBlockEffect : BaseBlockEffect() {

    override val id: String = "terminus"
    override val displayName: String = "终末神明"
    override val description: String = "HTML 粒子 · 五角星 · 澪御"

    @Volatile
    private var webView: WebView? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun buildOverlayView(
        context: Context,
        type: BlockEffectType,
        durationMs: Long
    ): View {
        val web = WebView(context).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = true
            settings.mediaPlaybackRequiresUserGesture = false
            webViewClient = WebViewClient()

            // 注入 JS 接口（HTML 里的"关闭"按钮回调）
            addJavascriptInterface(object {
                @JavascriptInterface
                fun closePage() {
                    Handler(Looper.getMainLooper()).post { dismiss() }
                }

                @JavascriptInterface
                fun finishActivity() {
                    Handler(Looper.getMainLooper()).post { dismiss() }
                }
            }, "AndroidWebView")

            val mode = when (type) {
                BlockEffectType.DELETE -> "delete"
                BlockEffectType.DISABLE -> "disable"
                BlockEffectType.FULL -> "full"
            }

            loadUrl("file:///android_asset/effect/Terminus.html?type=$mode")
        }
        webView = web
        return web
    }

    override fun dismiss() {
        // ★ 先清理 WebView（在 super.dismiss() 之前，避免 removeView 时 WebView 还在跑）
        webView?.let { view ->
            try {
                view.stopLoading()
                view.removeJavascriptInterface("AndroidWebView")
                view.loadUrl("about:blank")
            } catch (_: Exception) {}
        }

        // 调 super.dismiss() 处理 removeView + 清理 lifecycle
        super.dismiss()

        // removeView 之后再 destroy WebView
        webView?.let { view ->
            try {
                view.destroy()
            } catch (_: Exception) {}
        }
        webView = null
    }
}