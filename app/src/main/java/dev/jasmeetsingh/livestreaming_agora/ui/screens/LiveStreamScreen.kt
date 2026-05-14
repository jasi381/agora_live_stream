package dev.jasmeetsingh.livestreaming_agora.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.runtime.key
import dev.jasmeetsingh.livestreaming_agora.ui.components.AgoraVideoView
import dev.jasmeetsingh.livestreaming_agora.ui.components.RecordButton
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Amber500
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Dark700
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Dark800
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Dark900
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Gray400
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Green500
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Red500
import dev.jasmeetsingh.livestreaming_agora.ui.theme.White
import dev.jasmeetsingh.livestreaming_agora.utils.RecordingState
import dev.jasmeetsingh.livestreaming_agora.viewModel.LiveStreamViewModel

@Composable
fun LiveStreamScreen(
    channelName: String,
    isBroadcaster: Boolean,
    onLeave: () -> Unit,
    viewModel: LiveStreamViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val recordingState by viewModel.recordingState.collectAsState()
    val recordingDurationMs by viewModel.recordingDurationMs.collectAsState()
    val remoteUsers by viewModel.remoteUsers.collectAsState()

    // Initialize and join on first composition
    // Note: for broadcaster, actual joinChannel happens in onLocalVideoReady
    // after the SurfaceView is created
    LaunchedEffect(channelName, isBroadcaster) {
        viewModel.initializeAndJoin(channelName, isBroadcaster)
    }

    // Auto-clear errors after 5 seconds
    LaunchedEffect(uiState.errorMessage) {
        if (uiState.errorMessage != null) {
            kotlinx.coroutines.delay(5000)
            viewModel.clearError()
        }
    }

    // Cleanup on dispose
    DisposableEffect(Unit) {
        onDispose {
            viewModel.leaveChannel()
        }
    }

    val isRecording = recordingState is RecordingState.Recording
    val durationText = formatDuration(recordingDurationMs)

    Box(
        modifier = Modifier
            .navigationBarsPadding()
            .statusBarsPadding()
            .fillMaxSize()
            .background(Dark900)
    ) {
        // Video content
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            TopBar(
                channelName = channelName,
                isBroadcaster = isBroadcaster,
                isRecording = isRecording,
                remoteUserCount = remoteUsers.size
            )

            // Video area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
            ) {
                if (isBroadcaster) {
                    // Broadcaster: show local video full screen
                    Box(modifier = Modifier.fillMaxSize()) {
                        AgoraVideoView(
                            modifier = Modifier.fillMaxSize(),
                            onSurfaceViewCreated = { surfaceView ->
                                viewModel.onLocalVideoReady(surfaceView)
                            }
                        )

                        // Overlay avatar when broadcaster turns their own camera off
                        androidx.compose.animation.AnimatedVisibility(
                            visible = uiState.isCameraOff,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            CameraOffAvatar(
                                channelName = channelName,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // Show first remote user as PiP (if any)
                    val firstRemoteUser = remoteUsers.firstOrNull()
                    if (firstRemoteUser != null) {
                        key(firstRemoteUser) {
                            AgoraVideoView(
                                modifier = Modifier
                                    .size(width = 120.dp, height = 160.dp)
                                    .align(Alignment.TopEnd)
                                    .padding(12.dp),
                                onSurfaceViewCreated = { surfaceView ->
                                    viewModel.agoraManager.setupRemoteVideo(
                                        surfaceView,
                                        firstRemoteUser
                                    )
                                }
                            )
                        }
                    }
                } else {
                    // Audience: show remote broadcaster
                    val broadcasterUid = remoteUsers.firstOrNull()
                    val isBroadcasterVideoMuted = broadcasterUid != null &&
                            broadcasterUid in uiState.remoteVideoMuted

                    if (broadcasterUid != null) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            // Always keep the video view alive so we don't
                            // need to re-setup when camera toggles back on
                            key(broadcasterUid) {
                                AgoraVideoView(
                                    modifier = Modifier.fillMaxSize(),
                                    onSurfaceViewCreated = { surfaceView ->
                                        viewModel.agoraManager.setupRemoteVideo(
                                            surfaceView,
                                            broadcasterUid
                                        )
                                    }
                                )
                            }

                            // Overlay avatar when broadcaster turns camera off
                            androidx.compose.animation.AnimatedVisibility(
                                visible = isBroadcasterVideoMuted,
                                enter = fadeIn(),
                                exit = fadeOut()
                            ) {
                                CameraOffAvatar(
                                    channelName = channelName,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    } else {
                        // Waiting for broadcaster
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Dark800),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Waiting for broadcaster...",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Gray400
                                )
                                Text(
                                    text = "Channel: #$channelName",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Gray400.copy(alpha = 0.6f)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Bottom controls
            BottomControls(
                isBroadcaster = isBroadcaster,
                isMicMuted = uiState.isMicMuted,
                isCameraOff = uiState.isCameraOff,
                isRecording = isRecording,
                recordingDurationText = durationText,
                recordingState = recordingState,
                onToggleMic = viewModel::toggleMic,
                onToggleCamera = viewModel::toggleCamera,
                onSwitchCamera = viewModel::switchCamera,
                onToggleRecording = viewModel::toggleRecording,
                onLeave = {
                    viewModel.leaveChannel()
                    onLeave()
                }
            )
        }

        // Error snackbar
        AnimatedVisibility(
            visible = uiState.errorMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 100.dp)
        ) {
            uiState.errorMessage?.let { msg ->
                Snackbar(
                    modifier = Modifier.padding(16.dp),
                    containerColor = Red500
                ) {
                    Text(text = msg, color = White)
                }
            }
        }

        // Recording processing overlay
        if (recordingState is RecordingState.Processing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Dark900.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Encrypting recording...",
                        style = MaterialTheme.typography.titleMedium,
                        color = White
                    )
                    Text(
                        text = "Please wait",
                        style = MaterialTheme.typography.bodySmall,
                        color = Gray400
                    )
                }
            }
        }
    }
}

