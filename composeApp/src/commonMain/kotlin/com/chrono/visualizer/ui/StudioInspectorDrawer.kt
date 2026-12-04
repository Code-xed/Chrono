package com.chrono.visualizer.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chrono.shared.InspectorCategory
import com.chrono.visualizer.engine.VisualizerMath
import com.chrono.visualizer.model.BackdropEffectMode
import com.chrono.visualizer.model.BackdropScaleMode
import com.chrono.visualizer.model.BackdropType
import com.chrono.visualizer.model.BuiltinPresets
import com.chrono.visualizer.model.VideoOrientation
import com.chrono.visualizer.model.EmblemStyle
import com.chrono.visualizer.model.ModCurve
import com.chrono.visualizer.model.ModSource
import com.chrono.visualizer.model.ModTarget
import com.chrono.visualizer.model.ModulationRoute
import com.chrono.visualizer.model.ParametricEqBand
import com.chrono.visualizer.model.ParticleColorMode
import com.chrono.visualizer.model.ParticleEmitter
import com.chrono.visualizer.model.ParticleShape
import com.chrono.visualizer.model.PlayerControlsTheme
import com.chrono.visualizer.model.RenderMode
import com.chrono.visualizer.model.RenderScale
import com.chrono.visualizer.model.SpatialRouting
import com.chrono.visualizer.model.VisualizerConfig

