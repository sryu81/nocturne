package com.nocturne.ui.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nocturne.hips.Healpix
import com.nocturne.session.AppState
import com.nocturne.session.CoordInput
import com.nocturne.session.SessionController
import com.nocturne.session.Target
import com.nocturne.session.displayName
import com.nocturne.session.framingFovDeg
import com.nocturne.session.raDecDegrees
import com.nocturne.session.realLookupName
import com.nocturne.ui.components.BtnStyle
import com.nocturne.ui.components.FovOverlayBox
import com.nocturne.ui.components.MediaFramePreview
import com.nocturne.ui.components.NocturneButton
import com.nocturne.ui.components.PlanChip
import com.nocturne.ui.components.TextC
import com.nocturne.ui.theme.NocturneTheme
import kotlin.math.roundToInt

/**
 * Full-screen framing over the reference image, for placing the frame by hand: one finger drags
 * the planned (dashed) frame to move its centre, two fingers twist it to set the target angle.
 * "Fine" moves it at a quarter of the finger's speed. It lays out wide when the phone is turned
 * (the app never forces the orientation: that overrode the phone's auto-rotate lock).
 *
 * The image is the target-centred, north-up, east-left cutout the card shows, so a position on it
 * maps to RA/Dec through the same TAN projection it was drawn with ([Healpix.imageFractionToSky]).
 * "Use this center" saves the new centre as a custom target and frames it, so goto, the altitude
 * chart and add-to-sequence all take it by RA/Dec; a custom target is updated in place instead.
 */
