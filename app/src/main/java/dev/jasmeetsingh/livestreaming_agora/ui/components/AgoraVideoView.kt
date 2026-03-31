package dev.jasmeetsingh.livestreaming_agora.ui.components


import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.jasmeetsingh.livestreaming_agora.ui.theme.Dark700

@Composable
fun AgoraVideoView(
    modifier: Modifier = Modifier,
    onSurfaceViewCreated: (SurfaceView) -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Dark700),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { context ->
                SurfaceView(context).apply {
                    setZOrderMediaOverlay(true)
                    // Defer callback until view is attached and laid out
                    post { onSurfaceViewCreated(this) }
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}
