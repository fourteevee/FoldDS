package me.magnum.melonds.foldds.password

import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import me.magnum.melonds.R
import kotlin.math.roundToInt

private val panelColor = Color(0xE6202628)
private val gameBackground = Color(0xFF242424)
private val markColor = Color(0xFFB4552D)

@Composable
fun CameraOverlay(@StringRes hint: Int, canFixByHand: Boolean, onChoosePhoto: () -> Unit, onFixByHand: () -> Unit, onCancel: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 48.dp)) {
        Text(
            text = stringResource(hint),
            modifier = Modifier.align(Alignment.TopCenter).clip(RoundedCornerShape(20.dp)).background(panelColor).padding(horizontal = 20.dp, vertical = 10.dp),
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        // Has the shape of a password
        Box(Modifier.align(Alignment.Center).fillMaxWidth(0.8f).aspectRatio(3.6f).border(3.dp, MaterialTheme.colors.primary, RoundedCornerShape(12.dp)))
        Row(modifier = Modifier.align(Alignment.BottomCenter), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OverlayButton(R.string.cancel, isMain = false, onClick = onCancel)
            OverlayButton(R.string.password_choose_photo, isMain = !canFixByHand, onClick = onChoosePhoto)
            if (canFixByHand) OverlayButton(R.string.password_fix_by_hand, isMain = true, onClick = onFixByHand)
        }
    }
}

@Composable
private fun OverlayButton(@StringRes text: Int, isMain: Boolean, isEnabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = isEnabled,
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.buttonColors(
            backgroundColor = if (isMain) MaterialTheme.colors.primary else panelColor,
            contentColor = if (isMain) MaterialTheme.colors.onPrimary else Color.White,
        ),
    ) {
        Text(stringResource(text), modifier = Modifier.padding(vertical = 4.dp))
    }
}

/** Shows what was read next to the photo, so that wrong characters can be found and replaced. */
@Composable
fun PasswordEditor(reading: PasswordReading, onDone: (String) -> Unit, onBack: () -> Unit) {
    var text by remember(reading) { mutableStateOf(reading.text) }
    var fixed by remember(reading) { mutableStateOf(emptySet<Int>()) }
    val uncertain = remember(reading) { reading.certainty.indices.sortedBy { reading.certainty[it] }.take(UNCERTAIN_CHARACTERS) }
    var selected by remember(reading) { mutableIntStateOf(uncertain.first()) }
    val isValid = RescuePassword.parse(text) != null

    Column(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colors.surface).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(R.string.password_fix_title), style = MaterialTheme.typography.h6)
        Text(
            text = stringResource(if (isValid) R.string.password_fix_done else R.string.password_fix_explanation),
            modifier = Modifier.widthIn(max = 640.dp),
            textAlign = TextAlign.Center,
        )
        PasswordRows(reading, text, marked = if (isValid) emptySet() else uncertain.toSet() - fixed, selected) { selected = it }
        Keys(Modifier.widthIn(max = 480.dp)) { character ->
            text = text.replaceRange(selected, selected + 1, character.toString())
            fixed = fixed + selected
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OverlayButton(R.string.cancel, isMain = false, onClick = onBack)
            OverlayButton(R.string.password_type_it, isMain = true, isEnabled = isValid) { onDone(text) }
        }
    }
}

@Composable
private fun PasswordRows(reading: PasswordReading, text: String, marked: Set<Int>, selected: Int, onSelect: (Int) -> Unit) {
    val picture = remember(reading) { reading.picture.toBitmap().asImageBitmap() }
    val selectionColor = MaterialTheme.colors.primary
    Canvas(
        Modifier.widthIn(max = 860.dp).fillMaxWidth().aspectRatio(PasswordReading.PICTURE_WIDTH / (3f * ROW_HEIGHT)).clip(RoundedCornerShape(8.dp)).background(gameBackground)
            .semantics { contentDescription = text }
            .pointerInput(Unit) {
                detectTapGestures {
                    val column = (it.x / size.width * RescuePassword.COLUMNS).toInt().coerceIn(0, RescuePassword.COLUMNS - 1)
                    val row = (it.y / size.height * 3).toInt().coerceIn(0, 2)
                    onSelect(row * RescuePassword.COLUMNS + column)
                }
            }
    ) {
        val pixel = size.width / PasswordReading.PICTURE_WIDTH
        for (row in 0 until 3) {
            val rowHeight = PasswordReading.PICTURE_ROW_HEIGHT * PasswordReading.PICTURE_SCALE
            drawImage(
                image = picture,
                srcOffset = IntOffset(0, row * rowHeight),
                srcSize = IntSize(picture.width, rowHeight),
                dstOffset = IntOffset(0, (row * ROW_HEIGHT * pixel).roundToInt()),
                dstSize = IntSize(size.width.roundToInt(), (PasswordReading.PICTURE_ROW_HEIGHT * pixel).roundToInt()),
            )
        }
        text.forEachIndexed { index, character ->
            val left = index % RescuePassword.COLUMNS * CELL_WIDTH * pixel
            val top = (index / RescuePassword.COLUMNS * ROW_HEIGHT + PasswordReading.PICTURE_ROW_HEIGHT) * pixel
            val cell = Size((CELL_WIDTH - 1) * pixel, (GLYPH_AREA_HEIGHT - 1) * pixel)
            val isSelected = index == selected
            if (index in marked || isSelected) drawRect(if (isSelected) selectionColor else markColor, Offset(left, top), cell)
            drawGlyph(character, left + 2 * pixel, top + 2 * pixel, pixel, if (isSelected) Color.Black else Color.White)
        }
    }
}

@Composable
private fun Keys(modifier: Modifier, onPress: (Char) -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        KEYS.chunked(KEYS_PER_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { character ->
                    Canvas(
                        Modifier.weight(1f).aspectRatio(1.3f).clip(RoundedCornerShape(8.dp)).background(gameBackground)
                            .semantics { contentDescription = character.toString() }
                            .clickable(role = Role.Button) { onPress(character) }
                    ) {
                        val pixel = size.height / 13f
                        drawGlyph(character, (size.width - PasswordFont.GLYPH_WIDTH * pixel) / 2, 2.5f * pixel, pixel, Color.White)
                    }
                }
                repeat(KEYS_PER_ROW - row.length) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The game's own characters make it easier to compare them */
private fun DrawScope.drawGlyph(character: Char, left: Float, top: Float, pixel: Float, color: Color) {
    PasswordFont.glyphs[character]?.forEachIndexed { index, isLit ->
        if (isLit) {
            // Slightly larger, so that there are no gaps between them
            drawRect(color, Offset(left + index % PasswordFont.GLYPH_WIDTH * pixel, top + index / PasswordFont.GLYPH_WIDTH * pixel), Size(pixel * 1.05f, pixel * 1.05f))
        }
    }
}

private fun GrayImage.toBitmap() = Bitmap.createBitmap(
    IntArray(pixels.size) {
        val level = (pixels[it] * 255).roundToInt().coerceIn(0, 255)
        android.graphics.Color.rgb(level, level, level)
    },
    width, height, Bitmap.Config.ARGB_8888,
)

private const val UNCERTAIN_CHARACTERS = 6
private const val CELL_WIDTH = 13
private const val GLYPH_AREA_HEIGHT = 14
private const val ROW_HEIGHT = PasswordReading.PICTURE_ROW_HEIGHT + GLYPH_AREA_HEIGHT
private const val KEYS_PER_ROW = 9
// In the same order as in the game
private const val KEYS = "CFHJKMNPQRSTWXY0123456789@&-#%+="
