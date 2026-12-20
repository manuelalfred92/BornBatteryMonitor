# Born Battery Monitor - Bauanleitung fuer diesen Rechner

Die App baut ohne Android Studio. Es wird die Werkzeugkette aus `_tools`
benutzt, die bereits im Workspace liegt (dieselbe wie kreuzwort-app und
notizen-app).

## Wichtiger Hinweis zu Java

Android Studio 2026 bringt Java 25 mit. Gradle 8.9 laeuft nicht mit Java 25.
Deshalb immer das vorhandene JDK 17 verwenden:

```powershell
$env:JAVA_HOME      = 'C:\Users\manue\Documents\Strata\Workspace\_tools\jdk\jdk-17.0.21.1+2'
$env:ANDROID_HOME   = 'C:\Users\manue\Documents\Strata\Workspace\_tools\android-sdk'
$env:GRADLE_USER_HOME = 'C:\Users\manue\Documents\Strata\Workspace\_tools\gradle-cache'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
```

Das Projekt hat bewusst KEIN `gradlew`-Wrapper-Skript (wuerde Gradle 8.9
herunterladen und das JDK-Problem von oben reproduzieren). Stattdessen wird
die lokale Gradle-Version benutzt:

```powershell
cd C:\Users\manue\Documents\Strata\Workspace\BornBatteryMonitor
& 'C:\Users\manue\Documents\Strata\Workspace\_tools\gradle-8.9\gradle-8.9\bin\gradle.bat' :app:assembleDebug --console=plain
```

## Kuerzer: das Umgebungs-Hilfsskript

`_tools\umgebung.cmd` druckt die Zuweisungen oben aus; PowerShell uebernimmt
sie aus der Ausgabe. Damit wird das Bauen zu zwei Zeilen:

```powershell
cmd /c C:\Users\manue\Documents\Strata\Workspace\_tools\umgebung.cmd | ForEach-Object { if ($_ -match '^[A-Z_]+=.+$') { $k,$v = $_ -split '=',2; Set-Item "Env:$k" $v } }
& "$env:GRADLE_BIN" :app:assembleDebug :app:testDebugUnitTest --console=plain --no-daemon
```

Der Umweg ueber `cmd /c` ist noetig, weil die PowerShell-Skriptausfuehrung auf
diesem Rechner gesperrt ist (`about_Execution_Policies`). Ein `.ps1` laedt nicht.
Wer das aendern will: `Set-ExecutionPolicy -Scope CurrentUser RemoteSigned`.
Die Variablen gelten nur fuer das offene PowerShell-Fenster, also jedes Mal
erneut aufrufen.

## Ergebnis

`app\build\outputs\apk\debug\app-debug.apk`

Installieren (Telefon per USB, USB-Debugging am Telefon eingeschaltet):

```powershell
& 'C:\Users\manue\Documents\Strata\Workspace\_tools\android-sdk\platform-tools\adb.exe' install -r app\build\outputs\apk\debug\app-debug.apk
```

## Reine Logik-Tests (ohne Telefon)

```powershell
& 'C:\Users\manue\Documents\Strata\Workspace\_tools\gradle-8.9\gradle-8.9\bin\gradle.bat' :app:testDebugUnitTest --console=plain
```

## Versionen, die hier funktionieren

| Stueck          | Version   |
|-----------------|-----------|
| Gradle          | 8.9       |
| Android Gradle Plugin | 8.7.3 |
| Kotlin          | 2.0.21    |
| Compose BOM     | 2024.11.00 |
| compileSdk      | 35        |
| minSdk          | 26        |
| JDK             | 17.0.21   |

## Fallstricke

- `compileSdk` muss 35 sein: installiert ist nur `platforms\android-35`.
- `local.properties` zeigt auf `_tools\android-sdk` (Rechner-gebunden).
- `material-icons-extended` enthaelt hier **kein** `Icons.Filled.BatteryCharging`
  (dafuer `BatteryChargingFull`). `BluetoothSearching` ist deprecated, die
  AutoMirrored-Variante verwenden.
