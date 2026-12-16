package com.gymform.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymform.ui.components.DisclaimerBanner

@Composable
fun HomeScreen(
    onNavigateToRecord: () -> Unit,
    onNavigateToAnalyze: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToStats: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "GymForm",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "Đánh giá form tập, đếm rep/set và theo dõi tiến bộ hoàn toàn offline.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        DisclaimerBanner()
        Button(
            onClick = onNavigateToRecord,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Quay tập trực tiếp")
        }
        OutlinedButton(
            onClick = onNavigateToAnalyze,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Phân tích video có sẵn")
        }
        OutlinedButton(
            onClick = onNavigateToHistory,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Xem lịch sử buổi tập")
        }
        OutlinedButton(
            onClick = onNavigateToStats,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Thống kê lỗi & mức tạ")
        }
    }
}