@Composable
fun StudioInspectorDrawer(
    visible: Boolean,
    activeCategory: InspectorCategory,
    config: VisualizerConfig,
    customPresets: List<VisualizerConfig>,
    playerTheme: PlayerControlsTheme,
    selectedEqIdx: Int,
    fftMagnitudes: FloatArray?,
    simpleMode: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    onToggleSimpleMode: (Boolean) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClose: () -> Unit,
    onSelectCategory: (InspectorCategory) -> Unit,
    onApplyPreset: (VisualizerConfig) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (String) -> Unit,
    onImportJsonFile: () -> Unit,
    onExportJsonFile: () -> Unit,
    onPickEmblemImage: () -> Unit,
    onClearEmblemImage: () -> Unit,
    onPickBackdropImage: () -> Unit,
    onPickLoopVideo: () -> Unit,
    animatedArtworkStatus: com.chrono.artwork.AnimatedArtworkStatus,
    onFetchAnimatedArtworkForTrack: () -> Unit,
    onFetchAnimatedArtworkByInput: (String) -> Unit,
    onUpdateConfig: ((VisualizerConfig) -> VisualizerConfig) -> Unit,
    onSelectEqBand: (Int) -> Unit,
    onUpdateEqBand: (Int, (ParametricEqBand) -> ParametricEqBand) -> Unit,
    onResetFlatEq: () -> Unit,
    onUpdatePlayerTheme: ((PlayerControlsTheme) -> PlayerControlsTheme) -> Unit,
    onResetPlayerTheme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var drawerWidthDp by remember { mutableStateOf(312f) }
    var compactHeight by remember { mutableStateOf(false) }
    val density = LocalDensity.current

    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
        exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .width(drawerWidthDp.dp)
                .widthIn(min = 250.dp, max = 440.dp)
                .fillMaxHeight(if (compactHeight) 0.68f else 1f)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF070A14).copy(alpha = 0.90f))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
        ) {
            // Left-edge Drag-to-Resize Handle
            Box(
                modifier = Modifier
                    .width(14.dp)
                    .fillMaxHeight()
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { change, dragAmount ->
                            change.consume()
                            val deltaDp = with(density) { dragAmount.toDp().value }
                            // Dragging left (negative) widens the right-docked drawer
                            drawerWidthDp = (drawerWidthDp - deltaDp).coerceIn(250f, 440f)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(42.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.24f))
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
            // Header with Undo/Redo + Resize + Simple/Studio Mode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, end = 10.dp, top = 10.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Chrono Studio", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(config.name, fontSize = 10.sp, color = Color(0xFF22D3EE), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (simpleMode) Color(0xFF06B6D4).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.06f))
                            .border(1.dp, if (simpleMode) Color(0xFF22D3EE).copy(alpha = 0.6f) else Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
                            .clickable { onToggleSimpleMode(!simpleMode) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(if (simpleMode) "Simple" else "Studio", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                    IconButton(onClick = { compactHeight = !compactHeight }, modifier = Modifier.size(26.dp)) {
                        Icon(
                            imageVector = if (compactHeight) Icons.Default.OpenInFull else Icons.Default.CloseFullscreen,
                            contentDescription = "Resize Studio Height",
                            tint = Color(0xFFCBD5E1),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Default.Undo, contentDescription = "Undo", tint = if (canUndo) Color.White else Color(0xFF475569), modifier = Modifier.size(15.dp))
                    }
                    IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Default.Redo, contentDescription = "Redo", tint = if (canRedo) Color.White else Color(0xFF475569), modifier = Modifier.size(15.dp))
                    }
                    IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close Studio", tint = Color(0xFF94A3B8), modifier = Modifier.size(15.dp))
                    }
                }
            }

            // Scrollable Category Pills (curated in Simple mode)
            val visibleCategories = if (simpleMode) {
                listOf(InspectorCategory.GENERAL, InspectorCategory.COLORS, InspectorCategory.BACKGROUND, InspectorCategory.SAFETY, InspectorCategory.PLAYER_CONTROLS)
            } else {
                InspectorCategory.entries
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                visibleCategories.forEach { cat ->
                    val active = cat == activeCategory
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (active) Color(0xFF06B6D4).copy(alpha = 0.28f)
                                else Color.White.copy(alpha = 0.05f)
                            )
                            .border(
                                1.dp,
                                if (active) Color(0xFF22D3EE).copy(alpha = 0.7f) else Color.White.copy(alpha = 0.08f),
                                RoundedCornerShape(50)
                            )
                            .clickable { onSelectCategory(cat) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = cat.label,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) Color.White else Color(0xFF94A3B8)
                        )
                    }
                }
            }

            // Body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedContent(
                    targetState = activeCategory,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "StudioCategoryContent"
                ) { cat ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        when (cat) {
                            InspectorCategory.GENERAL -> GeneralCategory(
                                config = config,
                                customPresets = customPresets,
                                onApplyPreset = onApplyPreset,
                                onSaveCustomPreset = onSaveCustomPreset,
                                onDeleteCustomPreset = onDeleteCustomPreset,
                                onImportJsonFile = onImportJsonFile,
                                onExportJsonFile = onExportJsonFile
                            )
                            InspectorCategory.RENDERING -> RenderingCategory(config, onUpdateConfig)
                            InspectorCategory.AUDIO_RESPONSE -> AudioResponseCategory(config, onUpdateConfig)
                            InspectorCategory.AUDIO_BANDS -> AudioBandsCategory(
                                config = config,
                                selectedEqIdx = selectedEqIdx,
                                fftMagnitudes = fftMagnitudes,
                                onSelectEqBand = onSelectEqBand,
                                onUpdateEqBand = onUpdateEqBand,
                                onResetFlatEq = onResetFlatEq
                            )
                            InspectorCategory.MODULATION -> ModulationCategory(config, onUpdateConfig)
                            InspectorCategory.COLORS -> ColorsCategory(config, onUpdateConfig)
                            InspectorCategory.EMBLEM -> EmblemCategory(config, onUpdateConfig, onPickEmblemImage, onClearEmblemImage)
                            InspectorCategory.PARTICLES -> ParticlesCategory(config, onUpdateConfig)
                            InspectorCategory.BACKGROUND -> BackgroundCategory(
                                config = config,
                                animatedArtworkStatus = animatedArtworkStatus,
                                onUpdateConfig = onUpdateConfig,
                                onPickBackdropImage = onPickBackdropImage,
                                onPickLoopVideo = onPickLoopVideo,
                                onFetchAnimatedArtworkForTrack = onFetchAnimatedArtworkForTrack,
                                onFetchAnimatedArtworkByInput = onFetchAnimatedArtworkByInput,
                            )
                            InspectorCategory.SAFETY -> SafetyCategory(config, onUpdateConfig)
                            InspectorCategory.PLAYER_CONTROLS -> PlayerControlsCategory(
                                theme = playerTheme,
                                onUpdateTheme = onUpdatePlayerTheme,
                                onResetTheme = onResetPlayerTheme
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun GeneralCategory(
    config: VisualizerConfig,
    customPresets: List<VisualizerConfig>,
    onApplyPreset: (VisualizerConfig) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (String) -> Unit,
    onImportJsonFile: () -> Unit,
    onExportJsonFile: () -> Unit,
) {
    var search by remember { mutableStateOf("") }
    var newName by remember { mutableStateOf("") }

    CollapsibleSection("Import & Export JSON", initiallyExpanded = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onImportJsonFile,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF06B6D4).copy(alpha = 0.25f))
            ) {
                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF22D3EE))
                Text(" Import JSON", fontSize = 11.sp, color = Color.White)
            }
            Button(
                onClick = onExportJsonFile,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.08f))
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                Text(" Export JSON", fontSize = 11.sp, color = Color.White)
            }
        }
    }

    CollapsibleSection("Save Custom Preset", initiallyExpanded = false) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                placeholder = { Text("Preset name", fontSize = 12.sp, color = Color(0xFF64748B)) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF22D3EE),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.14f)
                )
            )
            Button(
                onClick = {
                    onSaveCustomPreset(newName)
                    newName = ""
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF06B6D4))
            ) {
                Icon(Icons.Default.Save, contentDescription = "Save", modifier = Modifier.size(16.dp))
            }
        }
        customPresets.forEach { preset ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .clickable { onApplyPreset(preset) }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(preset.name, fontSize = 12.sp, color = Color.White, modifier = Modifier.weight(1f))
                IconButton(onClick = { onDeleteCustomPreset(preset.id) }, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFF43F5E), modifier = Modifier.size(15.dp))
                }
            }
        }
    }

    val filtered = remember(search) {
        if (search.isBlank()) BuiltinPresets.all
        else BuiltinPresets.all.filter {
            it.name.contains(search, ignoreCase = true) || it.tag.contains(search, ignoreCase = true)
        }
    }

    CollapsibleSection("14 Built-In Studio Presets", initiallyExpanded = true) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search presets...", fontSize = 12.sp, color = Color(0xFF64748B)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF64748B), modifier = Modifier.size(16.dp)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color(0xFF22D3EE),
                unfocusedBorderColor = Color.White.copy(alpha = 0.14f)
            )
        )
        filtered.forEach { preset ->
            val active = preset.id == config.id
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (active) Color(0xFF06B6D4).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.04f))
                    .border(
                        1.dp,
                        if (active) Color(0xFF22D3EE).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.08f),
                        RoundedCornerShape(12.dp)
                    )
                    .clickable { onApplyPreset(preset) }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(preset.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(preset.tag, fontSize = 10.sp, color = Color(0xFF94A3B8))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    preset.palette.take(4).forEach { hex ->
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(VisualizerMath.parseHexColor(hex)))
                    }
                }
            }
        }
    }
}

