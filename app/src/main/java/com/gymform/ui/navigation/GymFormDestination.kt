package com.gymform.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Top-level navigation destinations for GymForm.
 */
enum class GymFormDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    HOME("home", "Trang chủ", Icons.Default.Home),
    RECORD("record", "Quay tập", Icons.Default.Videocam),
    ANALYZE("analyze", "Phân tích", Icons.Default.Analytics),
    HISTORY("history", "Lịch sử", Icons.Default.History),
    STATS("stats", "Thống kê", Icons.AutoMirrored.Filled.ShowChart)
}