- Warnung "SDK XML version 4" beim Build ist ungefaehrlich.
- Warnung "Unable to strip libandroidx.graphics.path.so" beim Build ist ungefaehrlich.

## Fallstricke in den API-Schnittstellen (hier schon gefunden)

- `android.bluetooth.BluetoothGattCallback` (API 35) hat **kein**
  `onConnectionLost`. Ein `override` darauf ist ein Compile-Fehler.
- `LazyColumn(contentPadding = ...)` erwartet `PaddingValues`, nicht `Padding`.
- BLE-Suche: `startScan(null, settings, callback)` (die Filter-Variante ist
  `startScan(List<ScanFilter>, ScanSettings, callback)`).
- Einen Kotlin-`Channel` durchlaufen mit `for (c in channel)`, nicht `.collect`.
- `Text(..., fontWeight = ...)` gibt es nicht als Parameter:
  `style = MaterialTheme.typography.titleMedium.copy(fontWeight = ...)` verwenden.
- `MaterialTheme.colorScheme.good` und `.warn` sind eigene Farben aus
  `ui\Theme.kt`; sie sind nur im `@Composable`-Kontext erreichbar.
- Im ViewModel: `var x by mutableStateOf(...)` braucht die Imports
  `androidx.compose.runtime.getValue` und `setValue`. Ein dazu geschriebenes
  `fun setX(...)` erzeugt einen "Platform declaration clash" - weglassen.
- `@Composable`-Funktionen, die `FlowRow` benutzen, brauchen
  `@OptIn(ExperimentalLayoutApi::class)` an der Funktion selbst.
- In `viewModelScope.launch { ... }` ist `isActive` eine **Eigenschaft** des
  Coroutinebereichs (`import kotlinx.coroutines.isActive`), keine Funktion:
  `while (isActive)`, nicht `while (isActive())`.
- Ein Textfeld, das an eine `Double` gebunden ist, springt beim Tippen
  ("77," wird zu "77,0"): den Feldtext in eigenem `remember`-Zustand halten und
  nur gueltige Zahlen in den ViewModel uebernehmen.
- `import`-Pflege: Nach dem Entfernen eines Feldes bleibt der Import des
  Typs uebrig - der Build laeuft, aber die Warnung bleibt.
- Zeichnen im `Canvas`: `Stroke` liegt in `androidx.compose.ui.graphics.drawscope`
  (nicht in `graphics`), `clipPath` ist eine **top-level-Erweiterung** und braucht
  `import androidx.compose.ui.graphics.drawscope.clipPath`.
- `Modifier.matchParentSize()` ist eine Mitgliedsfunktion von `BoxScope`: kein
  Import moeglich, und nur innerhalb von `Box { ... }` verwendbar.
- `Path.combine(Op.Intersect, ...)` und das `Op`-Enum gibt es in Compose UI 1.7.5
  **nicht**. Einen Fuellstand innerhalb einer Form schneiden: `clipPath(form) { ... }`.
- Die `Canvas`-Lambda ist **kein** `@Composable`-Kontext: `MaterialTheme.colorScheme`
  vorher ausserhalb in einer Variablen holen und in die Lambda mitnehmen.
- `Path.addRect` nimmt in dieser Version ein `Rect`, nicht vier Gleitzahlen.

## Protokoll-Feinheiten, die hier schon eingebaut sind

- Negativantwort auf Service 22 ist fuelf Byte: `7F 22 <hi> <lo> <NRC>`. Die DID
  steht in den Bytes 2 und 3, der Fehlercode in Byte 4 - nicht in 1 und 2.
- `10 03` als saubere ISO-TP-Meldung ist der Einzelrahmen `02 10 03`. Die in
  Community-Skripten uebliche Kurzform `1003` ist ein First Frame mit Laenge 3;
  der MEB-Diagnosekern duldet sie. `MebQuery.openSession()` probiert erst die
  saubere, dann die Community-Form.

## Stand der Arbeit