@Composable
private fun RenderingCategory(
    config: VisualizerConfig,
    onUpdateConfig: ((VisualizerConfig) -> VisualizerConfig) -> Unit,
) {
    CollapsibleSection("Spectrum Mode & Geometry", initiallyExpanded = true) {
        SegmentedPills(
            options = RenderMode.entries.map { it to it.label },
            selected = config.renderMode,
            columns = 2,
            onSelect = { mode -> onUpdateConfig { it.copy(renderMode = mode) } }
        )
        StudioSlider("Base Radius", config.baseRadiusPct, 0.12f, 0.40f, 0.01f, formatDisplay = { "${(it * 100).toInt()}%" }) { v ->
            onUpdateConfig { it.copy(baseRadiusPct = v) }
        }
        StudioSlider("Wave Amplitude", config.waveAmplitude, 0.10f, 3.00f, 0.02f) { v ->
            onUpdateConfig { it.copy(waveAmplitude = v) }
        }
        StudioSlider("Symmetry Folds", config.symmetry.toFloat(), 1f, 16f, 1f, decimals = 0) { v ->
            onUpdateConfig { it.copy(symmetry = v.toInt()) }
        }
        StudioToggle("Mirror Symmetry", config.mirrorSymmetry) { v ->
            onUpdateConfig { it.copy(mirrorSymmetry = v) }
        }
    }

    CollapsibleSection("Precision, Arc & Frequency Window", initiallyExpanded = false) {
        StudioSlider("Noise Gate", config.noiseGate, 0.0f, 0.65f, 0.01f) { v ->
            onUpdateConfig { it.copy(noiseGate = v) }
        }
        StudioSlider("Peak Focus", config.peakFocus, 0.30f, 4.50f, 0.05f) { v ->
            onUpdateConfig { it.copy(peakFocus = v) }
        }
        StudioSlider("Spatial Smoothness", config.spatialSmoothness.toFloat(), 0f, 5f, 1f, decimals = 0) { v ->
            onUpdateConfig { it.copy(spatialSmoothness = v.toInt()) }
        }
        StudioSlider("Active Arc Span", config.arcSpan, 0.15f, 1.0f, 0.02f, formatDisplay = { "${(it * 100).toInt()}%" }) { v ->
            onUpdateConfig { it.copy(arcSpan = v) }
        }
        StudioSlider("Arc Offset", config.arcOffset, -180f, 180f, 5f, unit = "deg", decimals = 0) { v ->
            onUpdateConfig { it.copy(arcOffset = v) }
        }
        StudioSlider("Min Frequency", config.freqMinHz, 20f, 1000f, 5f, decimals = 0, formatDisplay = { VisualizerMath.formatHz(it) }) { v ->
            onUpdateConfig { it.copy(freqMinHz = v) }
        }
        StudioSlider("Max Frequency", config.freqMaxHz, 2000f, 16000f, 100f, decimals = 0, formatDisplay = { VisualizerMath.formatHz(it) }) { v ->
            onUpdateConfig { it.copy(freqMaxHz = v) }
        }
    }

    CollapsibleSection("Layers, Stroke & Rotation", initiallyExpanded = false) {
        StudioSlider("Layer Count", config.layerCount.toFloat(), 1f, 8f, 1f, decimals = 0) { v ->
            onUpdateConfig { it.copy(layerCount = v.toInt()) }
        }
        StudioSlider("Layer Spread", config.layerSpread, 0.05f, 1.0f, 0.02f) { v ->
            onUpdateConfig { it.copy(layerSpread = v) }
        }
        StudioSlider("Layer Decay Lag", config.layerDecayLag, 0.0f, 0.95f, 0.02f) { v ->
            onUpdateConfig { it.copy(layerDecayLag = v) }
        }
        StudioSlider("Stroke Width", config.strokeWidth, 0.5f, 6.0f, 0.1f, unit = "px", decimals = 1) { v ->
            onUpdateConfig { it.copy(strokeWidth = v) }
        }
        StudioSlider("Curve Tension", config.curveTension, 0.0f, 0.85f, 0.02f) { v ->
            onUpdateConfig { it.copy(curveTension = v) }
        }
        StudioSlider("Glow Intensity", config.glowIntensity, 0.0f, 1.5f, 0.05f) { v ->
            onUpdateConfig { it.copy(glowIntensity = v) }
        }
        StudioSlider("Auto Rotate", config.autoRotate, -1.5f, 1.5f, 0.02f) { v ->
            onUpdateConfig { it.copy(autoRotate = v) }
        }
        StudioSlider("Bass Rotate Boost", config.bassRotateBoost, 0.0f, 2.0f, 0.05f) { v ->
            onUpdateConfig { it.copy(bassRotateBoost = v) }
        }
    }
}

