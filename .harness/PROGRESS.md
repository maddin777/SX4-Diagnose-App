# PROGRESS

> Gedaechtnis ausserhalb des Kontextfensters. Was hier nicht steht, ist nicht passiert.
> Nach jeder fertigen Einheit aktualisieren. Eine frische Sitzung muss allein hieraus weitermachen koennen.

## Aktuell
- Kein aktiver Vertrag. Vertrag 7 (alle Werte aufnehmen, Fehlerscan bei Start/Ende der Aufnahme, Befund ins
  Wartungsbuch) am 2026-12-05 abgeschlossen, Pruefer Durchgang 3 BESTANDEN (1 und 2 DURCHGEFALLEN, Befunde behoben),
  184 Tests. Am Pixel im Demo belegt; am SX4 noch nie gelaufen (Raten nur gerechnet, kein echter Befund-Eintrag).
  Offen: Eintrag schon beim Start anlegen (sonst fehlt er bei Wegwischen/Absturz) - Nutzer nicht entschieden.
  Harness-Fehler Haltepunkt-Freigabe (Hinweis der App vor der Nachricht) am 2026-12-05 behoben (FEHLERLOG), Test:
  python -B .harness/hooks/test_user_prompt.py. Am echten Haltepunkt noch nicht erlebt; schlaegt es dort wieder fehl,
  zeigt trace.jsonl ("keine_freigabe"), was der Hook bekommen hat. Im harness-init-Stamm
  (D:\Documents\Programmierung\claude-harness, ohne git) seit 2026-12-05 uebernommen (Nutzer): Hooks, README,
  10 neue Faelle in selftest.py; erst rot (4 FAIL), dann 79 ok.
- Vertrag 6 (Aufnahme bei Bildschirm aus, Vordergrunddienst) am 2026-12-05 abgeschlossen,
  Pruefer Durchgang 4 BESTANDEN (1-3 DURCHGEFALLEN, Befunde behoben), 154 Tests. Am Pixel belegt (Demo, Android 17);
  am SX4 nur laut Auswertung der Fahrt 05.12. ohne Luecke (Datei nicht im Repo).
- Vertrag 4 (CSV-Aufzeichnung + PIDs 03/2E/43/45/47/49/4A/4C + Verbrauch) am 2026-12-02
  abgeschlossen, Pruefer BESTANDEN. Am SX4 noch nie aufgenommen, neue PIDs am Auto nie gelesen.
- Vertrag 5 (Dashboard mit Deutung jedes Werts) am 2026-12-02 abgeschlossen, Pruefer
  Durchgang 3 BESTANDEN (1 und 2 DURCHGEFALLEN, Befunde behoben), 141 Tests. Am SX4 nie gelaufen; Grenzwerte der
  Deutungen allgemeines OBD-Wissen, fuer den SX4 unverifiziert; Fahrtwerte nie mit echter Fahrt; Gang fehlt.
  Moegliche naechste Schritte: am Auto lesend testen (neue PIDs, Dashboard, Aufnahme einer Fahrt), Fehlerhilfe.
- Vertrag 3 (Wartungsbuch) am 2026-12-02 abgeschlossen, Pruefer Durchgang 2 BESTANDEN
  (Durchgang 1 DURCHGEFALLEN, Befunde behoben), 107 Tests. Drive am Pixel gespeichert und wiederhergestellt; Verknuepfung
  zur Datei SX4-Wartungsbuch.md (googlemail-Drive, Meine Ablage) bleibt als Sicherung. Mail-Versand am Geraet nie ausgefuehrt.
- Vertrag 2 (Echter Mitschnitt vom SX4) am 2026-12-02 abgeschlossen, Pruefer BESTANDEN;
  Vertrag 1 (OBD-II-Grundversion) ebenfalls abgeschlossen. Stand: App lief am SX4 lesend, Abspieltest vorhanden.
- Offen fuer spaeter: Fehler loeschen am Auto nie gesendet; Freeze Frame mit echtem Fehler nie gesehen; Fahrt mit
  Geschwindigkeit > 0 nicht mitgeschnitten; Bluetooth-Auswege (unsicheres SPP, Kanal 1) ungetestet.
  Naechste Vertraege laut Notizen: Fehlerhilfe; Suzuki-eigene Steuergeraete nur lesend.
- Hinweise fuer kuenftige Sitzungen: Check selbst ausfuehren wie das Gate (cmd, nicht Git-Bash): Batch-Datei mit
  `cd /d <Projekt>` + der Check-Zeile aus CONTRACT.md, dann `cmd //c <bat>`. Direkt `cmd //c 'set "JAVA_HOME=..." && ...'`
  aus Git-Bash verliert die Anfuehrungszeichen (JAVA_HOME nicht gesetzt, Exit 49). ANDROID_HOME wird im Check gesetzt,
  local.properties ist geschuetzt. adb aus Git-Bash mit MSYS_NO_PATHCONV=1 (sonst wird /sdcard umgebogen).
  Am Haltepunkt blockiert die Harness '>' im Befehl - Commit-Trailer "<noreply@...>" also VOR dem Abhaken committen.

## Plan
<!-- Einheiten in Reihenfolge, jede klein und pruefbar: "- [ ] 1. Was | Beleg: welcher Test/Check".
     Wird mit dem Vertrag entworfen und vom Nutzer freigegeben. Abhaken mit [x] (+ Commit).
     Schritte aendern/ergaenzen/streichen: unter "Entscheidungen" begruenden und dem Nutzer berichten. -->

## Erledigt
- 2026-12-05 Vertrag 7, Einheit 7 (Abschluss): Pruefer Durchgang 3 BESTANDEN (Checks --rerun-tasks, 183 Tests).
  Danach niedrig behoben: N-1 Drive-Merker erst nach erfolgreichem Speichern und nur mit vorhandener Buchdatei (Test);
  N-3 README nennt das geordnete App-Ende ("App geschlossen", nur aus dem Code). Bewusst gelassen: N-2 (ViewModel-
  Verdrahtung von Scope-Ende und Drive-beim-Oeffnen ohne eigenen Test, nur die Bausteine getestet). 184 Tests.
  Commits Vertrag 7: 39fb224..(Abschluss-Commit).
- 2026-12-05 Vertrag 7, Einheit 7, Pruefer-Durchgang 2 DURCHGEFALLEN -> behoben: M-A Befund kam nach Neustart nie nach
  Drive (Revision je Prozess 0) - jetzt Merker-Datei wartungsbuch.json.drive-offen (gesetzt bei update/replace,
  geloescht nach erfolgreichem Drive-Schreiben des neuesten Stands), WartungViewModel schreibt beim Oeffnen, wenn
  offen; Tests Neustart, nur neuester Stand, Datenverlust loescht Merker. M-B closing kam zu spaet (Scope wird vor
  onCleared abgebrochen) - finally wertet zusaetzlich den abgebrochenen viewModelScope. Niedrig: syncedRevision/writes
  vor init; Hinweis "nicht im Demo-Modus". Bewusst gelassen: join-Timeout vor bus.close, doppeltes endSession,
  kurzes Zurueckspringen der Anzeige, Laden aus Drive ohne writeLock. Checks --rerun-tasks Exit 0, 183 Tests.
- 2026-12-05 Vertrag 7, Einheit 7, Pruefer-Durchgang 1 DURCHGEFALLEN -> behoben: M1 Kriterium 6 mit Nutzer angepasst,
  Pixel-Protokoll als Testresource + Test (beide Scans, kein TX 04, kein Eintrag im Demo); M2 onCleared ohne
  runBlocking (Deadlock bus.run/Main), Aufraeumen nach join der Schleife, Flag closing, RecordingEnd.afterLoop mit
  Test; am Pixel Wegwischen waehrend Aufnahme: Prozess sofort beendet, Dienst/Wach-Halter weg, CSV vollstaendig, kein
  Eintrag (Doku korrigiert); M3 Drive-Sync ueber Revision; M4 Titel nie "keine Fehler", wenn Mode 03 nicht gelesen
  (wasRead) + Test; N1 shown() + Test; N2 fail beendet die Aufnahme vor dem Protokollende; N5 Aenderungen seriell,
  Anzeige sofort. Hinweistext im Werte-Tab ("alle Werte", Fehlerscan). Bewusst gelassen: N3 (UI bleibt nach
  Endscan-Fehler verbunden bis zur naechsten Aktion), N4 (flush bis 1 s im Bus-Thread beim Dateinamen). 180 Tests.
- 2026-12-05 Vertrag 7, Einheit 6: README (Stand Vertraege 1-7, neue Zeile "Aufnahme mit allen Werten und
  Fehlerscan" mit gerechneten Raten, Scan, Eintrag, Grenzen; Aufbau rec/wartung) und Funktionsbaum (2.3.6, 2.4.4b,
  2.6.7, Ausbaustufe 2). Checks Exit 0.
- 2026-12-05 Vertrag 7, Einheit 5: Pixel 7 Pro (Android 17), Demo, Dashboard Seite "Motor", Aufnahme gestartet, nach
  ~25 s auf "Verbrauch" gewischt, nach ~1:10 min gestoppt. CSV SX4-Aufzeichnung_2026-12-05_17-54-17-383_demo.csv
  (Testresource): 32 Spalten, 70 Zeilen, nur Sonde-2-Kurzzeit-Korrektur und l/100 km leer (wie im Simulator-Test),
  Kontext/Verbrauch in jeder Zeile, uebrige Werte in 14 von 70 Zeilen (alle ~5 Runden), Abstand Median 0,99 s, max
  1,31 s, erste Zeile 1,2 s nach Ende des Startscans. Trace: "Fehlerscan Start"/"Ende" (P0420, P0301 des Simulators),
  "nicht ins Wartungsbuch (Demo-Modus)", kein TX 04. Wartungsbuch am Pixel vor/nach byte-gleich (SHA1 b8d4a4e3e4fa,
  0 Eintraege). Ohne Aufnahme danach 1,9 Runden/s. Startscan dauert ~2 s (Freeze Frame liest jede FF-PID einzeln).
  Screenshot (Aufnahme laeuft, 5 Zeilen, 0,8/s) im Notizordner der Planungssitzung. PixelAllValuesRecordingTest (3).
  Checks Exit 0, 175 Tests.
- 2026-12-05 Vertrag 7, Einheit 4: ScannedRecording (rec/) - Startscan (DiagSession.scanFaults: readFaults + Trace-
  Zeilen) vor dem Oeffnen der CSV; stop(session, scanEnd, note) liest den Endscan nur, wenn gewuenscht und verbunden,
  sonst Grund; Adapter weg beim Endscan -> "Endscan fehlgeschlagen"; liefert den Befund (null bei Demo oder 0 Zeilen).
  DiagViewModel: stopRecording/stopLive (Anhalten, "Beenden", Dashboard zu) mit Endscan; Trennen (Flag disconnecting),
  Fehler der Abfrage, App geschlossen ohne Endscan mit Grund; Eintrag ueber MaintenanceRepository im Bus-Thread,
  Trace-Zeile "Wartungsbuch: <Titel>" bzw. "nicht ins Wartungsbuch (Demo-Modus)". ScannedRecordingTest (4) gegen den
  Simulator mit Befehlsmitschnitt: Start und Ende senden 03/07/0A/02xx/0101, nie 04; Trennen sendet nichts.
  Checks Exit 0, 172 Tests.
