package com.nocturne.ui.frames

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.nocturne.session.AppState
import com.nocturne.session.SessionController
import com.nocturne.ui.components.IconBtn
import com.nocturne.ui.components.TextC
import com.nocturne.ui.icons.Phosphor
import com.nocturne.ui.theme.NocturneTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_ZOOM = 10f
private const val DOUBLE_TAP_ZOOM = 3f

/**
 * The phone's orientation request from before the viewer opened. Process-level, not composition
 * state: turning to landscape recreates the activity, which keeps the landscape request, so a value
 * read in the new composition would be landscape and closing would leave the app stuck there.
 */
private var orientationBeforeZoom: Int? = null

/**
 * Landscape, pinch-to-zoom view of one frame's phone copy, for checking star shapes: two fingers
 * zoom (up to [MAX_ZOOM]×) around the point between them and pan, one finger pans once zoomed,
 * double-tap toggles 1×/[DOUBLE_TAP_ZOOM]× at the tapped point. From [DOUBLE_TAP_ZOOM]× up the
 * pixels are drawn unsmoothed, so a star's real profile shows instead of a blur.
 *
 * It asks for landscape while open (the user asked for it here) and puts the previous request back
 * on close, so the phone's own auto-rotate setting is untouched afterwards.
 */
@Composable
fun FrameZoomViewer(state: AppState, ctrl: SessionController) {
    val frame = state.frameRows.firstOrNull { it.id.toString() == state.zoomFrameId } ?: return
    androidx.activity.compose.BackHandler(onBack = ctrl::closeFrameZoom)
    val c = NocturneTheme.colors
    val t = NocturneTheme.type

    val context = LocalContext.current
    DisposableEffect(Unit) {
        val activity = context.findActivity()
        if (activity != null) {
            if (orientationBeforeZoom == null) orientationBeforeZoom = activity.requestedOrientation
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        onDispose {
            if (activity != null && !activity.isChangingConfigurations) {
                activity.requestedOrientation = orientationBeforeZoom ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                orientationBeforeZoom = null
            }
        }
    }

    val bitmap by produceState<ImageBitmap?>(null, frame.filePath) {
        value = withContext(Dispatchers.Default) { runCatching { BitmapFactory.decodeFile(frame.filePath)?.asImageBitmap() }.getOrNull() }
    }
    var scale by remember(frame.id) { mutableFloatStateOf(1f) }
    var offset by remember(frame.id) { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }

    /** Keeps the image covering the box: no panning past its edges. */
    fun clamp(o: Offset, s: Float): Offset {
        val maxX = (s - 1f) * box.width / 2f
        val maxY = (s - 1f) * box.height / 2f
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    /** Zoom to [newScale] keeping the image point under [focus] (box coordinates) where it is. */
    fun zoomAt(focus: Offset, newScale: Float) {
        val s = newScale.coerceIn(1f, MAX_ZOOM)
        val center = Offset(box.width / 2f, box.height / 2f)
        val f = focus - center
        offset = clamp((offset - f) * (s / scale) + f, s)
        scale = s
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(c.surfaceDeep)
            .onSizeChanged { box = it }
            .pointerInput(frame.id) {
                detectTapGestures(onDoubleTap = { p -> if (scale > 1.01f) { scale = 1f; offset = Offset.Zero } else zoomAt(p, DOUBLE_TAP_ZOOM) })
            }
            .pointerInput(frame.id) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    if (zoom != 1f) zoomAt(centroid, scale * zoom)
                    offset = clamp(offset + pan, scale)
                }
            },
    ) {
        bitmap?.let { bmp ->
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                filterQuality = if (scale >= DOUBLE_TAP_ZOOM) FilterQuality.None else FilterQuality.Low,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale; scaleY = scale
                        translationX = offset.x; translationY = offset.y
                    },
            )
        } ?: TextC("loading…", style = t.Caption, color = c.textFaint, modifier = Modifier.align(Alignment.Center))

        Column(
            Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
                .background(c.surfaceDeep.copy(alpha = 0.7f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            TextC(File(frame.filePath).name, style = t.MonoSmall, color = c.textMuted)
            TextC(
                listOfNotNull(
                    frame.hfr?.let { "HFR %.2f".format(it) },
                    "%.1f×".format(scale),
                    bitmap?.let { "${it.width}×${it.height} px phone copy" },
                ).joinToString(" · "),
                style = t.MonoMicro, color = c.textFaint,
            )
            TextC("pinch to zoom · double-tap 1×/3×", style = t.MonoMicro, color = c.textFaint)
        }
        IconBtn(
            icon = Phosphor.X,
            onClick = ctrl::closeFrameZoom,
            size = 40,
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
