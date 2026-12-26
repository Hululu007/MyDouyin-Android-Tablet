package dev.margbug.mydouyin.core

internal enum class DouyinWorkAction(val noun: String) { LIKE("点赞"), COLLECT("收藏") }

internal data class DouyinWorkRequest(
    val videoId: String,
    val album: Boolean,
    val action: DouyinWorkAction,
    val enabled: Boolean
) {
    val label get() = (if (enabled) "" else "取消") + action.noun
    val pagePath get() = "/${if (album) "note" else "video"}/$videoId"
}

internal data class DouyinWorkState(val liked: Boolean, val collected: Boolean) {
    fun isEnabled(action: DouyinWorkAction) = when (action) {
        DouyinWorkAction.LIKE -> liked
        DouyinWorkAction.COLLECT -> collected
    }
}

internal data class DouyinWorkTask(val token: Long, val request: DouyinWorkRequest) {
    fun matches(videoId: String, action: DouyinWorkAction) =
        request.videoId == videoId && request.action == action
}

/** Tracks only confirmed account state and this session's still-pending user intentions. */
internal data class DouyinWorkQueue(
    val active: DouyinWorkTask? = null,
    private val queued: List<DouyinWorkTask> = emptyList(),
    private val confirmed: Map<String, DouyinWorkState> = emptyMap(),
    private val completed: Map<DouyinWorkAction, Long> = emptyMap(),
    private val lastToken: Long = 0L
) {
    fun selected(videoId: String, action: DouyinWorkAction): Boolean =
        queued.lastOrNull { it.matches(videoId, action) }?.request?.enabled
            ?: active?.takeIf { it.matches(videoId, action) }?.request?.enabled
            ?: (confirmed[videoId]?.isEnabled(action) == true)

    fun revision(action: DouyinWorkAction): Long = completed[action] ?: 0L

    fun toggle(videoId: String, album: Boolean, action: DouyinWorkAction): DouyinWorkQueue {
        val desired = !selected(videoId, action)
        val outstanding = active?.takeIf { it.matches(videoId, action) }?.request?.enabled
            ?: (confirmed[videoId]?.isEnabled(action) == true)
        val other = queued.filterNot { it.matches(videoId, action) }
        // Only coalesce items that have not started. Never change a submitted target.
        if (desired == outstanding) return copy(queued = other)
        val task = DouyinWorkTask(lastToken + 1, DouyinWorkRequest(videoId, album, action, desired))
        return copy(queued = other + task, lastToken = task.token).advance()
    }

    fun succeed(token: Long, state: DouyinWorkState): DouyinWorkQueue {
        val task = active?.takeIf { it.token == token } ?: return this
        return copy(
            active = null,
            confirmed = confirmed + (task.request.videoId to state),
            completed = completed + (task.request.action to token)
        ).advance()
    }

    fun fail(token: Long, clearQueue: Boolean = false): DouyinWorkQueue {
        if (active?.token != token) return this
        // A failed or ambiguous write isn't retried. New explicit intents remain independent.
        return copy(active = null, queued = if (clearQueue) emptyList() else queued).advance()
    }

    private fun advance(): DouyinWorkQueue =
        if (active != null || queued.isEmpty()) this else copy(active = queued.first(), queued = queued.drop(1))
}
