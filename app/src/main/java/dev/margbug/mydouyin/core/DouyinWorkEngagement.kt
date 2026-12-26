package dev.margbug.mydouyin.core

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Uses the official work page's own controls and session. No API requests or
 * verification responses are manufactured here.
 */
internal object DouyinWorkEngagement {
    private const val ORIGIN = "https://www.douyin.com"
    private const val PAGE_TIMEOUT = 24_000L
    private const val WRITE_TIMEOUT = 12_000L
    private const val CHALLENGE_TIMEOUT = 300_000L

    private data class Page(
        val verification: Boolean,
        val state: DouyinWorkState?,
        val clicked: Boolean
    )

    @SuppressLint("SetJavaScriptEnabled")
    fun open(context: Context, request: DouyinWorkRequest): WebView {
        require(request.videoId.isNotEmpty() && request.videoId.all { it in '0'..'9' }) { "作品 ID 无效" }
        return WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.userAgentString = DouyinWebBridge.desktopUserAgent
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.mediaPlaybackRequiresUserGesture = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    request.isForMainFrame && (request.url.scheme != "https" ||
                        request.url.host !in setOf("www.douyin.com", "login.douyin.com"))
            }
            loadUrl(ORIGIN + request.pagePath)
        }
    }

    suspend fun apply(
        view: WebView, request: DouyinWorkRequest, showVerification: () -> Unit
    ): DouyinWorkState = withContext(Dispatchers.Main.immediate) {
        var deadline = now() + PAGE_TIMEOUT
        var verificationDeadline = 0L
        var waitingForVerification = false
        var submitted = false
        var lastState: DouyinWorkState? = null
        var stateSeenAt = 0L

        while (true) {
            val limit = if (verificationDeadline > 0L) verificationDeadline else deadline
            if (now() >= limit) break
            val page = inspect(view, request)
            val time = now()
            if (page.verification) {
                if (verificationDeadline == 0L) {
                    verificationDeadline = time + CHALLENGE_TIMEOUT
                    showVerification()
                }
                waitingForVerification = true
                lastState = null
            } else {
                if (!DouyinWebBridge.hasOfficialSession()) throw DouyinCommentLoginRequired()
                if (waitingForVerification) {
                    waitingForVerification = false
                    deadline = time + WRITE_TIMEOUT
                }
                val state = page.state
                if (state != lastState) {
                    lastState = state
                    stateSeenAt = time
                }
                if (state != null && time - stateSeenAt >= 360L) {
                    // On the official page these controls change after its write succeeds.
                    if (state.isEnabled(request.action) == request.enabled) return@withContext state
                    if (!submitted && inspect(view, request, click = true).clicked) {
                        submitted = true
                        deadline = time + WRITE_TIMEOUT
                    }
                }
                // The official control owns its own verification and continuation after submission.
                // A layer disappearing alone is not approval; never synthesize a second click.
                if (time >= deadline) break
            }
            delay(180)
        }
        error(if (verificationDeadline > 0L && waitingForVerification) "抖音验证未完成，已停止${request.label}"
            else "抖音未确认${request.label}，请稍后重试")
    }

    private fun now() = SystemClock.elapsedRealtime()

    private suspend fun inspect(view: WebView, request: DouyinWorkRequest, click: Boolean = false): Page {
        val action = JSONObject.quote(request.action.name)
        val raw = DouyinWebBridge.evaluate(view, """
            (() => {
                const page = {verification:false, clicked:false};
                if (!['$ORIGIN', 'https://login.douyin.com'].includes(location.origin)) return page;
                page.verification = ${DouyinWebBridge.challengePresent};
                if (page.verification || location.origin !== '$ORIGIN' || document.readyState === 'loading' ||
                    location.pathname.replace(/\/$/, '') !== ${JSONObject.quote(request.pagePath)}) return page;
                const likes = document.querySelectorAll('[data-e2e="video-player-digg"]');
                const collects = document.querySelectorAll('[data-e2e="video-player-collect"]');
                if (likes.length !== 1 || collects.length !== 1) return page;
                const like = likes[0], collect = collects[0];
                const l = like.getAttribute('data-e2e-state'), c = collect.getAttribute('data-e2e-state');
                if (!['video-player-is-digged','video-player-no-digged'].includes(l) ||
                    !['video-player-is-collected','video-player-no-collect'].includes(c)) return page;
                page.liked = l === 'video-player-is-digged';
                page.collected = c === 'video-player-is-collected';
                if ($click) {
                    const isLike = $action === 'LIKE';
                    if ((isLike ? page.liked : page.collected) !== ${request.enabled}) {
                        (isLike ? like : collect).click();
                        page.clicked = true;
                    }
                }
                return page;
            })()
        """.trimIndent())
        val json = if (raw.startsWith("{")) JSONObject(raw) else JSONObject()
        val state = if (json.has("liked") && json.has("collected")) {
            DouyinWorkState(json.getBoolean("liked"), json.getBoolean("collected"))
        } else null
        return Page(json.optBoolean("verification"), state, json.optBoolean("clicked"))
    }
}
