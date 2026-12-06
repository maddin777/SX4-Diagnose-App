# SX4 Diagnose – OBD-II-Diagnose-App für Android

Eine private Hobby-App, mit der sich ein **Suzuki SX4** (1. Generation, 1.6 VVT) über einen günstigen
**ELM327-Bluetooth-Adapter** auslesen lässt: Fehlerspeicher, Live-Werte, Verbrauch, Wartungsbuch. Sie ist aus dem Wunsch
entstanden, Car-Scanner-ähnliche Funktionen auf Deutsch und mit verständlichen Erklärungen zu bekommen.

> **Hinweis:** Das ist ein privates Projekt, keine Werkstatt-Software. Es besteht keine Verbindung zu Suzuki, und es gibt
> keine Gewähr. Die App liest nur. Die Funktion „Fehler löschen“ (OBD-Mode 04) ist eingebaut, hinter einer Rückfrage und
> einer Warnung, setzt aber den Bereitschaftsstatus für die Abgasuntersuchung zurück. Nutzung auf eigene Verantwortung.

## Was die App kann

- **Verbinden** mit einem gekoppelten ELM327-Adapter (Bluetooth Classic) in drei Anläufen, auch mit billigen Nachbauten.
- **Adapter-Selbsttest**: zeigt, ob der Adapter echt, ein brauchbarer Nachbau oder ungeeignet ist.
- **Fahrzeug und Fehler**: Protokoll, unterstützte Messwerte, Fehlercodes (gespeichert, anstehend, permanent) mit Einordnung,
  Freeze Frame, Bereitschaft der Prüfprogramme.
- **Live-Werte** mit Umrechnung (Drehzahl, Temperaturen, Luftmasse, Lambda, Zündzeitpunkt …) und Aufzeichnung als **CSV**
- **Fahrt aufzeichnen und später auswerten:** Während der Fahrt schreibt die App jede Messrunde als Zeile in eine **CSV-Datei** (alle Werte des Wagens plus berechneter Verbrauch, Zeit und Uhrzeit, Semikolon und Dezimalkomma, direkt in deutschem Excel lesbar). Die Aufnahme läuft auch bei ausgeschaltetem Bildschirm weiter. Zu Beginn und am Ende liest die App den Fehlerspeicher (nur lesend) und legt das Ergebnis im Wartungsbuch ab. Die Dateien lassen sich in der App teilen, am Rechner auswerten (Diagramme, Verbrauch, Vergleich von Fahrten) und als Protokoll weitergeben. Zusätzlich speichert die App von jeder Verbindung ein Rohprotokoll.
  (Semikolon und Dezimalkomma, direkt in deutschem Excel lesbar).
- **Berechneter Verbrauch** aus Luftmasse und Lambda (Schätzung).
- **Dashboard** im Vollbild mit Klartext-Deutung der Werte, läuft auch bei ausgeschaltetem Bildschirm weiter.
- **Wartungsbuch** nach Intervallen aus dem Bordbuch, mit Historie, Export per Mail und Sicherung als Datei in Google Drive.
- **Demo-Modus** mit simuliertem Fahrzeug – zum Ausprobieren ganz ohne Auto und Adapter.

## Screenshots

Alle Bilder stammen aus dem Demo-Modus (simulierter SX4, erfundene Werte und Fehler).

<img src="docs/screenshots/01-verbindung.png" alt="Verbindung" width="220"> <img src="docs/screenshots/02-fahrzeug.png" alt="Fahrzeug" width="220"> <img src="docs/screenshots/03-fehler.png" alt="Fehler" width="220">

<img src="docs/screenshots/04-werte.png" alt="Live-Werte" width="220"> <img src="docs/screenshots/05-dashboard-motor.png" alt="Dashboard Motor" width="220"> <img src="docs/screenshots/06-dashboard-verbrauch.png" alt="Dashboard Verbrauch" width="220">

## Was du brauchst

- Android-Handy (die App ist unter dem Paketnamen `de.sx4diag` gebaut).
- Einen ELM327-Bluetooth-Adapter. Ein „OBD II Mini“ hat funktioniert; empfohlen sind vLinker MC+ oder OBDLink.
- Zum Bauen: JDK 17, Android SDK. Ein Android-Studio-Projekt ist nicht nötig, der Gradle-Wrapper liegt bei.

## Schnellstart

```powershell
# Pfade an deinen Rechner anpassen
$env:JAVA_HOME  = 'C:\Pfad\zu\jdk-17'
$env:ANDROID_HOME = 'C:\Pfad\zu\Android\Sdk'
.\gradlew.bat testDebugUnitTest assembleDebug
```

Die APK liegt danach unter `app\build\outputs\apk\debug\app-debug.apk`. Installieren per USB mit `adb install -r` oder die
Datei aufs Handy kopieren. Beim ersten Start den Demo-Modus ausprobieren; am Auto Adapter einstecken, Zündung an, in den
Android-Einstellungen koppeln und in der App „Verbinden“ wählen.

## Projektstand und Grenzen

