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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chrono.shared.InspectorTab
import com.chrono.visualizer.engine.VisualizerMath
import com.chrono.visualizer.model.BackdropType
import com.chrono.visualizer.model.BuiltinPresets
import com.chrono.visualizer.model.EmblemStyle
import com.chrono.visualizer.model.ParticleColorMode
import com.chrono.visualizer.model.ParticleEmitter
import com.chrono.visualizer.model.ParticleShape
import com.chrono.visualizer.model.RenderMode
import com.chrono.visualizer.model.RenderScale
import com.chrono.visualizer.model.SpatialRouting
import com.chrono.visualizer.model.VisualizerConfig

@Composable
fun StudioInspectorDrawer(
    visible: Boolean,
    activeTab: InspectorTab,
    config: VisualizerConfig,
    customPresets: List<VisualizerConfig>,
    selectedEqIdx: Int,
    fftMagnitudes: FloatArray?,
    onClose: () -> Unit,
    onSelectTab: (InspectorTab) -> Unit,
    onApplyPreset: (VisualizerConfig) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (String) -> Unit,
    onUpdateConfig: ((VisualizerConfig) -> VisualizerConfig) -> Unit,
    onSelectEqBand: (Int) -> Unit,
    onUpdateEqBand: (Int, (com.chrono.visualizer.model.ParametricEqBand) -> com.chrono.visualizer.model.ParametricEqBand) -> Unit,
    onResetFlatEq: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
        exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .width(340.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF070A14).copy(alpha = 0.90f))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
        ) {
            // Tab Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White.copy(alpha = 0.03f))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    InspectorTab.entries.forEach { tab ->
                        val isActive = tab == activeTab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isActive) Color(0xFF06B6D4).copy(alpha = 0.25f)
                                    else Color.Transparent
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isActive) Color(0xFF22D3EE).copy(alpha = 0.45f)
                                    else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectTab(tab) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tab.label,
                                fontSize = 10.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                color = if (isActive) Color.White else Color(0xFF94A3B8),
                                maxLines = 1
                            )
                        }
                    }
                }
                IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close Inspector", tint = Color(0xFF94A3B8), modifier = Modifier.size(16.dp))
                }
            }

            // Scrollable Tab Content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "InspectorTabTransition"
                ) { tab ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        when (tab) {
                            InspectorTab.PRESETS -> PresetsTabContent(
                                config = config,
                                customPresets = customPresets,
                                onApplyPreset = onApplyPreset,
                                onSaveCustomPreset = onSaveCustomPreset,
                                onDeleteCustomPreset = onDeleteCustomPreset
                            )
                            InspectorTab.LAYERS -> LayersTabContent(
                                config = config,
                                onUpdateConfig = onUpdateConfig
                            )
                            InspectorTab.IMPACT -> ImpactTabContent(
                                config = config,
                                selectedEqIdx = selectedEqIdx,
                                fftMagnitudes = fftMagnitudes,
                                onUpdateConfig = onUpdateConfig,
                                onSelectEqBand = onSelectEqBand,
                                onUpdateEqBand = onUpdateEqBand,
                                onResetFlatEq = onResetFlatEq
                            )
                            InspectorTab.PARTICLES -> ParticlesTabContent(
                                config = config,
                                onUpdateConfig = onUpdateConfig
                            )
                            InspectorTab.BACKDROP -> BackdropTabContent(
                                config = config,
                                onUpdateConfig = onUpdateConfig
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetsTabContent(
    config: VisualizerConfig,
    customPresets: List<VisualizerConfig>,
    onApplyPreset: (VisualizerConfig) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (String) -> Unit,
) {
    var search by remember { mutableStateOf("") }
    var newName by remember { mutableStateOf("") }

    val filtered = remember(search) {
        if (search.isBlank()) BuiltinPresets.all
        else BuiltinPresets.all.filter {
            it.name.contains(search, ignoreCase = true) || it.tag.contains(search, ignoreCase = true)
        }
    }

    SectionTitle("14 Studio Presets")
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
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (active) Color(0xFF06B6D4).copy(alpha = 0.22f)
                    else Color.White.copy(alpha = 0.04f)
                )
                .border(
                    width = 1.dp,
                    color = if (active) Color(0xFF22D3EE).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(14.dp)
                )
                .clickable { onApplyPreset(preset) }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(preset.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(preset.tag, fontSize = 10.sp, color = Color(0xFF94A3B8))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                preset.palette.take(4).forEach { hex ->
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(VisualizerMath.parseHexColor(hex))
                    )
                }
            }
        }
    }

    SectionTitle("Custom Presets")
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
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.05f))
                .clickable { onApplyPreset(preset) }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(preset.name, fontSize = 12.sp, color = Color.White, modifier = Modifier.weight(1f))
            IconButton(onClick = { onDeleteCustomPreset(preset.id) }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFF43F5E), modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun LayersTabContent(
    config: VisualizerConfig,
    onUpdateConfig: ((VisualizerConfig) -> VisualizerConfig) -> Unit,
) {
    SectionTitle("Spectrum Render Mode")
    SegmentedPills(
        options = RenderMode.entries.map { it to it.label },
        selected = config.renderMode,
        columns = 2,
        onSelect = { mode -> onUpdateConfig { it.copy(renderMode = mode) } }
    )

    SectionTitle("Surgical Amplitude & Arc")
    StudioSlider("Base Radius", config.baseRadiusPct, 0.12f, 0.40f, 0.01f, formatDisplay = { "${(it * 100).toInt()}%" }) { v ->
        onUpdateConfig { it.copy(baseRadiusPct = v) }
    }
    StudioSlider("Wave Amplitude", config.waveAmplitude, 0.10f, 3.00f, 0.02f) { v ->
        onUpdateConfig { it.copy(waveAmplitude = v) }
    }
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

    SectionTitle("Symmetry & Layer Stack")
    StudioSlider("Symmetry Folds", config.symmetry.toFloat(), 1f, 16f, 1f, decimals = 0) { v ->
        onUpdateConfig { it.copy(symmetry = v.toInt()) }
    }
    StudioToggle("Mirror Symmetry", config.mirrorSymmetry) { v ->
        onUpdateConfig { it.copy(mirrorSymmetry = v) }
    }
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

    SectionTitle("Center Emblem")
    SegmentedPills(
        options = EmblemStyle.entries.map { it to it.label },
        selected = config.emblemStyle,
        columns = 3,
        onSelect = { style -> onUpdateConfig { it.copy(emblemStyle = style) } }
    )
    StudioToggle("Circular Artwork Crop", config.emblemCircularCrop) { v ->
        onUpdateConfig { it.copy(emblemCircularCrop = v) }
    }
    StudioToggle("Emblem Glow Border", config.emblemGlowBorder) { v ->
        onUpdateConfig { it.copy(emblemGlowBorder = v) }
    }
}

