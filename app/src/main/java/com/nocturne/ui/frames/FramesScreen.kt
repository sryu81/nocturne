package com.nocturne.ui.frames

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.nocturne.data.FrameEntity
import com.nocturne.session.AppState
import com.nocturne.session.CaptureLayout
import com.nocturne.session.FrameCategory
import com.nocturne.session.SessionController
import com.nocturne.session.formatDecDegrees
import com.nocturne.session.formatRaHours
import com.nocturne.session.keepCount
import com.nocturne.session.rejectCount
import com.nocturne.session.rigStorageSummary
import com.nocturne.ui.components.BtnStyle
import com.nocturne.ui.components.Card
import com.nocturne.ui.components.HfrRunChart
import com.nocturne.ui.components.IconBtn
import com.nocturne.ui.components.MediaFramePreviewFile
import com.nocturne.ui.components.NocturneButton
import com.nocturne.ui.components.TabItem
import com.nocturne.ui.components.TabPane
import com.nocturne.ui.components.TextC
import com.nocturne.ui.components.WindowConfirmDialog
import com.nocturne.ui.icons.Phosphor
import com.nocturne.ui.theme.NocturneTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TIMESTAMP_FMT = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

/**
 * Capture frames from Room ([FrameEntity] via [AppState.frameRows]). Top level picks Preview or
 * Plan; Plan drills into a per-target list, then a target's grid. [FrameEntity.target] is null
 * for Preview captures.
 */
@Composable
fun FramesScreen(
    state: AppState,
    ctrl: SessionController,
    landscape: Boolean,
    modifier: Modifier = Modifier,
) {
    val previewRows = state.frameRows.filter { it.target == null }
    val planRows = state.frameRows.filter { it.target != null }

    when {
        state.rigStorage.open -> RigStorageScreen(state, ctrl, landscape, modifier)
        state.frameCategory == null -> CategoryPicker(
            previewRows.size, planRows.size, rigStorageSummary(state.rigStorage.drives), ctrl, landscape, modifier,
        )
        state.frameCategory == FrameCategory.PREVIEW -> FrameListScreen(
            title = "Preview",
            rows = previewRows,
            ctrl = ctrl,
            landscape = landscape,
            modifier = modifier,
            onBack = { ctrl.selectFrameCategory(null) },
        )
        state.frameTarget == null -> TargetListScreen(planRows, ctrl, landscape, modifier)
        else -> {
            val target = state.frameTarget
            FrameListScreen(
                title = target,
                rows = planRows.filter { it.target == target },
                ctrl = ctrl,
                landscape = landscape,
                modifier = modifier,
                onBack = { ctrl.selectFrameTarget(null) },
            )
        }
    }
}

@Composable
private fun CategoryPicker(
    previewCount: Int,
    planCount: Int,
    rigStorageSummary: String?,
    ctrl: SessionController,
    landscape: Boolean,
    modifier: Modifier,
) {
    // The picker's one-liner for Rig storage; an older fork never answers and the card keeps its default.
    LaunchedEffect(Unit) { ctrl.requestRigStorageSummary() }
    TabPane(
        landscape = landscape,
        modifier = modifier,
        items = listOf(
            TabItem(full = true) {
                CategoryCard(
                    icon = Phosphor.Camera,
                    title = "Preview",
                    sub = "$previewCount test capture${if (previewCount == 1) "" else "s"}",
                    onClick = { ctrl.selectFrameCategory(FrameCategory.PREVIEW) },
                )
            },
            TabItem(full = true) {
                CategoryCard(
                    icon = Phosphor.Target,
                    title = "Plan",
                    sub = "$planCount real target capture${if (planCount == 1) "" else "s"}",
                    onClick = { ctrl.selectFrameCategory(FrameCategory.PLAN) },
                )
            },
            TabItem(full = true) {
                CategoryCard(
                    icon = Phosphor.HardDrive,
                    title = "Rig storage",
                    sub = rigStorageSummary ?: "the Pi's SD card and USB drives",
                    onClick = ctrl::openRigStorage,
                )
            },
            // Where the frames land is fixed (CaptureLayout); this only shows the rule.
            TabItem(full = true) { SaveLocationCard() },
        ),
    )
}

/** Where frames are saved on the Pi. Fixed by [CaptureLayout], so it is shown, not edited. */
@Composable
private fun SaveLocationCard() {
    val c = NocturneTheme.colors
    val t = NocturneTheme.type
    Card(Modifier.fillMaxWidth()) {
        TextC("Saved on the Pi", style = t.MonoSmall, color = c.textMuted)
        Spacer(Modifier.height(4.dp))
        TextC(CaptureLayout.ROOT, style = t.Body135, color = c.text)
        Spacer(Modifier.height(10.dp))
        TextC(
            "<Target> / <night> / <Type> / <Filter> / <Target>_<Type>_<Filter>_<exposure>_<time>_<n>.fits",
            style = t.MonoSmall, color = c.text,
        )
        Spacer(Modifier.height(8.dp))
        TextC(
            "The night is the date it began, so frames after midnight stay with the evening before. " +
                "Every USB drive uses the same layout under its own Nocturne folder. The path is fixed so " +
                "Rig storage can find, copy and move whole nights.",
            style = t.MonoMicro, color = c.textMuted,
        )
    }
}