Der Code ist durch Tests abgesichert, die gegen simulierte Steuergeräte und gegen einen echten Mitschnitt vom SX4
laufen. Viele Funktionen wurden **noch nicht am echten Auto** erprobt; das steht im Detail in der Tabelle weiter unten.
Die Grenzwerte im Dashboard sind allgemeines OBD-Wissen für Benziner, keine Herstellerangaben.

Der Rest dieser Datei ist die ausführliche technische Dokumentation des Projekts (auf Deutsch): Funktionsstand, Quellen
der Wartungsintervalle, Deutungsgrenzen, Aufbau der Pakete.

## Lizenz

MIT-Lizenz, siehe [LICENSE](LICENSE).

---
# SX4 Diagnose (Android)

Diagnose-App für den **Suzuki SX4** (1. Generation, Typ EY, 1.6 VVT Benziner M16A, 88 kW, Euro 5, EZ 12/2013)
über einen **ELM327-kompatiblen Bluetooth-Adapter** (Bluetooth Classic, SPP). Gelesen wird Standard-OBD-II nach
SAE J1979. Funktionsumfang und Ausbaustufen: siehe [SX4-Diagnose-App_Funktionsbaum.md](SX4-Diagnose-App_Funktionsbaum.md).
Vorbild für Aufbau, Protokolldateien und Demo-Ansatz ist die T4-Diagnose-App (KW1281 über KKL-Kabel).

## Stand 0.1.0 (Verträge 1 bis 7)

> **Erster echter Lauf am SX4 am 02.12.2026** – Pixel 7 Pro, blauer „OBD II Mini“-Adapter, nur gelesen:
> Verbinden, Fahrzeug lesen, Adapter-Selbsttest, Fehler lesen, Live-Werte. Der Mitschnitt liegt als
> `app/src/test/resources/real/SX4-Diagnose_2026-12-02_12-08-54-710_bt.txt` im Projekt; `RealSx4ReplayTest`
> spielt ihn ab. **Am Auto noch nie gemacht:** Fehler löschen (Mode 04), ein Freeze Frame mit echtem Fehler,
> Fahrt mit Geschwindigkeit > 0.

