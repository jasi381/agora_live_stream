package dev.jasmeetsingh.livestreaming_agora.ui.components


import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Dark700
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Gray400
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Gray500
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Green500
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Red500
import dev.jasmeetsingh.livestreaming_agora.ui.theme.White
import dev.jasmeetsingh.livestreaming_agora.utils.Recording
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RecordingItem(
    recording: Recording,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateFormat = SimpleDateFormat("MMM dd, yyyy • hh:mm a", Locale.getDefault())

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Dark700)
            .clickable(onClick = onPlay)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Play button circle
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(Green500.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = "Play",
                tint = Green500,
                modifier = Modifier.size(28.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        // Recording info
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = Gray500,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = "Encrypted Recording",
                    style = MaterialTheme.typography.titleMedium,
                    color = White
                )
            }

            Text(
                text = "#${recording.channelName}",
                style = MaterialTheme.typography.bodySmall,
                color = Gray400
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = recording.formattedDuration,
                    style = MaterialTheme.typography.bodySmall,
                    color = Gray400
                )
                Text(
                    text = "•",
                    style = MaterialTheme.typography.bodySmall,
                    color = Gray500
                )
                Text(
                    text = recording.formattedSize,
                    style = MaterialTheme.typography.bodySmall,
                    color = Gray400
                )
                Text(
                    text = "•",
                    style = MaterialTheme.typography.bodySmall,
                    color = Gray500
                )
                Text(
                    text = dateFormat.format(Date(recording.createdAt)),
                    style = MaterialTheme.typography.bodySmall,
                    color = Gray400
                )
            }
        }

        // Delete button
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = "Delete",
                tint = Red500.copy(alpha = 0.7f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}