# Offene Punkte und Pruefliste fuer das Auto

Diese Liste ist der Rest der Arbeit. Sie ist so geschrieben, dass sie im Auto am
Telefon abgearbeitet werden kann.

## Voraussetzung: Adapter

Es wird ein BLE-Adapter mit ELM327 erwartet. Empfohlen, weil in der Community
fuer MEB erprobt:

- **vLinker MC+ (BLE)** - wird in den EVNotify- und Torque-Listen fuer MEB genannt
- **OBDLink CX / OBDLink MX+** - gemacht fuer CAN, antwortet schnell auf 29-Bit-Kennungen

Billige China-Klone funktionieren meist auch, brauchen aber oft eine lange
`ATZ`-Pause und senden den Flow-Control-Rahmen nicht selbst.

Vor dem Kauf hilft: Die App laeuft, es fehlt nur das Gerat.

## Was am Bildschirm schon geprueft ist

Die fuenf Tabs sind auf dem Emulator fotografiert, bei 360 dp und bei 411 dp
(`_vorschau/emulator/`, Herleitung in `BAUEN.md`, Schritt 9c). Dabei sind die
Lesbarkeitsfehler der schmalen Geraete gefunden und behoben worden:
Tab-Name, Knopfreihe, abgeschnittener Scan-Status, umrechender Wertetext,
SOH-Balken ohne Messung.

Was auf dem Emulator **nicht** geprueft werden kann: alles, was echte Busdaten
braucht. Die Pack-Grafik mit 108 gefaerbten Kacheln, die Zahlenreihe mit messbaren
Werten, der Temperaturbereich "21..28", die Rohwerte in den Abschnitten und die
Mehrfachrahmen von Serialnummer, Fahrgestellnummer und Lademengen. Dafuer ist
die Liste unten da.

## Pruefliste im Auto (Zuendung an, Auto steht)

Jeder Punkt ist im Terminal-Tab nachvollziehbar.

1. **Adapter verbinden**
   Tab "Adapter": Rechte geben, Suchen, Adapter antippen. "Bereit" muss erscheinen.
   - [ ] Adapter wird gefunden
   - [ ] Verbindung steht laenger als eine Minute

2. **Adapter lesen**
   Terminal: `ATAT1` (Version), `ATDP` (Protokoll), `ATI` (Identifikation).
   - [ ] Adapter antwortet prompt auf jede Zeile

3. **Batterie-Steuerung einstellen**
   Tab "Adapter" -> "Batterie (BMS)". Die Reportliste zeigt pro Befehl die Antwort.
   - [ ] `ATBI` nennt mindestens einen Kanal
   - [ ] `ATSH FC007B` bringt `OK`
   - [ ] `ATCRA17FE007B` bringt `OK`

4. **Session und erste Werte**
   Terminal, der Reihe nach:
   - [ ] `02100355555555` -> Antwort mit `50 03` (notfalls `10033355555555`)
   - [ ] `0322028C55555555` (Ladezustand) -> Antwort mit `62 02 8C ...`
   - [ ] `03221E3B55555555` (Hochspannung) -> Antwort, Wert zwischen 350 und 420 V
   - [ ] `03221E3D55555555` (Strom) -> Rohwert um 150000 bei stillstehendem Auto
   - [ ] `03221E4055555555` (Zelle 1) -> Rohwert unter 0x0F00, rechnet um 2,9 bis 4,1 V

5. **Zellscan**
   Tab "Zellen": Scan starten.
   - [ ] mindestens 100 von 108 Zellen antworten
   - [ ] die Warnung "Werte liegen ausserhalb 2,5 bis 4,3 V" erscheint NICHT
   - [ ] die Differenz der hoechsten zur tiefsten Zelle ist plausibel klein
         (unter 50 mV bei einer gesunden, geladenen Batterie)
   - [ ] die Zellspannungs-Summe (1E3C) passt zur Hochspannung (1E3B)

6. **Temperaturen**
   - [ ] die 16 Temperaturwerte liegen plausibel um die Aussentemperatur
   - [ ] die BMS-Temperaturen (1E0E/1E0F) liegen in derselben Groessenordnung

7. **Kapazitaet (der unsicherste Punkt)**
   Tab "Batterie" -> "Kapazitaet". Nennwert auf 79 kWh setzen.
   - [ ] `ATSH 710` und `ATCRA 77A` bringen `OK`
   - [ ] `22 2AB2` antwortet
   - [ ] der Wert liegt zwischen 60 und 85 kWh
   - [ ] der Wert steigt bei 20 % Ladezustand nicht deutlich gegenueber 90 %

8. **Nummern und Cockpit**
   - [ ] Serialnummer lesbar (Mehrfachrahmen, braucht Flow Control)
   - [ ] nach `0322050055555555` kommt ein Flow-Control-Rahmen `30 00 00` vom
         Adapter - dann senden diese Adapter die Mehrfachrahmen von selbst
   - [ ] Fahrgestellnummer stimmt mit dem Fahrzeugschein uebereinstimmen
   - [ ] Cockpit-Kilometerstand (295A) stimmt mit dem Tacho uebereinstimmen

