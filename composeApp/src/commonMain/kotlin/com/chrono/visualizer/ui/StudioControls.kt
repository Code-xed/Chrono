package com.chrono.visualizer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chrono.visualizer.engine.VisualizerMath
import com.chrono.visualizer.model.ParametricEqBand
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun SectionTitle(text: String) {
    Text(
        text = text.uppercase(),
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.4.sp,
        color = Color(0xFF94A3B8),
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
    )
}

@Composable
fun CollapsibleSection(
    title: String,
    initiallyExpanded: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.03f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title.uppercase(),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.3.sp,
                color = Color(0xFFCBD5E1)
            )
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                tint = Color(0xFF94A3B8),
                modifier = Modifier.size(16.dp)
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

@Composable
fun StudioSlider(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    step: Float = 0.01f,
    unit: String = "",
    decimals: Int = 2,
    formatDisplay: ((Float) -> String)? = null,
    onChange: (Float) -> Unit,
) {
    val display = formatDisplay?.invoke(value) ?: buildString {
        val factor = when (decimals) {
            0 -> 1f
            1 -> 10f
            else -> 100f
        }
        val rounded = (value * factor).roundToInt() / factor
        append(if (decimals == 0) rounded.toInt().toString() else rounded.toString())
        if (unit.isNotEmpty()) append(" $unit")
    }

    val clamped = value.coerceIn(min, max)
    val fraction = if (max > min) ((clamped - min) / (max - min)).coerceIn(0f, 1f) else 0f
    var isDragging by remember { mutableStateOf(false) }

    fun updateFromX(xPx: Float, widthPx: Float) {
        if (widthPx <= 0f) return
        val f = (xPx / widthPx).coerceIn(0f, 1f)
        val raw = min + f * (max - min)
        val snapped = ((raw - min) / step).roundToInt() * step + min
        onChange(snapped.coerceIn(min, max))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 11.5.sp,
                color = Color(0xFFE2E8F0),
                fontWeight = FontWeight.Medium
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isDragging) Color(0xFF22D3EE).copy(alpha = 0.24f) else Color(0xFF22D3EE).copy(alpha = 0.12f))
                    .border(
                        width = 1.dp,
                        color = if (isDragging) Color(0xFF22D3EE).copy(alpha = 0.6f) else Color.Transparent,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = display,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFF22D3EE),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = { onChange((clamped - step).coerceIn(min, max)) },
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(7.dp))
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease $label", tint = Color(0xFFCBD5E1), modifier = Modifier.size(13.dp))
            }

            // Precision custom Studio Track & Thumb
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp)
                    .pointerInput(min, max, step) {
                        detectTapGestures { offset ->
                            updateFromX(offset.x, size.width.toFloat())
                        }
                    }
                    .pointerInput(min, max, step) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                updateFromX(offset.x, size.width.toFloat())
                            },
                            onDragEnd = { isDragging = false },
                            onDragCancel = { isDragging = false },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                updateFromX(change.position.x, size.width.toFloat())
                            }
                        )
                    }
            ) {
                val trackH = 4.dp.toPx()
                val cy = size.height * 0.5f
                val thumbR = if (isDragging) 8.dp.toPx() else 6.5.dp.toPx()
                val usableW = (size.width - thumbR * 2f).coerceAtLeast(1f)
                val thumbX = thumbR + fraction * usableW

                // Inactive track
                drawLine(
                    color = Color.White.copy(alpha = 0.14f),
                    start = Offset(thumbR, cy),
                    end = Offset(size.width - thumbR, cy),
                    strokeWidth = trackH,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )

                // Active gradient track
                if (thumbX > thumbR) {
                    drawLine(
                        brush = Brush.horizontalGradient(listOf(Color(0xFF06B6D4), Color(0xFF22D3EE), Color(0xFFD946EF))),
                        start = Offset(thumbR, cy),
                        end = Offset(thumbX, cy),
                        strokeWidth = trackH,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                }

                // Thumb glow + crisp white core
                drawCircle(
                    color = Color(0xFF22D3EE).copy(alpha = if (isDragging) 0.35f else 0.22f),
                    radius = thumbR * 1.7f,
                    center = Offset(thumbX, cy)
                )
                drawCircle(
                    color = Color(0xFF22D3EE),
                    radius = thumbR,
                    center = Offset(thumbX, cy)
                )
                drawCircle(
                    color = Color.White,
                    radius = thumbR * 0.48f,
                    center = Offset(thumbX, cy)
                )
            }

            IconButton(
                onClick = { onChange((clamped + step).coerceIn(min, max)) },
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(7.dp))
            ) {
                Icon(Icons.Default.Add, contentDescription = "Increase $label", tint = Color(0xFFCBD5E1), modifier = Modifier.size(13.dp))
            }
        }
    }
}