@Composable
private fun AudioResponseCategory(
    config: VisualizerConfig,
    onUpdateConfig: ((VisualizerConfig) -> VisualizerConfig) -> Unit,
) {
    CollapsibleSection("Spatial Routing & Envelope", initiallyExpanded = true) {
        SegmentedPills(
            options = SpatialRouting.entries.map { it to it.label },
            selected = config.spatialRouting,
            columns = 2,
            onSelect = { r -> onUpdateConfig { it.copy(spatialRouting = r) } }
        )
        StudioSlider("Punch Exponent", config.punchExponent, 0.5f, 3.0f, 0.05f) { v ->
            onUpdateConfig { it.copy(punchExponent = v) }
        }
        StudioSlider("Attack Speed", config.attackSpeed, 0.1f, 1.0f, 0.02f) { v ->
            onUpdateConfig { it.copy(attackSpeed = v) }
        }
        StudioSlider("Decay Speed", config.decaySpeed, 0.02f, 0.8f, 0.02f) { v ->
            onUpdateConfig { it.copy(decaySpeed = v) }
        }
    }

    CollapsibleSection("Impact FX", initiallyExpanded = true) {
        StudioSlider("Shake Intensity", config.shakeIntensity, 0.0f, 2.0f, 0.05f) { v ->
            onUpdateConfig { it.copy(shakeIntensity = v) }
        }
        StudioSlider("Bass Zoom", config.bassZoom, 0.0f, 2.0f, 0.05f) { v ->
            onUpdateConfig { it.copy(bassZoom = v) }
        }
        StudioSlider("Chromatic Pulse", config.chromaticPulse, 0.0f, 2.0f, 0.05f) { v ->
            onUpdateConfig { it.copy(chromaticPulse = v) }
        }
        StudioToggle("Bass Shockwaves", config.shockwaves) { v ->
            onUpdateConfig { it.copy(shockwaves = v) }
        }
    }
}

@Composable
private fun AudioBandsCategory(
    config: VisualizerConfig,
    selectedEqIdx: Int,
    fftMagnitudes: FloatArray?,
    onSelectEqBand: (Int) -> Unit,
    onUpdateEqBand: (Int, (ParametricEqBand) -> ParametricEqBand) -> Unit,
    onResetFlatEq: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SectionTitle("5-Band Parametric EQ & Colors")
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .clickable(onClick = onResetFlatEq)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null, tint = Color(0xFF22D3EE), modifier = Modifier.size(12.dp))
            Text("Flat Gains", fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
        }
    }

    ParametricEqGraph(
        bands = config.parametricEQ,
        selectedIdx = selectedEqIdx,
        fftMagnitudes = fftMagnitudes,
        onSelectBand = onSelectEqBand
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        config.parametricEQ.forEachIndexed { idx, band ->
            val selected = idx == selectedEqIdx
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) VisualizerMath.parseHexColor(band.color, 0.28f) else Color.White.copy(alpha = 0.05f))
                    .border(
                        1.dp,
                        if (selected) VisualizerMath.parseHexColor(band.color, 0.85f) else Color.White.copy(alpha = 0.1f),
                        RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelectEqBand(idx) }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(band.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }

    val activeBand = config.parametricEQ.getOrNull(selectedEqIdx)
    if (activeBand != null) {
        CollapsibleSection("${activeBand.label} Band Settings", initiallyExpanded = true) {
            StudioToggle("${activeBand.label} Band Enabled", activeBand.enabled) { v ->
                onUpdateEqBand(selectedEqIdx) { it.copy(enabled = v) }
            }
            ColorPickerRow(
                label = "${activeBand.label} Band Color",
                hexValue = activeBand.color,
                allowTransparent = false
            ) { newHex ->
                onUpdateEqBand(selectedEqIdx) { it.copy(color = newHex) }
            }
            StudioSlider(
                label = "Center Frequency",
                value = VisualizerMath.hzToNormLog(activeBand.freq),
                min = 0f,
                max = 1f,
                step = 0.005f,
                formatDisplay = { VisualizerMath.formatHz(VisualizerMath.normLogToHz(it)) }
            ) { norm ->
                onUpdateEqBand(selectedEqIdx) { it.copy(freq = VisualizerMath.normLogToHz(norm)) }
            }
            StudioSlider("Band Gain", activeBand.gain, 0f, 3.0f, 0.02f, unit = "x") { v ->
                onUpdateEqBand(selectedEqIdx) { it.copy(gain = v) }
            }
            StudioSlider("Q Bandwidth", activeBand.q, 0.4f, 4.0f, 0.05f) { v ->
                onUpdateEqBand(selectedEqIdx) { it.copy(q = v) }
            }
        }
    }
}

@Composable
private fun ColorsCategory(
    config: VisualizerConfig,
    onUpdateConfig: ((VisualizerConfig) -> VisualizerConfig) -> Unit,
) {
    CollapsibleSection("Adaptive Album Art Theming", initiallyExpanded = true) {
        StudioToggle("Derive Palette from Music Artwork", config.adaptiveArtworkPalette) { v ->
            onUpdateConfig { it.copy(adaptiveArtworkPalette = v) }
        }
    }
    CollapsibleSection("8-Layer Spectrum Palette", initiallyExpanded = true) {
        config.palette.forEachIndexed { idx, hex ->
            ColorPickerRow(
                label = if (idx == 0) "Layer 1 (Inner Core)" else "Layer ${idx + 1}",
                hexValue = hex,
                allowTransparent = false
            ) { newHex ->
                onUpdateConfig { cfg ->
                    val next = cfg.palette.toMutableList()
                    while (next.size <= idx) next.add("#FFFFFF")
                    next[idx] = newHex
                    cfg.copy(palette = next)
                }
            }
        }
    }
}

