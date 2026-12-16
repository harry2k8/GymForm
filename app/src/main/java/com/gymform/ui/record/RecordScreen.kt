package com.gymform.ui.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gymform.ui.components.CameraPermissionGate

@Composable
fun RecordScreen(modifier: Modifier = Modifier) {
    CameraPermissionGate(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Quay tập & Hướng dẫn góc đặt máy",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "Đã cấp quyền Camera. Tính năng quay và hướng dẫn góc máy sẽ được hoàn thiện ở GĐ1.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
