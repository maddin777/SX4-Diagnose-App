# PROGRESS

> Gedaechtnis ausserhalb des Kontextfensters. Was hier nicht steht, ist nicht passiert.
> Nach jeder fertigen Einheit aktualisieren. Eine frische Sitzung muss allein hieraus weitermachen koennen.

## Aktuell
- Vertrag 1 (OBD-II-Grundversion) vom Nutzer am 2026-12-02 freigegeben ("Passt, freigeben"), aktiv. Einheiten 1-6 fertig. HALTEPUNKT nach Einheit 6: Nutzer muss mit "weiter" freigeben, dann Einheit 7
  (README, Funktionsbaum, /harness-abschluss). OFFEN: Test mit dem Mini-Adapter am echten SX4 (nur lesend, kein
  Mode 04, nur wenn der Nutzer dabei ist) - bisher nur Demo/Simulation; Bluetooth-Berechtigung und -Verbindung
  auf dem Pixel noch nie ausgefuehrt. Wenn der Nutzer am Auto ist: vor Einheit 7 nachholen, Protokolldatei sichern
  und daraus den Abspieltest bauen.
  Alles bisher nur gegen den simulierten Adapter geprueft, nicht am Auto.
  Check selbst ausfuehren wie das Gate (cmd, nicht Git-Bash): Batch-Datei mit
  `cd /d <Projekt>` + der Check-Zeile aus CONTRACT.md, dann `cmd //c <bat>`. Direkt `cmd //c 'set "JAVA_HOME=..." && ...'`
  aus Git-Bash verliert die Anfuehrungszeichen (JAVA_HOME nicht gesetzt, Exit 49).
  Hinweise aus der Planung: Adapter ist ein blauer "OBD II Mini"-Nachbau (Bluetooth Classic, Chip unbekannt).
  Nutzer schickt evtl. echte Adapter-Antworten (Serial Bluetooth Terminal: ATZ, ATI, AT@1, ATE0, ATH1, ATSP0, 0100, ATDPN, 0120, 0140, 03, 07, 0902) -
  wenn vorhanden, den simulierten ELM327 danach bauen und einen Abspieltest anlegen (wie RealEcuReplayTest in der T4-App).
  ANDROID_HOME wird im Check gesetzt, local.properties ist geschuetzt und wird nicht angelegt.

## Plan
<!-- Einheiten in Reihenfolge, jede klein und pruefbar: "- [ ] 1. Was | Beleg: welcher Test/Check".
     Wird mit dem Vertrag entworfen und vom Nutzer freigegeben. Abhaken mit [x] (+ Commit).
     Schritte aendern/ergaenzen/streichen: unter "Entscheidungen" begruenden und dem Nutzer berichten. -->
### Vertrag 1: OBD-II-Grundversion (Entwurf)
- [x] 1. Gradle-Projekt de.sx4diag (Versionen wie T4-App, Compose), App-Geruest, Trace-Log und Protokolldateien aus der T4-App uebernommen | Beleg: Checks Exit 0, TraceFileStoreTest
- [x] 2. ELM327-Schicht: Transport-Schnittstelle, Befehl/Antwort bis '>', Init-Folge, Fehlermeldungen, Mehrfachrahmen; simulierter ELM327 (sauber und billiger Nachbau) | Beleg: Elm327Test
- [x] 3. OBD-II-Dienste: unterstuetzte PIDs, Mode-01-Umrechnung, Fehlercodes 03/07/0A, Bereitschaft, Freeze Frame, VIN, Mode 04; Adapter-Selbsttest | Beleg: ObdTest, AdapterCheckTest ⏸
- [x] 4. Bluetooth-Transport (SPP, gekoppelte Geraete, BLUETOOTH_CONNECT, Ersatzweg fuer billige Nachbauten: unsicheres RFCOMM bzw. Kanal 1), Bus-Thread im ViewModel, Demo-Modus mit simuliertem SX4 | Beleg: Checks Exit 0, BusRulesTest
- [x] 5. Oberflaeche: Verbindung, Fahrzeug, Fehler (Loeschen mit Rueckfrage und AU-Warnung), Werte, Log | Beleg: Checks Exit 0
- [x] 6. Pixel-Durchlauf im Demo-Modus; wenn der Nutzer dabei ist, mit dem Mini-Adapter am SX4 nur lesend | Beleg: Screenshots, Protokolldatei ⏸
- [ ] 7. README und Funktionsbaum, Gesamt-Checks, /harness-abschluss | Beleg: Checks Exit 0, Pruefer BESTANDEN