@Composable
private fun EmblemCategory(
    config: VisualizerConfig,
    onUpdateConfig: ((VisualizerConfig) -> VisualizerConfig) -> Unit,
    onPickEmblemImage: () -> Unit,
    onClearEmblemImage: () -> Unit,
) {
    CollapsibleSection("Center Emblem Style", initiallyExpanded = true) {
        SegmentedPills(
            options = EmblemStyle.entries.map { it to it.label },
            selected = config.emblemStyle,
            columns = 3,
            onSelect = { style -> onUpdateConfig { it.copy(emblemStyle = style) } }
        )
        StudioToggle("Display Music Artwork", config.showMusicArtwork) { v ->
            onUpdateConfig { it.copy(showMusicArtwork = v) }
        }
        StudioToggle("Circular Artwork Crop", config.emblemCircularCrop) { v ->
            onUpdateConfig { it.copy(emblemCircularCrop = v) }
        }
        StudioToggle("Emblem Glow Border", config.emblemGlowBorder) { v ->
            onUpdateConfig { it.copy(emblemGlowBorder = v) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onPickEmblemImage,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF06B6D4).copy(alpha = 0.25f))
            ) {
                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF22D3EE))
                Text(" Pick Logo", fontSize = 11.sp, color = Color.White)
            }
            Button(
                onClick = onClearEmblemImage,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.08f))
            ) {
                Text("Reset", fontSize = 11.sp, color = Color.White)
            }
        }
    }
}

@Composable
private fun ParticlesCategory(
    config: VisualizerConfig,
    onUpdateConfig: ((VisualizerConfig) -> VisualizerConfig) -> Unit,
) {
    CollapsibleSection("Emitter & Shape", initiallyExpanded = true) {
        SegmentedPills(
            options = ParticleEmitter.entries.map { it to it.label },
            selected = config.particleEmitter,
            columns = 3,
            onSelect = { e -> onUpdateConfig { it.copy(particleEmitter = e) } }
        )
        SegmentedPills(
            options = ParticleShape.entries.map { it to it.label },
            selected = config.particleShape,
            columns = 3,
            onSelect = { s -> onUpdateConfig { it.copy(particleShape = s) } }
        )
        SegmentedPills(
            options = ParticleColorMode.entries.map { it to it.label },
            selected = config.particleColorMode,
            columns = 2,
            onSelect = { c -> onUpdateConfig { it.copy(particleColorMode = c) } }
        )
        if (config.particleColorMode == ParticleColorMode.DUAL) {
            ColorPickerRow("Dual Color A", config.particleDualA) { hex ->
                onUpdateConfig { it.copy(particleDualA = hex) }
            }
            ColorPickerRow("Dual Color B", config.particleDualB) { hex ->
                onUpdateConfig { it.copy(particleDualB = hex) }
            }
        }
    }

    CollapsibleSection("Density, Size & Trails", initiallyExpanded = false) {
        StudioSlider("Particle Count", config.particleCount.toFloat(), 0f, 1500f, 20f, decimals = 0) { v ->
            onUpdateConfig { it.copy(particleCount = v.toInt()) }
        }
        StudioSlider("Min Size", config.particleSizeMin, 1f, 12f, 0.5f, decimals = 1) { v ->
            onUpdateConfig { it.copy(particleSizeMin = v) }
        }
        StudioSlider("Max Size", config.particleSizeMax, 2f, 28f, 0.5f, decimals = 1) { v ->
            onUpdateConfig { it.copy(particleSizeMax = v) }
        }
        StudioSlider("Opacity", config.particleOpacity, 0.1f, 1.0f, 0.05f) { v ->
            onUpdateConfig { it.copy(particleOpacity = v) }
        }
        StudioSlider("Motion Trail", config.particleTrail, 0.0f, 0.9f, 0.02f) { v ->
            onUpdateConfig { it.copy(particleTrail = v) }
        }
    }

    CollapsibleSection("Physics & Beat Response", initiallyExpanded = false) {
        StudioSlider("Base Speed", config.particleBaseSpeed, 0.1f, 3.0f, 0.05f) { v ->
            onUpdateConfig { it.copy(particleBaseSpeed = v) }
        }
        StudioSlider("Bass Surge", config.particleBassSurge, 0.0f, 5.0f, 0.1f, decimals = 1) { v ->
            onUpdateConfig { it.copy(particleBassSurge = v) }
        }
        StudioSlider("Gravity X", config.particleGravityX, -1.5f, 1.5f, 0.05f) { v ->
            onUpdateConfig { it.copy(particleGravityX = v) }
        }
        StudioSlider("Gravity Y", config.particleGravityY, -1.5f, 1.5f, 0.05f) { v ->
            onUpdateConfig { it.copy(particleGravityY = v) }
        }
        StudioSlider("Turbulence", config.particleTurbulence, 0.0f, 2.0f, 0.05f) { v ->
            onUpdateConfig { it.copy(particleTurbulence = v) }
        }
        StudioSlider("Air Drag", config.particleDrag, 0.90f, 1.00f, 0.005f) { v ->
            onUpdateConfig { it.copy(particleDrag = v) }
        }
        StudioSlider("Spin", config.particleSpin, -2.0f, 2.0f, 0.05f) { v ->
            onUpdateConfig { it.copy(particleSpin = v) }
        }
        StudioSlider("Lifespan", config.particleLifespan, 0.5f, 6.0f, 0.1f, unit = "s", decimals = 1) { v ->
            onUpdateConfig { it.copy(particleLifespan = v) }
        }
        StudioToggle("Bass Size Pulse", config.particleBassSizePulse) { v ->
            onUpdateConfig { it.copy(particleBassSizePulse = v) }
        }
        StudioToggle("Beat Flash", config.particleBeatFlash) { v ->
            onUpdateConfig { it.copy(particleBeatFlash = v) }
        }
    }
}

