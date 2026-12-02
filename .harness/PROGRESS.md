# PROGRESS

> Gedaechtnis ausserhalb des Kontextfensters. Was hier nicht steht, ist nicht passiert.
> Nach jeder fertigen Einheit aktualisieren. Eine frische Sitzung muss allein hieraus weitermachen koennen.

## Aktuell
- Vertrag 1 (OBD-II-Grundversion) vom Nutzer am 2026-12-02 freigegeben ("Passt, freigeben"), aktiv. Einheiten 1-3 fertig. HALTEPUNKT nach Einheit 3: Nutzer muss mit "weiter" freigeben,
  dann Einheit 4 (Bluetooth SPP, Bus-Thread im ViewModel, Demo-Modus mit SimulatedSx4).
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

## Entscheidungen
- Code von ELM/OBD ohne android.*-Importe (reine JVM-Tests). Pakete: core (Log, Uhr), elm (Adapter-Schicht,
  Simulator), obd (J1979-Dienste). Abhaken einer Einheit im selben Commit wie ihr Code und PROGRESS.
- Planabweichung: SimulatedSx4 (laut Plan Einheit 4, Demo-Modus) schon in Einheit 3 gebaut, weil ObdTest und
  AdapterCheckTest ein realistisches Fahrzeug brauchen. Einheit 4 haengt ihn nur noch an den Demo-Modus (ggf. lebendigere Werte).
- Kein Parser fuer Antworten ohne Kopfzeilen (ATH0): Adapter, die ATH1 ablehnen, werden in Init/Selbsttest klar als
  ungeeignet gemeldet. Der Simulator kann ATH0-Ausgabe, die App nutzt sie nicht.
- Simulierter sauberer Adapter meldet "ELM327 v1.4b" (echte Versionen); "v1.5" gab es nur bei Nachbauten -> Hinweis im Selbsttest.

## Sackgassen

## Blockiert

## Archiv (Plaene abgeschlossener Vertraege)
<!-- Ausserhalb von "## Plan", damit die Harness alte abgehakte Einheiten nicht als Haltepunkt des
     laufenden Vertrags liest. Beim Abschluss eines Vertrags seinen Plan hierher verschieben. -->