@Composable
private fun CategoryCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, onClick: () -> Unit) {
    val c = NocturneTheme.colors
    val t = NocturneTheme.type
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Phosphor.Icon(icon, size = 22.dp, tint = c.accent400)
            Spacer(Modifier.width(11.2.dp))
            Column(Modifier.weight(1f)) {
                TextC(title, style = t.Body135, color = c.text)
                TextC(sub, style = t.Body13, color = c.textMuted)
            }
            Phosphor.Icon(Phosphor.CaretRight, size = 18.dp, tint = c.textFaint)
        }
    }
}

/** Shared back-navigation header for both a target's own grid and the flat Preview list. */
@Composable
private fun BackHeader(title: String, onBack: () -> Unit) {
    val c = NocturneTheme.colors
    val t = NocturneTheme.type
    Row(Modifier.fillMaxWidth().clickable(onClick = onBack), verticalAlignment = Alignment.CenterVertically) {
        Phosphor.Icon(Phosphor.CaretLeft, size = 18.dp, tint = c.textMuted)
        Spacer(Modifier.width(6.dp))
        TextC(title, style = t.Body135, color = c.text)
    }
}

@Composable
private fun TargetListScreen(planRows: List<FrameEntity>, ctrl: SessionController, landscape: Boolean, modifier: Modifier) {
    val byTarget = planRows.groupBy { it.target!! }
    TabPane(
        landscape = landscape,
        modifier = modifier,
        items = buildList {
            add(TabItem(full = true) { BackHeader("Plan", onBack = { ctrl.selectFrameCategory(null) }) })
            if (byTarget.isEmpty()) {
                add(
                    TabItem(full = true) {
                        Card {
                            TextC("No target captures yet", style = NocturneTheme.type.Body135, color = NocturneTheme.colors.text)
                            androidx.compose.foundation.layout.Spacer(Modifier.height(4.dp))
                            TextC(
                                "Real captures land here once a scheduler job is actually imaging.",
                                style = NocturneTheme.type.Body13, color = NocturneTheme.colors.textMuted,
                            )
                        }
                    },
                )
            }
            byTarget.forEach { (target, rows) ->
                add(TabItem(full = true) { TargetRow(target, rows, onClick = { ctrl.selectFrameTarget(target) }) })
            }
        },
    )
}