| Schritt | Inhalt                                   | Status |
|--------|-------------------------------------------|--------|
| 1      | Grundgeruest, Werkzeugkette, APK           | fertig |
| 2      | BLE-Transport, Scanner, Rechte             | fertig |
| 3      | AT-Schicht, ISO-TP, Terminal-Tab           | fertig |
| 4      | DID-Tabelle, Umrechnung, Live-Tab          | fertig |
| 5      | Zellscan (108 Zellen, 16 Temperaturen)     | fertig |
| 6      | Kapazitaet/SOH, Lademengen, CSV-Export     | fertig |
| 7      | Doku und Pruefliste                        | fertig |
| 8      | Code-Pruefung und Nachbesserungen (Schritt 8)  | fertig |
| 9      | Optik nach der Vorlage (Farben, Pack-Grafik)   | fertig |
| 9b     | Tabs uebersichtlicher (Statusstreifen, Abschnitte) | fertig |
| 9c     | Pruefung auf dem Emulator (360 dp und 411 dp)  | fertig |
| -      | Messen am Auto mit einem Adapter           | offen, braucht Geraet |

## Schritt 8: was die Pruefung gebracht hat

- `MebQuery.kt`: Negativantwort `7F 22 hi lo <NRC>` wird jetzt richtig
  zerlegt (DID aus Byte 2+3, Fehlercode aus Byte 4). Vorher wurde eine
  Ablehnung als "keine Antwort" gemeldet.
- `IsoTp.kt` / `MebQuery.kt`: Session `10 03` zuerst als sauberer
  Einzelrahmen `02 10 03`, dann die Community-Formen.
- `ObdRepository.ensureSender(...)`: Kennung wird nur umgestellt, wenn sie
  sich unterscheidet; die Kapazitaetsmessung stellt danach auf die
  Vorher-Kennung zurueck (nicht stur auf BMS).
- `CsvExport.kt`: Temperaturen mit Rohwert, Zell- und Temperaturzeilen mit
  der echten DID, Kernwerte mit DID und Rohwert.
- `CellsScreen.kt` und `CellScanResult.kt`: Plausibilitaetsbereich 2,5 bis
  4,3 V wird zuerst geprueft, dazu eine Warnung im Statistikfeld.
- `BatteryScreen.kt`: Nennkapazitaet in eigenem Feldzustand (tippen ohne
  Springen), Ziffern-Tastatur, Hinweis auf 79 kWh.
- `LiveViewModel.kt`: `while (isActive)` statt eigener Helferfunktion;
  tote Felder `LiveSnapshot.counters` und `BatteryViewModel.liveSnapshot`
  entfernt; deprecated `Icons.Filled.Send` auf die AutoMirrored-Version
  gestellt.

## Schritt 9: die Optik

Nur die UI-Schicht ist angefasst, keine einzige Zeile in `obd/`, `data/`,
`ble/` oder `export/`. Die 31 Tests sind unveraendert gruen.

- `ui/Theme.kt`: neue Farbwelt, gemessen aus den Grafiken der Vorlage
  (`#111111` Grund, `#1897CC` Akzentblau, drei Gruenstufen fuer Zellen,
  `#00FF21` fuer Laden). Die extensions `.good`, `.warn`, `.bad` bleiben,
  neu ist `.charge`.
- `ui/BatteryPack.kt` (neu): der nierenfoermige Pack-Umriss als `Path`,
  die 108 Zellen als 12 Module zu neun Kacheln (drei Reihen a vier Module),
  `PackGauge` als Fuellstandsanzeige, `cellFillColor` mit gruener Skala,
  `textOn` fuer schwarze/weisse Kachelbeschriftung.
- `ui/Widgets.kt` (neu): `SectionTitle`, `ValueRow`, `ValueTable`,
  `ValueItem`, `Rule`, `BigNumber` - die flache Tabellen-Optik
  der Vorlage, ohne Karten.
- `LiveScreen`: Kopf mit grosser SoC-Zahl und Pack als Fuellstand, Werte als
  zwei Tabellen. `CellsScreen`: Pack-Grafik mit Legende, Klick auf eine Kachel
  zeigt Einzelwert, Rohwert, DID und Abstand zum Mittel. `BatteryScreen`:
  Kapazitaet gross, SOH mit Balken, Zahlen als Tabellen. `ConnectScreen` und
  `TerminalScreen`: flache Abschnitte statt Karten.
