package mio.lock.kill.ui.common.data

data class Announcement(val content: String)

sealed interface NoticeResult {
    data class Success(val notice: Announcement) : NoticeResult
    data class Failure(val message: String) : NoticeResult
}
