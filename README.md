# Born Battery Monitor

Android-App, die einen Cupra Born Endurance (2026, VW MEB, 79 kWh) ueber einen
Bluetooth-OBD-Adapter ausliest: Zellspannungen, Temperaturen, Ladezustand,
Hochspannung und Strom, nutzbare Kapazitaet und Lademengen.

Sie ist als Werkstattwerkzeug gedacht, nicht als Navi-Ersatz: angeschlossen,
gelesen, verglichen, als CSV gespeichert.

## Was die App kann

| Bereich     | Inhalt                                                             |
|------------|--------------------------------------------------------------------|
| Adapter    | Adapter suchen, verbinden, Steuergeraet-Kennung einstellen          |
| Live       | Ladezustand, Spannung, Strom, Zellsumme, hoechste/tiefste Zelle, Temperaturen, Kilometerstand, Status, Abfragepause, Rohwerte |
| Zellen     | Scan aller 108 Zellspannungen und 16 Temperaturen, Pack-Grafik in 12 Modulen, Einzelpunkt per Klick, Diff, CSV-Export |
| Batterie   | nutzbare Kapazitaet (Kennung 710, DID 2AB2), SOH-Rechnung mit Balken, Lade- und Entlademengen (1E32), Serialnummer, Fahrgestellnummer, Cockpit-Kilometer |
| Terminal   | rohe AT-Befehle und rohe CAN-Rahmen, mit Vorlagen fuer die MEB-Schritte |

Die App schreibt nichts ins Steuergeraet. Sie verwendet Service `22`
(Lesen), die Session `10 03` und die Adapter-Initialisierung `AT...`.

## Aussehen

Die Optik folgt der App *electrified* (Vorbild dieser App, XAPK im Ordner
`Downloads`). Aus deren Grafiken wurden die Farben ausgelesen:

| Rolle          | Farbe    | Wo                                          |
|----------------|----------|---------------------------------------------|
| Grund          | `#111111`| alles, dunkel wie ein Messgeraet             |
| Akzent         | `#1897CC`| Kopfzeilen, Werte, Verbundener Adapter       |
| Zellgruen      | `#2FA80F` / `#1B9100` / `#0F6B0A` | Zellen, je naeher am Mittel desto heller |
| Laden          | `#00FF21`| Ladestrom, Lademengen, Fuellstand beim Laden |
| Warnung        | `#FFB300`| 20 bis 50 mV Abstand, kalte Fuehler          |
| Fehler         | `#E05050`| ueber 50 mV Abstand, Werte ausserhalb 2,5-4,3 V |

Dazu das Signatur-Element: **das Batteriepack in seinem nierenfoermigen Umriss**
(`ui/BatteryPack.kt`, ganz gezeichnet, kein Bild). Die 108 Messpunkte sitzen in
12 Modulen zu neun Kacheln, drei Reihen a vier Module. Ein Klick auf eine Kachel
zeigt den Einzelwert mit Rohwert und DID. Derselbe Umriss dient im Live- und im
Batterie-Tab als Fuellstandsanzeige (`PackGauge`).

Die Werte stehen wie in der Vorlage als flache Tabellen: Bezeichnung links, Wert
rechts in Monospace, dunne Linien dazwischen - keine Karten mit Schatten. Die
Bausteine dafuer sind in `ui/Widgets.kt` (`SectionTitle`, `ValueRow`,
`ValueTable`, `BigNumber`, `Section`, `StatStrip`, `InfoLine`).

Uebersichtlich ist der Tab dadurch, dass er von oben nach unten nach der
Alltagsfrage geordnet ist:

1. **Zustandsstreifen** (`ui/LinkStrip.kt`) oben auf jedem Daten-Tab: Farbpunkt
   fuer die Verbindung, Adaptername, eingestellte Kennung. Ohne Verbindung sind
   alle Zahlen Striche - das sieht man jetzt, ohne den Tab zu wechseln.