- App-Icon: Batterie hellgrau, Blitz in Akzentblau, Grund `#111111`
  (`res/drawable/ic_launcher_foreground.xml`, `res/values/colors.xml`).
- Das Terminal sendet die Session jetzt zuerst als sauberen Einzelrahmen
  (`02100355555555`), die Community-Form bleibt als zweiter Knopf.

### Was beim Zeichnen des Packs zu beachten ist

- **Der Umriss muss die Kacheln einschliessen.** Die Kachelflaeche sitzt mit
  16 dp seitlich und 18 dp oben/unten im selben Rahmen wie der Umriss. Eine
  tiefe Einbuchtung in der oberen Mitte (der Nierenknick) schneidet sonst in
  die oberste Modulreihe: die Kacheln ragen dann ueber die Form hinaus. Die
  Kante der Form liegt darum hoeher als 18 dp, der Knick ist flach (5,5 % der
  Hoehe) und die unteren Ecken reichen bis 4 % / 96 % der Breite.
- **Die Modulzahl bestimmt die Proportion.** 12 Module zu neun quadratischen
  Kacheln ergeben auf einem 360-dp-Display 21 dp grosse Kacheln. Eine 2 x 6
  Anordnung waere die breitere, mehr der Vorlage entsprechende Form, macht die
  Kacheln aber auf etwa 12 dp klein - unter die antippbare Groesse. Darum 3 x 4.
- **Schriftfarbe auf Kacheln** ueber die Helligkeit: `textOn()` entscheidet ab
  0,42 (nicht ab 0,55). Auf dem hellen Gruen und auf dem Akzentblau ist
  schwarze Schrift etwa doppelt so gut lesbar wie weisse, auf dem dunklen Gruen
  umgekehrt. Im Browser geprueft: 4,6:1 auf Mittelgruen, 6,1:1 auf Hellgruen,
  5,7:1 auf Akzentblau, 13,9:1 auf dem Ladegruen.
- **Layout-Pruefung ohne Geraet:** `_vorschau/optik.html` zeichnet denselben
  Umriss und dieselben Kacheln im Browser und prueft mit
  `path.isPointInFill()` die Ecken aller 12 Module. Ein Screenshot dieser Seite
  ist die schnellste Kontrolle fuer Farben und Proportionen, weil der Build
  allein ueber die Optik nichts sagt.

## Schritt 9b: die Tabs uebersichtlicher

Anlass: Nach der neuen Farbwelt standen auf jedem Tab viele Zeilen gleich
berechtigt nebeneinander - Einstellungen ueber den Daten, Erlaeuterungen als
Absaetze, Rohwerte immer sichtbar, der Verbindungszustand nur im Tab
"Verbinden".

- `ui/LinkStrip.kt` (neu): Zustandsstreifen oben auf Live, Zellen und Batterie.
  Die Daten-Tabs bekommen darum `repository` als Parameter
  (`LiveScreen(repository, vm)`), `MainActivity` gibt es weiter.
- `ui/Widgets.kt`: dazu gekommen sind `Section` (zusammenklappbarer Abschnitt
  mit Kurzsumme im Kopf), `StatStrip`/`StatItem` (vier Kernwerte in einer Reihe)
  und `InfoLine` (einzeilige Erlaeuterung mit "i" statt Absatz).
- Live: Zustand -> grosse Zahl -> vier Kernwerte -> Abfrage-Schalter ->
  Abschnitte. Der Abschnitt "Anzeige" (Stromrichtung, Rohwerte) und "Letzte
  Antworten" starten zugeklappt.
- Zellen: Pack, vier Kennzahlen, dazu die Abschnitte "Temperaturen" (mit
  Schalter im Abschnittskopf, 16 Werte in zwei Spalten) und "Scan-Details".
- Batterie: Kapazitaet und SOH oben, die Nennkapazitaet als Rechengrundlage und
  die letzte Antwort in Abschnitten.