9. **Export**
   - [ ] CSV taucht unter Downloads auf und oeffnet in einer Tabellenkalkulation
         mit Semikolon-Trennung
   - [ ] die Spalte "quelle" nennt pro Zeile die DID, die den Wert geliefert hat
   - [ ] "rohwert_hex" ist bei Zellspannungen UND bei Temperaturen gefuellt

## Antworten des Steuergeraets lesen

Eine Anfrage `22 <DID>` wird beantwortet mit:

```
62 <DID hi> <DID lo>  ...         positiv, die Nutzdaten folgen dahinter
7F 22 <DID hi> <DID lo> <Code>    abgelehnt, der Code erklaert warum
```

Die App zeigt eine Ablehnung im Live-Protokoll als `abgelehnt (Code NNN)`. Die
Codes, die am Born wahrscheinlich auftauchen:

| Code | Name | Bedeutung und was dann zu tun ist |
|-----|------|-----------------------------------|
| `0x11` | serviceNotSupported | das Gerat hinter der Kennung kennt Service 22 nicht - Kennung passt nicht |
| `0x12` | subFunctionNotSupported | Session-Typ passt nicht - mit `02100355555555` erneut oeffnen |
| `0x22` | conditionsNotCorrect | Bedingungen fehlen: Zuendung an, Auto steht, bei HV-Arbeiten Ladekarte ziehen |
| `0x31` | requestOutOfRange | diese DID kennt das Gerat nicht - in `MebDids.kt` als ungueltig vermerken |
| `0x33` | securityAccessDenied | SFD2-Schutz aktiv: Diagnose braucht eine berechtigte Sitzung, kein App-Problem |
| `0x7E` | subFunctionNotSupported-ISO | wie `0x12`, MEB-typisch wenn die Session nicht offen ist |

Ein "keine Antwort" ist keine Ablehnung: Dann ist der Rahmen nicht angekommen
(Adapter, Filter `ATCRA`, Flow Control). Ein `7F` ist eine Aussage des
Steuergeraets - und damit die wertvollste Information der Prüfliste.

## Was noch unklar ist (und wie die App damit umgeht)

| Punkt | App-verhalten |
|------|----------------|
| `1E3D` Stromrichtung: die Listen sind sich uneins | Schalter "Stromrichtung" im Live-Tab, Rohwert wird angezeigt |
| `1E0E`/`1E0F`: welche Zahl ist die hoechste Temperatur? | beide Werte werden mit ihrem DID-Namen gezeigt |
| Kapazitaetsfaktor `50 / 1000` nur aus einer Quelle | Rohwert wird angezeigt, SOH-Rechnung ist als Hochrechnung beschriftet |
| SFD2 am Born ab Modelljahr 2025: kann die Verbindung verweigert werden | Fall: Adapter verbindet, aber `ATSP7`/`ATSH` bringen keine `OK`-Antwort. Dann ist es kein App-Problem, und es hilft nur ein Gerat, das SFD2 beherrscht |
| Faktor fuer Zellspannungen (`1E40`-Bereich, `/1000 + 1`) ist in der Community bestaetigt, nicht am Born | Rohwert-Anzeige, der Scan zeigt die Ausreisser |
| MEB-Softwarestand unbekannt | Scan-Report nennt die DID-Liste, damit laesst sich nachtragen, was fehlt |
| Mehrfachrahmen brauchen Flow Control vom Adapter: Serialnummer, Fahrgestellnummer und Lademengen (`0500`, `F190`, `1E32`) werden nicht zusammengesetzt, wenn der Adapter den Flow-Control-Rahmen nicht selbst sendet | im Terminal manuell `30000055555555` nachsenden und die Rahmen von Hand lesen; im Feldtest pruefen, ob der Adapter Flow Control selbst macht (Checkliste Punkt 8) |
| Die CSV-Zeilen "SoC Cockpit Naeherung" und "SoC Anzeige" sind vertauscht beschriftet (erste Zeile zeigt den BMS-Wert) | Export pruefen: die Cockpit-Naeherung liegt typischerweise 2 bis 6 % ueber dem BMS-Wert, das erkennt die Vertauschung |

## Nach dem ersten echten Scan zu tun

1. Die Werte des Scans in `OFFENE_PUNKTE.md` eintragen (Welche DID hat nicht geantwortet?).
2. Die Faktoren, die nicht passen, in `obd\MebDids.kt` nachziehen.
3. Die Community-Beispiele um eigene Born-Werte ergaenzen: die Tests in
   `app\src\test\java\de\bornbattery\app\MebDecodeTest.kt` sind der Ort dafuer.
