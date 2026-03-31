package dev.jasmeetsingh.livestreaming_agora.ui.screens


import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.ui.PlayerView
import dev.jasmeetsingh.livestreaming_agora.ui.components.RecordingItem
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Dark700
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Dark800
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Dark900
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Gray400
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Gray500
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Red500
import dev.jasmeetsingh.livestreaming_agora.ui.theme.White
import dev.jasmeetsingh.livestreaming_agora.viewModel.RecordingsViewModel


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordingsScreen(
    onBack: () -> Unit,
    viewModel: RecordingsViewModel = hiltViewModel()
) {
    val recordings by viewModel.recordings.collectAsState()
    val uiState by viewModel.uiState.collectAsState()

    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopPlayback()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Dark900)
    ) {
        TopAppBar(
            title = {
                Text(
                    text = "My Recordings",
                    style = MaterialTheme.typography.titleLarge,
                    color = White
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = White
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Dark900
            )
        )

        // Player view (shows when something is playing)
        if (uiState.currentlyPlaying != null) {
            PlayerSection(
                viewModel = viewModel,
                onStop = { viewModel.stopPlayback() }
            )
        }

        if (recordings.isEmpty()) {
            // Empty state
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(48.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VideoLibrary,
                        contentDescription = null,
                        tint = Gray500,
                        modifier = Modifier.size(64.dp)
                    )
                    Text(
                        text = "No recordings yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = Gray400
                    )
                    Text(
                        text = "Join a live stream and tap the\nrecord button to save encrypted recordings",
                        style = MaterialTheme.typography.bodySmall,
                        color = Gray500,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            // Recordings list
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    // Security badge
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Dark800)
                            .padding(12.dp)
                    ) {
                        androidx.compose.foundation.layout.Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = Gray500,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "All recordings are AES-256 encrypted. Only this app can play them.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Gray500
                            )
                        }
                    }
                }

                items(
                    items = recordings,
                    key = { it.id }
                ) { recording ->
                    RecordingItem(
                        recording = recording,
                        onPlay = { viewModel.playRecording(recording) },
                        onDelete = { viewModel.showDeleteConfirmation(recording) }
                    )
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    // Delete confirmation dialog
    uiState.showDeleteDialog?.let { recording ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissDeleteDialog() },
            title = { Text("Delete Recording?", color = White) },
            text = {
                Text(
                    "This will permanently delete this encrypted recording. This action cannot be undone.",
                    color = Gray400
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.deleteRecording(recording) }
                ) {
                    Text("Delete", color = Red500)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissDeleteDialog() }
                ) {
                    Text("Cancel", color = Gray400)
                }
            },
            containerColor = Dark800
        )
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun PlayerSection(
    viewModel: RecordingsViewModel,
    onStop: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Dark700)
    ) {
        // ExoPlayer view
        AndroidView(
            factory = { context ->
                PlayerView(context).apply {
                    player = viewModel.playerManager.getPlayer()
                    useController = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
        )

        // Stop button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            IconButton(onClick = onStop) {
                Icon(
                    imageVector = Icons.Default.Stop,
                    contentDescription = "Stop",
                    tint = Red500
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(8.dp))
}