- Adapter (der Tab heisst so, frueher "Verbinden"): Haken an den drei Schritten
  und die Zeile "x von 3 Schritten erledigt"; die Initialisierungs-Antworten in
  einem zugeklappten Abschnitt.
- `MainActivity.kt`: das ungenutzte `Placeholder` und der importierte, aber nicht
  verwendete `Icons.Filled.Refresh` sind weg.

### Neu dazu gekommene Fallstricke

- `items { ... }` ist eine Funktion des `LazyListScope`: sie ist **nur** direkt
  in `LazyColumn { }` benutzbar, nicht im Inhaltsblock eines `Section` innerhalb
  eines `item { }`. Dort: normales `Column` mit `forEach`.
- Zustandsklammer in der Listenlaeufe: `rememberSaveable(key) { mutableStateOf(...) }`
  mit dem Abschnittstitel als Schluessel, sonst merkt sich der Tab die
  auf/zu-Stellung beim Hinausscrollen nicht.
- Ein `Switch` im Kopf eines klickbaren Abschnitts verbraucht den eigenen
  Klick: der Abschnitt oeffnet sich dadurch nicht mit.
- Werte in der Viererreihe (`StatStrip`) sind 78 dp breit (360-dp-Display):
  lange Zahlen mit Einheiten brechen in die zweite Zeile. Temperatur darum
  "21..28" mit der Einheit im Label, Zellwerte "3,860 V" (7 Zeichen) passen.
  In Schritt 9c ist die Reihe auf vier Felder mit `Modifier.weight(1f)`
  umgestellt - die Breite teilt sich jetzt von selbst, umbrechen kann nichts
  mehr.

## Schritt 9c: die Pruefung auf dem Emulator

Der Build sagt ueber die Optik nichts, und der Browser-Vorschau fehlen die
 echten Leisten- und Tastatureinblicke. Die Tabs sind deshalb auf dem
 vorhandenen Emulator-Abbild `kreuzwort_api35` (API 35, x86_64) gefahren und
 fotografiert worden, bei zwei Displaybreiten:

```powershell
cmd /c C:\Users\manue\Documents\Strata\Workspace\_tools\umgebung.cmd | ForEach-Object { if ($_ -match '^[A-Z_]+=.+$') { $k,$v = $_ -split '=',2; Set-Item "Env:$k" $v } }
& "$env:ANDROID_HOME\emulator\emulator.exe" -avd kreuzwort_api35 -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect -netfast -no-snapshot-save
# im zweiten Fenster, nach `sys.boot_completed` = 1:
& "$env:ADB_BIN" install -r -g app\build\outputs\apk\debug\app-debug.apk
& "$env:ADB_BIN" shell am start -n de.bornbattery.app/.MainActivity
& "$env:ADB_BIN" shell wm density 480    # 1080 px = 360 dp, das schmalste Zielgeraet
& "$env:ADB_BIN" shell wm density 420    # 1080 px = 411 dp, das breitere
& "$env:ADB_BIN" shell screencap -p /sdcard/s.png
& "$env:ADB_BIN" pull /sdcard/s.png _vorschau\emulator\tab.png
```

