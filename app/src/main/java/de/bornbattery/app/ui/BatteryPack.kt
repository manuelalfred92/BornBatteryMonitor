package de.bornbattery.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/**
 * Das Signatur-Element der App: das Batteriepack in seinem nierenfoermigen
 * Umriss, wie die Vorlage ("electrified") die Zellen als Pack-Grafik zeigt.
 *
 * Der Cupra Born Endurance hat 108 Messpunkte. Die Anzeige gruppiert sie zu
 * 12 Modulen zu je 9 Zellen, in drei Reihen aehnlich der Packform: der Umriss
 * ist oben in der Mitte eingedellt (die "Niere"), unten gewoelbt.
 *
 * Alles ist gezeichnet (Canvas/Path), nichts ist ein Bild - so bleibt die
 * Grafik bei jeder Displaygroesse scharf und die Farben kommen aus dem Thema.
 */

/** Drei Modulreihen mit je vier Modulen a neun Zellen = 108. */
const val PACK_MODULE_ROWS = 3
const val PACK_MODULE_COLS = 4
const val PACK_MODULE_CELLS = 9

private val PackCorner = RoundedCornerShape(4.dp)

/**
 * Der Umriss des Packs in den Grenzen [width] x [height].
 *
 * Die Anteile sind bewusst Prozente: die Form bleibt gleich, egal wie breit
 * das Display ist. Die Einbuchtung oben in der Mitte ist der "Nierenknick"
 * der Vorlage. Sie ist flach gehalten, weil im selben Rahmen 12 Module zu
 * neun Kacheln liegen muessen - die Kacheln sollen nicht ueber den Umriss
 * hinausragen. Der Rand des Umrisses liegt darum deutlich ausserhalb der
 * Kachelflaeche (die Kacheln haben 16 dp seitlich und 18 dp oben/unten
 * Abstand, die oberste Kante der Form liegt hoeher als 18 dp in der Mitte).
 */
fun packOutline(width: Float, height: Float): Path = Path().apply {
    val w = width
    val h = height
    moveTo(0.015f * w, 0.13f * h)
    // obere Kante: links hoch, in der Mitte eingedellt, rechts wieder hoch
    cubicTo(0.02f * w, 0.035f * h, 0.06f * w, 0.012f * h, 0.14f * w, 0.015f * h)
    cubicTo(0.30f * w, 0.028f * h, 0.42f * w, 0.05f * h, 0.50f * w, 0.05f * h)
    cubicTo(0.58f * w, 0.05f * h, 0.70f * w, 0.028f * h, 0.86f * w, 0.015f * h)
    cubicTo(0.94f * w, 0.012f * h, 0.98f * w, 0.035f * h, 0.985f * w, 0.13f * h)
    // rechte Seite nach unten
    cubicTo(0.998f * w, 0.40f * h, 0.99f * w, 0.82f * h, 0.96f * w, 0.94f * h)
    // untere Kante: gewoelbt, in der einen Richtung abgeflacht
    cubicTo(0.84f * w, 0.992f * h, 0.62f * w, 0.995f * h, 0.50f * w, 0.995f * h)
    cubicTo(0.38f * w, 0.995f * h, 0.16f * w, 0.992f * h, 0.04f * w, 0.94f * h)
    // linke Seite zurueck nach oben
    cubicTo(0.01f * w, 0.82f * h, 0.002f * w, 0.40f * h, 0.015f * w, 0.13f * h)
    close()
}

/**
 * Pack-Umriss als Fuellstandsanzeige: von unten gefuellte Niere, anteilig nach
 * [fraction] (0 .. 1). Ein Ladezustand wird damit als Koerper sichtbar, nicht
 * als Zahl allein.
 */
@Composable
fun PackGauge(
    fraction: Double?,
    fill: Color,
    modifier: Modifier = Modifier,
    overlay: @Composable () -> Unit = {}
) {
    val line = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
    val empty = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    val part = ((fraction ?: 0.0) / 1.0).coerceIn(0.0, 1.0).toFloat()

    Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            val shape = packOutline(size.width, size.height)
            clipPath(shape) {
                drawRect(empty)
                drawRect(
                    color = fill,
                    topLeft = Offset(0f, size.height * (1f - part)),
                    size = Size(size.width, size.height * part)
                )
            }
            drawPath(shape, line, style = Stroke(width = 1.6.dp.toPx()))
        }
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) { overlay() }
    }
}