| Funktion | Stand |
|---|---|
| Bluetooth: Berechtigung „Geräte in der Nähe“ (ab Android 12), gekoppelte Geräte zur Auswahl (OBD-Adapter zuerst), gewähltes Gerät gemerkt | **am SX4 gelaufen** |
| Verbinden in drei Anläufen: SPP sicher → SPP unsicher → RFCOMM Kanal 1 (Ausweg für billige Nachbauten), jeder Versuch im Log | **SPP sicher am SX4 beim ersten Versuch**; die beiden Auswege ungetestet |
| ELM327-Schicht: Init `ATZ ATE0 ATL0 ATS0 ATH1 ATSP0`, Antwort bis `>`, `SEARCHING...`, Fehlermeldungen (`NO DATA`, `UNABLE TO CONNECT`, `CAN ERROR`, `BUS INIT: ...ERROR`, `?`, `STOPPED` …), Zeitüberschreitung mit Neusynchronisieren, ISO-TP-Mehrfachrahmen mit Kopfzeilen, mehrere antwortende Steuergeräte, K-Line-Zeilen | **am SX4: Init, SEARCHING, NO DATA, Einzelrahmen**; der Rest nur gegen Simulation (`Elm327Test`) – der SX4 schickt bei diesen Diensten keine Mehrfachrahmen |
| Robust gegen Nachbauten: Echo trotz ATE0, Leerzeichen trotz ATS0, Leerzeilen, unlesbare Zeichen, abgelehnte AT-Befehle; Füllbytes zählen nicht (Länge aus dem PCI-Byte) | nur gegen Simulation – der Mini-Adapter hält sich an E0/L0/S0 |
| Adapter-Selbsttest: ATI, AT@1, ATDP/ATDPN, ATRV, ATIGN, ATCS, ATPPS, ATAT1, ATCAF1 + Fahrzeug ansprechen; Urteil „wie ein ELM327“ / „Nachbau, brauchbar“ / „ungeeignet“; Hinweise bei Kennung v1.5 (gab es nur bei Nachbauten) und bei Befehlen, die nur „OK“ statt eines Werts liefern | **am SX4 gelaufen**: „ELM327 v1.5“, ATPPS abgelehnt, ATIGN/ATCS nur „OK“ → „Nachbau, brauchbar“ |
| Fahrzeug: Protokoll, unterstützte PIDs (Ketten 0100/0120/0140/0160 …), Fahrgestellnummer (Mode 09) | **am SX4**: CAN 11 Bit/500 kBit/s (A6), 29 PIDs. **Der SX4 liefert keine Fahrgestellnummer** (0902 → NO DATA); die App zeigt „vom Fahrzeug nicht geliefert“. VIN-Dekodierung nur gegen Simulation |
| Fehler: gespeichert (03), anstehend (07), permanent (0A), P/C/B/U, Einordnung nur aus der Codestruktur (z. B. P03xx = Zündung/Aussetzer), Freeze Frame (Mode 02) | **am SX4: 03/07 gelesen (keine Fehler), 0A nicht unterstützt, Freeze-Frame-Abfrage (keiner gespeichert)**; Codes und Freeze-Frame-Werte nur gegen Simulation |
| Bereitschaft (PID 01) für Benziner: Motorkontrollleuchte, Anzahl Fehler, je Prüfprogramm vorhanden/fertig; Hinweis, dass die AU mit leuchtender MIL nicht besteht | **am SX4**: Kat und Lambdasonde offen, Sondenheizung wurde während der Sitzung fertig |
| **Fehler löschen (Mode 04)** nur nach Lesen, mit Rückfrage, Warnung zum AU-Bereitschaftsstatus und Pflicht-Haken „Verstanden“. Technisch abgesichert: ohne einmal verwendbare Bestätigung sendet die App nie `04`, mit ihr genau einmal (kein automatisches Wiederholen nach `STOPPED`, dann „bitte neu lesen“); leere Befehle und Steuerzeichen sind gesperrt (der ELM327 würde sonst den letzten Befehl wiederholen bzw. zwei Befehle ausführen) | fertig, getestet; am Pixel im Demo gelöscht; **am Auto nie gesendet** |
| Live-Werte: nur was der Wagen meldet und die App umrechnen kann (03, 04, 05, 06–09, 0B–11, 14–1B, 1F, 21, 2E, 2F, 30, 31, 33, 34, 42, 43, 45, 46, 47, 49, 4A, 4C), Auswahl, Durchläufe/s. Regelkreisstatus (03) als Satz mit Deutung (geregelt – warm / ungeregelt – Kaltstart / Schub oder Volllast / Fehler / geregelt, aber Sondenfehler) | **am SX4: 18 Werte**; die 8 seit Vertrag 4 (03, 2E, 43, 45, 47, 49, 4A, 4C) meldet der SX4, am Auto aber noch nie gelesen – nur gegen Handrechnung und Demo geprüft; Umrechnung im Abspieltest von Hand nachgerechnet; nicht mit einem Messgerät verglichen. Im Mittel etwa 100 ms je Wert (gemessen 60–180 ms, Protokollsuche bis 240 ms), 18 Werte ≈ 1,8–2 s je Durchlauf |
| Ein Bus-Thread für alle Adapterzugriffe (Live, Knöpfe, Selbsttest überlappen nie); Adapter-Ausfall trennt, „Zündung aus“ nicht | fertig; `BusRulesTest` prüft den Bus-Thread selbst, dass das ViewModel jeden Zugriff darüber leitet, ist nur durch Lesen des Codes belegt (Ausnahme: beim Beenden der App wird der Socket direkt geschlossen) |
| Protokoll jeder Verbindung als Datei `SX4-Diagnose_<Datum>_<Uhrzeit>_<bt\|demo>.txt` (Zeit ab Verbindungsbeginn, letzte 20, je max. 20 MB), Rohzeilen an/aus, als Datei teilbar; ältere `log_…`-Dateien bleiben sichtbar | **am SX4 gelaufen** (damals noch `log_…`) |
| Demo-Modus: simulierter SX4 mit PIDs, Prüfprogrammen und fehlender VIN wie beim echten Wagen, Adapter wie der Mini (`OBD_II_MINI`, ~90 ms je Anfrage), erfundene Fehler P0420 (gespeichert, MIL an, Freeze Frame) und P0301 (anstehend); wahlweise schlechter Nachbau | fertig, am Pixel durchgeklickt |
| Reiter **Wartung**: Wartungsplan nach dem **Bordbuch des SX4** (S. 8-3 bis 8-6, Benziner, Takt 15.000 km / 12 Monate; 28 Punkte mit Prüfen/Wechseln und Seitenangabe, dazu HU/AU nach Gesetz 3 Jahre, dann 2; Herkunft je Punkt siehe unten), es gilt was zuerst kommt; ein Wechsel zählt auch als Prüfung; Kühlmittel blau erstmals 150.000 km / 96 Monate, dann 75.000 / 48; extreme Fahrbedingungen A–H einzeln wählbar (nur Punkte mit passendem Code werden kürzer, Radlager nur bei B/C/D/H); Ausstattung wählbar (Iridium/Nickel, Kühlmittel blau/grün, Getriebeöl original/anderes, Trommelbremsen); Status überfällig / noch nie eingetragen / bald (≤ 1.500 km oder ≤ 60 Tage) / ok; Intervalle änderbar | fertig; `MaintenancePlanTest` spielt alle 24 Rasterzeilen des Hefts mit der echten Rechnung nach; am Pixel durchgeklickt |
| Historie: Einträge (Datum auch nur Monat/Jahr, km, Art, Text, Kosten, Werkstatt, erledigte Punkte) anlegen, bearbeiten, löschen mit Rückfrage; km-Stand von Hand (der SX4 meldet keinen über OBD); Hauptkopie `files/wartung/wartungsbuch.json`, kaputte Datei sperrt Änderungen statt sie zu überschreiben | fertig, am Pixel gesehen; keine Vorbelegung – frühere Wartungen trägt der Nutzer ein |
| Sicherung **`SX4-Wartungsbuch.md` in Google Drive** über den Android-Dateidialog (keine Google-Anmeldung in der App): nach jeder Änderung überschrieben, oben lesbar, unten die Daten als JSON-Block; „Aus Drive laden“ / vorhandene Datei wählen stellt den Stand wieder her; nur ein echtes SX4-Wartungsbuch mit Einträgen wird geladen (nie ein leeres, fremdes oder das des T4) | Logik getestet (`MaintenanceExportTest`); am Pixel am 02.12.2026 gespeichert und nach Löschen der lokalen Datei aus Drive wiederhergestellt |
| Export per Mail: nur Mail-Apps, Empfänger vorbelegt (änderbar), Fälligkeiten und Historie als Text, CSV `SX4-Wartungsbuch_<Datum>.csv` (Semikolon, Dezimalkomma, UTF-8 mit BOM) | Logik getestet; am Pixel nicht gesendet |
| **CSV-Aufzeichnung** im Reiter Werte, während Live läuft: eine Zeile je Durchlauf, Spalten „Zeit [s]; Uhrzeit; <Wert> [Einheit] …“ in Leserichtung, fest ab Start (fehlender Wert = leere Zelle), Zustände als Text; Semikolon, Dezimalkomma, UTF-8 mit BOM (deutsches Excel). Dateien `SX4-Aufzeichnung_<Datum>_<Uhrzeit>_<bt\|demo>.csv` unter `Android/data/de.sx4diag/files/recordings`, letzte 30, je max. 50 MB; Liste mit Teilen und Löschen; Bildschirm bleibt während der Aufnahme an; Anhalten/Trennen/Fehler beenden die Datei. Selten: kommt der Speicher nicht nach oder ist die Datei 50 MB groß, steht dort eine Hinweiszeile „# …“ statt Werten | Format und Ablauf getestet (`CsvRecordingTest`, `RecordingTest`, echte Durchläufe im `RealSx4ReplayTest`); **am SX4 aufgenommen (Fahrt 04.12.2026, 12:51 min bis 95 km/h)** – dabei brach die Aufnahme nach dem Ausschalten des Bildschirms ab (vor Vertrag 6, siehe unten). Seit Vertrag 7 immer mit allen Werten, siehe nächste Zeile |
| **Aufnahme mit allen Werten und Fehlerscan** (Vertrag 7): jede Aufnahme hat **alle vom Wagen gemeldeten Werte plus Verbrauch** als Spalten – egal welche Dashboard-Seite oder Werte-Auswahl offen ist. Abfrage während der Aufnahme: sichtbare Seite bzw. Auswahl plus Kühlmittel, Drehzahl, Geschwindigkeit, Luftmasse und Lambda in jeder Runde, die übrigen Werte reihum, 4 je Runde (Zelle leer, wenn der Wert in dieser Runde nicht dran war); ohne Aufnahme wie bisher nur die Auswahl. Werte-Liste und Dashboard zeigen nur die Auswahl. Gerechnet für den SX4 (70–130 ms je Anfrage): 10 schnelle + 16 übrige Werte → eine Zeile alle 1,0–1,9 s, jeder übrige Wert alle 4–7,5 s; 6 schnelle + 20 übrige → 0,75–1,35 s, übrige alle 4–7 s; alle 26 im Werte-Tab gewählt → jeder Wert jede Zeile, 1,9–3,4 s. **Fehlerscan** beim Start (vor der ersten Zeile, im Demo ≈ 2 s, weil der Freeze Frame jeden Wert einzeln liest) und am Ende (Aufnahme stoppen, Anhalten, „Beenden“, Dashboard schließen): Mode 03, 07, 0A, Freeze Frame, PID 01 an alle OBD-Steuergeräte (Adresse 7DF) – **nur lesen, nie Mode 04**; Zusammenfassung im Protokoll („Fehlerscan Start: …“). **Wartungsbuch:** je Aufnahme ein Befund „Fehlerscan Aufnahme: <Codes>“ bzw. „… keine Fehler“ mit beiden Scans, Dateiname der CSV und km-Stand des Wartungsbuchs, geschrieben am Ende; bei Trennen oder Fehler der Abfrage ohne Endscan, Titel „(Ende nicht gelesen)“ und Grund im Text; antwortet beim Endscan kein Steuergerät (z. B. Zündung schon aus), ebenso „(Ende nicht gelesen)“ – nie „keine Fehler“, wenn nichts gelesen wurde. Demo-Modus und Aufnahmen ohne Zeile schreiben keinen Eintrag. Lokal sofort; nach Drive sofort, wenn der Reiter Wartung in dieser Sitzung schon offen war, sonst beim nächsten Öffnen des Reiters – auch nach einem Neustart der App (Merker-Datei `wartungsbuch.json.drive-offen` neben dem Buch; gehen die App-Daten verloren, ist auch der Merker weg, ohne Buchdatei zählt der Merker nicht – ein leeres Buch überschreibt Drive also nie von selbst). Wer gleich nach dem Öffnen „Aus Drive laden“ wählt, bevor die Sicherung durch ist, ersetzt den Befund. Grenze: wird die App mitten in der Aufnahme beendet – Wegwischen aus der Übersicht (am Pixel beendet Android den Prozess sofort, das Protokoll bricht mitten in einer Abfrage ab), Absturz, Akku –, fehlt der Eintrag ganz; der Startscan steht dann nur im Protokoll, die CSV ist bis zur letzten Zeile da. Räumt Android die App geordnet ab (z. B. „Zurück“ im Hauptbildschirm unter Android 8–11), entsteht ein Eintrag „(Ende nicht gelesen)“ mit Grund „App geschlossen“ (nur aus dem Code, am Gerät nicht nachgestellt) | Abfrageplan, Texte und gemeinsamer Wartungsbuch-Speicher getestet (`RecordingScheduleTest`, `FaultScanReportTest`, `MaintenanceRepositoryTest` mit zwei gleichzeitigen Schreibern); Ablauf gegen den Simulator mit Mitschnitt aller Befehle – Start und Ende senden 03/07/0A/02xx/0101, nie 04, Trennen sendet nichts (`ScannedRecordingTest`); **am Pixel im Demo belegt** (05.12.2026, Seite „Motor“, Seitenwechsel während der Aufnahme: 32 Spalten, 70 Zeilen, eine Zeile ≈ 1 s, übrige Werte jede 5. Zeile, beide Scans im Protokoll, Wartungsbuch byte-gleich; `PixelAllValuesRecordingTest`). **Am SX4 noch nicht** – die Raten dort sind gerechnet; ob außer 7E8 weitere Steuergeräte antworten und was der Endscan bei schon ausgeschalteter Zündung liefert, ist ungeprüft |
| **Läuft bei ausgeschaltetem Bildschirm weiter** (Vertrag 6): solange Live läuft (Werte, Aufnahme, Dashboard), hält ein Vordergrunddienst (`connectedDevice`) die App im Vordergrund und die CPU wach; Benachrichtigung „SX4 Diagnose: Aufnahme läuft“ mit „123 Zeilen · 4:05 min · 1,4 /s“ und Knopf **Beenden** (ab Android 13 fragt die App einmal nach Benachrichtigungen; ohne Erlaubnis läuft der Dienst unsichtbar). „Beenden“ schließt auch ein offenes Dashboard. Grenzen: „Zurück“ im Dashboard schließt das Dashboard und beendet die Abfrage; „Zurück“ im Hauptbildschirm schickt die App ab Android 12 nur in den Hintergrund (Abfrage und Aufnahme laufen weiter, bis „Beenden“, Anhalten oder Trennen), unter Android 8–11 beendet es die App und damit alles; das Wegwischen aus der Übersicht beendet immer alles; Energiesparmodus und Hersteller-Akkusparen können trotzdem eingreifen (Pixel: nicht beobachtet); Wach-Halter höchstens 6 h; geprüft nur unter Android 17 (Pixel), nicht unter 14/15 | **am Pixel belegt**: Demo-Aufnahme 5:34 min mit Bildschirm aus (Gerät „Dozing“), 133 Zeilen, Abstand höchstens 2,73 s, keine Lücke über 3 s (`RecordingGapsTest` mit der gezogenen Datei); „Beenden“ stoppt Dienst, Wach-Halter und Aufnahme. Am SX4: laut Auswertung der Fahrt vom 05.12.2026 (Planungssitzung) keine Lücke über 3 s mit Bildschirm aus – die Datei liegt nicht im Projekt, im Test nicht belegt |
| **Verbrauch berechnet** (Karte im Reiter Werte und zwei CSV-Spalten): l/h = Luftmasse (PID 10) / (14,4 × Lambda) × 3600 / 745 g/l – Super E5 (14,4 kg Luft je kg bei bis 5 % Ethanol), Lambda aus der Breitbandsonde (PID 34, sonst 1,0); Lambda ≥ 1,8 gilt als Schubabschaltung (0 l/h); l/100 km ab 5 km/h | gegen Handrechnung getestet (`FuelTest`); eine **Schätzung, etwa ±10 %** (Toleranz Luftmassenmesser, Kraftstoffdichte, Lambda); nicht mit Tankquittungen verglichen. **Schuberkennung und l/100 km nie mit echten Daten gesehen** – es gibt noch keinen Mitschnitt einer Fahrt |
| **Dashboard** (Reiter Werte → „Dashboard (Vollbild)“): 6 Seiten zum Wischen – Motor, Verbrauch, Gemisch und Abgas, Last und Zündung, Elektrik und Umgebung, AU-Bereitschaft; je Kachel große Zahl, Einheit, **Deutung im Klartext** mit Farbe (grün gut / grau neutral / gelb Hinweis / rot Warnung) und min/max der Fahrt; Fahrtwerte ab Öffnen (Zeit, Strecke, Ø l/100 km ab 0,5 km); Aufnahme als CSV; Hoch- (2 Spalten) und Querformat (3 Spalten); Bildschirm bleibt an; Schließen beendet Abfrage und Aufnahme | Deutungen und Fahrtwerte gegen Handrechnung getestet (`InterpretationTest`, `TripTest`, `DashboardTest`); am Pixel im Demo (dunkles Design) hoch und quer gesehen; **am SX4 noch nicht**, Fahrtwerte nie mit echter Fahrt |
| Fehlerklartexte | später, eigener Vertrag |