@Composable
private fun TargetRow(target: String, rows: List<FrameEntity>, onClick: () -> Unit) {
    val c = NocturneTheme.colors
    val t = NocturneTheme.type
    // rows is a slice of frameRows, itself already newest-first.
    val latest = rows.first()
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(c.surfaceDeep),
            ) {
                MediaFramePreviewFile(latest.filePath, Modifier.fillMaxSize(), hatchColor = c.surfaceRaised)
            }
            Spacer(Modifier.width(11.2.dp))
            Column(Modifier.weight(1f)) {
                TextC(target, style = t.Body135, color = c.text)
                val coords = if (latest.targetRA != null && latest.targetDEC != null) {
                    "${formatRaHours(latest.targetRA)} ${formatDecDegrees(latest.targetDEC)}"
                } else {
                    "coordinates unknown"
                }
                TextC(coords, style = t.MonoMicro, color = c.textMuted)
                TextC("${rows.size} frame${if (rows.size == 1) "" else "s"}", style = t.Body13, color = c.textMuted)
            }
            Phosphor.Icon(Phosphor.CaretRight, size = 18.dp, tint = c.textFaint)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun FrameListScreen(
    title: String,
    rows: List<FrameEntity>,
    ctrl: SessionController,
    landscape: Boolean,
    modifier: Modifier,
    onBack: () -> Unit,
) {
    val c = NocturneTheme.colors
    val t = NocturneTheme.type
    // Selection is screen-local UI state: it resets on leaving the list and never reaches the controller.
    var selecting by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(emptySet<Long>()) }
    var confirming by remember { mutableStateOf(false) }
    // Rows can vanish under the selection (a delete elsewhere); only count ids still shown.
    val selected = picked.intersect(rows.map { it.id }.toSet())
    fun exitSelect() { selecting = false; picked = emptySet(); confirming = false }
    androidx.activity.compose.BackHandler(enabled = selecting, onBack = ::exitSelect)
    LaunchedEffect(selecting, rows.isEmpty()) { if (selecting && rows.isEmpty()) exitSelect() }

    Box(modifier) {
        TabPane(
            landscape = landscape,
            modifier = Modifier,
            items = buildList {
                if (selecting) {
                    add(
                        TabItem(full = true) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconBtn(icon = Phosphor.X, onClick = ::exitSelect, size = 34)
                                    Spacer(Modifier.width(10.dp))
                                    TextC("${selected.size} selected", style = t.Body135, color = c.text)
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NocturneButton(
                                        text = "All",
                                        onClick = { picked = rows.map { it.id }.toSet() },
                                        style = BtnStyle.SUBTLE,
                                        modifier = Modifier.weight(1f).height(40.dp),
                                    )
                                    NocturneButton(
                                        text = "Cut (${rows.count { !it.keep }})",
                                        onClick = { picked = rows.filter { !it.keep }.map { it.id }.toSet() },
                                        style = BtnStyle.SUBTLE,
                                        modifier = Modifier.weight(1f).height(40.dp),
                                    )
                                    NocturneButton(
                                        text = "Delete",
                                        onClick = { confirming = true },
                                        style = BtnStyle.DANGER,
                                        enabled = selected.isNotEmpty(),
                                        modifier = Modifier.weight(1f).height(40.dp),
                                    )
                                }
                            }
                        },
                    )
                } else {
                    add(TabItem(full = true) { BackHeader(title, onBack) })
                }
                if (rows.isEmpty()) {
                    add(
                        TabItem(full = true) {
                            Card {
                                TextC("No frames yet", style = t.Body135, color = c.text)
                                Spacer(Modifier.height(4.dp))
                                TextC(
                                    "Real captures land here as they arrive over the Media channel.",
                                    style = t.Body13, color = c.textMuted,
                                )
                            }
                        },
                    )
                } else {
                    add(
                        TabItem(full = true) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextC(
                                        "${rows.count { it.keep }} kept · ${rows.count { !it.keep }} cut",
                                        style = t.MonoSmall, color = c.textMuted,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (!selecting) {
                                        TextC(
                                            "SELECT", style = t.MonoSmall, color = c.accent400,
                                            modifier = Modifier.clickable { selecting = true }.padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                // Reversed so the run reads left-to-right in capture order.
                                HfrRunChart(
                                    values = rows.mapNotNull { it.hfr?.toFloat() }.asReversed(),
                                    modifier = Modifier.fillMaxWidth().height(60.dp),
                                )
                            }
                        },
                    )
                    add(
                        TabItem(full = true) {
                            FrameGrid(
                                rows = rows,
                                selecting = selecting,
                                selected = selected,
                                onTap = { f ->
                                    if (selecting) picked = if (f.id in picked) picked - f.id else picked + f.id
                                    else ctrl.expandFrame(f.id.toString())
                                },
                                onLongPress = { f -> selecting = true; picked = picked + f.id },
                                onDoubleTap = { f -> if (!selecting) ctrl.openFrameZoom(f.id.toString()) },
                            )
                        },
                    )
                }
            },
        )
        if (confirming) {
            WindowConfirmDialog(
                title = "Delete ${selected.size} frame${if (selected.size == 1) "" else "s"}?",
                message = "Removes the copies on this phone only. The originals on the rig are not touched.",
                confirmText = "Delete",
                onConfirm = {
                    ctrl.deleteFrames(selected.map { it.toString() })
                    exitSelect()
                },
                onDismiss = { confirming = false },
            )
        }
    }
}

@Composable
private fun FrameGrid(
    rows: List<FrameEntity>,
    selecting: Boolean,
    selected: Set<Long>,
    onTap: (FrameEntity) -> Unit,
    onLongPress: (FrameEntity) -> Unit,
    onDoubleTap: (FrameEntity) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.chunked(3).forEach { rowItems ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { f ->
                    FrameThumb(
                        f, Modifier.weight(1f),
                        selecting = selecting, isSelected = f.id in selected,
                        onClick = { onTap(f) }, onLongClick = { onLongPress(f) }, onDoubleClick = { onDoubleTap(f) },
                    )
                }
                repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun FrameThumb(
    f: FrameEntity,
    modifier: Modifier,
    selecting: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDoubleClick: () -> Unit,
) {
    val c = NocturneTheme.colors
    val t = NocturneTheme.type
    Box(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(6.dp))
            .background(c.surfaceDeep)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onDoubleClick = onDoubleClick),
    ) {
        MediaFramePreviewFile(f.filePath, Modifier.fillMaxSize(), hatchColor = c.surfaceRaised)
        if (!f.keep) {
            Box(Modifier.fillMaxSize().background(c.danger.copy(alpha = 0.28f)))
        }
        f.hfr?.let {
            TextC(
                "%.2f".format(it), style = t.MonoMicro, color = c.text,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .background(c.bg.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
                    .padding(horizontal = 3.dp, vertical = 1.dp),
            )
        }
        if (selecting) {
            if (isSelected) {
                Box(Modifier.fillMaxSize().border(3.dp, c.accent, RoundedCornerShape(6.dp)))
            }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(20.dp)
                    .background(if (isSelected) c.accent else c.bg.copy(alpha = 0.6f), CircleShape)
                    .border(1.5.dp, if (isSelected) c.accent else c.textMuted, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) Phosphor.Icon(Phosphor.CheckFill, size = 12.dp, tint = c.surfaceDeep)
            }
        }
    }
}