@Composable
fun StudioToggle(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .clickable { onChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = Color(0xFFE2E8F0),
            fontWeight = FontWeight.Medium
        )
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF06B6D4),
                uncheckedThumbColor = Color(0xFF94A3B8),
                uncheckedTrackColor = Color.White.copy(alpha = 0.12f)
            )
        )
    }
}

@Composable
fun <T> SegmentedPills(
    options: List<Pair<T, String>>,
    selected: T,
    columns: Int = 2,
    onSelect: (T) -> Unit,
) {
    val rows = options.chunked(columns)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowItems.forEach { (value, label) ->
                    val isSelected = value == selected
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) Color(0xFF06B6D4).copy(alpha = 0.24f)
                                else Color.White.copy(alpha = 0.05f)
                            )
                            .border(
                                width = 1.dp,
                                color = if (isSelected) Color(0xFF22D3EE).copy(alpha = 0.65f)
                                else Color.White.copy(alpha = 0.10f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onSelect(value) }
                            .padding(vertical = 8.dp, horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) Color.White else Color(0xFFCBD5E1),
                            maxLines = 1
                        )
                    }
                }
                repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun ColorPickerRow(
    label: String,
    hexValue: String,
    allowTransparent: Boolean = false,
    onColorChange: (String) -> Unit,
) {
    var showDialog by remember { mutableStateOf(false) }
    val previewColor = parseFlexibleColor(hexValue)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .clickable { showDialog = true }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.sp, color = Color(0xFFE2E8F0), fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (hexValue.equals("#00000000", ignoreCase = true)) "TRANSPARENT" else hexValue.uppercase(),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF94A3B8)
            )
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(previewColor)
                    .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
            )
        }
    }

    if (showDialog) {
        StudioColorPickerDialog(
            title = label,
            initialHex = hexValue,
            allowTransparent = allowTransparent,
            onDismiss = { showDialog = false },
            onConfirm = { newHex ->
                onColorChange(newHex)
                showDialog = false
            }
        )
    }
}

@Composable
fun StudioColorPickerDialog(
    title: String,
    initialHex: String,
    allowTransparent: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var hexInput by remember(initialHex) { mutableStateOf(initialHex.uppercase()) }
    val swatches = listOf(
        "#FFFFFF", "#00F0FF", "#2D6BFF", "#D926FF",
        "#FF2667", "#FF9900", "#FFE600", "#00FF99",
        "#F43F5E", "#A855F7", "#38BDF8", "#10B981",
        "#070A14", "#1E293B", "#64748B", "#000000"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0A0F1E),
        titleContentColor = Color.White,
        textContentColor = Color(0xFFCBD5E1),
        title = { Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(parseFlexibleColor(hexInput))
                            .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                    )
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { hexInput = it.uppercase() },
                        label = { Text("HEX (#RRGGBB or #AARRGGBB)", fontSize = 10.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF22D3EE),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.2f)
                        )
                    )
                }

                swatches.chunked(4).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { swatch ->
                            val selected = hexInput.equals(swatch, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(parseFlexibleColor(swatch))
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) Color(0xFF22D3EE) else Color.White.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable { hexInput = swatch }
                            )
                        }
                    }
                }

                if (allowTransparent) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                            .clickable { hexInput = "#00000000" }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Use Transparent (#00000000)", fontSize = 12.sp, color = Color(0xFF22D3EE), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val normalized = if (hexInput.startsWith("#")) hexInput else "#$hexInput"
                    onConfirm(normalized)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF06B6D4))
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color(0xFF94A3B8))
            }
        }
    )
}