Die Bilder liegen in `_vorschau\emulator\`. Die Tabwechsel werden ueber
`uiautomator dump` und `input tap` auf die Mittelpunkte der Leistentexte
gemacht; ein Wechsel gilt als angekommen, wenn sich der MD5-Hash des
`screencap`-Bildes aendert.

### Was auf dem Geraet kaputt war (und jetzt geaendert ist)

| Befund auf dem Geraet | Behoben |
|-----------------------|---------|
| Tab "Verbinden" bricht bei 360 dp in zwei Zeilen um ("Verbinde / n") | Kurzwort "Adapter": neun Zeichen passen in das 72-dp-Feld der Leiste |
| Auf Batterie steht bei 360 dp der dritte Knopf allein in der zweiten Zeile ("Nummer / n") | Knopfe mit eigenem Polster (`contentPadding`, 12 dp statt 24 dp): drei Knopfe brauchen 261 dp |
| Der Scan-Status "noch kein Scan" ist bei 360 dp rechts abgeschnitten | Der Text steht nicht mehr neben den Knopfen, sondern darunter in eigener Zeile (`overflow = TextOverflow.Ellipsis`) |
| "Rohwert * 50 / 1000" bricht in der Wertetabelle um und klebt die Wortteile aneinander | Wert kuerzer als `x 50 / 1000`; die Bezeichnung der Zeile nennt den Rohwert |
| Der SOH-Balken ist ohne Messung voll gezeichnet - liesbar als 100 Prozent | Der Balken erscheint nur, wenn ein SOH gemessen ist |

### Fallstricke aus dieser Runde

- `toggleable` liegt in `androidx.compose.foundation.selection`, **nicht** in
  `androidx.compose.foundation`. Der Abschnittskopf benutzt
  `Modifier.toggleable(value = open, role = Role.Switch, onValueChange = { open = it })`.
- `FlowRow` hat in Compose 1.7.5 **keine** `horizontalGap`- oder
  `verticalGap`-Parameter. Abstand ueber
  `horizontalArrangement = Arrangement.spacedBy(6.dp)` und
  `verticalArrangement = Arrangement.spacedBy(6.dp)`.
- `SaveableStateProvider` ist eine **Mitgliedsfunktion** von
  `SaveableStateHolder`, kein freier Import:
  `val holder = rememberSaveableStateHolder()` und dann
  `holder.SaveableStateProvider(schluessel) { ... }`.
- Der gemerkte Tab muss eine Zahl sein
  (`rememberSaveable { mutableStateOf(Screen.Connect.ordinal) }`): ein enum ist
  kein zulaessiger Saveable-Wert. `current` ist ein `val`, der Klick setzt die
  Zahl (`currentIndex = screen.ordinal`).
- Felder der unteren Leiste sind 72 dp breit. Tab-Namen ueber neun Zeichen
  brauchen zwei Zeilen und sehen dann kaputt aus.
- Das Standardpolster eines `Button` ist 24 dp je Seite. Drei Knopfe mit langen
  Woertern passen damit nicht in 360 dp.
- Der Emulator braucht mit `-no-window` und Swiftshader bis zu 15 s fuer einen
  Bildwechsel. Nicht mit festem `Start-Sleep` arbeiten, sondern den
  Bild-Hash abfragen, bis er sich aendert.
- Das Abbild `kreuzwort_api35` hat eine fluechtige Datenpartition: nach einem
  Neustart ist die App verschwunden und muss mit `adb install -r` erneut
  installiert werden.
- `uiautomator dump` zeigt Compose-Knoepfe am Textknoten ohne `clickable`.
  Getippt wird der Mittelpunkt des `bounds` vom Textknoten - die Leiste
  reagiert darauf.


## Bekannte Funde aus der Code-Kontrolle (bewusst nicht behoben)

Die reine Kontrolle ohne Eingriff hat zwei echte Punkte ergeben. Sie sind
dokumentiert, weil sie am Auto auffallen koennen:

- **Mehrfachrahmen ueber zwei Anfragen**: `MebQuery.ask()` schickt die
  Anfrage und danach den Flow-Control-Rahmen, aber `read()` baut pro Aufruf
  einen neuen `IsoTp.Assembler`. Antworten, die erst nach dem Flow-Control
  eintreffen (First Frame im ersten, Consecutive Frames im zweiten Schwung),
  werden nicht zusammengesetzt. Betroffen: Serialnummer `0500`, VIN `F190`,
  Lademengen `1E32` - und nur, wenn der Adapter den Flow-Control-Rahmen
  **nicht** selbst sendet. Gute Adapter (vLinker MC+, OBDLink) senden ihn
  selbst, dort fallen die drei DIDs ganz normal an.
- **CSV-Etikett vertauscht**: im Export tragen die Zeile "SoC Cockpit
  Naeherung" den BMS-Wert und "SoC Anzeige" die Cockpit-Naeherung. Im Live-Tab
  ist die Beschriftung korrekt. Nach dem Export die beiden SoC-Zeilen
  gegeneinander lesen.