@Composable
internal fun FramingWideView(state: AppState, ctrl: SessionController, tgt: Target, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val c = NocturneTheme.colors
        val t = NocturneTheme.type
        val center = tgt.raDecDegrees
        val fovDeg = state.framingFovDeg
        val cutoutFov = state.referenceImageFovDeg
        // Planned frame centre as a fraction of the image, (0.5, 0.5) = the target.
        // Saveable: turning the phone recreates the activity, and the placement must survive it.
        var fx by rememberSaveable(tgt.id, tgt.coords) { mutableFloatStateOf(0.5f) }
        var fy by rememberSaveable(tgt.id, tgt.coords) { mutableFloatStateOf(0.5f) }
        var fine by rememberSaveable { mutableStateOf(false) }
        val newCenter = if (center != null && cutoutFov != null) {
            Healpix.imageFractionToSky(center.first, center.second, cutoutFov, fx.toDouble(), fy.toDouble())
        } else null
        val moved = fx != 0.5f || fy != 0.5f

        BoxWithConstraints(Modifier.fillMaxSize().background(c.bg)) {
            val wide = maxWidth > maxHeight
            val image = @Composable { mod: Modifier ->
                WideFramingImage(
                    state = state, ctrl = ctrl, fovDeg = fovDeg, cutoutFov = cutoutFov,
                    fx = fx, fy = fy, fine = fine,
                    onMove = { dx, dy -> fx = (fx + dx).coerceIn(0f, 1f); fy = (fy + dy).coerceIn(0f, 1f) },
                    modifier = mod,
                )
            }
            val panel = @Composable { mod: Modifier ->
                Column(mod.verticalScroll(rememberScrollState()).padding(12.dp)) {
                    TextC(tgt.displayName, style = t.CardTitle, color = c.text)
                    Spacer(Modifier.height(4.dp))
                    TextC(
                        if (wide) "Drag to move · twist with two fingers to rotate"
                        else "Drag to move · twist with two fingers to rotate · turn the phone for a wider view",
                        style = t.Caption, color = c.textFaint,
                    )
                    Spacer(Modifier.height(10.dp))
                    TextC("CENTER (J2000)", style = t.MicroLabel, color = c.textFaint)
                    TextC(newCenter?.let { CoordInput.format(it.first, it.second) } ?: "N/A", style = t.Mono13, color = if (moved) c.accent400 else c.text)
                    if (moved && center != null && newCenter != null) {
                        TextC(offsetText(center, newCenter), style = t.MonoMicro, color = c.textMuted)
                    }
                    Spacer(Modifier.height(10.dp))
                    TargetAngleRow(angle = state.rotatorAngle, onAngleChange = ctrl::setRotatorAngle)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PlanChip(text = "Fine ¼×", selected = fine, onClick = { fine = !fine })
                        PlanChip(text = "Re-center", selected = false, onClick = { fx = 0.5f; fy = 0.5f })
                    }
                    Spacer(Modifier.height(12.dp))
                    NocturneButton(
                        text = if (tgt.custom) "Use this center" else "Use this center (new target)",
                        onClick = {
                            val nc = newCenter ?: return@NocturneButton
                            val coords = CoordInput.format(nc.first, nc.second)
                            if (tgt.custom) {
                                ctrl.editUserTarget(tgt.id, tgt.common, coords)
                            } else {
                                val id = "custom_${state.userTargetSeq}"
                                ctrl.addUserTarget("${tgt.realLookupName} framed", coords)
                                ctrl.selectTarget(id)
                            }
                            onClose()
                        },
                        enabled = moved && newCenter != null,
                        modifier = Modifier.fillMaxWidth().height(40.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    NocturneButton(text = "Close", onClick = onClose, style = BtnStyle.SUBTLE, modifier = Modifier.fillMaxWidth().height(40.dp))
                }
            }
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    image(Modifier.fillMaxHeight().aspectRatio(1f))
                    panel(Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    image(Modifier.fillMaxWidth().aspectRatio(1f))
                    panel(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

/** The square reference image with the current (solid) and planned (dashed, movable) frames. */
@Composable
private fun WideFramingImage(
    state: AppState,
    ctrl: SessionController,
    fovDeg: Pair<Double, Double>?,
    cutoutFov: Double?,
    fx: Float,
    fy: Float,
    fine: Boolean,
    onMove: (dx: Float, dy: Float) -> Unit,
    modifier: Modifier,
) {
    val c = NocturneTheme.colors
    val t = NocturneTheme.type
    var sidePx by remember { mutableFloatStateOf(1f) }
    val canPlace = fovDeg != null && cutoutFov != null && state.referenceImageJpeg != null
    // The gesture block outlives recompositions; read the latest values through these.
    val currentFine by rememberUpdatedState(fine)
    val currentOnMove by rememberUpdatedState(onMove)
    Box(
        modifier
            .background(c.surfaceDeep)
            .onSizeChanged { sidePx = it.width.coerceAtLeast(1).toFloat() }
            .then(
                if (canPlace) Modifier.pointerInput(Unit) {
                    detectTransformGestures { _, pan, _, rotation ->
                        val k = if (currentFine) 0.25f else 1f
                        currentOnMove(pan.x * k / sidePx, pan.y * k / sidePx)
                        // The live angle, not the last composed one: events arrive faster than
                        // recompositions, and adding to a stale value drops the twist in between.
                        if (rotation != 0f) ctrl.setRotatorAngle((ctrl.state.value.rotatorAngle + rotation * k).mod(360.0))
                    }
                } else Modifier,
            ),
    ) {
        MediaFramePreview(state.referenceImageJpeg, Modifier.fillMaxSize(), hatchColor = c.divider)
        if (!canPlace) {
            TextC("reference image and camera field needed", style = t.Caption, color = c.textFaint, modifier = Modifier.align(Alignment.Center))
            return@Box
        }
        val widthFraction = (fovDeg!!.first / cutoutFov!!).toFloat().coerceIn(0.05f, 1f)
        val currentPa = (state.wireAlignSolution?.PA ?: state.wireRotatorCurrentPA)?.toFloat() ?: 0f
        FovOverlayBox(
            rotationDeg = currentPa,
            aspectW = fovDeg.first.toFloat(), aspectH = fovDeg.second.toFloat(),
            color = c.warn,
            modifier = Modifier.align(Alignment.Center).fillMaxWidth(widthFraction),
        )
        val density = LocalDensity.current
        FovOverlayBox(
            rotationDeg = state.rotatorAngle.toFloat(),
            aspectW = fovDeg.first.toFloat(), aspectH = fovDeg.second.toFloat(),
            color = c.accent, dashed = true,
            modifier = Modifier
                .align(Alignment.Center)
                .offset { IntOffset(((fx - 0.5f) * sidePx).roundToInt(), ((fy - 0.5f) * sidePx).roundToInt()) }
                .fillMaxWidth(widthFraction),
        )
        // Centre mark of the planned frame, so small moves are easy to see.
        Box(
            Modifier
                .align(Alignment.Center)
                .offset { IntOffset(((fx - 0.5f) * sidePx).roundToInt(), ((fy - 0.5f) * sidePx).roundToInt()) }
                .width(with(density) { 9.dp })
                .height(with(density) { 9.dp })
                .background(c.accent.copy(alpha = 0.7f), androidx.compose.foundation.shape.CircleShape),
        )
        TextC(
            "N ↑  E ←", style = t.MonoMicro, color = c.textFaint,
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
        )
    }
}

/** "12.3′ E · 4.0′ N" — the move from the target, for the readout. */
private fun offsetText(from: Pair<Double, Double>, to: Pair<Double, Double>): String {
    var dRa = to.first - from.first
    if (dRa > 180) dRa -= 360
    if (dRa < -180) dRa += 360
    val east = dRa * kotlin.math.cos(Math.toRadians(from.second)) * 60
    val north = (to.second - from.second) * 60
    return "%.1f′ %s · %.1f′ %s".format(kotlin.math.abs(east), if (east >= 0) "E" else "W", kotlin.math.abs(north), if (north >= 0) "N" else "S")
}
