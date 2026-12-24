package me.magnum.melonds.foldds

import android.graphics.Color.TRANSPARENT
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Scaffold
import androidx.compose.material.Slider
import androidx.compose.material.SliderDefaults
import androidx.compose.material.Text
import androidx.compose.material.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dagger.hilt.android.AndroidEntryPoint
import me.magnum.melonds.R
import me.magnum.melonds.domain.model.Rect
import me.magnum.melonds.ui.theme.MelonTheme
import javax.inject.Inject

@AndroidEntryPoint
class ConsoleStyleActivity : AppCompatActivity() {

    @Inject
    lateinit var skinRepository: ConsoleSkinRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.light(TRANSPARENT, TRANSPARENT))
        super.onCreate(savedInstanceState)
        setContent {
            // Only changed from here. Collecting it from the repository would deliver each change late, while the sliders are already at the next one
            var skin by remember { mutableStateOf(skinRepository.skin.value) }
            MelonTheme {
                ConsoleStyleScreen(
                    skin = skin,
                    onSkinChange = {
                        skin = it
                        skinRepository.setSkin(it)
                    },
                    onBack = ::finish,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConsoleStyleScreen(skin: ConsoleSkin, onSkinChange: (ConsoleSkin) -> Unit, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.console_style)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                backgroundColor = MaterialTheme.colors.primary,
                contentColor = MaterialTheme.colors.onPrimary,
                windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
            )
        },
        backgroundColor = MaterialTheme.colors.surface,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    OpenConsolePreview(skin, Modifier.weight(1f))
                    LidPreview(skin, Modifier.weight(1f))
                }

                SectionTitle(stringResource(R.string.style_model))
                ChoiceRow(ConsoleModel.entries, skin.model, { it.displayName }) { onSkinChange(skin.copy(model = it)) }

                SectionTitle(stringResource(R.string.style_colors))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ConsoleColorPresets.forModel(skin.model).forEach { preset ->
                        PresetSwatch(
                            preset = preset,
                            isSelected = preset.lidColor == skin.lidColor && preset.interior == skin.interior,
                            onClick = { onSkinChange(skin.copy(lidColor = preset.lidColor, interior = preset.interior)) },
                        )
                    }
                }

                SectionTitle(stringResource(R.string.style_custom_color))
                CustomColorSliders(skin.lidColor) { onSkinChange(skin.copy(lidColor = it)) }

                SectionTitle(stringResource(R.string.style_interior))
                ChoiceRow(InteriorStyle.entries, skin.interior, { it.displayName }) { onSkinChange(skin.copy(interior = it)) }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.subtitle1, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun <T> ChoiceRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            val isSelected = option == selected
            val shape = RoundedCornerShape(24.dp)
            Text(
                text = label(option),
                color = if (isSelected) MaterialTheme.colors.onSecondary else MaterialTheme.colors.onSurface,
                modifier = Modifier
                    .clip(shape)
                    .background(if (isSelected) MaterialTheme.colors.secondary else Color.Transparent)
                    .border(1.dp, if (isSelected) MaterialTheme.colors.secondary else MaterialTheme.colors.onSurface.copy(alpha = 0.3f), shape)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(option) })
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun PresetSwatch(preset: ConsoleColorPreset, isSelected: Boolean, onClick: () -> Unit) {
    // Lid color outside, interior color inside
    val interior = ConsoleSkin(ConsoleModel.LITE, preset.lidColor, preset.interior).bodyColor
    Box(
        modifier = Modifier
            .size(56.dp)
            .border(if (isSelected) 3.dp else 1.dp, if (isSelected) MaterialTheme.colors.secondary else MaterialTheme.colors.onSurface.copy(alpha = 0.3f), CircleShape)
            .padding(5.dp)
            .clip(CircleShape)
            .background(Color(preset.lidColor))
            .semantics { contentDescription = preset.name }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(18.dp).clip(CircleShape).background(Color(interior)))
    }
}

