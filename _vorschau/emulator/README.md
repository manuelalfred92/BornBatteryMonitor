# Geraetbilder der Tabs

Fotos der App auf dem Emulator-Abbild `kreuzwort_api35` (API 35, x86_64,
1080 x 2400 px), ohne Fenster, mit Swiftshader-Software-Renderer.

| Name                     | Bedeutung                                        |
|--------------------------|--------------------------------------------------|
| `vor-360-<Tab>.png`      | vor der Layout-Kur, Dichte 480 = 360 dp Breite   |
| `vor-411-<Tab>.png`      | vor der Kur, Dichte 420 = 411 dp Breite          |
| `nach-360-<Tab>.png`     | nach der Kur, 360 dp                             |
| `nach-411-<Tab>.png`     | nach der Kur, 411 dp                             |

Der Tab fuer die Verbindung heisst in `vor-*` noch "Verbinden", in `nach-*`
"Adapter" - das Kurzwort ist die Antwort auf den umfallenden Leistennamen.

## Bilder neu machen

```powershell
cmd /c C:\Users\manue\Documents\Strata\Workspace\_tools\umgebung.cmd | ForEach-Object { if ($_ -match '^[A-Z_]+=.+$') { $k,$v = $_ -split '=',2; Set-Item "Env:$k" $v } }
& "$env:ANDROID_HOME\emulator\emulator.exe" -avd kreuzwort_api35 -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect -netfast -no-snapshot-save
# im zweiten Fenster, wenn `adb shell getprop sys.boot_completed` = 1:
& "$env:ADB_BIN" install -r -g app\build\outputs\apk\debug\app-debug.apk
& "$env:ADB_BIN" shell am force-stop de.bornbattery.app
& "$env:ADB_BIN" shell am start -W -n de.bornbattery.app/.MainActivity
& "$env:ADB_BIN" shell wm density 480          # 360 dp, das schmale Zielgeraet
& "$env:ADB_BIN" shell wm density 420          # 411 dp, das breite
& "$env:ADB_BIN" shell uiautomator dump /sdcard/d.xml
& "$env:ADB_BIN" pull /sdcard/d.xml _vorschau\emulator\dump.xml
& "$env:ADB_BIN" shell input tap 320 2274      # Tab "Live" in der untersten Leiste
& "$env:ADB_BIN" shell screencap -p /sdcard/s.png
& "$env:ADB_BIN" pull /sdcard/s.png _vorschau\emulator\nach-411-Live.png
```

## Was beim Aufnehmen stoerisch ist

- Der Emulator braucht bis zu 15 s fuer einen Bildwechsel. Darum nicht blind
  `Start-Sleep` verwenden, sondern den MD5-Hash des Bildes abfragen, bis er
  sich aendert.
- Die Datenpartition des Abbilds ist fluechtig: nach einem Neustart ist die
  App weg und muss erneut installiert werden.
- Die Dichte wird mit `wm density` gesetzt; die App danach mit
  `am force-stop` und `am start` neu starten, sonst werden die Bilder bei der
  alten Dichte aufgenommen.
- Die Mittelpunkte der Leistentexte stehen im `uiautomator dump`
  (`bounds`-Angabe des Textknotens). Bei 1080 px Breite: 100 / 320 / 540 /
  760 / 980, y = 2274 bei Dichte 420 und 2256 bei Dichte 480.
