package dev.stellar.hijack

import android.content.pm.PackageInfo

data class AppItem(
    val info: PackageInfo,
    val label: String,
    val isShizuku: Boolean,
    val state: Int // 0:询问 1:允许 2:拒绝
)

data class HomeUiState(
    val isRunning: Boolean = false,
    val scopeText: String = "未连接",
    val apps: List<AppItem> = emptyList(),
    val isLoadingApps: Boolean = false,
    val logs: List<String> = emptyList()
)
