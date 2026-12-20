package de.bornbattery.app.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Farbwelt nach dem Vorbild der App "electrified" (Vorbild fuer diese App).
 *
 * Die Werte sind aus den Grafiken der Vorlage gemessen (Farbflaechen der
 * mitgelieferten PNGs ausgelesen):
 *
 *   Grund      fast schwarz   #111111
 *   Akzent     Blau           #1897CC   (Icon-Blitz, Kopfzeilen)
 *   Zellgruen  Gruen          #0B7B00 bis #2FA80F  (gesunde Zellen)
 *   Laden      hell Gruen     #00FF21   (Ladevorgang, Leistung)
 *
 * Die App ist damit ein Messgeraet: dunkle Flaeche, monochrome Werte,
 * Farbe nur dort, wo ein Wert eine Aussage hat.
 */
private val Blue = Color(0xFF1897CC)
private val BlueDeep = Color(0xFF0F6EB2)
private val Night = Color(0xFF111111)
private val Surface = Color(0xFF1A1A1A)
private val SurfaceShade = Color(0xFF242424)
private val WarnAmber = Color(0xFFFFB300)
private val BadRed = Color(0xFFE05050)

/** Gruen der gesunden Zelle, in drei Abstufungen (hell = nahe am Mittel). */
val CellBright = Color(0xFF2FA80F)
val CellMid = Color(0xFF1B9100)
val CellDeep = Color(0xFF0F6B0A)

/** Akzent- und Signal-farben, auch ausserhalb des Themas brauchbar. */
val BornBlue = Blue
val BornNight = Night
val BornChargeGreen = Color(0xFF00FF21)

private val BornColorScheme = darkColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    secondary = BlueDeep,
    onSecondary = Color.White,
    background = Night,
    onBackground = Color(0xFFEDEDED),
    surface = Surface,
    onSurface = Color(0xFFEDEDED),
    surfaceVariant = SurfaceShade,
    onSurfaceVariant = Color(0xFF9A9A9A),
    error = BadRed,
    onError = Color.White
)

/** Farben fuer Zell- und Temperaturbewertung (im UI mehrfach benutzt). */
val ColorScheme.good: Color get() = CellMid
val ColorScheme.warn: Color get() = WarnAmber
val ColorScheme.bad: Color get() = BadRed

/** Helles Gruen: geladen wird (Ladestrom, Ladestand, Lademengen). */
val ColorScheme.charge: Color get() = BornChargeGreen

@Composable
fun BornBatteryTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BornColorScheme,
        content = content
    )
}
