# PROGRESS

> Gedaechtnis ausserhalb des Kontextfensters. Was hier nicht steht, ist nicht passiert.
> Nach jeder fertigen Einheit aktualisieren. Eine frische Sitzung muss allein hieraus weitermachen koennen.

## Aktuell
- Vertrag 1 (OBD-II-Grundversion) vom Nutzer am 2026-12-02 freigegeben ("Passt, freigeben"), aktiv. Einheiten 1-2 fertig, naechster Schritt: Einheit 3 (OBD-II-Dienste, Adapter-Selbsttest).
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
- [ ] 3. OBD-II-Dienste: unterstuetzte PIDs, Mode-01-Umrechnung, Fehlercodes 03/07/0A, Bereitschaft, Freeze Frame, VIN, Mode 04; Adapter-Selbsttest | Beleg: ObdTest, AdapterCheckTest ⏸
- [ ] 4. Bluetooth-Transport (SPP, gekoppelte Geraete, BLUETOOTH_CONNECT, Ersatzweg fuer billige Nachbauten: unsicheres RFCOMM bzw. Kanal 1), Bus-Thread im ViewModel, Demo-Modus mit simuliertem SX4 | Beleg: Checks Exit 0, BusRulesTest
- [ ] 5. Oberflaeche: Verbindung, Fahrzeug, Fehler (Loeschen mit Rueckfrage und AU-Warnung), Werte, Log | Beleg: Checks Exit 0
- [ ] 6. Pixel-Durchlauf im Demo-Modus; wenn der Nutzer dabei ist, mit dem Mini-Adapter am SX4 nur lesend | Beleg: Screenshots, Protokolldatei ⏸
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

## Entscheidungen
- Code von ELM/OBD ohne android.*-Importe (reine JVM-Tests). Pakete: core (Log, Uhr), elm (Adapter-Schicht,
  Simulator), obd (J1979-Dienste). Abhaken einer Einheit im selben Commit wie ihr Code und PROGRESS.

## Sackgassen

## Blockiert

## Archiv (Plaene abgeschlossener Vertraege)
<!-- Ausserhalb von "## Plan", damit die Harness alte abgehakte Einheiten nicht als Haltepunkt des
     laufenden Vertrags liest. Beim Abschluss eines Vertrags seinen Plan hierher verschieben. -->