## Erledigt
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
  "Fehler loeschen (Mode 04) nach Bestaetigung". Befunde behoben (efa9bb1): Statuszeile abgeschnitten -> Kurzname +
  1 Zeile; Bezeichnungen brachen mitten im Wort -> Wert hoechstens 170 dp; Bereitschaft "gruen" trotz MIL -> Hinweis
  AU nicht bestanden; Knopftext; Live-Rate verdraengte "Auswahl"; Eigenheiten erst nach OBD-Antworten erfassen
  (+Test); "brauchbar" nicht mehr rosa. Nachher erneut am Geraet geprueft. Beleg: 18 Screenshots + Protokolldatei
  im Notizordner der Sitzungsgruppe (side-session-notes/local_5673e0de-.../sx4-screens, ausserhalb des Repos),
  Check Exit 0, 66 Tests. Bluetooth-Berechtigungsdialog nicht ausgeloest (erteilt der Nutzer selbst).
  Echter Adapter am SX4: OFFEN (Nutzer war nicht am Auto).

## Entscheidungen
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
- Thread-Pruefung ueber den Namen: im Test (Assertions an) haengt kotlinx-coroutines " @coroutine#N" an den Namen.
  Deshalb SingleThreadBus.onBusThread ueber die Thread-Identitaet.

## Blockiert

## Material fuer spaetere Vertraege
- Wartungsbuch (eigener Vertrag): Nutzer hat am 2026-12-02 Screenshots aus der SX4-Bedienungsanleitung, Kapitel
  "Wartung und Instandhaltung" (S. 7-2 bis 7-12, ManualsLib), geschickt. Die Bilder lagen nur im temporaeren
  Sitzungsordner - fuer den Wartungs-Vertrag den Nutzer erneut um die Seiten bitten (oder als Datei ins Projekt legen).
  Sicher abgelesen, Klasse 1 = Benziner, Normalplan (Takt 20 000 km / 12 Monate, bis 240 000 km, danach wiederholen):
  Oel+Filter mit ACEA/Original-Suzuki-Oel alle 20 000 km/12 Mon. (ohne ACEA 15 000/12); Kuehlmittel LLC Super (blau)
  erstmals 160 000 km/96 Mon., dann alle 80 000/48 (Standard gruen 40 000/36); Zuendkerzen Iridium 100 000 km/84 Mon.,
  Nickel 40 000/36 (50 000, falls gesetzlich vorgeschrieben); Luftfilter pruefen 20 000/12, wechseln 40 000/36;
  Schaltgetriebeoel (Original 75W-80) pruefen 40 000/24, wechseln 160 000/96; Antriebsriemen Pruefung/Austausch
  im 40 000er-Raster, Austausch bei 120 000 und 240 000. Plan "extreme Bedingungen" (Kurzstrecke < 6 km, Frost
  < 16 km, Stop-and-go, Staub, Anhaenger ...): Takt 10 000 km / 6 Monate, Oel 7 500/6, Iridium 30 000/24, Nickel
  10 000/8, Luftfilter pruefen 2 500, wechseln 30 000/24, Kurbelgehaeuseentlueftung pruefen 80 000/48,
  Getriebeoel pruefen 20 000/12, wechseln 80 000/48. Die Pruefraster (Ue/-) der uebrigen Zeilen (Bremsen,
  Fahrwerk, Leitungen, Kurbelgehaeuseentlueftung im Normalplan) beim Wartungs-Vertrag aus den Seiten neu ablesen.

## Archiv (Plaene abgeschlossener Vertraege)
<!-- Ausserhalb von "## Plan", damit die Harness alte abgehakte Einheiten nicht als Haltepunkt des
     laufenden Vertrags liest. Beim Abschluss eines Vertrags seinen Plan hierher verschieben. -->
