package com.kupymusic.eq

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Service runs regardless; permission only controls notification visibility on Android 13+ */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        KupyAudioEngine.init(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        KupyEqService.start(this)

        setContent {
            val scheme = darkColorScheme(
                primary = Color(0xFF4CC9F0),
                onPrimary = Color(0xFF04141D),
                secondary = Color(0xFF1F2B38),
                onSecondary = Color(0xFFE6EEF6),
                background = Color(0xFF0D1117),
                surface = Color(0xFF161C24),
                onBackground = Color(0xFFE6EEF6),
                onSurface = Color(0xFFE6EEF6),
                onSurfaceVariant = Color(0xFF93A4B8),
                outline = Color(0xFF2B3544)
            )
            MaterialTheme(colorScheme = scheme) {
                KupyEqScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun KupyEqScreen() {
    val state by KupyAudioEngine.state.collectAsState()
    val bandListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "kupy music",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "31-Band System EQ · ${state.attachedPackage}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = state.eqEnabled,
                    onCheckedChange = { KupyAudioEngine.setEqEnabled(it) }
                )
            }

            // Session Status Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = state.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = state.globalMixMode,
                        onClick = { KupyAudioEngine.setGlobalMixMode(true) },
                        label = { Text("Global Mix (0)") }
                    )
                    state.activeSessions.forEach { (sid, pkg) ->
                        val shortName = pkg.substringAfterLast('.')
                        FilterChip(
                            selected = !state.globalMixMode && state.attachedSessionId == sid,
                            onClick = { KupyAudioEngine.attachManualSession(sid) },
                            label = { Text("$shortName ($sid)") }
                        )
                    }
                }
            }

            // EQ Curve Visualizer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 14.dp)
            ) {
                EqCurveCanvas(
                    gains = state.gainsDb,
                    enabled = state.eqEnabled,
                    lineColor = MaterialTheme.colorScheme.primary,
                    gridColor = MaterialTheme.colorScheme.outline
                )
                Text(
                    text = if (state.eqEnabled) "Preset: ${state.activePreset}" else "EQ ปิด (Bypass)",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }

            // Preset Chips + Save/Reset
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("พรีเซ็ต", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { showSaveDialog = true }) { Text("บันทึก") }
                    TextButton(onClick = { KupyAudioEngine.resetAll() }) { Text("รีเซ็ต") }
                }
            }

            val allPresetNames = remember(state.customPresets) {
                EqPresets.BUILT_IN.keys.toList() + state.customPresets.keys.toList()
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                allPresetNames.forEach { name ->
                    val isCustom = state.customPresets.containsKey(name)
                    FilterChip(
                        selected = state.activePreset == name,
                        onClick = { KupyAudioEngine.applyPreset(name) },
                        label = { Text(if (isCustom) "★ $name" else name) }
                    )
                }
            }

            // Quick Band Jump Buttons
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("ไปย่าน:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                AssistChip(
                    onClick = { scope.launch { bandListState.animateScrollToItem(0) } },
                    label = { Text("ต่ำ 20–160") }
                )
                AssistChip(
                    onClick = { scope.launch { bandListState.animateScrollToItem(10) } },
                    label = { Text("กลาง 200–2k") }
                )
                AssistChip(
                    onClick = { scope.launch { bandListState.animateScrollToItem(21) } },
                    label = { Text("แหลม 2.5k–20k") }
                )
            }

            // 31-Band Vertical Faders
            LazyRow(
                state = bandListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                    .padding(vertical = 12.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(EqPresets.FREQUENCIES.indices.toList()) { idx ->
                    val gain = state.gainsDb[idx]
                    Column(
                        modifier = Modifier
                            .width(46.dp)
                            .combinedClickable(
                                onClick = {},
                                onDoubleClick = { KupyAudioEngine.setBandGain(idx, 0f) },
                                onLongClick = { KupyAudioEngine.setBandGain(idx, 0f) }
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = formatDb(gain),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        VerticalSlider(
                            value = gain,
                            enabled = state.eqEnabled,
                            onValueChange = { KupyAudioEngine.setBandGain(idx, (it * 2f).roundToInt() / 2f) }
                        )
                        Text(
                            text = EqPresets.LABELS[idx],
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            // Preamp / Bass Boost / Limiter Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Preamp (ก่อนเข้า EQ)", style = MaterialTheme.typography.bodyMedium)
                    Text("${formatDb(state.preampDb)} dB", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
                Slider(
                    value = state.preampDb,
                    onValueChange = { KupyAudioEngine.setPreampDb((it * 2f).roundToInt() / 2f) },
                    valueRange = -12f..12f,
                    enabled = state.eqEnabled
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Bass Boost", style = MaterialTheme.typography.bodyMedium)
                    Text("${state.bassBoostPercent}%", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
                Slider(
                    value = state.bassBoostPercent.toFloat(),
                    onValueChange = { KupyAudioEngine.setBassBoostPercent(it.roundToInt()) },
                    valueRange = 0f..100f,
                    enabled = state.eqEnabled
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("กันเสียงแตก (Limiter)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "ป้องกันเสียงคลิปเมื่อเร่งหลายย่านความถี่",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.limiterEnabled,
                        onCheckedChange = { KupyAudioEngine.setLimiterEnabled(it) }
                    )
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("บันทึก Preset") },
            text = {
                OutlinedTextField(
                    value = presetNameInput,
                    onValueChange = { presetNameInput = it },
                    label = { Text("ชื่อ Preset (เช่น หูฟังโปรด)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    KupyAudioEngine.saveCustomPreset(presetNameInput)
                    presetNameInput = ""
                    showSaveDialog = false
                }) { Text("บันทึก") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("ยกเลิก") }
            }
        )
    }
}

@Composable
private fun VerticalSlider(
    value: Float,
    enabled: Boolean,
    onValueChange: (Float) -> Unit
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = -12f..12f,
        enabled = enabled,
        modifier = Modifier
            .graphicsLayer {
                rotationZ = -90f
                transformOrigin = TransformOrigin(0.5f, 0.5f)
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = constraints.minHeight,
                        maxWidth = constraints.maxHeight,
                        minHeight = constraints.minWidth,
                        maxHeight = constraints.maxWidth
                    )
                )
                layout(placeable.height, placeable.width) {
                    placeable.place(
                        x = -(placeable.width - placeable.height) / 2,
                        y = (placeable.width - placeable.height) / 2
                    )
                }
            }
            .width(176.dp)
            .height(40.dp)
    )
}

@Composable
private fun EqCurveCanvas(
    gains: List<Float>,
    enabled: Boolean,
    lineColor: Color,
    gridColor: Color
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val zeroY = h / 2f

        // Horizontal grid lines (+12, +6, 0, -6, -12 dB)
        listOf(12f, 6f, 0f, -6f, -12f).forEach { db ->
            val y = ((12f - db) / 24f) * h
            drawLine(
                color = gridColor.copy(alpha = if (db == 0f) 0.9f else 0.35f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = if (db == 0f) 2f else 1f
            )
        }

        if (gains.isEmpty()) return@Canvas
        val path = Path()
        val points = gains.mapIndexed { idx, db ->
            val x = (idx.toFloat() / (gains.size - 1).coerceAtLeast(1)) * w
            val effective = if (enabled) db else 0f
            val y = ((12f - effective.coerceIn(-12f, 12f)) / 24f) * h
            Offset(x, y)
        }
        path.moveTo(points.first().x, points.first().y)
        for (i in 0 until points.lastIndex) {
            val midX = (points[i].x + points[i + 1].x) / 2f
            path.cubicTo(midX, points[i].y, midX, points[i + 1].y, points[i + 1].x, points[i + 1].y)
        }

        drawPath(
            path = path,
            color = if (enabled) lineColor else lineColor.copy(alpha = 0.45f),
            style = Stroke(
                width = 4f,
                pathEffect = if (enabled) null else PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
            )
        )
    }
}

private fun formatDb(value: Float): String {
    val rounded = (value * 10f).roundToInt() / 10f
    if (abs(rounded) < 0.05f) return "0"
    val sign = if (rounded > 0f) "+" else ""
    return if (rounded % 1f == 0f) "$sign${rounded.toInt()}" else "$sign$rounded"
}