@Composable
private fun ImpactTabContent(
    config: VisualizerConfig,
    selectedEqIdx: Int,
    fftMagnitudes: FloatArray?,
    onUpdateConfig: ((VisualizerConfig) -> VisualizerConfig) -> Unit,
    onSelectEqBand: (Int) -> Unit,
    onUpdateEqBand: (Int, (com.chrono.visualizer.model.ParametricEqBand) -> com.chrono.visualizer.model.ParametricEqBand) -> Unit,
    onResetFlatEq: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SectionTitle("5-Band Parametric EQ")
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
            Text("Flat", fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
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
                    .background(if (selected) VisualizerMath.parseHexColor(band.color, 0.25f) else Color.White.copy(alpha = 0.05f))
                    .border(
                        width = 1.dp,
                        color = if (selected) VisualizerMath.parseHexColor(band.color, 0.8f) else Color.White.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(10.dp)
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
        StudioToggle("${activeBand.label} Band Enabled", activeBand.enabled) { v ->
            onUpdateEqBand(selectedEqIdx) { it.copy(enabled = v) }
        }
        StudioSlider(
            label = "Frequency",
            value = VisualizerMath.hzToNormLog(activeBand.freq),
            min = 0f,
            max = 1f,
            step = 0.005f,
            formatDisplay = { VisualizerMath.formatHz(VisualizerMath.normLogToHz(it)) }
        ) { norm ->
            onUpdateEqBand(selectedEqIdx) { it.copy(freq = VisualizerMath.normLogToHz(norm)) }
        }
        StudioSlider("Gain", activeBand.gain, 0f, 3.0f, 0.02f, unit = "x") { v ->
            onUpdateEqBand(selectedEqIdx) { it.copy(gain = v) }
        }
        StudioSlider("Q Factor", activeBand.q, 0.4f, 4.0f, 0.05f) { v ->
            onUpdateEqBand(selectedEqIdx) { it.copy(q = v) }
        }
    }

    SectionTitle("Spatial Routing & Dynamics")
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

@Composable
private fun ParticlesTabContent(
    config: VisualizerConfig,
    onUpdateConfig: ((VisualizerConfig) -> VisualizerConfig) -> Unit,
) {
    SectionTitle("Emitter Mode")
    SegmentedPills(
        options = ParticleEmitter.entries.map { it to it.label },
        selected = config.particleEmitter,
        columns = 3,
        onSelect = { e -> onUpdateConfig { it.copy(particleEmitter = e) } }
    )

    SectionTitle("Particle Shape")
    SegmentedPills(
        options = ParticleShape.entries.map { it to it.label },
        selected = config.particleShape,
        columns = 3,
        onSelect = { s -> onUpdateConfig { it.copy(particleShape = s) } }
    )

    SectionTitle("Color Mode")
    SegmentedPills(
        options = ParticleColorMode.entries.map { it to it.label },
        selected = config.particleColorMode,
        columns = 2,
        onSelect = { c -> onUpdateConfig { it.copy(particleColorMode = c) } }
    )

    SectionTitle("Physics & Density")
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
    StudioSlider("Base Speed", config.particleBaseSpeed, 0.1f, 3.0f, 0.05f) { v ->
        onUpdateConfig { it.copy(particleBaseSpeed = v) }
    }
    StudioSlider("Bass Surge", config.particleBassSurge, 0.0f, 5.0f, 0.1f, decimals = 1) { v ->
        onUpdateConfig { it.copy(particleBassSurge = v) }
    }
    StudioSlider("Turbulence", config.particleTurbulence, 0.0f, 2.0f, 0.05f) { v ->
        onUpdateConfig { it.copy(particleTurbulence = v) }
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

@Composable
private fun BackdropTabContent(
    config: VisualizerConfig,
    onUpdateConfig: ((VisualizerConfig) -> VisualizerConfig) -> Unit,
) {
    SectionTitle("Procedural Backdrops")
    SegmentedPills(
        options = BackdropType.entries.filter { it != BackdropType.CUSTOM }.map { it to it.label },
        selected = config.bgType,
        columns = 2,
        onSelect = { b -> onUpdateConfig { it.copy(bgType = b) } }
    )

    SectionTitle("Render Resolution")
    SegmentedPills(
        options = RenderScale.entries.map { it to it.label },
        selected = config.renderScale,
        columns = 2,
        onSelect = { s -> onUpdateConfig { it.copy(renderScale = s) } }
    )

    SectionTitle("Reactive Backdrop FX")
    StudioToggle("Horizontal Mirror Kaleidoscope", config.bgMirror) { v ->
        onUpdateConfig { it.copy(bgMirror = v) }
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