- 2026-12-05 Vertrag 7, Einheit 3: MaintenanceRepository (wartung/) - ein Stand je Datei und Prozess (shared/ofApp),
  update(f) unter Sperre auf den neuesten Stand + sofort lokal speichern, Sperre nach Ladefehler bis replace.
  WartungViewModel spiegelt repo.state, change/replaceBook laufen ueber das Repository, persist schreibt nur noch Drive.
  FaultScanReport.writesEntry(demo) = !demo. MaintenanceRepositoryTest (4, u. a. zwei Threads je 50 Eintraege).
  Checks Exit 0, 168 Tests.
- 2026-12-05 Vertrag 7, Einheit 2: FaultScanReport (rec/FaultScanReport.kt) - logLines (eine Zeile je Scan + je
  Teilfehler), entry (Art BEFUND, Titel mit allen Codes aus beiden Scans bzw. "keine Fehler", "(Ende nicht gelesen)"
  mit Grund, Dateiname der Aufnahme im Text, Datum aus dem Startscan, km uebergeben). Freeze Frame nur mit ausloesendem
  Code. FaultScanReportTest (4). Checks Exit 0, 164 Tests.
- 2026-12-05 Vertrag 7, Einheit 1: RecordingSchedule (rec/RecordingSchedule.kt) - ohne Aufnahme genau die Auswahl,
  mit Aufnahme Auswahl + 05/0C/0D/10/34 jede Runde, Rest reihum 4 je Runde (weiterzaehlen nach PID, damit Seitenwechsel
  die Reihe nicht neu startet). startRecording nimmt alle vehicle.livePids als Spalten. Live-Liste/Dashboard bekommen
  nur die Auswahl (liveValues gefiltert), Verbrauch und Fahrt rechnen mit der ganzen Runde. RecordingScheduleTest (6),
  davon Simulator-Ablauf: Seite "Motor", 12 Runden, jede Spalte mit Wert ausser Kurzzeit-Korrektur Sonde 2 und
  l/100 km (Simulator steht). Checks Exit 0, 160 Tests.
- 2026-12-05 Vertrag 6, Einheit 5 (Abschluss): Pruefer Durchgang 4 BESTANDEN (Checks --rerun-tasks, 154 Tests).
  Danach niedrig behoben: Controller-Uhr monoton (SystemClock.elapsedRealtime statt Wanduhr). Bewusst gelassen:
  zweite Zeitlogik in LiveService.stop ohne eigenen Test; Startzaehler vor startForegroundService gesetzt (theoretisch).
  Commits Vertrag 6: e92affe..(Abschluss-Commit).
- 2026-12-05 Vertrag 6, Einheit 5, Pruefer-Durchgang 3 DURCHGEFALLEN (Doku-Widerspruch README "am SX4 noch nicht" vs.
  Funktionsbaum "laut Fahrt 05.12. ohne Luecke"; Entscheidung (c) falsch begruendet). Behoben: beide Dokumente nennen
  jetzt gleich "laut Auswertung der Fahrt 05.12. (Planungssitzung), Datei nicht im Projekt, im Test nicht belegt" (kein
  Auto-Zeichen); LiveService.stop schiebt den Stopp bis 1,5 s nach dem letzten Start auf (deckt onCleared ab).
- 2026-12-05 Vertrag 6, Einheit 5, Pruefer-Durchgang 2 DURCHGEFALLEN -> behoben (0e1dae4): Funktionsbaum 2.4.4a mit
  Grenzen; LiveServiceController.onStartFailed (verweigerter Vordergrund nicht in jeder Runde neu versucht) und
  Generationszaehler (alter aufgeschobener Stopp trifft neuen Dienst nicht), 2 neue Tests (7 im Controller); README
  "Zurueck" je Android-Version und im Dashboard; Entscheidungen (a)-(d) unter "Entscheidungen". Pixel mit Build 0e1dae4,
  jeweils MIT laufender Aufnahme: (d) Trennen -> Datei bleibt bei 12 Zeilen, Dienst 0, Wake-Lock 0. (e) Wegwischen
  -> Datei bleibt bei 6 Zeilen, Dienst 0, Wake-Lock 0, Prozess beendet. Demo-Dateien danach geloescht; echte bt-
  Aufnahmen und Wartungsbuch des Nutzers unveraendert (ein versehentlich geoeffneter Intervall-Dialog wurde mit
  "Abbrechen" geschlossen, "intervalle" weiter leer). Beleg: Check Exit 0, 154 Tests.
- 2026-12-05 Vertrag 6, Einheit 5: Pixel-Nachweis mit Build 9d2eb7b (Demo, Android 17, adb-Ausgaben in dieser Sitzung):
  (a) Dashboard offen, Dienst laeuft (isForeground 1); Benachrichtigung "Abfrage laeuft (Demo)" mit "Beenden"
  (72_benachrichtigung_dashboard.png, nur SX4-Karte); "Beenden" angetippt -> Dashboard geschlossen, Reiter Werte zeigt
  "Live starten", nach 9 s Dienst 0, keine SX4-Benachrichtigung, Wake-Lock REL 12:40:07 (kein Neustart mehr).
  (b) Live gestartet (Dienst 1), Reiter Verbindung "Trennen" -> Dienst 0, Wake-Lock 0, Benachrichtigung 0.
  (c) Live gestartet (Dienst 1), App aus der Uebersicht weggewischt -> Dienst 0, Wake-Lock REL 12:41:53,
  Benachrichtigung 0, Prozess beendet (pidof leer). "Fehler" nur ueber LiveServiceControllerTest (live = false wie
  Trennen) und Code; im Demo nicht ausloesbar.
- 2026-12-05 Vertrag 6, Einheit 5, Pruefer-Durchgang 1 DURCHGEFALLEN. Behoben: (1) "Beenden" bei offenem Dashboard
  startete die Abfrage sofort neu -> stoppedByNotification (Dashboard startet nicht mehr von selbst, erst Nutzer-Start
  oder Dashboard oeffnen), Dashboard wird geschlossen (UiState.dashboardCloseRequests). (2) maxIntervalS gab ohne Luecken
  den Median zurueck -> echter groesster Abstand, Pixel-Test jetzt 2,731 s. (3)/(5)/(6)/(7) Steuerung des Dienstes in
  LiveServiceController (rein JVM, LiveServiceControllerTest 5: Start/Stopp mit live = Anhalten/Trennen/Fehler, Stopp
  < 1,5 s nach Start aufgeschoben (startForeground-Absturz), schnell wieder live bleibt laufen, "Beenden", verweigerter
  Start nicht staendig wiederholt); startForeground im Dienst abgesichert (Fehler -> Hinweis statt Absturz).
  (8) onDestroy entfernt die Benachrichtigung sicher. (4) README: "Zurueck" vs. Wegwischen, Energiesparmodus, Android 17.
  (10) Entscheidung connectedDevice/CHANGE_NETWORK_STATE notiert. (9) Gegenprobe ohne Dienst = echte Fahrt 04.12.
  (andere Bedingungen) - bewusst so gelassen. Beleg: Check Exit 0, 152 Tests.