### Woher die Wartungsintervalle stammen

Quelle ist das **Bordbuch des Nutzers** (Fotos der Seiten 8-3 bis 8-6 vom 02.12.2026; nicht die ManualsLib-Seiten
mit Takt 20.000 km, die für diesen Wagen nicht gelten). Raster S. 8-3/8-4: Spalten 15–90 tausend km = 12–72 Monate,
Ü = prüfen, A = auswechseln. Die App zeigt an jeder Zeile die Quelle: „Bordbuch S. …“, „Gesetz“ oder „eigene Angabe“
(vom Nutzer im Reiter geändert; ersetzt auch ein Erstintervall).

| Punkt | normal (km / Monate) | bei Bedingung | Quelle |
|---|---|---|---|
| Antriebsriemen prüfen / wechseln | 45.000 / 36 · 90.000 / 72 | B C D: 15.000 / 12 · 45.000 / 36 | Bordbuch 8-3, 8-6 |
| Ventilspiel prüfen | 30.000 / 24 | – | Bordbuch 8-3 |
| Motoröl und Ölfilter wechseln | 15.000 / 12 | A C D E F H: 7.500 / 6 | Bordbuch 8-3, 8-6 |
| Kühlmittel blau (LLC Super) / grün wechseln | erstmals 150.000 / 96, dann 75.000 / 48 · grün 45.000 / 36 | – | Bordbuch 8-3 |
| Abgasanlage prüfen | 30.000 / 24 | – | Bordbuch 8-3 |
| Zündkerzen Iridium / Nickel wechseln | 105.000 / 84 · 45.000 / 36 | A B C E F H: 30.000 / 24 · 10.000 / 8 | Bordbuch 8-3, 8-6 |
| Luftfilter prüfen / wechseln | 15.000 / 12 · 45.000 / 36 | C: alle 2.500 km · 30.000 / 24 | Bordbuch 8-3, 8-6 |
| Kraftstoffleitungen / Kraftstofftank prüfen | 30.000 / 24 · 45.000 / 36 | – | Bordbuch 8-3 |
| Kurbelgehäuse-Entlüftung / Kraftstoffverdunstung prüfen | 90.000 / 72 | – | Bordbuch 8-4 |
| Bremsscheiben und -klötze / Trommeln (falls vorhanden) prüfen | 15.000 / 12 · 30.000 / 24 | – | Bordbuch 8-4 |
| Bremsleitungen prüfen / Bremsflüssigkeit wechseln | 30.000 / 24 | – | Bordbuch 8-4 |
| Kupplung, Aufhängung, Lenkung prüfen | 30.000 / 24 | – | Bordbuch 8-4 |
| Reifen/Räder prüfen | 15.000 / 12 | – | Bordbuch 8-4 |
| Antriebsachsmanschetten prüfen | 45.000 / 36 | B D E H: 15.000 / 12 | Bordbuch 8-4, 8-6 |
| Schaltgetriebeöl original 75W-80 prüfen / wechseln | 45.000 / 36 · 150.000 / 120 | B E H: 15.000 / 12 · 75.000 / 60 | Bordbuch 8-4, 8-6 |
| Schaltgetriebeöl nicht original wechseln | 45.000 / 36 | B E H: erstmals 15.000 / 12, dann 30.000 / 24 | Bordbuch 8-4, 8-6 |
| Radlager prüfen | nur bei Bedingung | B C D H: 15.000 / 12 | Bordbuch 8-6 |
| Verriegelungen, Scharniere, Schlösser prüfen | 30.000 / 24 | – | Bordbuch 8-4 |
| Filtereinsatz Klimaanlage prüfen / wechseln | 30.000 / 24 · 45.000 / 36 | C D: gleiches Intervall, häufiger reinigen | Bordbuch 8-4, 8-6 |
| Hauptuntersuchung mit AU | erstmals 36 Monate, dann 24 | – | Gesetz (StVZO), nicht Bordbuch |

