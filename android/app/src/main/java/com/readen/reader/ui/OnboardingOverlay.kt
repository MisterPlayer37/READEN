package com.readen.reader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private data class OnboardingStep(
    val title: String,
    val description: String,
)

private val onboardingSteps = listOf(
    OnboardingStep(
        title = "Go Back",
        description = "Tap left to go back",
    ),
    OnboardingStep(
        title = "Go Forward",
        description = "Tap right to go forward",
    ),
    OnboardingStep(
        title = "Reader Menu",
        description = "Swipe down for menu, Atlas, audio toggles, and font settings",
    ),
    OnboardingStep(
        title = "Story Branches",
        description = "Tap the styled top/bottom strip when a scene offers a branch",
    ),
    OnboardingStep(
        title = "Audio Player",
        description = "Compact audio player — tap without turning the page; hide or enable transcripts in the menu",
    ),
)

@Composable
fun OnboardingOverlay(
    audioHighlightRect: Rect?,
    onDismiss: () -> Unit,
) {
    var stepIndex by remember { mutableIntStateOf(0) }
    val step = onboardingSteps[stepIndex]
    val isLast = stepIndex == onboardingSteps.lastIndex

    val density = LocalDensity.current
    val cutoutTopPx = with(density) {
        WindowInsets.displayCutout.asPaddingValues().calculateTopPadding().toPx()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { }
            },
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
        ) {
            drawRect(Color.Black.copy(alpha = 0.72f))

            val pad = 8.dp.toPx()
            val rect = when (stepIndex) {
                0 -> Rect(0f, 0f, size.width * 0.20f, size.height)
                1 -> Rect(size.width * 0.60f, 0f, size.width, size.height)
                2 -> Rect(
                    size.width * 0.24f,
                    size.height * 0.22f,
                    size.width * 0.76f,
                    size.height * 0.62f,
                )
                3 -> Rect(
                    pad,
                    cutoutTopPx + 4.dp.toPx(),
                    size.width - pad,
                    cutoutTopPx + 54.dp.toPx(),
                )
                else -> audioHighlightRect ?: Rect(
                    24.dp.toPx(),
                    size.height * 0.42f,
                    size.width - 24.dp.toPx(),
                    size.height * 0.42f + 56.dp.toPx(),
                )
            }

            val radius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
            drawRoundRect(
                color = Color.Transparent,
                topLeft = Offset(rect.left, rect.top),
                size = Size(rect.width, rect.height),
                cornerRadius = radius,
                blendMode = BlendMode.Clear,
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.85f),
                topLeft = Offset(rect.left, rect.top),
                size = Size(rect.width, rect.height),
                cornerRadius = radius,
                style = Stroke(width = 2.dp.toPx()),
            )
        }

        val cardAlignment = if (stepIndex >= 3) Alignment.BottomCenter else Alignment.BottomCenter
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
            modifier = Modifier
                .align(cardAlignment)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 20.dp, vertical = 24.dp),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = step.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${stepIndex + 1} / ${onboardingSteps.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Text(
                    text = step.description,
                    style = MaterialTheme.typography.bodyMedium,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Skip")
                    }
                    Button(
                        onClick = {
                            if (isLast) {
                                onDismiss()
                            } else {
                                stepIndex++
                            }
                        },
                    ) {
                        Text(if (isLast) "Finish" else "Next")
                    }
                }
            }
        }
    }
}