- 2026-12-04 Vertrag 6, Einheit 4: README (Stand bis Vertrag 6; CSV-Zeile "am SX4 aufgenommen", neue Zeile
  "Laeuft bei ausgeschaltetem Bildschirm weiter" mit Grenzen und Beleg; Abschnitt "Warum die Aufnahme am 04.12.2026
  abbrach"; Pakete rec/live) und Funktionsbaum (2.4.4 mit Fahrt, 2.4.4a Bildschirm aus). Beleg: Check Exit 0.
- 2026-12-04 Vertrag 6, Einheit 3: Pixel (WLAN-adb neu gekoppelt, Nutzer selbst), Demo, alle 26 Werte: Live-Start ->
  Frage nach Benachrichtigungen (70_benachrichtigung_frage.png, Nutzer: "Erlauben"), Dienst isForeground types=0x10
  (connectedDevice), PARTIAL_WAKE_LOCK sx4diag:live gehalten. Aufnahme 23:09:37, Bildschirm aus (keyevent SLEEP)
  23:09:48, Geraet "Dozing", Datei gezogen 23:15:22: 133 Zeilen, Median 2,59 s, max 2,73 s, keine Luecke > 3 s ->
  Testresource real/SX4-Aufzeichnung_2026-12-04_23-09-37-795_demo.csv, RecordingGapsTest.pixelMitDienstUndBildschirmAus.
  Benachrichtigung (71_benachrichtigung_aufnahme.png, nur die SX4-Karte ausgeschnitten): "SX4 Diagnose: Aufnahme
  laeuft (Demo)", "164 Zeilen · 7:06 min · 0,4 /s", Knopf "Beenden"; Kanal "Lautlos" (IMPORTANCE_LOW): Text und Knopf
  erst nach Aufklappen sichtbar. "Beenden" angetippt: Dienst weg, Datei waechst nicht mehr (170 Zeilen), Wake-Lock
  REL 23:16:53. Demo-Datei danach auf dem Pixel geloescht; die zwei echten bt-Aufnahmen des Nutzers unangetastet.
  Schoenheitsfehler: Benachrichtigungs-Symbol zeigt den Android-Roboter (App ohne eigenes Symbol). Beleg: Check Exit 0.
- 2026-12-04 Vertrag 6, Einheit 2: Paket `live` - LiveServiceRules (rein JVM: Dienst genau solange live; Titel
  "Abfrage/Aufnahme laeuft (Demo)", Text "123 Zeilen · 4:05 min · 1,4 /s"), LiveControl (Stand vom ViewModel, "Beenden"
  zurueck ans ViewModel), LiveService (Vordergrunddienst connectedDevice, Partial-Wake-Lock max. 6 h, Kanal
  "Abfrage und Aufnahme" IMPORTANCE_LOW, Benachrichtigung jede Sekunde aufgefrischt, Knopf "Beenden" -> stopLive,
  Antippen oeffnet die App, START_NOT_STICKY). DiagViewModel startet/stoppt den Dienst aus dem Zustand (live),
  Fehler beim Start -> Hinweis "nur bei eingeschaltetem Bildschirm"; onCleared stoppt ihn. Manifest: FOREGROUND_SERVICE,
  FOREGROUND_SERVICE_CONNECTED_DEVICE, WAKE_LOCK, POST_NOTIFICATIONS, CHANGE_NETWORK_STATE (Voraussetzung fuer
  connectedDevice ab Android 14 auch im Demo ohne BT-Berechtigung). AppScreen fragt ab Android 13 einmal nach
  Benachrichtigungen, sobald live. LiveServiceRulesTest 2. Am Geraet noch nicht gestartet (Einheit 3).
  Beleg: Check Exit 0.
- 2026-12-04 Vertrag 6, Einheit 1: Echtfahrt-Aufnahme 04.12. als Testresource (real/SX4-Aufzeichnung_2026-12-04_...
  _bt.csv, 490 Zeilen, Fahrt bis 95 km/h, Schub erkannt). rec/RecordingGaps (Zeit-Spalte, Median, Luecken > 3 s,
  Hinweiszeilen "#" ignoriert). RecordingGapsTest 3: echte Fahrt -> Median 1,47 s, erste Luecke 667,4->670,8 s, keine
  davor, 17 Luecken, laengste 6,94 s, Ende 772,6 s. Erwartung zuerst geschaetzt (20) -> Test rot -> von Hand
  nachgezaehlt 17. Beleg: Check Exit 0, 144 Tests.
- 2026-12-02 Vertrag 5, Einheit 6 (Abschluss): Pruefer Durchgang 3 BESTANDEN (Checks mit --rerun-tasks, 141 Tests).
  Danach niedrige Befunde behoben: stopLive loescht die Aufnahme-Anzeige nicht mehr, wenn inzwischen neu gestartet;
  cancelAndJoin der alten Schleife im try (finally raeumt auch beim Abbruch waehrend des Wartens auf); Kacheln
  "Verbrauch je 100 km" / "je Stunde" statt zweimal "Verbrauch jetzt". Bewusst gelassen (niedrig): quer ist die zweite
  Kachelreihe nur per Scrollen ganz lesbar; Wettlauf/Laufnummer nur per Code und Pixel belegt (ViewModel ohne Test).
  Commits Vertrag 5: 3a50eb8..(Abschluss-Commit).
- 2026-12-02 Vertrag 5, Einheit 6: Querformat mit dem Build von a940c91 neu aufgenommen: alle 6 Seiten 62_quer_1..6
  (Statuszeile kurz "1,1 /s", beim laengsten Titel Fahrtzeile mit "..." gekuerzt). Schnelles Schliessen und sofortiges
  Wiederoeffnen (0,3 s) am Pixel: Dashboard laeuft weiter, Fahrt neu ab 0, 1,2 /s (63_schnell_wieder_auf_a/b).
  Gueltige Belege jetzt: hoch 60_hoch_1..6, quer 62_quer_1..6; 61_quer_* sind ueberholt.
- 2026-12-02 Vertrag 5, Einheit 6, Pruefer-Durchgang 2 DURCHGEFALLEN: Quer-Screenshots 1-4 und 6 vor e6bce0d entstanden;
  Wettlauf beim schnellen Schliessen/Oeffnen nur verschoben (finally der alten Schleife setzte live = false fuer die
  neue, Dashboard fror ein, konnte neue Aufnahme beenden). Behoben: Laufnummer liveRun - nur die neueste Schleife setzt
  live/recording zurueck, eine ueberholte endet still; stopLive beendet die Aufnahme selbst; startLive setzt die Rate
  auf 0 (vorher eine Runde lang die alte Rate). PROGRESS-Reste korrigiert. Quer-Screenshots folgen. Kein Test fuer den
  Wettlauf (ViewModel ist Android, nur Code-Lesen). Beleg: Check Exit 0.
- 2026-12-02 Vertrag 5, Einheit 6: Pixel-Durchlauf (Demo, dunkles Design): alle 6 Seiten hoch
  (60_hoch_1..6, Seite 5 mit zweizeiligem Titel neu) und quer (61_quer_1..6; nur Seite 5 nach der Kurzform der Statuszeile neu aufgenommen, 1-4 und 6 zeigen noch
  die alte Statuszeile - Nachtrag siehe Pruefer-Durchgang 2).
  Fahrtwerte liefen beim Drehen weiter (Fahrt 0:13 hoch -> 0:49 / 1:12 min quer, gleiche Sitzung). Zuvor ging die
  WLAN-adb-Verbindung kurz verloren (Taps landeten nicht in der App, Startbildschirm-Screenshot sofort geloescht).
  Pixel-Befunde behoben: Seitentitel hoch zweizeilig ("Elektrik und Umgebung" war abgeschnitten); quer Statuszeile
  kurz und einzeilig ("1,0 /s"), beim laengsten Titel wird die Fahrtzeile mit "..." gekuerzt. Rate jetzt mit Pause:
  0,9-1,7 /s je Seite. Beleg: Check Exit 0, 141 Tests.
- 2026-12-02 Vertrag 5, Einheit 6, Pruefer-Durchgang 1 DURCHGEFALLEN. Befunde und Behebung: Fahrtschnitt ohne Deutung
  sobald er einen Wert hat -> Interpretation.tripAverage; Grenzen nicht alle beidseitig getestet (LAMBDA_LOW,
  ENGINE_RUNNING_RPM, IDLE_MAX_RPM, warm 80 °C, Last) -> neuer Test restlicheGrenzenBeidseitig; Literale Last 20/70 und
  Leerlauf 1 km/h -> Limits; Funktionsbaum ohne Seitenliste und ohne "was nicht geht" -> ergaenzt; README 7-11 PIDs ->
  5-11, Lambda-Stufen und Leerlauf/warm-Definition; Rate mass nur Bus-Zeit -> jetzt Runde von Start zu Start (mit
  Pause); Dashboard zeigt nach Fehler state.error; Abfrage startet neu, wenn der Bus beim Oeffnen belegt war (Effekt auf
  live/busy); schnelles Schliessen/Oeffnen: startLive beendet eine auslaufende Schleife zuerst (cancelAndJoin);
  PROGRESS-Widersprueche korrigiert. Screenshots aller Seiten im aktuellen Layout fehlen noch (Pixel). Der Pruefer hatte
  scratchpad/check.bat auf Log-Ausgabe umgeschrieben -> wiederhergestellt. Beleg: Check Exit 0, 141 Tests.
- 2026-12-02 Vertrag 5, Einheit 6 (laeuft): Gesamt-Checks mit --rerun gruen (BUILD SUCCESSFUL, 140 Tests),
  Arbeitsstand sauber; harness-pruefer gestartet, Urteil steht aus. Danach Befunde einarbeiten und Vertrag schliessen.
- 2026-12-02 Vertrag 5, Einheit 5: README (Dashboard-Zeile, Abschnitt "Dashboard: Seiten, Abfrage und Deutungen" mit
  Grenzwert-Tabelle, Quelle "allgemeines OBD-Wissen, fuer den SX4 nicht geprueft", was nicht geht; Paket dash) und
  Funktionsbaum (2.4.6-2.4.9, Ausbaustufe 2). Beleg: Check Exit 0.
- 2026-12-02 Vertrag 5, Einheit 4: ui/DashboardScreen.kt - Vollbild (System-Leisten ausgeblendet), Seiten wischen
  (HorizontalPager, je Seite changeLiveSelection), Kacheln mit grosser Zahl, Einheit, Deutung, Farbe der Stufe
  (gruen/neutral/gelb/rot) und min/max der Fahrt; Hochformat 2, Querformat 3 Spalten mit einzeiliger Kopfzeile;
  Aufnahme-Knopf mit Zeilenzahl; Aktualisierungen/s und Fahrt (Zeit, km, Schnitt); Hinweis Quelle + "nicht
  bedienen"; Schliessen/Zurueck beendet Abfrage und Aufnahme; Bildschirm bleibt an. Einstieg "Dashboard (Vollbild)"
  im Reiter Werte. VM: startTrip (laeuft beim Drehen weiter), closeDashboard, UiState.trip. Pixel-Befunde behoben:
  Kopfzeile im dunklen Design unsichtbar (Surface), Kacheltexte abgeschnitten (Hoehe nach Inhalt), Titel mitten im
  Wort umbrochen (kuerzere Titel, Seitentitel eigene Zeile), Deutungen wiederholten die Zahl, Fahrt begann beim
  Drehen neu. Pixel im Demo (dunkles Design): alle 6 Seiten hoch nur im Stand VOR den Layout-Korrekturen (50_*), danach
  hoch 52/53 und quer 54_quer_motor/55/56 (Nachtrag: vollstaendiger Durchlauf in Einheit 6), 1,1-2,1 Aktualisierungen/s;
  Aufnahme aus dem Dashboard: Datei mit 13 Zeilen und den Spalten der Seite (56_..csv im Notizordner), danach
  geloescht. Nicht am Geraet gesehen: Fahrtwerte beim Drehen erhalten (nur Code), helles Design des Dashboards.
  Beleg: Check Exit 0, 140 Tests.
- 2026-12-02 Vertrag 5, Einheit 3: dash/Trip.kt - Fahrzeit, Strecke (Trapez ueber Geschwindigkeit), Liter (Trapez ueber
  l/h), Durchschnitt nur ueber Abschnitte mit Luftmasse (ab 0,5 km), Luecken > 10 s nicht ueberbrueckt, Min/Max je Wert
  (ohne Zustaende). TripTest 6 gegen Handrechnung (1,0 km / 0,0503 l / 5,03 l/100 km bei 36 s mit 100 km/h). Plan-
  Aenderung Einheit 2: jede Seite liest Luftmasse und Lambda mit (sonst stockt der Fahrtschnitt beim Blaettern),
  5-11 PIDs je Seite. Beleg: Check Exit 0, 140 Tests.
- 2026-12-02 Vertrag 5, Einheit 2: dash/DashPages.kt - 6 Seiten (Motor, Verbrauch, Gemisch und Abgas, Last und
  Zuendung, Elektrik und Umgebung, AU-Bereitschaft) mit 4-6 Kacheln; TileSource Pid/FuelPerHour/FuelPer100/TripAverage/
  ReadinessMonitors; forVehicle laesst nicht gemeldete Kacheln und leere Seiten weg; queryPids = Kachel-PIDs + 05/0C/0D
  (Deutung) + 10/34/0D (Verbrauch) -> 5-8 statt 26 PIDs je Seite; valueOf liefert Wert, Einheit, Deutung (Zustand kurz
  "geregelt", Satz darunter; Lesefehler mit Grund); Pruefprogramme aus PID 01 vom Verbinden (echter SX4: 4/6, offen Kat
  und Lambdasonde). DiagViewModel.changeLiveSelection (Seite wechseln ohne Neustart), Aufnahme-Spalten werden weiter
  gelesen (recordingPids). DashboardTest 5. Beleg: Check Exit 0, 134 Tests.
- 2026-12-02 Vertrag 5, Einheit 1: dash/Interpretation.kt - Level (GOOD/NEUTRAL/HINT/WARN), Verdict, Context (Drehzahl,
  Geschwindigkeit, Kuehlmittel -> Motor laeuft / warm / Leerlauf), Limits (alle Grenzwerte als Konstanten, Quelle:
  allgemeines OBD-Wissen, fuer den SX4 unverifiziert), Interpretation.of fuer alle 26 SX4-PIDs + fuel(). Grenzen:
  Kuehlmittel 60/80/105/112 °C; Langzeit-Korrektur ±5/±10 %, Kurzzeit ±10/±25 % (erst warm); Lambda 0,90/0,97/1,03/1,8;
  Sonde hinter Kat 0,2 / 0,5-0,9 V; Spannung Motor an 13,2/13,5/14,8/15,0 V, Motor aus 12,0/12,4 V; Ansaugluft 60 °C;
  Zuendung nach OT; Luftmasse Leerlauf 1,5 g/s; Drehzahl 400 (aus) / 6000; Verbrauch Leerlauf 1,5 l/h, 6/9 l/100 km;
  Strecke seit Loeschen 100 km; Hoehe aus Luftdruck (Standardatmosphaere). InterpretationTest 9 (jede Grenze beidseitig,
  alle Werte des simulierten SX4 haben Stufe und Satz). Test fand: Drehzahl 400 = "Fahrbetrieb" statt "Motor aus" ->
  gleiche Grenze wie Context. Beleg: Check Exit 0, 129 Tests.
- 2026-12-02 Vertrag 4, Einheit 6 (Abschluss): Pruefer BESTANDEN (120 Tests, Checks mit --rerun-tasks). Niedrige Befunde
  behoben: Wettlauf startRecording/Live-Ende (live=false vor dem Bus-Block im finally), stopRecording gibt die Datei in
  der Liste erst nach dem Schliessen frei, onCleared beendet die Aufnahme noch im Bus-Thread (runBlocking, max. 2 s),
  damit eine leere Datei auch beim App-Ende verworfen wird; E5 mit 14,4 statt 14,7 (Tests neu gerechnet: 0,87 l/h,
  5,03 l/h, 22,37 l/h, echter Leerlauf 1,34 l/h); PID 03 reicht 1 Byte; README: Sondenfehler-Deutung, Schub und l/100 km
  nie mit echten Daten gesehen, seltene "#"-Hinweiszeilen in der CSV. Bewusst gelassen: Pruefer-Hinweis, dass der
  adb-Inhalt der Pixel-Datei nur im Sitzungsverlauf steht (Datei danach geloescht). Beleg: Check Exit 0, 120 Tests.
  Commits Vertrag 4: fe748ac..(Abschluss-Commit).
- 2026-12-02 Vertrag 4, Einheit 5: README (Stand Vertraege 1-4, Live-Werte-Zeile mit den 8 neuen PIDs und "am Auto
  nie gelesen", Zeilen CSV-Aufzeichnung und Verbrauch mit Formel, Genauigkeit und Stand, Paket rec) und Funktionsbaum
  (2.4.3-2.4.6, Ausbaustufe 2). Beleg: Check Exit 0.
- 2026-12-02 Vertrag 4, Einheit 4: Reiter Werte - waehrend Live "Aufnahme starten"/"Aufnahme beenden" (rot), Anzeige
  Dauer und Zeilen, Karte "Verbrauch (berechnet)" (l/h, l/100 km ab 5 km/h, Schub-Hinweis, Genauigkeit), Zustandswerte
  (Regelkreis) mit Bezeichnung darueber statt abgeschnitten, Karte "Aufzeichnungen" (auch ohne Verbindung) mit Teilen
  (text/csv) und Loeschen mit Rueckfrage, beides gesperrt fuer die laufende Datei. Bildschirm bleibt waehrend der
  Aufnahme an (AppScreen, keepScreenOn). VM liefert RecordingFile(file, bytes), sonst zeigte die Liste nach dem Ende
  die alte Groesse (Pixel-Befund). Pixel im Demo-Modus: 26 Werte, 0,4 Durchlaeufe/s, Aufnahme 3 Zeilen nach 10 s,
  Datei per adb gelesen (BOM, Kopf, Zeilen), Loeschen mit Rueckfrage; Screenshots 44-49. Teilen nicht angetippt
  (Teilen-Dialog zeigt private Kontakte). Testdateien wieder geloescht. Beleg: Check Exit 0, 120 Tests.
- 2026-12-02 Vertrag 4, Einheit 3: rec/Recording.kt - Recordings.store (TraceFileStore "SX4-Aufzeichnung_"/".csv",
  ohne Kopfzeile des Protokolls, letzte 30, 50 MB je Datei) und CsvRecording (Datei je Aufnahme, ohne Datenzeile
  verworfen). DiagViewModel: recordFiles in Android/data/de.sx4diag/files/recordings, recording nur im Bus-Thread
  angefasst (Start, add im selben bus.run wie readLive, Ende), Ende im finally des Live-Durchlaufs (Anhalten, Trennen,
  Fehler); startRecording nur bei laufendem Live, deleteRecording nicht waehrend einer Aufnahme; UiState.recording
  (Beginn, Zeilen) und UiState.fuel. FileProvider-Pfad recordings. RecordingTest 3 (Demo-Aufnahme als Datei: Name,
  BOM, 32 Spalten, nur erwartbar leere Zellen; leere Aufnahme ohne Datei; letzte 30), RealSx4ReplayTest schreibt die
  7 echten Durchlaeufe als CSV (Drehzahl 1287, Lambda 1,003, 1,31 l/h). Beleg: Check Exit 0, 120 Tests.
- 2026-12-02 Vertrag 4, Einheit 2: Paket `rec` - CsvFormat (BOM, Semikolon, Dezimalkomma, Escaping, Uhrzeit mit Zone),
  LiveRecorder (Kopfzeile aus festen PidDef.columns der gewaehlten PIDs in Leserichtung + Verbrauch l/h und l/100 km,
  wenn PID 10 dabei; Zeile je Durchlauf, leere Zelle bei fehlendem Wert, Zustaende als Text), Fuel (Super E5:
  14,7 (spaeter 14,4, siehe Einheit 6) / 0,745 kg/l; Lambda aus PID 34, sonst 1,0; Lambda >= 1,8 = Schubabschaltung 0 l/h; l/100 km ab 5 km/h).
  PidDef hat jetzt feste Spalten (PidColumn), Pids.LAMBDA_LABEL. CsvRecordingTest 5 (u. a. jede decode-Ausgabe hat
  ihre Spalte), FuelTest 4 gegen Handrechnung. Beleg: Check Exit 0, 117 Tests.
- 2026-12-02 Vertrag 4, Einheit 1: Pids um 03 Regelkreisstatus (Reading.text mit Deutung: geregelt warm / Kaltstart /
  Schub oder Volllast / Fehler / Sondenfehler / kein Status), 2E Tankentlueftung soll, 43 absolute Last (2 Byte),
  45/47 Drosselklappe relativ/B, 49/4A Gaspedal D/E, 4C Drosselklappe soll ergaenzt. ObdTest.weiterePidsVomSx4 gegen
  Handbeispiele. RealSx4ReplayTest liest live die 18 PIDs aus dem Mitschnitt (loggedLivePids) und prueft, dass
  livePids jetzt zusaetzlich die 8 neuen enthaelt. Am echten SX4 unbestaetigt. Beleg: Check Exit 0, 108 Tests.
- 2026-12-02 Vertrag 3, Einheit 1: Paket `de.sx4diag.wartung` - PartDate/EntryKind (aus T4), Model (Entry, MaintenanceBook
  mit Fahrbedingungen, Zuendkerzen/Kuehlmittel/Getriebeoel-Ausfuehrung, Trommelbremsen, Erstzulassung 19.12.2013),
  MaintenanceItems (28 Punkte aus Bordbuch S. 8-3/8-4/8-6 + HU; Pruefen/Wechseln getrennt, doneAlsoBy "Wechsel zaehlt
  als Pruefung", first/extremeFirst, Codes A-H), MaintenancePlan (resolve, due: ohne Eintrag Rechnung ab EZ/km 0 nur
  zur Orientierung, Status "noch nie eingetragen"; ueberfaellig/bald (1 500 km / 60 Tage)/ok).
  MaintenancePlanTest 10: Raster aller 24 Heftzeilen ueber die echte Rechnung nachgespielt, Monate passen zu km-Spalten,
  km-oder-Monate, Kuehlmittel erst 150 000/96 dann 75 000/48, Wechsel=Pruefung, Codes A-H, HU erst 36 dann 24 Monate,
  Ausfuehrungen, eigene Intervalle. Gegenprobe: doneAlsoBy beim Klimafilter weg -> Zeile "-ÜA-ÜA" rot.
  Abweichung vom Heft, bewusst: einmalige Neuwagen-Pruefungen nach 15 000 km (Getriebeoel Ü*1, Handbremse) nur als Hinweis
  (so geplant; tatsaechlich erst in Einheit 6 nach Pruefer-Befund als Hinweis umgesetzt, siehe dort).
  Beleg: Check Exit 0, 86 Tests.
- 2026-12-02 Vertrag 3, Einheit 2: MaintenanceJson (Format "sx4diag-wartungsbuch", aus T4 + bedingungen, zuendkerzen,
  kuehlmittel, getriebeoel, trommelbremsen, erstzulassung; Unbekanntes ignoriert; readStrict fuer Drive: nur
  SX4-Buch mit Eintraegen, T4-Datei mit eigener Meldung abgelehnt), MaintenanceStore (Datei, leeres Buch beim ersten
  Start, kaputte Datei -> Fehler ohne Ueberschreiben, Speichern ueber .tmp + Umbenennen). testImplementation org.json.
  MaintenanceStoreTest 10. Beleg: Check Exit 0, 96 Tests.
- 2026-12-02 Vertrag 3, Einheit 3: WartungViewModel (lokal, MaintenanceStore, Schreib-Mutex, Sperre bei Ladefehler;
  Fahrbedingungen/Ausstattung setzen), ui/WartungTab (km-Stand, "Faellig" mit Status-Etikett, erst 8 Punkte + "Alle
  anzeigen", Intervalltext mit Quelle/Seite/Bedingung, Intervall-Dialog mit Bordbuch normal/extrem; Karte
  "Fahrbedingungen und Ausstattung" mit A-H, Zuendkerzen, Kuehlmittel, Getriebeoel, Trommelbremsen; Historie mit
  Eintrag-Dialog (Punkte nach Gruppen), Loeschen mit Rueckfrage). Reiter "Wartung" in AppScreen. Pixel: Screenshots
  30-38 (Start 28 "noch nie eingetragen", km 121400, Testeintrag Bremsfluessigkeit+Reifen -> 2 ok, Bedingung A ->
  Oel 7 500/6 "Bedingung A", Intervall-Dialog, Loeschen-Rueckfrage). Testdaten danach entfernt (Eintrag per App
  geloescht, Datei per run-as entfernt). uiautomator liefert am Pixel weiter fremde Benachrichtigungen -> nicht benutzt.
  Beleg: Check Exit 0, 96 Tests.
- 2026-12-02 Vertrag 3, Einheit 4: MaintenanceExport (aus T4: CSV mit BOM/Semikolon/Dezimalkomma, Mail-Text, Drive-Markdown
  "# SX4 Wartungsbuch" mit Tabelle Faellig + Historie + genau einem JSON-Datenblock, readDriveFile streng; Dateiname
  SX4-Wartungsbuch_<Datum>.csv, Betreff "SX4 Wartungsbuch <Datum>"), DriveLocation (aus T4), intervalDescription/lastText
  gemeinsam fuer Reiter/Mail/Drive (Befund im Test: bei eigenem Intervall stand noch "Bedingung DH" -> behoben).
  WartungViewModel mit Drive (SAF, dauerhafte Berechtigung, neue Datei SX4-Wartungsbuch.md / vorhandene waehlen mit
  Rueckfrage laden-oder-ueberschreiben, Aus Drive laden, Trennen) und CSV-Export nach cacheDir/export; ui/WartungSync
  (Karten Google Drive und Export per Mail, aus T4); file_paths cache export. MaintenanceExportTest 8.
  Beleg: Check Exit 0, 104 Tests. Drive und Mail am Geraet noch nicht ausgefuehrt (Einheit 5).
- 2026-12-02 Vertrag 3, Einheit 5: README und Funktionsbaum (Commit 230b0be). Pixel-Durchlauf Drive (Nutzer: "Entsperrt,
  mach du", Konto googlemail): Testeintrag angelegt, "Neue Datei anlegen" -> SX4-Wartungsbuch.md in Meine Ablage,
  Karte zeigt "Zuletzt in Drive gespeichert 02.12.2026 14:46"; App beendet, lokale wartungsbuch.json per run-as geloescht,
  App neu: Historie leer, Drive-Verknuepfung erhalten; "Aus Drive laden" mit Rueckfrage (0 Eintraege werden ersetzt)
  -> Testeintrag wieder da, lokal wieder geschrieben. Testeintrag danach per UI mit Rueckfrage geloescht (auch in Drive).
  Verknuepfung bleibt als Sicherung des Nutzers bestehen. Screenshots 39-43 im Notizordner (keine privaten Ordnerlisten).
  Mail-Export am Geraet nicht gesendet (braucht Zustimmung), nur logisch getestet.
- 2026-12-02 Vertrag 3, Einheit 6 (Abschluss), Pruefer-Durchgang 1 DURCHGEFALLEN. Befunde und Behebung:
  Handbremse 5-4 fehlte ganz, Getriebeoel-Erstpruefung nur als note, Rastertest erwartete fuer 6-6 die angepasste Rechnung
  statt des Hefts, README ohne Herkunft je Intervall. Behoben: MaintenanceItems.newCarChecks (OneTimeCheck Handbremse und
  Schaltgetriebeoel, pruefen nach 15 000/12, S. 8-4) mit newCarText als erledigter Hinweis in Faellig-Karte, Mail und
  Drive; Rastertest 6-6 wieder woertlich ("Ü-Ü--Ü", "Ü-A--A"), Spalte 15 000 nur maskiert, wenn der Neuwagen-Hinweis
  existiert; Handbremse als OneTimeCheck (Pruefen, 15 000/12, S. 8-4) geprueft. Klimafilter: Bedingung C/D aendert das Intervall nicht -> keine
  "Bedingung CD" mehr (resolve). Intervall-Dialog: "<Quelle> normal" (HU = Gesetz), Hinweis "eigene Angabe ersetzt auch
  das Erstintervall". Neue Tests: Neuwagen-Hinweis, reines Jahresdatum in due(), Bedingung ohne Aenderung.
  README-Abschnitt "Woher die Wartungsintervalle stammen" (Tabelle je Punkt, Gesetz/eigene Angabe, Abweichungen).
  Pruefer-Durchgang 2: BESTANDEN (107 Tests). Danach niedrige Befunde behoben: Notiz ohne Code-Namen, Dialog nennt
  Klimafilter-Bedingung nicht mehr, Erstintervall-Hinweis auch bei extremeFirst, Test: Neuwagen-Hinweis in Mail und Drive.
  Neuer Hinweis und Dialogtexte nicht mehr am Pixel angesehen (nur Tests und Code).
- 2026-12-02 Vertrag 2, Einheit 1: TraceFileStore.PREFIX = "SX4-Diagnose_" (Datei z. B.
  SX4-Diagnose_2026-12-02_12-08-54-710_bt.txt), LEGACY_PREFIXES "log_" weiter gelistet/teilbar/aufgeraeumt,
  Sortierung nach Zeitstempel statt Name; displayName versteht beide. TraceLog.restartClock() beim Verbinden
  (Zeit in der Datei ab 0). Tests +3 (TraceFileStoreTest 12). Beleg: Check Exit 0, 71 Tests.
- 2026-12-02 Vertrag 2, Einheit 2: Mitschnitt als app/src/test/resources/real/SX4-Diagnose_2026-12-02_12-08-54-710_bt.txt
  (181 Befehle). ReplayElmTransport (Test): App-Befehl muss dem naechsten TX gleichen, Antwort = RX-Zeilen + '>'.
  RealSx4ReplayTest: open, readVehicle x2, adapterCheck, readVehicle, readFaults, 7x readLive - alles zeilengenau;
  29 PIDs, A6, VIN null, Bereitschaft D=61 -> 21, 03/07 leer, 0A nicht beantwortet, kein Freeze Frame, Live-Werte
  von Hand gerechnet (1287 1/min, 29 C, Lambda 1,0029, 14,6 V; letzter Durchlauf 31 C, 1262,5 1/min).
  Gegenprobe: ATL0 aus der Init-Folge genommen -> Test rot. Beleg: Check Exit 0, 72 Tests.
- 2026-12-02 Vertrag 2, Einheit 3: AdapterProfile.OBD_II_MINI (v1.5, AT@1 bekannt, ATPPS '?', ATIGN/ATCS nur "OK"
  ueber neues Feld fakeOk) - Demo-Standard (schlechter Nachbau per Schalter), Demo-Antwortzeit 90 ms wie am Auto.
  AdapterCheck: Report.fakeOk (Wert-Befehle mit nur "OK"), Hinweis, Urteil dann USABLE. SimulatedSx4 wie der echte:
  0902 und 0A -> NO DATA (VIN-Dekodierung jetzt gegen TestVehicle getestet). DiagSession: vinError bei NO DATA
  "vom Fahrzeug nicht geliefert (Mode 09 nicht unterstuetzt)". Tests: Mini-Profil im Selbsttest == echter Adapter
  (ausser ATRV), simulierter SX4 == echter bei VIN/0A, AdapterCheckTest Mini, ObdTest VIN. Beleg: Check Exit 0, 76 Tests.
- 2026-12-02 Vertrag 2, Einheit 4: README (Stand am echten SX4 je Funktion, Wissen ueber den Wagen, Abspieltest,
  neue Dateinamen) und Funktionsbaum (🚗-Markierungen, Protokoll bestaetigt) aktualisiert (8a975d4). Log-Reiter zeigt
  den Dateinamen. Pixel (Demo, Mini-Profil): Screenshots 22 Demo-Schalter, 23 Fahrzeug "nicht geliefert" + Hinweis,
  24 Selbsttest (ATIGN/ATCS nur OK, ATPPS ?, v1.5-Hinweis), 25 Log mit SX4-Diagnose_..._demo.txt und alten log_-Dateien
  (9 Sitzungen). Datei auf dem Handy beginnt bei 0.007 s. Befund am Geraet behoben: langer VIN-Text quetschte die
  Bezeichnung -> Wert "nicht geliefert", Begruendung als Hinweis darunter. Beleg: Check Exit 0 (BUILD SUCCESSFUL), 76 Tests.
  Screenshots im Notizordner (side-session-notes/.../sx4-screens), nicht im Repo; keiner mit der Liste gekoppelter Geraete.
  (Screenshot 25 zeigt nur die neuen SX4-Diagnose-Dateien oben, die alten log_-Dateien nur in der Zahl "(9)";
  die Sichtbarkeit alter Dateien belegt TraceFileStoreTest.)
- 2026-12-02 Vertrag 2, Einheit 5: /harness-abschluss, Pruefer BESTANDEN (Checks auch mit --rerun-tasks, 76 Tests;
  Erwartungswerte des Abspieltests von Hand nachgerechnet; Mitschnitt identisch mit dem Original). Niedrige Befunde
  behoben (020b0d3): VIN-Zeile "nicht lesbar" statt "nicht geliefert" bei Adapter-/Busfehlern, Zeitangaben in
  README/Funktionsbaum aus dem Mitschnitt (Mittel ~100 ms, 60-180 ms, Durchlauf 1,8-2 s), Assertion-Text im
  Abspieltest ehrlich (L0/Leerzeilen/Muell aus dem Mitschnitt nicht pruefbar), Legende. Bewusst offen:
  restartClock-Aufruf im ViewModel ohne eigenen Test (Datei am Handy beginnt bei 0.007 s, per adb gesehen).
  Commits Vertrag 2: de0762d..(Abschluss-Commit).
- 2026-12-02 Einheit 1: Gradle-Projekt de.sx4diag (AGP 8.7.3, Kotlin 2.0.21, Compose-BOM 2024.10.01, Gradle 8.10.2,
  minSdk 26/targetSdk 35 wie T4), ohne usb-serial/JitPack. Paket `de.sx4diag.core`: Clock/RealClock (eigene Datei),
  TraceLog (rawTrace statt byteTrace), TraceFileStore (Kopfzeile "# SX4 Diagnose Protokoll"). Manifest ohne USB/GPS,
  FileProvider nur fuer logs/. MainActivity = Geruest. Test: FakeClock (eigene Datei), TraceFileStoreTest 9/9.
  Beleg: Check `testDebugUnitTest assembleDebug` Exit 0.
- 2026-12-02 Einheit 2: Paket `de.sx4diag.elm` - ElmTransport (Bytes), Elm327 (Befehl bis '>', Init ATZ/ATE0/ATL0/ATS0/ATH1/ATSP0,
  E0/L0/S0 optional, H1/SP0 Pflicht; Fehlermeldungen ohne Leerzeichen erkannt; SEARCHING.../BUS INIT: ...OK entfernt;
  Echo/Leerzeilen/Muellzeichen bereinigt und als ElmQuirk vermerkt; Zeitueberschreitung -> Resync (Eingang leeren,
  bis Ruhe lesen), STOPPED -> einmal wiederholen; ATDPN nach erster Antwort), ElmFrames (11/29-Bit-CAN mit ISO-TP je
  Kopfzeile, Laenge aus PCI, Folgenummer F->0, 7F xx 78 uebersprungen; K-Line-Zeilen mit Pruefsumme),
  ClearDtcConfirmation (Mode 04/14 nur ueber Elm327.clearDtcs mit einmaliger Bestaetigung).
  `de.sx4diag.sim.SimulatedElm327` mit AdapterProfile CLEAN und CHEAP_CLONE (v2.1, lehnt AT@1/ATL0/ATCS/ATPPS/ATIGN ab,
  Echo trotz E0, Leerzeichen trotz S0, Leerzeilen, Muell nach ATZ, Fuellbytes) und SimVehicle-Schnittstelle.
  Elm327Test 20/20; Gegenprobe: Resync abgeschaltet -> lateTail-Test rot (deshalb Fall "Rest liegt schon im Puffer" ergaenzt).
  Beleg: Check Exit 0.
- 2026-12-02 Einheit 3: Paket `de.sx4diag.obd` - Pids (Mode-01-Umrechnung 04,05,06-09,0B-11,14-1B mit FF=ohne Trim,
  1F,2F,33,42,46; Bitmasken MSB zuerst), Dtc (P/C/B/U, Einordnung nur aus Codestruktur), Readiness (PID 01, Benziner
  und Diesel-Belegung, 1 = nicht abgeschlossen), ObdClient (Kette 0100/0120/0140/0160..., Vereinigung ueber Steuergeraete,
  readLive nur unterstuetzte PIDs, 03/07/0A mit Anzahl-Byte bei CAN bzw. ohne und mit 0000 bei K-Line, NO DATA =
  "nicht beantwortet", Freeze Frame 02 PP 00, VIN CAN und K-Line mit Zaehler, clearDtcs nur mit Bestaetigung).
  `de.sx4diag.elm.AdapterCheck` (ATI, AT@1, ATDP, ATDPN, ATRV, ATIGN, ATCS, ATPPS, ATAT1, ATCAF1, dann 0100;
  Urteil GOOD/USABLE/UNSUITABLE, Hinweise; am Ende erneute Init). `de.sx4diag.sim.SimulatedSx4` (7E8, CAN 6,
  P0420 gespeichert mit Freeze Frame, P0301 anstehend, Mode 04 setzt Monitore zurueck).
  Nach Gegenpruefung: leerer Befehl verboten (ELM327 wiederholt bei nur CR den letzten Befehl -> haette ein
  zweites 04 ohne Rueckfrage senden koennen), Simulator bildet das nach; 0160-Kette getestet; Hinweis "v1.5 = Nachbau".
  Tests: Elm327Test 21, ObdTest 17, AdapterCheckTest 6, TraceFileStoreTest 9 = 53. Beleg: Check Exit 0.
- 2026-12-02 Einheit 4: `bt/BluetoothElmTransport.kt` - BluetoothAccess (BLUETOOTH_CONNECT ab Android 12, gekoppelte
  Geraete, OBD-Namen zuerst; Verbinden: SPP sicher -> SPP unsicher -> RFCOMM Kanal 1 per Reflection, jeder Versuch im
  Log), BluetoothElmTransport (Lese-Thread -> Warteschlange, Verbindungsabriss -> IOException). Manifest: BLUETOOTH/
  BLUETOOTH_ADMIN bis API 30, BLUETOOTH_CONNECT, Bluetooth nicht Pflicht (Demo). `core/SingleThreadBus` (ein Thread
  "elm-bus" + Mutex). `BusRules` (Adapter-Fehler TIMEOUT/LV RESET/ACT ALERT/BUFFER FULL trennen, Fahrzeug-Fehler nicht;
  Folgefehler ignorieren; Aktionen nur bei freiem Bus). `DiagSession` (open, readVehicle - Zuendung aus ist kein Abbruch,
  readFaults, clearFaults mit Bestaetigung, readLive, adapterCheck; Adapter-Ausfall -> AdapterLostException).
  `DiagViewModel` (alle Adapterzugriffe ueber bus.run, Demo = SimulatedElm327 sauber/Nachbau + SimulatedSx4 mit RealClock,
  gewaehltes Geraet in SharedPreferences, Live-Schleife). SimulatedSx4 nach Car-Scanner-Liste; Pids + 21, 30, 31, 34.
  Tests: BusRulesTest 5 (inkl. 40 gleichzeitige Aufrufer -> ein Thread, nie zwei gleichzeitig), DiagSessionTest 8
  (Demo-Ablauf sauber/Nachbau, Zuendung aus, Fehler+Freeze Frame, Loeschen setzt Bereitschaft zurueck, Live-Werte
  plausibel, stummer Adapter, ATH1 fehlt, Selbsttest). Gesamt 66. Beleg: Check Exit 0.
  Bluetooth am echten Adapter noch NICHT probiert (nur kompiliert) - Einheit 6.
- 2026-12-02 Einheit 5: Oberflaeche `ui/` - AppScreen (Reiter Verbindung, Fahrzeug, Fehler, Werte, Log; Status in der
  Titelleiste, Fortschrittsbalken mit Aktion, Fehlerbanner), ConnectionTab (Demo-Schalter + "Nachbau simulieren",
  Berechtigung "Geraete in der Naehe" per Launcher, Bluetooth aus -> Einstellungen, gekoppelte Geraete als Auswahl,
  Verbinden/Trennen, Adapterdaten, Selbsttest mit Ergebniskarte), VehicleTab (VIN, Protokoll, PIDs, Bereitschaftskarte),
  FaultsTab (Lesen; Loeschen erst nach dem Lesen, Dialog mit AU-Warnung und Pflicht-Haken - nur dann entsteht die
  ClearDtcConfirmation), LiveTab (nur gemeldete PIDs, Auswahl, Durchlaeufe/s), LogTab (Teilen per FileProvider,
  gespeicherte Sitzungen, Rohzeilen an/aus). MainActivity: refreshBluetooth in onResume. Demo-Adapter antwortet mit
  40 ms je OBD-Anfrage (wie Bluetooth). Beleg: Check Exit 0, 66 Tests. Auf dem Geraet noch nicht gesehen (Einheit 6).
- 2026-12-02 Einheit 6: Pixel 7 Pro (Android 17, WLAN-ADB, grosse Systemschrift), Demo-Modus durchgeklickt:
  Verbinden (sauber und Nachbau), Fahrzeug (VIN, CAN 11/500, 29 PIDs/18 anzeigbar, Bereitschaft), Fehler lesen
  (P0420 gesp./perm., P0301 anstehend, Freeze Frame), Loeschen-Dialog (ohne Haken gesperrt, mit Haken geloescht,
  danach Kat/Sonde/Heizung offen, PID 30/31 = 0), Live (1,2 Durchlaeufe/s bei 18 PIDs, Lambda 0,995), Log, Selbsttest
  Nachbau (USABLE, AT@1/ATIGN/ATCS/ATPPS/ATL0 abgelehnt). Protokolldatei: genau ein "TX 04" direkt nach
  "Fehler loeschen (Mode 04) nach Bestaetigung". Befunde behoben (30caa8a): Statuszeile abgeschnitten -> Kurzname +
  1 Zeile; Bezeichnungen brachen mitten im Wort -> Wert hoechstens 170 dp; Bereitschaft "gruen" trotz MIL -> Hinweis
  AU nicht bestanden; Knopftext; Live-Rate verdraengte "Auswahl"; Eigenheiten erst nach OBD-Antworten erfassen
  (+Test); "brauchbar" nicht mehr rosa. Nachher erneut am Geraet geprueft (Screenshot 18; Fehler, Live, Selbsttest
  erst in Einheit 7 nachgeholt: 19-21). Beleg: Screenshots + Protokolldatei
  im Notizordner der Sitzungsgruppe (side-session-notes/local_5673e0de-.../sx4-screens, ausserhalb des Repos),
  Check Exit 0, 66 Tests. Bluetooth-Berechtigungsdialog nicht ausgeloest (erteilt der Nutzer selbst).
  Echter Adapter am SX4: OFFEN (Nutzer war nicht am Auto).
- 2026-12-02 Einheit 7: README.md (Stand mit Kasten "noch nie am echten Auto", Tabelle je Funktion mit Pruefstand,
  Wissen ueber den echten SX4, Bauen, aufs Pixel, erster Test am Auto, Aufbau), SX4-Diagnose-App_Funktionsbaum.md
  (Legende Simulation/Pixel/Auto, Baum, Ausbaustufen), CLAUDE.md-Projektkarte aktualisiert (3c0f8fc).
  /harness-abschluss: Pruefer BESTANDEN, nur niedrige Befunde. Behoben (2797d7e): 04 bei STOPPED nicht automatisch
  wiederholen ("bitte neu lesen"), Steuerzeichen im Befehl gesperrt ("ATI\r04"), Bereitschaft nach "Fahrzeug lesen"
  auch im Fehler-Stand aktualisiert, README-Aussagen zu 04 und Bus-Thread praezisiert; Tests +2 (Gegenprobe:
  mit Wiederholung wird clearIsNotRepeatedWhenAdapterSaysStopped rot). Screenshots 19-21 am korrigierten Stand.
  Nicht behoben (bewusst, niedrig): onCleared schliesst den Socket ausserhalb des Bus-Threads (damit haengende
  Lesevorgaenge abbrechen); readFaults fragt 0101 ohne Pruefung der Bitmaske (schlimmstenfalls Fehlermeldung);
  VIN ohne 0900-Maske; kein ViewModel-Test fuer "alles ueber den Bus" (nur Code-Lesen).
  Beleg: Check Exit 0, 68 Tests.
- Commits Vertrag 1: 52a44df..(Abschluss-Commit) auf main.

## Entscheidungen
- 2026-12-05 Vertrag 7: Fehlerscan-Eintraege der Diagnose landen sofort in der lokalen Datei; nach Drive ueber die
  Beobachtung im WartungViewModel (Revision des gemeinsamen Stands, Laden zaehlt nicht) - sofort, wenn der Reiter
  Wartung in der Sitzung offen war, sonst beim naechsten Oeffnen (Pruefer M3: vorher erst bei der naechsten Aenderung,
  "Aus Drive laden" haette den Befund geloescht).
- 2026-12-05 Vertrag 7, Kriterium 6 auf Wunsch des Nutzers angepasst (AskUserQuestion "Anpassen"): l/100 km und
  Sonde-2-Kurzzeit-Korrektur duerfen in der Demo-CSV leer sein (stehender Simulator).
- Vertrag 6, 2026-12-05 (Pruefer-Durchgang 2, dem Nutzer im Bericht genannt): bewusst gelassen - (a) keine Gegenprobe
  ohne Dienst am Pixel; als Gegenprobe dient die echte Fahrt 04.12. (andere Bedingungen). (b) Scheitert startForeground
  im Dienst, kann Android die App trotzdem beenden (nicht abfangbar); praktisch ausgeschlossen, weil nur aus der
  Bedienung im Vordergrund gestartet wird und CHANGE_NETWORK_STATE die Voraussetzung erfuellt. (c) [ueberholt durch Pruefer-Durchgang 3:
  onCleared laeuft unter Android 8-11 auch bei "Zurueck", Prozess lebt weiter] -> behoben: LiveService.stop schiebt
  jeden Stopp bis 1,5 s nach dem letzten Start auf, auch ausserhalb des Controllers. (d) "Beenden" im Hintergrund + Neuaufbau der Activity vor
  der Rueckkehr kann das Dashboard kurz neu starten lassen - sehr selten, nur Komfort.
- Vertrag 6, 2026-12-04/05: Diensttyp connectedDevice (passt: Abfrage eines Bluetooth-Adapters). Android 14+ verlangt
  dafuer eine von mehreren Berechtigungen; BLUETOOTH_CONNECT fehlt im Demo ohne Bluetooth-Erlaubnis, deshalb zusaetzlich
  CHANGE_NETWORK_STATE (normale Berechtigung, automatisch erteilt; die App aendert damit nichts). Nur unter Android 17
  am Pixel gesehen. "Beenden" in der Benachrichtigung schliesst auch das Dashboard und verhindert dessen automatischen
  Neustart, bis der Nutzer selbst startet (Pruefer-Befund 1).
- Vertrag 5, Einheit 3: jede Dashboard-Seite liest Luftmasse (10) und Lambda (34) mit, damit der Fahrtschnitt beim
  Blaettern weiterlaeuft (~0,2 s mehr je Durchlauf). Faellt unter "plus was die Rechnung braucht" im Vertrag.
- Vertrag 5, 2026-12-02: eingelegter Gang bleibt weg (Frage nach Uebersetzungen/Reifengroesse unbeantwortet,
  Vorschlag galt). Spaeter moeglich mit Daten aus dem Bordbuch oder aus Aufzeichnungen gelernt.
- Vertrag 4, 2026-12-02: Verbrauchsrechnung mit Super E5 (Nutzer): stoechiometrisch 14,4 kg Luft je kg Kraftstoff
  (zuerst 14,7 = reines Benzin; nach Pruefer-Befund auf E5 mit ~5,3 Massen-% Ethanol korrigiert, etwa 2 % mehr Verbrauch),
  Dichte 0,745 kg/l. Dashboard nicht in Vertrag 4, sondern als Vertrag 5 danach.
- Vertrag 3, 2026-12-02 nach Pruefer-Befund, Nutzer: "der Wagen hat einen km Stand von ca 117000km, also alles was davor
  war kann abgehakt werden". Daher: einmalige Neuwagen-Pruefungen (Handbremse 5-4, Getriebeoel Ü*1 nach 15 000 km)
  nicht gerechnet, sondern als erledigter Hinweis. Vertragstext ("Lenkung bzw. Getriebeoel erste Pruefung") bleibt
  unveraendert; gemeint war die Handbremse (Lenkung hat laut Heft keine Sonderregel) - so umgesetzt.
  Vom Erbauer gelassen (niedrig, nicht vom Nutzer entschieden): eigene Angabe ersetzt auch das Erstintervall (Kuehlmittel
  blau, HU, Getriebeoel nicht original unter B/E/H; im Intervall-Dialog genannt); Kosten "1.252" ohne Komma wird als
  1,252 gelesen (Punkt als Dezimaltrenner wie "9.65"); bei gewaehlter Bedingung nennt die Zeile die Seite des
  Normalintervalls, das kuerzere steht auf S. 8-5/8-6 (README nennt beide).
- Vertrag 3, Annahmen nach Freigabe ohne Einzelantworten (2026-12-02): Zeilen 6-10 Verriegelungen "- Ue - Ue - Ue" und
  6-11 Klimafilter "- Ue A - Ue A" wie abgelesen; Manschetten (6-3) auch fuer 2WD aufgenommen; verbaut: Iridiumkerzen,
  Kuehlmittel blau (LLC Super), Original-Getriebeoel 75W-80 - als Auswahl in der App umstellbar (Nickel, gruen, nicht
  original); Trommelbremsen als "falls vorhanden"; keine extreme Fahrbedingung vorgewaehlt; keine Historie vorbelegt
  (Nutzer traegt ein); Drive-Datei und Mail-Export wie T4 (Mail-Empfaenger wie in der T4-App vorbelegt, aenderbar).
- Code von ELM/OBD ohne android.*-Importe (reine JVM-Tests). Pakete: core (Log, Uhr), elm (Adapter-Schicht,
  Simulator), obd (J1979-Dienste). Abhaken einer Einheit im selben Commit wie ihr Code und PROGRESS.
- Planabweichung: SimulatedSx4 (laut Plan Einheit 4, Demo-Modus) schon in Einheit 3 gebaut, weil ObdTest und
  AdapterCheckTest ein realistisches Fahrzeug brauchen. Einheit 4 haengt ihn nur noch an den Demo-Modus (ggf. lebendigere Werte).
- Kein Parser fuer Antworten ohne Kopfzeilen (ATH0): Adapter, die ATH1 ablehnen, werden in Init/Selbsttest klar als
  ungeeignet gemeldet. Der Simulator kann ATH0-Ausgabe, die App nutzt sie nicht.
- 2026-12-02 Car-Scanner-Export vom echten SX4 (Nutzer, freeze_frame_0_*.csv; PID-Nummern dort DEZIMAL):
  BT-SPP mit dem Mini-Adapter funktioniert (Car Scanner verbindet). Gemeldete PIDs (hex): 01 03 04 05 06 07 0C 0D 0E 0F
  10 11 13 15 1C 1F 21 2E 30 31 33 34 42 43 45 47 49 4A 4C. Also: KEIN 0B (Saugrohrdruck, der Wagen hat Luftmasse 10),
  KEIN 14 - Sonde vorn ist eine Breitbandsonde an PID 34 (Lambda + Strom), Sonde hinten an 15. Bereitschaft: Benziner,
  unterstuetzt Aussetzer/Kraftstoff/Bauteile + Katalysator, Lambdasonde, Sondenheizung (kein EVAP, kein AGR);
  Kat/Sonde/Heizung standen auf "unvollstaendig". MIL aus, 0 Fehler. Freeze-Frame-Werte alle 0 = kein Freeze Frame gespeichert.
  Kein Roh-Mitschnitt der Adapterantworten -> Abspieltest bleibt offen.
  Planaenderung fuer Einheit 4 (dem Nutzer genannt): SimulatedSx4 an diese PID-Liste und Bereitschaft anpassen
  (Demo-Fehler P0420/P0301 bleiben, wie im Vertrag verlangt), PID 34 umrechnen (Lambda = (256A+B)*2/65536,
  Strom = (256C+D)/256 - 128 mA), dazu 21 (km mit MIL), 30 (Warmlaeufe seit Loeschen), 31 (km seit Loeschen) - die
  zeigen, wie weit die AU-Bereitschaft nach einem Loeschen ist. Ohne 34 fehlte bei diesem Wagen die vordere Sonde ganz.
- Simulierter sauberer Adapter meldet "ELM327 v1.4b" (echte Versionen); "v1.5" gab es nur bei Nachbauten -> Hinweis im Selbsttest.

## Sackgassen
- 2026-12-05 Ein --rerun-tasks-Lauf brach einmal mit "Daemon compilation failed: null" und mergeProjectDexDebug ab
  (Tests gruen); der naechste identische Lauf war sauber. Kein Codefehler - bei Wiederholung Gradle-Daemon stoppen.
  Ebenso einmal beim Pruefer: dexBuilderDebug NoSuchFileException in build/intermediates/project_dex_archive (zweiter
  Lauf sauber).
- 2026-12-05 Test "Adapter weg" mit readByte = -1 und FakeClock hing den Gradle-Lauf auf (Elm327 wartet bis zur
  Frist nach Uhr, die FakeClock lief nicht weiter). Loesung: der tote Transport rueckt die FakeClock um die Wartezeit vor.
- 2026-12-05: Mehrere Sitzungen (SX4, T4, Kamiq) teilen sich das Pixel ueber adb. Die T4-Sitzung tippte um 12:52 in
  die SX4-App (Demo-Schalter, Reiter Wartung, Intervall-Dialog Motoroel) - Dialog mit "Abbrechen" geschlossen,
  Wartungsbuch unveraendert (intervalle/eintraege leer). Vor Pixel-Tests immer pruefen, welche App vorne ist
  (dumpsys window mCurrentFocus), und Pixel-Nutzung mit den anderen Sitzungen absprechen.
- 2026-12-04 erneut: `export MSYS_NO_PATHCONV=1` (fuer adb) im SELBEN Bash-Aufruf wie `cmd //c check.bat` -> cmd
  startet interaktiv und haengt (diesmal 10 min bis zum Abbruch). adb-Befehle und Check immer in getrennten Aufrufen.
- Pruefer und Stop-Gate bauen gleichzeitig mit Gradle -> "Could not delete app/build/tmp/kotlin-classes" (Exit 1),
  kein Code-Fehler. Waehrend der Pruefer laeuft, nicht beenden bzw. das als bewusste Pause melden.
- adb ueber WLAN: "svc power stayon usb" greift nicht (kein USB-Strom), das Pixel sperrt sich nach kurzer Zeit;
  Durchlaeufe kurz halten und vorher dumpsys window (isKeyguardShowing) pruefen.
- Thread-Pruefung ueber den Namen: im Test (Assertions an) haengt kotlinx-coroutines " @coroutine#N" an den Namen.
  Deshalb SingleThreadBus.onBusThread ueber die Thread-Identitaet.
- Check aus Git-Bash mit `export MSYS_NO_PATHCONV=1` davor: `cmd //c x.bat` wird dann NICHT zu `/c` -> cmd startet
  interaktiv, endet mit Exit 0, baut nichts (2026-12-02, falsches Gruen). Check nie im selben Aufruf wie
  MSYS_NO_PATHCONV; immer zusaetzlich "BUILD SUCCESSFUL" im Log pruefen.
- uiautomator dump am Pixel liefert die (zugeklappte) Benachrichtigungsleiste statt der App, sobald dort private
  Nachrichten haengen - dann nur Screenshots + Koordinaten, Screenshots mit fremden Inhalten sofort loeschen.

## Blockiert

## Material fuer spaetere Vertraege
- AUFTRAG VERTRAG 7 (Nutzer ueber Planungssitzung, 05.12.2026; erst nach Abschluss Vertrag 6 entwerfen, Freigabe noetig):
  1. Aufnahme ALLER Werte (26 PIDs + Verbrauch), nicht nur die Dashboard-Seite; Abfragestrategie vorschlagen (z. B.
     sichtbare Seite schnell, Rest reihum langsamer) mit erwarteter Abtastrate je Wert (Mini-Adapter am Auto 70-130 ms
     je Anfrage). Anlass: Fahrt 05.12. ohne 06/07/15.
  2. Fehlerscan bei Start und Ende der Aufnahme, nur lesend: Mode 03, 07, 0A an alle OBD-Steuergeraete + PID 01;
     Ergebnis ins Protokoll und ins Wartungsbuch. Mit Nutzer klaeren: immer ein Eintrag (auch "keine Fehler")?
     einer oder zwei? Demo: keine Eintraege ins echte Wartungsbuch. Kein Mode 04.
  NUTZER 05.12.2026: Wartungsbuch-Eintrag IMMER (auch "keine Fehler"), EIN Eintrag je Aufnahme beim Ende mit Start-
  und Ende-Scan (Ende nicht moeglich -> nur Start-Scan mit Hinweis). Entwurf-Idee Abfrage: sichtbare Seite/Auswahl jede
  Runde, restliche Aufnahme-PIDs reihum (z. B. 4 je Runde); nicht gelesene Zellen leer.
  T4 und Kamiq bekommen dasselbe in eigenen Sitzungen; Loesung moeglichst gleich halten (Kamiq ist Kopie dieser App).
- ZUSTAND SX4 aus Fahrt 05.12.2026 (Protokoll SX4-Diagnose_2026-12-05_10-18-52-084_bt.txt beim Nutzer in C:\Downloads,
  nicht im Repo; ausgewertet in der Planungssitzung, ohne Code-Aenderung): 27 min, ~19 km, Kaltstart, Dashboard-Seite Motor
  (nur 03/05/0C/0D/0F/10/1F/34). Keine Luecke > 3 s (Bildschirm-aus-Aufnahme am Auto - Aussage dieser Auswertung, Datei nicht im Repo, im Test nicht belegt). MIL aus, 0 Fehler, 0 anstehend,
  alle Monitore fertig. Kuehlmittel 15 -> 80 °C in ~5 min, Fahrt 81-91 °C. Leerlauf warm 701 /min (sd 12), MAF 1,86 g/s,
  kalt ~1380. Regelkreis ab 15 °C; warm Lambda Median 0,996, p5-p95 0,963-1,020. Verbrauch grob ~6,7 l/100 km.
  Urteil: unauffaellig. Offen: Kraftstoffkorrekturen (06/07) und Sonde hinter Kat (15) - naechste Fahrt Seite "Gemisch und Abgas".
  Idee: Fahrtbericht in der App (diese Auswertung automatisch aus einer Aufnahme).
- VERTRAG 5 DASHBOARD (Skizze, Nutzerwunsch 02.12.2026: "genauso wie vorgeschlagen", formell anlegen nach Vertrag 4).
  Vorbild T4-App de.t4diag.dash (Dashboard.kt, DashboardScreen, DashGauges: Seiten, Grenzwerte, Kacheln, Tag/Nacht, Querformat).
  NUTZERVORGABE: zu JEDEM Wert eine Erklaerung bzw. Deutung im Klartext, z. B. Regelkreis "warm / Kaltstart",
  Kuehlmittel "kalt / Betriebstemperatur / heiss", Langzeit-Korrektur "unauffaellig / Falschluft? / zu fett?".
  Grenzwerte sind allgemeines OBD-Wissen, fuer den SX4 unverifiziert -> so kennzeichnen.
  Seiten mit je 4-6 Werten (~2 Aktualisierungen/s): Motor (Kuehlmittel °C, Ansaugluft, Regelkreis, Laufzeit),
  Verbrauch (l/h, l/100 km, Fahrtdurchschnitt; aus Vertrag 4), Gemisch (Kurz-/Langzeit-Korrektur, Lambda vor Kat,
  Sonde hinter Kat = Kat-Zustand), Last (berechnete/absolute Last, Gaspedal, Drosselklappe ist/soll, Zuendzeitpunkt =
  Klopfregelung), Elektrik/Umgebung (Bordspannung = Lichtmaschine/Batterie, Luftdruck = Hoehe, Tankentlueftung),
  AU-Bereitschaft (Warmlaufzyklen/Strecke seit Fehlerloeschen, Pruefprogramme).
  Berechnet: eingelegter Gang aus Drehzahl/Geschwindigkeit (Uebersetzungen des SX4 noch beschaffen oder aus
  Aufzeichnungen lernen), Max-/Durchschnittswerte der Fahrt. Aufnahme vom Dashboard aus (CSV aus Vertrag 4).
  Nicht moeglich (SX4 meldet nicht): Oeltemperatur, Oeldruck, Tankfuellstand, Aussentemperatur, km-Stand.
- WARTUNGSPLAN laut BORDBUCH DES NUTZERS (Fotos 02.12.2026, S. 8-3 bis 8-6) - massgeblich fuer Vertrag 3.
  (Die vorher geschickten ManualsLib-Seiten 7-x mit Takt 20 000 km gelten NICHT fuer diesen Wagen.)
  Raster S. 8-3/8-4: Spalten 15/30/45/60/75/90 tausend km = 12/24/36/48/60/72 Monate, "was zuerst eintritt";
  Ue = pruefen (ggf. reinigen/einstellen/ersetzen), A = auswechseln. Klasse 1 = Benziner. Abgeleitete Intervalle:
  MOTOR  1-1 Antriebsriemen Zusatzaggregate: - - Ue - - A -> pruefen 45 000/36, wechseln 90 000/72
         1-2 Steuerriemen: nur Klasse 2 (M16A hat Steuerkette) - entfaellt
         1-3 Ventilspiel: - Ue - Ue - Ue -> pruefen 30 000/24
         1-4 Motoroel + Filter: A A A A A A -> 15 000/12
         1-5 Kuehlmittel Standard (gruen): - - A - - A -> 45 000/36; Super (blau): erstmals 150 000 km/96 Mon.,
             danach alle 75 000/48 (Fussnote: anderes Kuehlmittel nachgefuellt -> Plan "gruen")
         1-6 Abgasanlage (ohne Kat): - Ue - Ue - Ue -> pruefen 30 000/24
  ZUEND  2-1 Iridiumkerzen (empfohlen): 105 000/84; Nickelkerzen: - - A - - A -> 45 000/36 (50 000, falls gesetzlich)
  KRAFTST 3-1 Luftfilter (asphaltierte Strasse): Ue Ue A Ue Ue A -> pruefen 15 000/12, wechseln 45 000/36
         3-2 Kraftstoffleitungen: - Ue - Ue - Ue -> 30 000/24; 3-3 Kraftstofffilter: nur Klasse 2 - entfaellt
         3-4 Kraftstofftank: - - Ue - - Ue -> 45 000/36
  ABGAS  4-1 Kurbelgehaeuse-Entlueftungsventil: - - - - - Ue -> 90 000/72; 4-2 Kraftstoffverdunstung: gleich 90 000/72
  BREMS  5-1 Scheiben/Kloetze: Ue x6 -> 15 000/12; Trommeln/Backen (falls vorhanden): - Ue - Ue - Ue -> 30 000/24
         5-2 Leitungen/Schlaeuche: - Ue - Ue - Ue -> 30 000/24; 5-3 Bremsfluessigkeit: - A - A - A -> wechseln 30 000/24
         5-4 Handbremse: Ue nur erste 15 000 km (Neuwagen) - nur als Hinweis
  CHASSIS 6-1 Kupplung (Pedal, Fluessigkeit): - Ue - Ue - Ue -> 30 000/24; 6-2 Reifen/Raeder: Ue x6 -> 15 000/12
         6-3 Antriebsachsmanschetten/Gelenkwellen (4WD): - - Ue - - Ue -> 45 000/36 (Manschetten auch bei 2WD?)
         6-4 Aufhaengung: - Ue - Ue - Ue -> 30 000/24; 6-5 Lenkung: - Ue - Ue - Ue -> 30 000/24
         6-6 Schaltgetriebeoel Original 75W-80: Ue*1 - Ue - - Ue (Ue*1 erst nach 15 000 km) -> pruefen 45 000/36,
             wechseln 150 000/120; nicht original: Ue nur erste 15 000, dann A 45 000/36
         6-7 Automatik, 6-8/6-9 4WD-Getriebe - entfallen
         6-10 Verriegelungen/Scharniere/Schloesser: - Ue - Ue - Ue -> 30 000/24 (Zeile auf dem Foto versetzt, bestaetigen)
         6-11 Klimafilter (falls vorhanden): - Ue A - Ue A -> wechseln 45 000/36, pruefen 30 000 nach letztem Pruefen/Wechsel
             (Zeile auf dem Foto versetzt, bestaetigen)
  EXTREM (S. 8-5/8-6) Codes: A Kurzstrecke, B schlechte/verschmutzte Strassen, C Staub, D extrem kalt und/oder Salz,
         E Kurzstrecke bei extremer Kaelte, F verbleiter Kraftstoff, G (leer), H Anhaenger. Gilt, wenn einer der Codes zutrifft:
         Antriebsriemen (B C D): Ue 15 000/12, A 45 000/36 | Motoroel Benziner (A C D E F H): 7 500/6 |
         Zuendkerzen (A B C E F H): Iridium 30 000/24, Nickel 10 000/8 | Luftfilter (C): Ue alle 2 500 km, A 30 000/24 |
         Radlager (B C D H): Ue 15 000/12 | Antriebsachsmanschetten/Gelenkwelle 4WD (B D E H): Ue 15 000/12 |
         Getriebeoel nicht original (B E H): A erstmals 15 000/12, dann 30 000/24 | Original 75W-80 Schaltgetriebe
         (B E H): Ue 15 000/12, A 75 000/60 | Klimafilter (C D): A 45 000/36 (haeufiger reinigen) |
         Automatikgetriebefluessigkeit, Steuerriemen/Oel Diesel - entfallen.

## Archiv (Plaene abgeschlossener Vertraege)
<!-- Ausserhalb von "## Plan", damit die Harness alte abgehakte Einheiten nicht als Haltepunkt des
     laufenden Vertrags liest. Beim Abschluss eines Vertrags seinen Plan hierher verschieben. -->
### Vertrag 7: Alle Werte aufnehmen, Fehlerscan bei Start und Ende (abgeschlossen 2026-12-05, Pruefer BESTANDEN im 3. Durchgang; Commits 39fb224..)
- 1. Aufnahme-Spalten alle livePids + Verbrauch, RecordingSchedule | RecordingScheduleTest
- 2. FaultScanReport | FaultScanReportTest
- 3. MaintenanceRepository (gemeinsamer Stand), Demo-Regel | MaintenanceRepositoryTest
- 4. ScannedRecording im ViewModel, Endscan-Regeln | ScannedRecordingTest (Befehlsmitschnitt, nie 04)
- 5. Pixel Demo: CSV 32 Spalten, Protokoll mit Scans, Wartungsbuch unveraendert | PixelAllValuesRecordingTest
- 6. README, Funktionsbaum | Checks
- 7. Abschluss, Pruefer-Befunde (3 Durchgaenge), Drive-Merker, App-Ende | Pruefer BESTANDEN
### Vertrag 6: Aufnahme bei Bildschirm aus (abgeschlossen 2026-12-05, Pruefer BESTANDEN im 4. Durchgang; Commits e92affe..)
- 1. Echtfahrt 04.12. als Testresource, RecordingGaps | RecordingGapsTest
- 2. Vordergrunddienst, Wake-Lock, Benachrichtigung | LiveServiceRulesTest, LiveServiceControllerTest
- 3. Pixel Bildschirm aus 5:34 min ohne Luecke, Beenden | Test mit Pixel-CSV, Screenshots 70-72
- 4. README, Funktionsbaum | Checks
- 5. Abschluss, Pruefer-Befunde (4 Durchgaenge), Pixel: Beenden im Dashboard, Trennen/Wegwischen mit Aufnahme | Pruefer BESTANDEN
### Vertrag 5: Dashboard (abgeschlossen 2026-12-02, Pruefer BESTANDEN im 3. Durchgang; Commits 3a50eb8..)
- 1. Deutungen fuer 26 Werte + Verbrauch, Limits | InterpretationTest
- 2. Seiten-Modell, Abfrage je Seite | DashboardTest
- 3. Fahrtwerte | TripTest
- 4. Dashboard-Bildschirm, Pixel | Screenshots 60_hoch_*, 62_quer_*, 63_*
- 5. README, Funktionsbaum | Checks
- 6. Abschluss, Pruefer-Befunde (3 Durchgaenge) | Pruefer BESTANDEN
### Vertrag 4: CSV-Aufzeichnung (abgeschlossen 2026-12-02, Pruefer BESTANDEN; Commits fe748ac..)
- 1. Weitere PIDs 03 (mit Deutung), 2E, 43, 45, 47, 49, 4A, 4C | ObdTest
- 2. CSV-Format, LiveRecorder, Verbrauch | CsvRecordingTest, FuelTest
- 3. Aufnahme im Live-Durchlauf, Ablage SX4-Aufzeichnung_*.csv | RecordingTest, RealSx4ReplayTest
- 4. Reiter Werte, Pixel im Demo | Screenshots 44-49
- 5. README, Funktionsbaum | Checks
- 6. Abschluss, Pruefer-Befunde | Pruefer BESTANDEN
### Vertrag 3: Wartungsbuch (abgeschlossen 2026-12-02, Pruefer BESTANDEN im 2. Durchgang; Commits 25ec712..)
- 1. Wartungsmodell nach Bordbuch S. 8-3 bis 8-6, A-H, HU/AU, Faelligkeiten | MaintenancePlanTest
- 2. Historie und JSON-Speicher | MaintenanceStoreTest
- 3. Reiter Wartung | Checks, Screenshots
- 4. Drive-Sicherung und Mail-CSV | MaintenanceExportTest
- 5. Pixel-Durchlauf Drive, README, Funktionsbaum | Screenshots 39-43, Checks
- 6. Abschluss, Pruefer-Befunde (Neuwagen-Hinweis, Raster woertlich, Herkunft der Intervalle) | Checks, Pruefer BESTANDEN
### Vertrag 2: Echter Mitschnitt vom SX4 (abgeschlossen 2026-12-02, Pruefer BESTANDEN)
- 1. Dateinamen SX4-Diagnose_..., alte log_ sichtbar, Zeit ab Verbindung (de0762d)
- 2. Abspieltest RealSx4ReplayTest mit echtem Mitschnitt (7e4c996)
- 3. Profil OBD II Mini, "nur OK"-Erkennung, SX4 ohne VIN/0A (11d87fb)
- 4. Pixel-Durchlauf, README, Funktionsbaum (8a975d4, 9b776a7)
- 5. Abschluss, Pruefer-Befunde (020b0d3)

### Vertrag 1: OBD-II-Grundversion (abgeschlossen 2026-12-02, Pruefer BESTANDEN)
- 1. Gradle-Projekt, Trace-Log, Protokolldateien (52a44df)
- 2. ELM327-Schicht mit simuliertem Adapter (f2afe54)
- 3. OBD-II-Dienste, Adapter-Selbsttest (196f79d) - Haltepunkt
- 4. Bluetooth-SPP, Bus-Thread, DiagSession, ViewModel, Demo (2bb8bfa)
- 5. Oberflaeche mit fuenf Reitern (e97d1a6)
- 6. Pixel-Durchlauf im Demo, Befunde behoben (30caa8a) - Haltepunkt; Test am Auto offen
- 7. README, Funktionsbaum, Abschluss (3c0f8fc, 2797d7e)