fun parseFlexibleColor(hex: String): Color {
    val clean = hex.removePrefix("#").trim()
    return when (clean.length) {
        8 -> {
            val argb = clean.toLongOrNull(16) ?: return Color.White
            val a = ((argb shr 24) and 0xFF) / 255f
            val r = ((argb shr 16) and 0xFF) / 255f
            val g = ((argb shr 8) and 0xFF) / 255f
            val b = (argb and 0xFF) / 255f
            Color(r, g, b, a)
        }
        else -> VisualizerMath.parseHexColor(hex)
    }
}

@Composable
fun ParametricEqGraph(
    bands: List<ParametricEqBand>,
    selectedIdx: Int,
    fftMagnitudes: FloatArray?,
    onSelectBand: (Int) -> Unit,
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(128.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF03050C))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
            .pointerInput(bands) {
                detectTapGestures { offset ->
                    val padL = 12f
                    val padT = 14f
                    val plotW = size.width - 24f
                    val plotH = size.height - 28f
                    var bestIdx = selectedIdx
                    var bestDist = Float.MAX_VALUE
                    bands.forEachIndexed { idx, b ->
                        val nx = padL + VisualizerMath.hzToNormLog(b.freq) * plotW
                        val ny = padT + plotH * (1f - (b.gain.coerceIn(0f, 3f) / 3f))
                        val d = hypot(offset.x - nx, offset.y - ny)
                        if (d < bestDist) {
                            bestDist = d
                            bestIdx = idx
                        }
                    }
                    onSelectBand(bestIdx)
                }
            }
    ) {
        val padL = 12f
        val padT = 14f
        val plotW = size.width - 24f
        val plotH = size.height - 28f

        val unityY = padT + plotH * (1f - 1f / 3f)
        drawLine(
            color = Color.White.copy(alpha = 0.16f),
            start = Offset(padL, unityY),
            end = Offset(padL + plotW, unityY),
            strokeWidth = 1f
        )

        if (fftMagnitudes != null && fftMagnitudes.isNotEmpty()) {
            val fftPath = Path()
            fftPath.moveTo(padL, padT + plotH)
            val steps = 64
            for (s in 0..steps) {
                val u = s.toFloat() / steps
                val hz = VisualizerMath.normLogToHz(u)
                val bin = ((hz / 22050f) * fftMagnitudes.size).toInt().coerceIn(0, fftMagnitudes.lastIndex)
                val mag = fftMagnitudes[bin].coerceIn(0f, 1f)
                val x = padL + u * plotW
                val y = padT + plotH * (1f - mag * 0.85f)
                fftPath.lineTo(x, y)
            }
            fftPath.lineTo(padL + plotW, padT + plotH)
            fftPath.close()
            drawPath(fftPath, color = Color(0xFF00F0FF).copy(alpha = 0.14f))
        }

        val curvePath = Path()
        val steps = 80
        for (s in 0..steps) {
            val u = s.toFloat() / steps
            val hz = VisualizerMath.normLogToHz(u)
            val mult = VisualizerMath.evalParametricEQ(hz, bands).coerceIn(0f, 3f)
            val x = padL + u * plotW
            val y = padT + plotH * (1f - mult / 3f)
            if (s == 0) curvePath.moveTo(x, y) else curvePath.lineTo(x, y)
        }
        val gradColors = bands.map { VisualizerMath.parseHexColor(it.color) }.ifEmpty {
            listOf(Color(0xFFFF2667), Color(0xFF00F0FF))
        }
        drawPath(
            path = curvePath,
            brush = Brush.horizontalGradient(gradColors),
            style = Stroke(width = 3f)
        )

        bands.forEachIndexed { idx, band ->
            val nx = padL + VisualizerMath.hzToNormLog(band.freq) * plotW
            val ny = padT + plotH * (1f - (band.gain.coerceIn(0f, 3f) / 3f))
            val color = VisualizerMath.parseHexColor(band.color, if (band.enabled) 1f else 0.35f)
            val isSelected = idx == selectedIdx
            if (isSelected) {
                drawCircle(color = color.copy(alpha = 0.28f), radius = 14f, center = Offset(nx, ny))
            }
            drawCircle(color = color, radius = if (isSelected) 7.5f else 5.5f, center = Offset(nx, ny))
            drawCircle(color = Color.White, radius = 2.5f, center = Offset(nx, ny))
        }
    }
}