2. **Die eine grosse Zahl** mit dem Pack als Fuellstand.
3. **Vier Kernwerte in einer Reihe** (`StatStrip`): Spannung, Strom, Zell-Abstand,
   Temperatur.
4. **Alles Weitere in Abschnitten** (`Section`): Rohwerte, Verlaufsprotokoll,
   Temperaturenfelder, Scan-Details, Einstellungen. Was nur selten interessiert,
   faengt zugeklappt an und zeigt zugeklappt eine Kurzsumme (z. B. "Diff 162 mV").
5. Im Tab **Adapter** (frueher "Verbinden") tragen die drei Schritte einen
   Haken, und oben steht "x von 3 Schritten erledigt".

Der Entwurf ist als Seite mitgeprueft: `_vorschau/optik.html` zeigt die beiden
Haupttabs mit denselben Farb- und Masswerten (1 dp == 1 px), die Abschnitte sind
dort anklickbar, und im Browser wird nachgeprueft, ob alle 12 Module innerhalb
des Umrisses liegen. Im Build ist diese Datei nicht dabei.

Gesehen ist die App ausserdem auf dem Emulator, bei 360 dp und bei 411 dp
Displaybreite (`_vorschau/emulator/`, fuenf Tabs bei je zwei Dichten). Dabei
zeigen sich die echten Breitenprobleme, die ein Build nicht meldet: der
zweizeilige Namenstext in der untersten Leiste, ein abgeschnittener
Statustext neben den Knopfen, ein Umrechnungstext, der in zwei Zeilen bricht.
Was dabei gefunden und geaendert ist, steht in `BAUEN.md` unter "Schritt 9c".

## Bauen und installieren

Siehe `BAUEN.md`. Kurz (die Zeile setzt die Umgebungsvariablen; die Skript-
ausführung von PowerShell ist auf diesem Rechner gesperrt, deshalb der Umweg
über `cmd /c`):

```powershell
cd C:\Users\manue\Documents\Strata\Workspace\BornBatteryMonitor
cmd /c C:\Users\manue\Documents\Strata\Workspace\_tools\umgebung.cmd | ForEach-Object { if ($_ -match '^[A-Z_]+=.+$') { $k,$v = $_ -split '=',2; Set-Item "Env:$k" $v } }
& "$env:GRADLE_BIN" :app:assembleDebug :app:testDebugUnitTest --console=plain --no-daemon
```

Das APK liegt danach unter `app\build\outputs\apk\debug\app-debug.apk`.
Installieren, wenn das Telefon per USB verbunden ist:

```powershell
& "$env:ADB_BIN" install -r app\build\outputs\apk\debug\app-debug.apk
```

Die reinen Logik-Tests laufen ohne Telefon und ohne Adapter (31 Tests:
ISO-TP-Rahmen, alle Umrechnungsfaktoren, CSV-Text).

## Aufbau

```
app\src\main\java\de\bornbattery\app\
  MainActivity.kt              fuenf Tabs, verdraeht die Screens
  BornApp.kt                   Application: haelt die gemeinsame Verbindung
  ble\BleUuids.kt              Adapter-Dienste und Namensfilter
  ble\BleTransport.kt          BLE-Verbindung, Schreibwarteschlange, Zeichenkanal
  ble\BleScanner.kt            kurzzeitige BLE-Suche
  ble\BluetoothAdapterCompat.kt Rechte und Adapter-Zugriff
  obd\Elm327.kt                AT-Befehle, Prompt-Deutung, Initialisierungen
  obd\IsoTp.kt                 CAN-Rahmen und Mehrfachrahmen, reine Logik
  obd\MebDids.kt               DID-Liste und alle Umrechnungen, reine Logik
  obd\MebQuery.kt              Abfrage: Rahmen sammeln, positiv/ablehnend/keine
  data\ObdRepository.kt        Verbindung + Kennung fuer alle Screens
  data\LiveViewModel.kt        Abfrage-Schleife der Live-Anzeige
  data\CellsViewModel.kt       108-Zellen-Scan
  data\BatteryViewModel.kt     Kapazitaet, Mengen, Nummern
  model\LiveSnapshot.kt        ein Moment der Batterie
  model\CellScanResult.kt      Ergebnis eines Zell- und Temperaturscans
  export\CsvExport.kt          CSV-Text bauen, reine Logik
  export\CsvSaver.kt           CSV in den geteilten Speicher schreiben
  ui\ConnectScreen.kt          Tab "Adapter" (frueher "Verbinden")
  ui\LiveScreen.kt             Tab "Live"
  ui\CellsScreen.kt            Tab "Zellen"
  ui\BatteryScreen.kt          Tab "Batterie"
  ui\TerminalScreen.kt         Tab "Terminal"
  ui\Theme.kt                  Farben
```

