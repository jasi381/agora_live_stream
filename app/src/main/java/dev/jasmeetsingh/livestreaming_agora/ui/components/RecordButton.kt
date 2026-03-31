package dev.jasmeetsingh.livestreaming_agora.ui.components


import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Dark700
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Gray400
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Red500
import dev.jasmeetsingh.livestreaming_agora.ui.theme.White

@Composable
fun RecordButton(
    isRecording: Boolean,
    durationText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "record_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val dotColor by animateColorAsState(
        targetValue = if (isRecording) Red500 else Gray400,
        animationSpec = tween(300),
        label = "dot_color"
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Dark700.copy(alpha = 0.85f))
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Pulsing red dot
        Box(
            modifier = Modifier
                .size(14.dp)
                .then(
                    if (isRecording) Modifier.scale(pulseScale) else Modifier
                )
                .clip(CircleShape)
                .background(dotColor)
                .then(
                    if (!isRecording) {
                        Modifier.border(1.5.dp, Gray400, CircleShape)
                    } else Modifier
                )
        )

        // Label or duration
        Text(
            text = if (isRecording) durationText else "REC",
            color = if (isRecording) Red500 else White,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                letterSpacing = 1.sp
            )
        )
    }
}