package com.mineradio.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mineradio.android.data.VisualColorMode
import com.mineradio.android.data.VisualFxSettings
import com.mineradio.android.data.VisualPreset
import com.mineradio.android.data.VisualQuality

private val Accent = Color(0xFF00F5D4)
private val PanelBg = Color(0xF80A0E14)
private val CardBg = Color(0x22FFFFFF)
private val CardActiveBg = Color(0x2200F5D4)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisualConsolePanel(
    settings: VisualFxSettings,
    onClose: () -> Unit,
    onPreset: (VisualPreset) -> Unit,
    onQuality: (VisualQuality) -> Unit,
    onColorMode: (VisualColorMode) -> Unit,
    onToggleParticles: () -> Unit,
    onToggleBloom: () -> Unit,
    onToggleLyricGlow: () -> Unit,
    onToggleCinema: () -> Unit,
    onToggleEdge: () -> Unit,
    onToggleCameraGesture: () -> Unit,
    onIntensity: (Float) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = PanelBg,
        shadowElevation = 12.dp,
    ) {
        Column {
            // Drawer handle — tap to dismiss (same pattern as queue drawer).
            Box(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClose)
                    .padding(top = 10.dp, bottom = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.28f)),
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onClose,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = Accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(2.dp))
                    Text("返回", color = Accent, fontWeight = FontWeight.SemiBold)
                }
                Icon(Icons.Rounded.Palette, contentDescription = null, tint = Accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f)) {
                    Text("视觉控制台", color = Color.White, fontWeight = FontWeight.Bold)
                    Text(
                        "预设 / 特效 / 性能 · 侧滑也可返回",
                        color = Color.White.copy(alpha = 0.5f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                TextButton(onClick = onReset) {
                    Text("重置", color = Accent)
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "收起视觉控制台")
                }
            }

            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SectionLabel("视觉预设")
                val presets = VisualPreset.entries
                for (rowStart in presets.indices step 2) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PresetCard(
                            preset = presets[rowStart],
                            active = settings.preset == presets[rowStart],
                            onClick = { onPreset(presets[rowStart]) },
                            modifier = Modifier.weight(1f),
                        )
                        if (rowStart + 1 < presets.size) {
                            PresetCard(
                                preset = presets[rowStart + 1],
                                active = settings.preset == presets[rowStart + 1],
                                onClick = { onPreset(presets[rowStart + 1]) },
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }

                SectionLabel("主题色")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VisualColorMode.entries.forEach { mode ->
                        Chip(
                            label = mode.displayName,
                            active = settings.colorMode == mode,
                            onClick = { onColorMode(mode) },
                        )
                    }
                }

                SectionLabel("舞台特效")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FxToggle("氛围粒子", settings.particlesEnabled, onToggleParticles)
                    FxToggle("歌词溢光", settings.lyricGlowEnabled, onToggleLyricGlow)
                    FxToggle("高光 Bloom", settings.bloomEnabled, onToggleBloom)
                    FxToggle("电影镜头", settings.cinemaShake, onToggleCinema)
                    FxToggle("边缘高光", settings.edgeHighlight, onToggleEdge)
                    FxToggle("摄像头手势", settings.cameraGesture, onToggleCameraGesture)
                }

                if (settings.cameraGesture) {
                    Text(
                        "竖屏 · 前置镜头：手掌推开点阵 · 握拳收束 · 捏合旋转。手在镜头前移动即可联动封面。",
                        color = Color.White.copy(alpha = 0.48f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }

                SectionLabel("强度 ${"%.0f".format(settings.clampedIntensity * 100)}%")
                Slider(
                    value = settings.clampedIntensity,
                    onValueChange = onIntensity,
                    valueRange = 0.3f..1.2f,
                    modifier = Modifier.fillMaxWidth(),
                )

                SectionLabel("性能档位（优先流畅）")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VisualQuality.entries.forEach { q ->
                        Chip(
                            label = "${q.displayName} · ${q.coverGrid}²",
                            active = settings.quality == q,
                            onClick = { onQuality(q) },
                        )
                    }
                }

                Text(
                    "调节会立刻作用在背后舞台。关闭后播放台恢复。",
                    color = Color.White.copy(alpha = 0.38f),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        color = Color.White.copy(alpha = 0.62f),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun PresetCard(
    preset: VisualPreset,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) CardActiveBg else CardBg)
            .border(
                width = 1.dp,
                color = if (active) Accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            preset.displayName,
            color = if (active) Color.White else Color.White.copy(alpha = 0.9f),
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            preset.description,
            color = Color.White.copy(alpha = 0.48f),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun Chip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        color = if (active) Accent else Color.White.copy(alpha = 0.78f),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) CardActiveBg else CardBg)
            .border(
                1.dp,
                if (active) Accent.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.08f),
                RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun FxToggle(
    label: String,
    on: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (on) CardActiveBg else CardBg)
            .border(
                1.dp,
                if (on) Accent.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.08f),
                RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (on) Accent else Color.White.copy(alpha = 0.22f)),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            color = if (on) Accent else Color.White.copy(alpha = 0.78f),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}