@Composable
private fun CustomColorSliders(color: Int, onColorChange: (Int) -> Unit) {
    // The sliders own their position. Deriving it from the color would lose the hue of greys, and the thumb would jump
    var hsv by remember { mutableStateOf(color.toHsv()) }
    if (hsv.toColor() != color) {
        hsv = color.toHsv()
    }

    fun update(index: Int, value: Float) {
        hsv = hsv.copyOf().also { it[index] = value }
        onColorChange(hsv.toColor())
    }

    Column {
        ColorSlider(stringResource(R.string.style_hue), hsv[0], 0f..360f, Color.hsv(hsv[0].coerceIn(0f, 360f), 1f, 1f)) { update(0, it) }
        ColorSlider(stringResource(R.string.style_saturation), hsv[1], 0f..1f, Color(color)) { update(1, it) }
        ColorSlider(stringResource(R.string.style_brightness), hsv[2], 0f..1f, Color(color)) { update(2, it) }
    }
}

private fun Int.toHsv() = FloatArray(3).also { android.graphics.Color.colorToHSV(this, it) }
private fun FloatArray.toColor() = android.graphics.Color.HSVToColor(this)

@Composable
private fun ColorSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, color: Color, onValueChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(0.28f), style = MaterialTheme.typography.body2)
        Slider(
            modifier = Modifier.weight(0.72f).semantics { contentDescription = label },
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color),
        )
    }
}

@Composable
private fun OpenConsolePreview(skin: ConsoleSkin, modifier: Modifier = Modifier) {
    val geometry = remember(skin.model) { ConsoleGeometry.compute(PREVIEW_WIDTH, PREVIEW_HEIGHT, PREVIEW_HEIGHT / 2, skin.model) }
    val painter = remember(skin) { ConsolePainter(skin) }
    Canvas(
        // The artwork erases the area of the screens. Without its own layer, it would erase the window too
        modifier.aspectRatio(PREVIEW_WIDTH / PREVIEW_HEIGHT.toFloat()).clip(RoundedCornerShape(10.dp)).background(Color(0xFF101318))
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    ) {
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val pen = CanvasPen(native)
            native.save()
            native.scale(size.width / PREVIEW_WIDTH, size.height / PREVIEW_HEIGHT)
            painter.drawInterior(pen, geometry)
            fun at(rect: Rect, block: (Float, Float) -> Unit) {
                native.save()
                native.translate(rect.x.toFloat(), rect.y.toFloat())
                block(rect.width.toFloat(), rect.height.toFloat())
                native.restore()
            }
            at(geometry.dpad) { w, _ -> painter.drawDpad(pen, w, emptySet()) }
            at(geometry.faceButtons) { w, _ -> painter.drawFaceButtons(pen, w, emptySet()) }
            at(geometry.shoulderL) { w, h -> painter.drawShoulder(pen, w, h, "L", false) }
            at(geometry.shoulderR) { w, h -> painter.drawShoulder(pen, w, h, "R", false) }
            at(geometry.start) { w, h -> painter.drawSmallButton(pen, w, h, "START", false) }
            at(geometry.select) { w, h -> painter.drawSmallButton(pen, w, h, "SELECT", false) }
            at(geometry.menu) { w, h -> painter.drawSmallButton(pen, w, h, "MENU", false) }
            at(geometry.fastForward) { w, h -> painter.drawSmallButton(pen, w, h, "FAST", false) }
            at(geometry.scanPassword) { w, h -> painter.drawSmallButton(pen, w, h, "CODE", false) }
            native.restore()
        }
    }
}

@Composable
private fun LidPreview(skin: ConsoleSkin, modifier: Modifier = Modifier) {
    val painter = remember(skin) { ConsolePainter(skin) }
    Canvas(modifier.aspectRatio(2364f / 1080f).clip(RoundedCornerShape(10.dp))) {
        drawIntoCanvas { painter.drawLid(CanvasPen(it.nativeCanvas), size.width, size.height, isHingeOnTop = true) }
    }
}

private const val PREVIEW_WIDTH = 2152
private const val PREVIEW_HEIGHT = 2076