@Composable
private fun BackgroundCategory(
    config: VisualizerConfig,
    animatedArtworkStatus: com.chrono.artwork.AnimatedArtworkStatus,
    onUpdateConfig: ((VisualizerConfig) -> VisualizerConfig) -> Unit,
    onPickBackdropImage: () -> Unit,
    onPickLoopVideo: () -> Unit,
    onFetchAnimatedArtworkForTrack: () -> Unit,
    onFetchAnimatedArtworkByInput: (String) -> Unit,
) {
    var artworkQuery by remember { mutableStateOf("") }

    CollapsibleSection("Procedural, Image & Loop Video", initiallyExpanded = true) {
        SegmentedPills(
            options = BackdropType.entries.filter { it != BackdropType.CUSTOM }.map { it to it.label },
            selected = config.bgType,
            columns = 2,
            onSelect = { b -> onUpdateConfig { it.copy(bgType = b) } }
        )
        StudioToggle("Use Music Artwork as Backdrop", config.artworkAsBackdrop) { v ->
            onUpdateConfig { it.copy(artworkAsBackdrop = v) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Button(
                onClick = onPickBackdropImage,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF06B6D4).copy(alpha = 0.25f))
            ) {
                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color(0xFF22D3EE))
                Text(" Image", fontSize = 11.sp, color = Color.White)
            }
            Button(
                onClick = onPickLoopVideo,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD946EF).copy(alpha = 0.25f))
            ) {
                Text("Pick Loop Video", fontSize = 11.sp, color = Color.White)
            }
        }
    }

    CollapsibleSection("Apple Music Animated Artwork", initiallyExpanded = true) {
        StudioToggle("Auto-Fetch for Playing Track", config.autoFetchAnimatedArtwork) { v ->
            onUpdateConfig { it.copy(autoFetchAnimatedArtwork = v) }
        }
        Button(
            onClick = onFetchAnimatedArtworkForTrack,
            enabled = !animatedArtworkStatus.isFetching,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF06B6D4).copy(alpha = 0.25f))
        ) {
            Text(
                text = if (animatedArtworkStatus.isFetching) "Fetching..." else "Fetch for Current Track",
                fontSize = 11.sp,
                color = Color.White
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = artworkQuery,
                onValueChange = { artworkQuery = it },
                placeholder = { Text("Album name or Apple Music URL", fontSize = 11.sp, color = Color(0xFF64748B)) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF22D3EE),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.14f)
                )
            )
            Button(
                onClick = { onFetchAnimatedArtworkByInput(artworkQuery) },
                enabled = !animatedArtworkStatus.isFetching && artworkQuery.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF06B6D4))
            ) {
                Text("Go", fontSize = 11.sp)
            }
        }
        animatedArtworkStatus.message?.let { msg ->
            Text(msg, fontSize = 10.sp, color = Color(0xFF22D3EE))
        }
        animatedArtworkStatus.error?.let { err ->
            Text(err, fontSize = 10.sp, color = Color(0xFFF43F5E))
        }
    }

    CollapsibleSection("Image Sizing & Free Transform", initiallyExpanded = config.bgType == BackdropType.CUSTOM || config.artworkAsBackdrop) {
        SegmentedPills(
            options = BackdropScaleMode.entries.map { it to it.label },
            selected = config.bgScaleMode,
            columns = 2,
            onSelect = { mode -> onUpdateConfig { it.copy(bgScaleMode = mode) } }
        )
        if (config.bgScaleMode == BackdropScaleMode.CUSTOM) {
            Text(
                text = "Tip: Drag or pinch directly on the canvas to pan & zoom.",
                fontSize = 10.sp,
                color = Color(0xFF22D3EE)
            )
            StudioSlider("Offset X", config.bgOffsetX, -1.5f, 1.5f, 0.02f) { v ->
                onUpdateConfig { it.copy(bgOffsetX = v) }
            }
            StudioSlider("Offset Y", config.bgOffsetY, -1.5f, 1.5f, 0.02f) { v ->
                onUpdateConfig { it.copy(bgOffsetY = v) }
            }
            StudioSlider("Scale X (Free Aspect)", config.bgCustomScaleX, 0.2f, 4.0f, 0.02f, unit = "x") { v ->
                onUpdateConfig { it.copy(bgCustomScaleX = v) }
            }
            StudioSlider("Scale Y (Free Aspect)", config.bgCustomScaleY, 0.2f, 4.0f, 0.02f, unit = "x") { v ->
                onUpdateConfig { it.copy(bgCustomScaleY = v) }
            }
            Button(
                onClick = {
                    onUpdateConfig {
                        it.copy(bgOffsetX = 0f, bgOffsetY = 0f, bgCustomScaleX = 1f, bgCustomScaleY = 1f)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.08f))
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
                Text(" Reset Custom Transform", fontSize = 11.sp, color = Color.White)
            }
        }
    }

    CollapsibleSection("Backdrop Warp & Mirror Mode", initiallyExpanded = true) {
        SegmentedPills(
            options = BackdropEffectMode.entries.map { it to it.label },
            selected = config.bgEffectMode,
            columns = 3,
            onSelect = { mode ->
                onUpdateConfig {
                    it.copy(
                        bgEffectMode = mode,
                        bgMirror = mode != BackdropEffectMode.NONE
                    )
                }
            }
        )
    }

    CollapsibleSection("Backdrop FX & Render Scale", initiallyExpanded = true) {
        SegmentedPills(
            options = RenderScale.entries.map { it to it.label },
            selected = config.renderScale,
            columns = 2,
            onSelect = { s -> onUpdateConfig { it.copy(renderScale = s) } }
        )
        StudioSlider("Background Blur", config.bgBlur, 0f, 20f, 0.5f, unit = "px", decimals = 1) { v ->
            onUpdateConfig { it.copy(bgBlur = v) }
        }
        StudioSlider("Cinematic Vignette", config.bgVignette, 0f, 1.0f, 0.02f) { v ->
            onUpdateConfig { it.copy(bgVignette = v) }
        }
        StudioSlider("Bass Zoom Pulse", config.bgBassZoom, 0f, 1.5f, 0.05f) { v ->
            onUpdateConfig { it.copy(bgBassZoom = v) }
        }
        StudioSlider("Bass Brightness Flash", config.bgBassFlash, 0f, 1.0f, 0.05f) { v ->
            onUpdateConfig { it.copy(bgBassFlash = v) }
        }
    }

    CollapsibleSection("Video Recording", initiallyExpanded = false) {
        SegmentedPills(
            options = listOf(
                "Landscape 1080p" to "Landscape 1080p",
                "Landscape 720p" to "Landscape 720p",
                "Portrait 1080p" to "Portrait 1080p",
                "Portrait 720p" to "Portrait 720p"
            ).map { it.first to it.second },
            selected = when {
                config.videoRecording.orientation == VideoOrientation.LANDSCAPE -> {
                    if (config.videoRecording.resolutionWidth >= 1080) "Landscape 1080p" else "Landscape 720p"
                }
                else -> {
                    if (config.videoRecording.resolutionWidth >= 1080) "Portrait 1080p" else "Portrait 720p"
                }
            },
            columns = 2,
            onSelect = { option -> onUpdateConfig { cfg ->
                val newOrientation = when (option) {
                    "Landscape 1080p" -> VideoOrientation.LANDSCAPE
                    "Landscape 720p" -> VideoOrientation.LANDSCAPE
                    "Portrait 1080p" -> VideoOrientation.PORTRAIT
                    "Portrait 720p" -> VideoOrientation.PORTRAIT
                    else -> cfg.videoRecording.orientation
                }
                cfg.copy(videoRecording = cfg.videoRecording.copy(orientation = newOrientation))
            } }
        )

        StudioToggle("Enable Video Recording", config.videoRecording.isRecording) { v ->
            onUpdateConfig { cfg ->
                val newCfg = cfg.copy(videoRecording = cfg.videoRecording.copy(isRecording = v))
                if (v) {
                    // TODO: Initialize video recorder
                }
                newCfg
            }
        }

        if (config.videoRecording.isRecording) {
            StudioSlider("Resolution Width", config.videoRecording.resolutionWidth.width, 480, 1920, 100) { v ->
                onUpdateConfig { it.copy(videoRecording = it.videoRecording.copy(resolutionWidth = v)) }
            }
            StudioSlider("Resolution Height", config.videoRecording.resolutionHeight.height, 270, 1080, 100) { v ->
                onUpdateConfig { it.copy(videoRecording = it.videoRecording.copy(resolutionHeight = v)) }
            }
            StudioSlider("Frame Rate", config.videoRecording.frameRate.toFloat(), 10f, 60f, 5f, decimals = 0) { v ->
                onUpdateConfig { it.copy(videoRecording = it.videoRecording.copy(frameRate = v.toInt())) }
            }
            StudioSlider("Max Duration (s)", config.videoRecording.maxDurationMs / 1000, 10, 300, 10) { v ->
                onUpdateConfig { it.copy(videoRecording = it.videoRecording.copy(maxDurationMs = v.toLong() * 1000)) }
            }
        }
    }
}

