# SX4 Diagnose (Android)

Diagnose-App für den **Suzuki SX4** (1. Generation, Typ EY, 1.6 VVT Benziner M16A, 88 kW, Euro 5, EZ 12/2013)
über einen **ELM327-kompatiblen Bluetooth-Adapter** (Bluetooth Classic, SPP). Gelesen wird Standard-OBD-II nach
SAE J1979. Funktionsumfang und Ausbaustufen: siehe [SX4-Diagnose-App_Funktionsbaum.md](SX4-Diagnose-App_Funktionsbaum.md).
Vorbild für Aufbau, Protokolldateien und Demo-Ansatz ist die T4-Diagnose-App (KW1281 über KKL-Kabel).

## Stand 0.1.0 (Vertrag 1: OBD-II-Grundversion)

> **Noch nie am echten Auto gelaufen.** Alles unten ist gegen einen simulierten ELM327 und einen simulierten SX4
> getestet und im Demo-Modus am Pixel 7 Pro durchgeklickt. Bluetooth-Verbindung und Berechtigungsdialog sind
> gebaut, aber auf dem Handy noch nicht ausgeführt. Offen: ein erster Lauf mit dem blauen „OBD II Mini“ am SX4,
> nur lesend.

| Funktion | Stand |
|---|---|
| Bluetooth: Berechtigung „Geräte in der Nähe“ (ab Android 12), gekoppelte Geräte zur Auswahl (OBD-Adapter zuerst), gewähltes Gerät gemerkt | gebaut, am Handy nicht ausgeführt |
| Verbinden in drei Anläufen: SPP sicher → SPP unsicher → RFCOMM Kanal 1 (Ausweg für billige Nachbauten), jeder Versuch im Log | gebaut, ungetestet |
| ELM327-Schicht: Init `ATZ ATE0 ATL0 ATS0 ATH1 ATSP0`, Antwort bis `>`, `SEARCHING...`, Fehlermeldungen (`NO DATA`, `UNABLE TO CONNECT`, `CAN ERROR`, `BUS INIT: ...ERROR`, `?`, `STOPPED` …), Zeitüberschreitung mit Neusynchronisieren, ISO-TP-Mehrfachrahmen mit Kopfzeilen, mehrere antwortende Steuergeräte, K-Line-Zeilen | fertig, nur gegen Simulation (`Elm327Test`, 21 Tests) |
| Robust gegen Nachbauten: Echo trotz ATE0, Leerzeichen trotz ATS0, Leerzeilen, unlesbare Zeichen, abgelehnte AT-Befehle; Füllbytes zählen nicht (Länge aus dem PCI-Byte) | fertig, nur gegen Simulation |
| Adapter-Selbsttest: ATI, AT@1, ATDP/ATDPN, ATRV, ATIGN, ATCS, ATPPS, ATAT1, ATCAF1 + Fahrzeug ansprechen; Urteil „wie ein ELM327“ / „Nachbau, brauchbar“ / „ungeeignet“; Hinweis bei Kennung v1.5 (gab es nur bei Nachbauten). Nur lesende Befehle, danach erneute Init | fertig, gegen sauberen und schlechten simulierten Adapter (`AdapterCheckTest`); am Pixel im Demo gesehen |
| Fahrzeug: Fahrgestellnummer (Mode 09), Protokoll, unterstützte PIDs (Ketten 0100/0120/0140/0160 …) | fertig, nur gegen Simulation |
| Fehler: gespeichert (03), anstehend (07), permanent (0A), P/C/B/U, Einordnung nur aus der Codestruktur (z. B. P03xx = Zündung/Aussetzer), Freeze Frame (Mode 02) | fertig, nur gegen Simulation |
| Bereitschaft (PID 01) für Benziner: Motorkontrollleuchte, Anzahl Fehler, je Prüfprogramm vorhanden/fertig; Hinweis, dass die AU mit leuchtender MIL nicht besteht | fertig, nur gegen Simulation |
| **Fehler löschen (Mode 04)** nur nach Lesen, mit Rückfrage, Warnung zum AU-Bereitschaftsstatus und Pflicht-Haken „Verstanden“. Technisch abgesichert: ohne einmal verwendbare Bestätigung sendet die App nie `04`, mit ihr genau einmal (kein automatisches Wiederholen nach `STOPPED`, dann „bitte neu lesen“); leere Befehle und Steuerzeichen sind gesperrt (der ELM327 würde sonst den letzten Befehl wiederholen bzw. zwei Befehle ausführen) | fertig, getestet; am Pixel im Demo gelöscht |
| Live-Werte: nur was der Wagen meldet und die App umrechnen kann (04, 05, 06–09, 0B–11, 14–1B, 1F, 21, 2F, 30, 31, 33, 34, 42, 46), Auswahl, Durchläufe/s | fertig, Formeln gegen J1979-Beispielbytes getestet, nicht gegen Messgerät |
| Ein Bus-Thread für alle Adapterzugriffe (Live, Knöpfe, Selbsttest überlappen nie); Adapter-Ausfall trennt, „Zündung aus“ nicht | fertig; `BusRulesTest` prüft den Bus-Thread selbst, dass das ViewModel jeden Zugriff darüber leitet, ist nur durch Lesen des Codes belegt (Ausnahme: beim Beenden der App wird der Socket direkt geschlossen) |
| Protokoll jeder Verbindung als Datei (letzte 20, je max. 20 MB), Rohzeilen an/aus, als Datei teilbar | fertig, am Pixel gesehen |
| Demo-Modus: simulierter SX4 mit den PIDs und Prüfprogrammen des echten Wagens (Car-Scanner-Export 02.12.2026), erfundene Fehler P0420 (gespeichert, MIL an, Freeze Frame) und P0301 (anstehend), wahlweise mit schlechtem Nachbau | fertig, am Pixel durchgeklickt |
| CSV-Aufzeichnung, Dashboard, Wartungsbuch, Fehlerklartexte | später, eigene Verträge |