/**
 * Full-screen frame preview; tap anywhere, the close button, or back dismisses it; double-tap
 * opens the zoom viewer ([FrameZoomViewer]). The info
 * panel lists every field the row has (target/filter/coordinates only for Plan captures),
 * plus a solver placeholder.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun FrameExpandOverlay(state: AppState, ctrl: SessionController) {
    val frame = state.frameRows.firstOrNull { it.id.toString() == state.expandedFrameId } ?: return
    androidx.activity.compose.BackHandler(onBack = ctrl::closeFrameExpand)
    val c = NocturneTheme.colors
    val t = NocturneTheme.type
    Box(Modifier.fillMaxSize().background(c.surfaceDeep)) {
        Box(
            Modifier
                .fillMaxSize()
                .combinedClickable(
                    indication = null,
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    onClick = ctrl::closeFrameExpand,
                    onDoubleClick = { ctrl.openFrameZoom(frame.id.toString()) },
                ),
        ) {
            MediaFramePreviewFile(frame.filePath, Modifier.fillMaxSize(), hatchColor = c.surfaceRaised)
            TextC(
                // On-disk filename.
                File(frame.filePath).name, style = t.Mono17, color = c.textFaint,
                modifier = Modifier.align(Alignment.TopStart).padding(16.dp),
            )
        }
        IconBtn(
            icon = Phosphor.X,
            onClick = ctrl::closeFrameExpand,
            size = 34,
            modifier = Modifier.align(Alignment.TopEnd).padding(16.dp),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(c.surfaceDeep.copy(alpha = 0.92f))
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextC(
                    frame.hfr?.let { "HFR %.2f".format(it) } ?: "HFR —", style = t.Mono34,
                    color = if ((frame.hfr ?: 0.0) > 2.8) c.danger else c.text,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .size(44.dp)
                        .background(if (!frame.keep) c.danger else c.accent, CircleShape)
                        .clickable { ctrl.toggleCut(frame.id.toString()) },
                    contentAlignment = Alignment.Center,
                ) {
                    Phosphor.Icon(if (!frame.keep) Phosphor.XFill else Phosphor.CheckFill, size = 24.dp, tint = c.surfaceDeep)
                }
            }
            Spacer(Modifier.height(11.2.dp))
            FrameInfoRows(frame)
        }
    }
}

/** One label/value row for [FrameExpandOverlay]'s info panel; a null [value] hides the row. */
@Composable
private fun InfoRow(label: String, value: String?) {
    if (value == null) return
    val c = NocturneTheme.colors
    val t = NocturneTheme.type
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        TextC(label, style = t.MonoMicro, color = c.textFaint, modifier = Modifier.width(90.dp))
        TextC(value, style = t.MonoSmall, color = c.text)
    }
}

@Composable
private fun FrameInfoRows(frame: FrameEntity) {
    val c = NocturneTheme.colors
    val t = NocturneTheme.type
    InfoRow("CAPTURED", TIMESTAMP_FMT.format(Date(frame.timestampMs)))
    if (frame.target != null) {
        InfoRow("TARGET", frame.target)
        val coords = if (frame.targetRA != null && frame.targetDEC != null) {
            "${formatRaHours(frame.targetRA)} ${formatDecDegrees(frame.targetDEC)}"
        } else {
            null
        }
        InfoRow("COORDS", coords)
        InfoRow("FILTER", frame.filter ?: "none")
    }
    InfoRow(
        "CAPTURE",
        listOfNotNull(
            frame.exposure?.let { "${it}s" },
            frame.gain?.let { "g$it" },
            frame.bin?.let { "bin $it" },
            frame.resolution,
        ).joinToString(" · ").ifBlank { null },
    )
    InfoRow(
        "STATS",
        listOfNotNull(
            frame.mean?.let { "mean %.1f".format(it) },
            frame.median?.let { "median %.1f".format(it) },
            frame.stddev?.let { "stddev %.1f".format(it) },
        ).joinToString(" · ").ifBlank { null },
    )
    Spacer(Modifier.height(2.dp))
    // Placeholder until the offline solver exists.
    TextC("SOLVER: not solved yet", style = t.MonoMicro, color = c.textFaint)
}