Bewusste Abweichungen und Annahmen:
- **Einmalige Neuwagen-Prüfungen** nach 15.000 km / 12 Monaten (5-4 Handbremse, 6-6 Getriebeöl „Ü*1“) werden nicht
  gerechnet, sondern als erledigter Hinweis gezeigt: der Wagen hat rund 117.000 km (Entscheidung des Nutzers, 02.12.2026).
  Der Rastertest prüft die Heftzeilen trotzdem wörtlich und verlangt für diese Spalte den Hinweis.
- Weggelassen: Diesel (Klasse 2: Steuerriemen, Kraftstofffilter), Automatik und reine 4WD-Zeilen (Verteiler-/Hinterachsgetriebe).
- **Antriebsachsmanschetten** stehen im Heft als „(4WD)“, sind aber aufgenommen, weil auch der Frontantrieb sie hat.
- Die Zeilen **6-10 Verriegelungen** und **6-11 Klimafilter** waren auf dem Foto versetzt und wurden nach der
  Zeilenreihenfolge zugeordnet; vom Nutzer nicht einzeln bestätigt.
- Vorbelegt sind Iridiumkerzen, Kühlmittel blau, Original-Getriebeöl und Trommelbremsen; alles in der App umstellbar.

### Dashboard: Seiten, Abfrage und Deutungen