@Composable
private fun TopBar(
    channelName: String,
    isBroadcaster: Boolean,
    isRecording: Boolean,
    remoteUserCount: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Live badge
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(
                    if (isBroadcaster) Red500 else Green500
                )
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (isBroadcaster) "LIVE" else "WATCHING",
                color = White,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Text(
            text = "#$channelName",
            style = MaterialTheme.typography.titleMedium,
            color = White,
            modifier = Modifier.weight(1f)
        )

        // Viewer count
        if (remoteUserCount > 0) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Dark700)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "$remoteUserCount viewers",
                    style = MaterialTheme.typography.labelMedium,
                    color = Gray400
                )
            }
        }
    }
}

@Composable
private fun BottomControls(
    isBroadcaster: Boolean,
    isMicMuted: Boolean,
    isCameraOff: Boolean,
    isRecording: Boolean,
    recordingDurationText: String,
    recordingState: RecordingState,
    onToggleMic: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleRecording: () -> Unit,
    onLeave: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(Dark800)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Record button (available for both broadcaster and audience)
        RecordButton(
            isRecording = isRecording,
            durationText = recordingDurationText,
            onClick = onToggleRecording
        )

        if (recordingState is RecordingState.Saved) {
            Text(
                text = "Recording saved & encrypted!",
                style = MaterialTheme.typography.bodySmall,
                color = Green500
            )
        }

        // Stream controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isBroadcaster) {
                ControlButton(
                    icon = if (isMicMuted) Icons.Default.MicOff else Icons.Default.Mic,
                    label = if (isMicMuted) "Unmute" else "Mute",
                    tint = if (isMicMuted) Amber500 else White,
                    onClick = onToggleMic
                )

                ControlButton(
                    icon = if (isCameraOff) Icons.Default.VideocamOff else Icons.Default.Videocam,
                    label = if (isCameraOff) "Camera On" else "Camera Off",
                    tint = if (isCameraOff) Amber500 else White,
                    onClick = onToggleCamera
                )

                ControlButton(
                    icon = Icons.Default.Cameraswitch,
                    label = "Flip",
                    tint = White,
                    onClick = onSwitchCamera
                )
            }

            ControlButton(
                icon = Icons.AutoMirrored.Filled.ExitToApp,
                label = "Leave",
                tint = Red500,
                bgColor = Red500.copy(alpha = 0.15f),
                onClick = onLeave
            )
        }
    }
}

@Composable
private fun ControlButton(
    icon: ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color,
    bgColor: androidx.compose.ui.graphics.Color = Dark700,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(bgColor)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Gray400,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun CameraOffAvatar(
    channelName: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Dark800),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Circle with first letter of channel name
            val letter = channelName.firstOrNull()?.uppercaseChar() ?: 'B'
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(Red500.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = letter.toString(),
                    style = MaterialTheme.typography.displayMedium,
                    color = Red500,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "Camera is off",
                style = MaterialTheme.typography.titleMedium,
                color = Gray400
            )
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format("%02d:%02d", minutes, seconds)
}