@Composable
private fun ModulationCategory(
    config: VisualizerConfig,
    onUpdateConfig: ((VisualizerConfig) -> VisualizerConfig) -> Unit,
) {
    CollapsibleSection("Modulation Matrix (${config.modulationRoutes.size} Routes)", initiallyExpanded = true) {
        Text(
            text = "Route live audio features or LFOs to any visual parameter.",
            fontSize = 11.sp,
            color = Color(0xFF94A3B8)
        )
        Button(
            onClick = {
                onUpdateConfig { cfg ->
                    val nextId = "route-${cfg.modulationRoutes.size + 1}"
                    cfg.copy(
                        modulationRoutes = cfg.modulationRoutes + ModulationRoute(
                            id = nextId,
                            source = ModSource.BASS,
                            target = ModTarget.AMPLITUDE,
                            curve = ModCurve.LINEAR,
                            amount = 0.35f
                        )
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF06B6D4).copy(alpha = 0.28f))
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF22D3EE))
            Text(" Add Modulation Route", fontSize = 11.sp, color = Color.White)
        }

        config.modulationRoutes.forEachIndexed { idx, route ->
            CollapsibleSection("${route.source.label} -> ${route.target.label}", initiallyExpanded = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Route #${idx + 1}", fontSize = 11.sp, color = Color(0xFF94A3B8))
                    IconButton(
                        onClick = {
                            onUpdateConfig { cfg ->
                                cfg.copy(modulationRoutes = cfg.modulationRoutes.filterIndexed { i, _ -> i != idx })
                            }
                        },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove route", tint = Color(0xFFF43F5E), modifier = Modifier.size(15.dp))
                    }
                }
                StudioToggle("Enabled", route.enabled) { v ->
                    onUpdateConfig { cfg ->
                        cfg.copy(modulationRoutes = cfg.modulationRoutes.mapIndexed { i, r -> if (i == idx) r.copy(enabled = v) else r })
                    }
                }
                SectionTitle("Source")
                SegmentedPills(
                    options = ModSource.entries.map { it to it.label },
                    selected = route.source,
                    columns = 3,
                    onSelect = { s ->
                        onUpdateConfig { cfg ->
                            cfg.copy(modulationRoutes = cfg.modulationRoutes.mapIndexed { i, r -> if (i == idx) r.copy(source = s) else r })
                        }
                    }
                )
                SectionTitle("Target")
                SegmentedPills(
                    options = ModTarget.entries.map { it to it.label },
                    selected = route.target,
                    columns = 2,
                    onSelect = { t ->
                        onUpdateConfig { cfg ->
                            cfg.copy(modulationRoutes = cfg.modulationRoutes.mapIndexed { i, r -> if (i == idx) r.copy(target = t) else r })
                        }
                    }
                )
                SectionTitle("Curve")
                SegmentedPills(
                    options = ModCurve.entries.map { it to it.label },
                    selected = route.curve,
                    columns = 4,
                    onSelect = { c ->
                        onUpdateConfig { cfg ->
                            cfg.copy(modulationRoutes = cfg.modulationRoutes.mapIndexed { i, r -> if (i == idx) r.copy(curve = c) else r })
                        }
                    }
                )
                StudioSlider("Amount", route.amount, -1.5f, 1.5f, 0.05f) { v ->
                    onUpdateConfig { cfg ->
                        cfg.copy(modulationRoutes = cfg.modulationRoutes.mapIndexed { i, r -> if (i == idx) r.copy(amount = v) else r })
                    }
                }
                StudioToggle("Invert Source", route.invert) { v ->
                    onUpdateConfig { cfg ->
                        cfg.copy(modulationRoutes = cfg.modulationRoutes.mapIndexed { i, r -> if (i == idx) r.copy(invert = v) else r })
                    }
                }
            }
        }
    }
}