Jede Seite fragt nur ihre eigenen Werte ab, dazu Kühlmittel, Drehzahl und Geschwindigkeit (für die Deutung) und
Luftmasse und Lambda (Verbrauch und Fahrtschnitt laufen beim Blättern weiter): 5–11 statt 26 Werte. Die angezeigte
Rate zählt die ganze Runde (Abfrage + 50 ms Pause), so wie die CSV-Zeilen kommen; im Demo etwa 1–2 je Sekunde
(mit allen 26 Werten 0,4). Leerlauf heißt für die Deutungen: Motor läuft (über 400 1/min), Stand (unter 1 km/h) und
unter 1500 1/min; warm heißt Kühlmittel ab 80 °C. Werte, die ein Wagen nicht meldet, fallen samt Kachel weg.

**Die Grenzwerte sind allgemeines OBD- und Werkstattwissen für Benzin-Saugmotoren, keine Suzuki-Angaben – für den
SX4 nicht geprüft.** Die App schreibt das unter jede Seite. Alle Grenzen stehen als Konstanten in `dash/Interpretation.kt` (`Limits`).

| Wert | gut (grün) | Hinweis (gelb) | Warnung (rot) | sonst |
|---|---|---|---|---|
| Regelkreis (03) | geregelt – warm | – | Fehler / Sondenfehler: Fehlerspeicher lesen | Kaltstart, Schub/Volllast, kein Status |
| Kühlmittel | 80–105 °C Betriebstemperatur | 105–112 °C heiß (Stau, Lüfter) | ab 112 °C: anhalten | unter 60 kalt, 60–80 wird warm |
| Korrektur lang | ±5 % unauffällig | bis ±10 % leicht mager/fett | über +10 % Falschluft? / unter −10 % Einspritzdüse oder Sonde? | (kalt mit Vermerk) |
| Korrektur kurz (erst warm) | ±10 % | bis ±25 % | darüber | kalt: nicht bewertet |
| Lambda vor Kat | 0,97–1,03 | – | – | unter 0,90 fett (Volllast/Kaltstart), 0,90–0,97 etwas fett, über 1,03 mager, ab 1,8 Schub |
| Sonde hinter Kat | warm 0,5–0,9 V „Kat arbeitet“ | – | – | unter 0,2 V Schub; sonst Erklärung |
| Bordspannung, Motor an | 13,5–14,8 V lädt | 13,2–13,5 schwach, 14,8–15,0 kräftig | unter 13,2 lädt nicht, über 15,0 Überspannung | – |
| Bordspannung, Motor aus | ab 12,4 V voll | 12,0–12,4 halb | unter 12,0 schwach | – |
| Zündzeitpunkt | – | nach OT (spät: Warmlauf/Klopfen) | – | Erklärung |
| Ansaugluft | – | über 60 °C | – | kühle Luft = mehr Leistung |
| Luftmasse (warmer Leerlauf) | ab 1,5 g/s | unter 1,5 g/s (Luftmassenmesser/Falschluft?) | – | Fahrt: Erklärung |
| Drehzahl | – | über 6000 1/min | – | Motor aus (bis 400), Leerlauf, Kaltstart-Leerlauf, Fahrbetrieb |
| Verbrauch jetzt und Schnitt der Fahrt | Schub; unter 6 l/100 km | Leerlauf über 1,5 l/h; über 9 l/100 km | – | 6–9 normal |
| Last (berechnet) | – | – | – | unter 20 % wenig, 20–70 % Teillast, darüber hoch |
| km mit Kontrollleuchte | 0 | – | über 0: Fehler lesen | – |
| km seit Fehlerlöschen | – | unter 100 km (AU-Bereitschaft?) | – | 0 km: frisch gelöscht oder nicht gezählt |
| Prüfprogramme (PID 01) | alle fertig | offene nennen | MIL an: AU nicht bestanden | – |