/**
 * Die 108 Zellspannungen als Kacheln im Pack-Umriss.
 *
 * [onSelect] uebergibt den Index der angeklickten Zelle (0-basiert), damit die
 * Details zu einer Zelle separat gezeigt werden koennen.
 */
@Composable
fun BatteryPack(
    volts: List<Double?>,
    mean: Double?,
    selected: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    showNumbers: Boolean = true
) {
    val moduleLine = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    val packLine = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)

    Box(modifier.fillMaxWidth()) {
        Canvas(Modifier.matchParentSize()) {
            drawPath(
                path = packOutline(size.width, size.height),
                color = packLine,
                style = Stroke(width = 1.6.dp.toPx())
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            for (row in 0 until PACK_MODULE_ROWS) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    for (col in 0 until PACK_MODULE_COLS) {
                        ModuleTiles(
                            module = row * PACK_MODULE_COLS + col,
                            volts = volts,
                            mean = mean,
                            selected = selected,
                            onSelect = onSelect,
                            showNumbers = showNumbers,
                            moduleLine = moduleLine,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModuleTiles(
    module: Int,
    volts: List<Double?>,
    mean: Double?,
    selected: Int?,
    onSelect: (Int) -> Unit,
    showNumbers: Boolean,
    moduleLine: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .border(1.dp, moduleLine, PackCorner)
            .padding(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        for (row in 0 until 3) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                for (col in 0 until 3) {
                    val index = module * PACK_MODULE_CELLS + row * 3 + col
                    CellTile(
                        index = index,
                        volt = volts.getOrNull(index),
                        mean = mean,
                        isSelected = selected == index,
                        onSelect = onSelect,
                        number = showNumbers,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CellTile(
    index: Int,
    volt: Double?,
    mean: Double?,
    isSelected: Boolean,
    onSelect: (Int) -> Unit,
    number: Boolean,
    modifier: Modifier = Modifier
) {
    val fill = cellFillColor(volt, mean)
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(PackCorner)
            .background(fill)
            .then(
                if (isSelected) Modifier.border(1.5.dp, accent, PackCorner) else Modifier
            )
            .clickable { onSelect(index) },
        contentAlignment = Alignment.Center
    ) {
        if (number) {
            Text(
                text = "${index + 1}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.sp,
                    fontFamily = FontFamily.Monospace
                ),
                color = textOn(fill)
            )
        }
    }
}

/**
 * Farbe einer Zelle.
 *
 * Der plausible Bereich wird ZUERST geprueft: Laege er am Ende, wuerde eine
 * Zellreihe, die geschlossen denselben Unsinn anzeigt (etwa 2,0 V, weil der
 * Umrechnungsfaktor nicht passt), gruen leuchten - der Abstand zum Mittel ist
 * dort naemlich null.
 *
 * Innerhalb des gruenen Bereichs gibt es drei Abstufungen: je naeher am
 * Mittel, desto heller das Gruen. Das ist die Skala, die die Vorlage nutzt.
 */
@Composable
fun cellFillColor(volt: Double?, mean: Double?): Color = when {
    volt == null -> MaterialTheme.colorScheme.surfaceVariant
    volt < 2.5 || volt > 4.3 -> MaterialTheme.colorScheme.bad
    mean == null -> MaterialTheme.colorScheme.surfaceVariant
    abs(volt - mean) > 0.05 -> MaterialTheme.colorScheme.bad
    abs(volt - mean) > 0.02 -> MaterialTheme.colorScheme.warn
    abs(volt - mean) <= 0.005 -> CellBright
    abs(volt - mean) <= 0.015 -> CellMid
    else -> CellDeep
}

/**
 * Schwarze oder weisse Schrift auf einer gegebenen Kachelfarbe.
 *
 * Die Schwelle liegt bei 0,42: Das trifft fuer alle Farben der Zellskala den
 * besseren Wert - auf dem hellen Gruen und auf dem Akzentblau ist schwarze
 * Schrift rund doppelt so gut lesbar wie weisse, auf dem dunklen Gruen umgekehrt.
 */
fun textOn(background: Color): Color {
    val luminance = 0.299f * background.red + 0.587f * background.green + 0.114f * background.blue
    return if (luminance > 0.42f) Color(0xFF101010) else Color(0xFFFFFFFF)
}
