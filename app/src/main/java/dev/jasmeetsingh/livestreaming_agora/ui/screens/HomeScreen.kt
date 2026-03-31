package dev.jasmeetsingh.livestreaming_agora.ui.screens


import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Dark700
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Dark800
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Gray400
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Gray500
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Red500
import dev.jasmeetsingh.livestreaming_agora.ui.theme.White


@Composable
fun HomeScreen(
    onJoinStream: (channelName: String, isBroadcaster: Boolean) -> Unit,
    onNavigateToRecordings: () -> Unit
) {
    var channelName by remember { mutableStateOf("") }
    var isBroadcaster by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(60.dp))

        // App Icon
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(Red500.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Videocam,
                contentDescription = null,
                tint = Red500,
                modifier = Modifier.size(36.dp)
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "LiveStream Pro",
            style = MaterialTheme.typography.headlineLarge,
            color = White
        )

        Text(
            text = "Stream live with encrypted recordings",
            style = MaterialTheme.typography.bodyMedium,
            color = Gray400,
            modifier = Modifier.padding(top = 6.dp)
        )

        Spacer(modifier = Modifier.height(48.dp))

        // Channel Name Input
        OutlinedTextField(
            value = channelName,
            onValueChange = { channelName = it },
            label = { Text("Channel Name") },
            placeholder = { Text("Enter channel name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Red500,
                unfocusedBorderColor = Dark700,
                focusedContainerColor = Dark800,
                unfocusedContainerColor = Dark800,
                cursorColor = Red500,
                focusedLabelColor = Red500,
                unfocusedLabelColor = Gray500,
                focusedTextColor = White,
                unfocusedTextColor = White
            )
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Role Selection
        Text(
            text = "Join as",
            style = MaterialTheme.typography.labelLarge,
            color = Gray400,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RoleCard(
                icon = Icons.Default.Videocam,
                label = "Broadcaster",
                subtitle = "Go live & stream",
                isSelected = isBroadcaster,
                onClick = { isBroadcaster = true },
                modifier = Modifier.weight(1f)
            )
            RoleCard(
                icon = Icons.Default.Visibility,
                label = "Audience",
                subtitle = "Watch & record",
                isSelected = !isBroadcaster,
                onClick = { isBroadcaster = false },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(40.dp))

        // Join Button
        Button(
            onClick = {
                if (channelName.isNotBlank()) {
                    onJoinStream(channelName.trim(), isBroadcaster)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Red500,
                contentColor = White
            ),
            enabled = channelName.isNotBlank()
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isBroadcaster) "Go Live" else "Join Stream",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold
                )
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        // My Recordings Button
        TextButton(
            onClick = onNavigateToRecordings,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Outlined.VideoLibrary,
                contentDescription = null,
                tint = Gray400,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "My Recordings",
                color = Gray400,
                style = MaterialTheme.typography.titleMedium
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun RoleCard(
    icon: ImageVector,
    label: String,
    subtitle: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isSelected) Red500 else Dark700
    val bgColor = if (isSelected) Red500.copy(alpha = 0.08f) else Dark800

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .border(1.5.dp, borderColor, RoundedCornerShape(14.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isSelected) Red500 else Gray500,
            modifier = Modifier.size(28.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = if (isSelected) White else Gray400,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = Gray500,
            textAlign = TextAlign.Center
        )
    }
}