Alle übrigen Werte (Last, Gaspedal, Drosselklappen, Tankentlüftung, Laufzeit, Warmläufe, Luftdruck als Höhe,
Geschwindigkeit) bekommen einen erklärenden Satz ohne Bewertung.

**Was das Dashboard nicht kann**, weil der SX4 es über OBD nicht meldet: Öltemperatur, Öldruck, Tankfüllstand,
Außentemperatur, Kilometerstand. Den eingelegten Gang zeigt es nicht (Übersetzungen und Reifengröße fehlen).

### Was über den echten SX4 bekannt ist

Aus dem ersten Lauf (02.12.2026) und einem Car-Scanner-Export:
- Protokoll **ISO 15765-4 CAN 11 Bit/500 kBit/s**, ein Motorsteuergerät an **7E8**.
- Gemeldete PIDs: 01 03 04 05 06 07 0C 0D 0E 0F 10 11 13 15 1C 1F 21 2E 30 31 33 34 42 43 45 47 49 4A 4C.
  Also **Luftmasse (10) statt Saugrohrdruck (0B)**, eine **Breitband-Lambdasonde vorn an PID 34** und die
  Sprungsonde hinter dem Kat an 15.
- Prüfprogramme: Aussetzer, Kraftstoffsystem, Bauteile, Katalysator, Lambdasonde, Sondenheizung – keine
  Tankentlüftung, keine AGR.
