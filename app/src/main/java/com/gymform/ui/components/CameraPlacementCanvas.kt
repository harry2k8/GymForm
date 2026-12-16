package com.gymform.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.gymform.exercise.CameraAngleSpec
import com.gymform.exercise.CameraHeight
import com.gymform.exercise.ViewingAngle
import com.gymform.ui.theme.AmberWarning
import com.gymform.ui.theme.GreenPrimary
import com.gymform.ui.theme.TextSecondary

/**
 * Draws a data-driven top-down & elevation illustration of recommended camera placement
 * derived from [CameraAngleSpec].
 */
@Composable
fun CameraPlacementCanvas(
    spec: CameraAngleSpec,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Hướng dẫn đặt máy",
                style = MaterialTheme.typography.titleMedium
            )
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
            ) {
                val leftHalfCenter = Offset(size.width * 0.27f, size.height * 0.52f)
                val personRadius = size.minDimension * 0.11f

                // Left half: Top-down viewing angle diagram
                drawCircle(
                    color = GreenPrimary,
                    radius = personRadius,
                    center = leftHalfCenter
                )
                // Shoulders bar indicating person facing UP
                drawLine(
                    color = GreenPrimary,
                    start = Offset(leftHalfCenter.x - personRadius * 1.4f, leftHalfCenter.y),
                    end = Offset(leftHalfCenter.x + personRadius * 1.4f, leftHalfCenter.y),
                    strokeWidth = 6f
                )
                // Facing arrow (upward)
                drawLine(
                    color = TextSecondary,
                    start = leftHalfCenter,
                    end = Offset(leftHalfCenter.x, leftHalfCenter.y - personRadius * 2.2f),
                    strokeWidth = 4f
                )

                val angleRad = when (spec.viewingAngle) {
                    ViewingAngle.FRONT -> Math.toRadians(-90.0)
                    ViewingAngle.DIAGONAL_45 -> Math.toRadians(-45.0)
                    ViewingAngle.SIDE_OR_DIAGONAL -> Math.toRadians(-22.5)
                    ViewingAngle.SIDE -> Math.toRadians(0.0)
                }
                val camDist = size.minDimension * 0.42f
                val camCenter = Offset(
                    x = leftHalfCenter.x + (camDist * kotlin.math.cos(angleRad)).toFloat(),
                    y = leftHalfCenter.y - (camDist * kotlin.math.sin(angleRad)).toFloat()
                )

                // Dashed sightline
                drawLine(
                    color = AmberWarning,
                    start = camCenter,
                    end = leftHalfCenter,
                    strokeWidth = 4f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                )
                // Phone icon in top-down view
                drawRoundRect(
                    color = AmberWarning,
                    topLeft = Offset(camCenter.x - 10f, camCenter.y - 16f),
                    size = Size(20f, 32f),
                    cornerRadius = CornerRadius(4f, 4f)
                )

                // Divider between top-down and side-height view
                val midX = size.width * 0.54f
                drawLine(
                    color = Color.Gray.copy(alpha = 0.35f),
                    start = Offset(midX, 12f),
                    end = Offset(midX, size.height - 12f),
                    strokeWidth = 2f
                )

                // Right half: Elevation / height diagram
                val floorY = size.height * 0.86f
                val rightPersonX = size.width * 0.85f
                val rightCamX = size.width * 0.63f
                drawLine(
                    color = TextSecondary,
                    start = Offset(size.width * 0.58f, floorY),
                    end = Offset(size.width * 0.95f, floorY),
                    strokeWidth = 4f
                )

                // Stick figure lifter
                val headY = floorY - size.height * 0.62f
                val hipY = floorY - size.height * 0.34f
                drawCircle(
                    color = GreenPrimary,
                    radius = 12f,
                    center = Offset(rightPersonX, headY)
                )
                drawLine(
                    color = GreenPrimary,
                    start = Offset(rightPersonX, headY + 12f),
                    end = Offset(rightPersonX, hipY),
                    strokeWidth = 5f
                )
                drawLine(
                    color = GreenPrimary,
                    start = Offset(rightPersonX, hipY),
                    end = Offset(rightPersonX - 10f, floorY),
                    strokeWidth = 5f
                )
                drawLine(
                    color = GreenPrimary,
                    start = Offset(rightPersonX, hipY),
                    end = Offset(rightPersonX + 10f, floorY),
                    strokeWidth = 5f
                )

                val camHeightY = when (spec.cameraHeight) {
                    CameraHeight.HIP_LEVEL -> hipY
                    CameraHeight.BENCH_LEVEL -> floorY - size.height * 0.25f
                    CameraHeight.LOW_HIP_LEVEL -> floorY - size.height * 0.28f
                }

                // Tripod & camera
                drawLine(
                    color = TextSecondary,
                    start = Offset(rightCamX, camHeightY + 14f),
                    end = Offset(rightCamX - 12f, floorY),
                    strokeWidth = 3f
                )
                drawLine(
                    color = TextSecondary,
                    start = Offset(rightCamX, camHeightY + 14f),
                    end = Offset(rightCamX + 12f, floorY),
                    strokeWidth = 3f
                )
                drawRoundRect(
                    color = AmberWarning,
                    topLeft = Offset(rightCamX - 8f, camHeightY - 14f),
                    size = Size(16f, 28f),
                    cornerRadius = CornerRadius(4f, 4f)
                )

                // Camera FOV cone
                val fovPath = Path().apply {
                    moveTo(rightCamX + 8f, camHeightY)
                    lineTo(rightPersonX + 18f, headY - 16f)
                    lineTo(rightPersonX + 18f, floorY)
                    close()
                }
                drawPath(
                    path = fovPath,
                    color = AmberWarning.copy(alpha = 0.14f)
                )
                drawPath(
                    path = fovPath,
                    color = AmberWarning.copy(alpha = 0.5f),
                    style = Stroke(width = 2f)
                )
            }
            Text(
                text = "• Góc quay: ${spec.angleDescription}",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "• Độ cao: ${spec.heightDescription}",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "• Khoảng cách: ${spec.distanceDescription}",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "• Mẹo khung hình: ${spec.framingHint}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}
