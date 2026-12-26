package dev.margbug.mydouyin.ui.screens

import android.view.View
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import dev.margbug.mydouyin.core.DouyinWorkEngagement
import dev.margbug.mydouyin.core.DouyinWorkState
import dev.margbug.mydouyin.core.DouyinWorkTask
import kotlinx.coroutines.CancellationException

@Composable
internal fun DouyinWorkEngagementHost(
    task: DouyinWorkTask,
    onDone: (DouyinWorkState) -> Unit,
    onError: (Exception, Boolean) -> Unit,
    onCancel: () -> Unit
) {
    val request = task.request
    // Consecutive intents for the same work share the official page, not the request lifecycle.
    key(request.videoId, request.album) {
        var browser by remember { mutableStateOf<WebView?>(null) }
        var verifying by remember(task.token) { mutableStateOf(false) }
        BackHandler(enabled = verifying, onBack = onCancel)

        LaunchedEffect(browser, task.token) {
            val view = browser ?: return@LaunchedEffect
            try {
                onDone(DouyinWorkEngagement.apply(view, request) { verifying = true })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                onError(failure, verifying)
            }
        }

        Box(Modifier.fillMaxSize().zIndex(25f).clipToBounds()) {
            Column(
                Modifier.fillMaxSize().then(
                    if (verifying) Modifier.background(MaterialTheme.colorScheme.surface).safeDrawingPadding()
                    else Modifier.offset(x = (-10000).dp).alpha(0.01f).clearAndSetSemantics {}
                )
            ) {
                if (verifying) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("抖音需要验证", style = MaterialTheme.typography.titleMedium)
                            Text("请完成抖音页面中的验证。完成后自动继续刚才的「${request.label}」操作。",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = onCancel) { Text("取消验证") }
                    }
                }
                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    factory = { context -> DouyinWorkEngagement.open(context, request).also { browser = it } },
                    update = { view ->
                        view.importantForAccessibility = if (verifying) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                            else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                        view.isFocusable = verifying
                        view.isFocusableInTouchMode = verifying
                    },
                    onRelease = { view -> view.stopLoading(); view.destroy() }
                )
            }
        }
    }
}