- **Keine Fahrgestellnummer über OBD** (Mode 09 PID 02 bleibt ohne Antwort), keine permanenten Fehler (Mode 0A).
- Am 02.12.2026: keine Fehler, MIL aus; Strecke und Warmläufe seit dem Löschen (PID 31/30) = 0 – der
  Fehlerspeicher war also kurz vorher gelöscht worden (z. B. Batterie abgeklemmt), daher die offenen Prüfprogramme.

### Warum die Aufnahme am 04.12.2026 abbrach

Die echte Fahrt (Datei liegt als `app/src/test/resources/real/SX4-Aufzeichnung_2026-12-04_13-56-38-680_bt.csv` im
Projekt) lief 11 Minuten mit einer Zeile etwa alle 1,5 s. Nach dem Ausschalten des Bildschirms (≈ 14:08) kamen nur noch
alle 3–7 s Zeilen, um 14:09:31 hörte sie bei 86 km/h ganz auf: Ohne Vordergrunddienst drosselt Android eine App im
Hintergrund und friert sie dann ein. `RecordingGapsTest` belegt beides – die Lücken der echten Fahrt (17 über 3 s, erste
bei 667 s) und die lückenlose Pixel-Aufnahme mit Dienst. T4- und Kamiq-App haben dasselbe Muster (kein Dienst);
dort ist es noch nicht behoben (eigene Projekte).

### Was die Tests prüfen – und was nicht

Die meisten Unit-Tests laufen gegen `SimulatedElm327` (Profile „sauber“, „OBD II Mini“ und „billiger Nachbau“) und
`SimulatedSx4`, die nach Datenblatt bzw. J1979 und nach denselben Annahmen gebaut sind wie die App.
Zusätzlich spielt **`RealSx4ReplayTest`** den echten Mitschnitt ab: Die App muss Befehl für Befehl dasselbe senden
wie am Auto (181 Befehle), die Werte sind von Hand aus den Rohbytes gerechnet. Derselbe Test prüft, dass das
Demo-Profil „OBD II Mini“ im Selbsttest wie der echte Adapter antwortet.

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

## Am Auto (nur lesend)

1. Adapter in die OBD-Buchse, Zündung an.
2. In den Android-Einstellungen koppeln (Name „OBDII“, PIN meist 1234 oder 0000).
3. App: Demo-Modus aus, **Bluetooth erlauben**, Adapter auswählen, **Verbinden**.
4. **Adapter-Selbsttest** im Reiter Verbindung – zeigt, was der Nachbau kann und was nicht.
5. Reiter **Fahrzeug** (Protokoll, Bereitschaft), **Fehler lesen**, **Werte** live.
6. **Nicht** „Löschen“ tippen – setzt den AU-Bereitschaftsstatus zurück.
7. Reiter **Log** → **Teilen**: Die Protokolldatei
   (`Android/data/de.sx4diag/files/logs/SX4-Diagnose_<Datum>_<Uhrzeit>_bt.txt`) ist die Grundlage für weitere Abspieltests.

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
| `sim` | `SimulatedElm327`, `AdapterProfile` (sauber, OBD II Mini, Nachbau), `SimulatedSx4` (Tests und Demo) |
| Wurzel | `DiagSession` (Abläufe, ohne Android testbar), `DiagViewModel`, `BusRules`, `MainActivity` |
| `dash` | `Interpretation` (Deutung, `Limits`), `DashPages` (Seiten, Abfrage je Seite, Kachelwerte), `Trip` (Fahrtwerte) |
| `rec` | `CsvFormat`, `LiveRecorder` (CSV-Zeilen), `Fuel` (Verbrauch), `Recordings`/`CsvRecording` (Dateien), `RecordingGaps` (Lücken einer Aufnahme), `RecordingSchedule` (welche Werte eine Runde liest), `ScannedRecording` (Aufnahme mit Fehlerscan bei Start und Ende), `FaultScanReport` (Protokollzeilen, Wartungsbuch-Befund) |
| `live` | `LiveService` (Vordergrunddienst, Wach-Halter, Benachrichtigung), `LiveServiceRules` (wann, welcher Text), `LiveControl` (ViewModel ↔ Dienst) |
| `wartung` | `MaintenanceItems` (Plan laut Bordbuch), `MaintenancePlan` (Fälligkeiten), `Model`/`PartDate`, `MaintenanceJson`, `MaintenanceStore`, `MaintenanceRepository` (ein Stand je Prozess für Wartungs-Tab und Diagnose), `MaintenanceExport` (CSV, Mail, Drive-Markdown), `WartungViewModel` (Drive) |
| `ui` | Compose-Reiter Verbindung, Fahrzeug, Fehler, Werte, Log, Wartung (`WartungTab`, `WartungSync`) |

`elm`, `obd`, `sim`, `rec`, `dash` und `DiagSession` haben keine Android-Abhängigkeit und laufen in reinen JVM-Tests.