## Wie die Anfrage am Adapter ablaeuft

Der Adapter ist ein ELM327. Die App setzt ihn so:

```
ATD  ATZ  ATE0  ATL0  ATSP7  ATBI
ATSH FC007B      (Anfrage an die Batterie-Steuerung)
ATCP 17          (Praefix der Antwortkennung)
ATCAF0           (Header der Anfrage aus)
ATCF 17FE7       (Flow-Control-Kennung)
ATCRA17FE007B    (nur Antworten der Batterie-Steuerung)
```

Eine DID-Abfrage ist danach ein roher CAN-Rahmen:

```
03 22 1E 3B 55 55 55 55        (fragen: 1E3B, Hochspannung)
```

und die Antwort:

```
17FE007B 05 62 1E 3B 06 87 AA AA
                     |  +-------- Rohwert 0x0687 = 1671 -> 1671 / 4 = 417,75 V
                     +----------- 62 = positive Antwort auf Service 22
```

Der Zellscan ist dieselbe Abfrage, nur 108 mal nacheinander (`1E40` bis `1EAB`).
Die Kapazitaet braucht eine andere Kennung (11-Bit, `ATSH 710`), die App stellt
sie fuer die Messung um und danach auf die Kennung zurueck, die vorher galt.
Umgestellt wird nur, wenn es noetig ist (`ObdRepository.ensureSender`): ein
voller Initialisierungsdurchlauf setzt den Adapter neu auf und kostet mehrere
Sekunden.

Eine Antwort ist entweder positiv (`62 hi lo ...`), eine Ablehnung
(`7F 22 hi lo <code>`) oder ganz ausgeblieben. Die App unterscheidet die drei
Faelle und zeigt bei einer Ablehnung den Fehlercode. Was die Codes bedeuten,
steht in `OFFENE_PUNKTE.md`.

## Der CSV-Export

Eine Datei, drei Absaetze: Kommentar-Kopf mit Fahrzeug, Adapter und Kennung,
dann die Kernwerte, dann die Zellspannungen, dann die Temperaturen. Getrennt
mit Semikolon, deutsches Komma als Dezimalzeichen.

```
zeit;quelle;nummer;wert;einheit;rohwert_hex;gueltig
2026-12-15 21:11:02;BMS 1E40;1;3,902;V;03E8;true
2026-12-15 21:11:02;BMS 1EAE;1;21,3;°C;0155;true
```

`quelle` nennt die DID, die den Wert geliefert hat, `nummer` die Zell- oder
Fuhlernummer, `rohwert_hex` den unveraenderten Wert aus dem Bus. Damit ist jede
Zeile nachrechnbar, ohne die App zu oeffnen.

## Woher die Werte stammen

Die DID-Liste und die Umrechnungsfaktoren kommen aus der Community, die MEB-Fahrzeuge
ueber OBD2 ausliest: gsnw.de, meinid.com, das EVNotify-Projekt, OpenVWOC und
ov70-cell-pulse. Die Faktoren sind fuer MEB-Software 3.8 (ID.3, Enyaq)
bestaetigt, nicht fuer einen Cupra Born 2026.

Deshalb zeigt die App fast ueberall den Rohwert mit an. Damit laesst sich jede
Umrechnung am Auto gegenpruefen, ohne den Code anzufassen.
