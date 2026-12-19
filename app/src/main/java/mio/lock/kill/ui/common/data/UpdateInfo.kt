package mio.lock.kill.ui.common.data

data class UpdateInfo(
    val version: String,
    val updateLog: String,
    val downloadUrl: String,
    val updateSwitch: Boolean
)

sealed interface UpdateResult {
    data class Success(val info: UpdateInfo) : UpdateResult
    data class Failure(val message: String) : UpdateResult
}