### Was über den echten SX4 bekannt ist

Aus einem Car-Scanner-Export des Nutzers (02.12.2026): Der Wagen meldet die PIDs
01 03 04 05 06 07 0C 0D 0E 0F 10 11 13 15 1C 1F 21 2E 30 31 33 34 42 43 45 47 49 4A 4C.
Also **Luftmasse (10) statt Saugrohrdruck (0B)**, eine **Breitband-Lambdasonde vorn an PID 34** (nicht 14) und die
Sprungsonde hinter dem Kat an 15. Prüfprogramme: Aussetzer, Kraftstoffsystem, Bauteile, Katalysator, Lambdasonde,
Sondenheizung – keine Tankentlüftung, keine AGR. Car Scanner hat sich mit dem Mini-Adapter verbunden; das Protokoll
(vermutlich CAN 11 Bit/500 kBit/s) ist damit nicht belegt.

### Was die Tests prüfen – und was nicht

66 Unit-Tests laufen gegen `SimulatedElm327` (Profile „sauber“ und „billiger Nachbau“) und `SimulatedSx4`.
Beide sind nach Datenblatt bzw. J1979 und nach denselben Annahmen gebaut wie die App. Ein Abspieltest mit
**echten** Adapterantworten fehlt noch: Sobald es eine Protokolldatei vom SX4 gibt, wird daraus ein Test, der
die App Zeile für Zeile gegen den echten Mitschnitt laufen lässt (wie `RealEcuReplayTest` in der T4-App).

## Bauen

Voraussetzungen auf diesem Rechner: JDK 17 (`D:\Tools\jdk-17.0.21+9`), Android SDK (`D:\Android\Sdk`).
`local.properties` wird nicht gebraucht, `ANDROID_HOME` reicht.

```powershell
$env:JAVA_HOME='D:\Tools\jdk-17.0.21+9'; $env:ANDROID_HOME='D:\Android\Sdk'; .\gradlew.bat testDebugUnitTest assembleDebug
```

Die APK liegt danach unter `app\build\outputs\apk\debug\app-debug.apk`.

## Aufs Pixel bringen

USB- oder WLAN-Debugging an, dann:

```powershell
D:\Android\Sdk\platform-tools\adb.exe install -r app\build\outputs\apk\debug\app-debug.apk
```

Alternativ die APK aufs Handy kopieren und antippen („Installation aus unbekannten Quellen“ einmal erlauben).

## Erster Test am Auto (nur lesend)

1. Adapter in die OBD-Buchse (dort, wo Car Scanner schon lief), Zündung an.
2. In den Android-Einstellungen koppeln (Name meist „OBDII“, PIN 1234 oder 0000).
3. App: Demo-Modus aus, **Bluetooth erlauben**, Adapter auswählen, **Verbinden**.
4. **Adapter-Selbsttest** im Reiter Verbindung – zeigt, was der Nachbau kann und was nicht.
5. Reiter **Fahrzeug** (VIN, Protokoll, Bereitschaft), **Fehler lesen**, **Werte** live (Motor im Leerlauf).
6. **Nicht** „Löschen“ tippen – setzt den AU-Bereitschaftsstatus zurück.
7. Reiter **Log** → **Teilen**: Die Protokolldatei
   (`Android/data/de.sx4diag/files/logs/log_<Datum>_<Uhrzeit>_bt.txt`) ist die Grundlage für den Abspieltest.

**Wenn es nicht klappt:**
- „Adapter nicht erreichbar“: Zündung an? Gekoppelt? Läuft gleichzeitig eine andere OBD-App (Car Scanner) mit dem Adapter? Im Log stehen alle drei Verbindungsversuche.
- „Adapter kann ATH1 nicht“: Der Nachbau taugt nicht; Empfehlung vLinker MC+ oder OBDLink.
- „Keine Verbindung zum Fahrzeug (UNABLE TO CONNECT)“: Zündung an, dann im Reiter Fahrzeug „Fahrzeug lesen“.

## Aufbau

| Paket | Inhalt |
|---|---|
| `core` | `TraceLog`, `TraceFileStore` (aus der T4-App), `Clock`, `SingleThreadBus` |
| `elm` | `ElmTransport`, `Elm327`, `ElmFrames` (ISO-TP), `AdapterCheck`, `ClearDtcConfirmation` |
| `obd` | `ObdClient`, `Pids`, `Dtc`, `Readiness` |
| `bt` | `BluetoothAccess`, `BluetoothElmTransport` |
| `sim` | `SimulatedElm327`, `AdapterProfile`, `SimulatedSx4` (Tests und Demo) |
| Wurzel | `DiagSession` (Abläufe, ohne Android testbar), `DiagViewModel`, `BusRules`, `MainActivity` |
| `ui` | Compose-Reiter Verbindung, Fahrzeug, Fehler, Werte, Log |

`elm`, `obd`, `sim` und `DiagSession` haben keine Android-Abhängigkeit und laufen in reinen JVM-Tests.