@Composable
private fun SafetyCategory(
    config: VisualizerConfig,
    onUpdateConfig: ((VisualizerConfig) -> VisualizerConfig) -> Unit,
) {
    CollapsibleSection("Photosensitivity & Motion Safety", initiallyExpanded = true) {
        Text(
            text = "Flash limiter caps shockwaves and luminance flashes to <= 3 Hz. Reduce Motion disables shake, auto-rotation, and trails.",
            fontSize = 11.sp,
            color = Color(0xFF94A3B8)
        )
        StudioToggle("Photosensitivity Flash Limiter", config.safetyLimiterEnabled) { v ->
            onUpdateConfig { it.copy(safetyLimiterEnabled = v) }
        }
        StudioToggle("Reduce Motion", config.reduceMotion) { v ->
            onUpdateConfig { it.copy(reduceMotion = v) }
        }
    }
}

@Composable
private fun PlayerControlsCategory(
    theme: PlayerControlsTheme,
    onUpdateTheme: ((PlayerControlsTheme) -> PlayerControlsTheme) -> Unit,
    onResetTheme: () -> Unit,
) {
    CollapsibleSection("Player Controls Colors", initiallyExpanded = true) {
        Text(
            text = "Backgrounds and button containers are transparent by default. Customize any color below.",
            fontSize = 11.sp,
            color = Color(0xFF94A3B8)
        )
        ColorPickerRow("Foreground / Text", theme.foregroundColor, allowTransparent = false) { hex ->
            onUpdateTheme { it.copy(foregroundColor = hex) }
        }
        ColorPickerRow("Icon Color", theme.iconColor, allowTransparent = false) { hex ->
            onUpdateTheme { it.copy(iconColor = hex) }
        }
        ColorPickerRow("Accent / Active Color", theme.accentColor, allowTransparent = false) { hex ->
            onUpdateTheme { it.copy(accentColor = hex) }
        }
        ColorPickerRow("Controls Background", theme.backgroundColor, allowTransparent = true) { hex ->
            onUpdateTheme { it.copy(backgroundColor = hex) }
        }
        ColorPickerRow("Button Container Color", theme.buttonContainerColor, allowTransparent = true) { hex ->
            onUpdateTheme { it.copy(buttonContainerColor = hex) }
        }
        Button(
            onClick = onResetTheme,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.08f))
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.White)
            Text(" Reset to Transparent Defaults", fontSize = 11.sp, color = Color.White)
        }
    }
}
