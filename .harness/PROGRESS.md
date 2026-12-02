# PROGRESS

> Gedaechtnis ausserhalb des Kontextfensters. Was hier nicht steht, ist nicht passiert.
> Nach jeder fertigen Einheit aktualisieren. Eine frische Sitzung muss allein hieraus weitermachen koennen.

## Aktuell
- Vertrag 1 (OBD-II-Grundversion) vom Nutzer am 2026-12-02 freigegeben ("Passt, freigeben"), aktiv. Naechster Schritt: Einheit 1.
  Hinweise aus der Planung: Adapter ist ein blauer "OBD II Mini"-Nachbau (Bluetooth Classic, Chip unbekannt).
  Nutzer schickt evtl. echte Adapter-Antworten (Serial Bluetooth Terminal: ATZ, ATI, AT@1, ATE0, ATH1, ATSP0, 0100, ATDPN, 0120, 0140, 03, 07, 0902) -
  wenn vorhanden, den simulierten ELM327 danach bauen und einen Abspieltest anlegen (wie RealEcuReplayTest in der T4-App).
  ANDROID_HOME wird im Check gesetzt, local.properties ist geschuetzt und wird nicht angelegt.

## Plan
<!-- Einheiten in Reihenfolge, jede klein und pruefbar: "- [ ] 1. Was | Beleg: welcher Test/Check".
     Wird mit dem Vertrag entworfen und vom Nutzer freigegeben. Abhaken mit [x] (+ Commit).
     Schritte aendern/ergaenzen/streichen: unter "Entscheidungen" begruenden und dem Nutzer berichten. -->
### Vertrag 1: OBD-II-Grundversion (Entwurf)
- [ ] 1. Gradle-Projekt de.sx4diag (Versionen wie T4-App, Compose), App-Geruest, Trace-Log und Protokolldateien aus der T4-App uebernommen | Beleg: Checks Exit 0, TraceFileStoreTest
- [ ] 2. ELM327-Schicht: Transport-Schnittstelle, Befehl/Antwort bis '>', Init-Folge, Fehlermeldungen, Mehrfachrahmen; simulierter ELM327 (sauber und billiger Nachbau) | Beleg: Elm327Test
- [ ] 3. OBD-II-Dienste: unterstuetzte PIDs, Mode-01-Umrechnung, Fehlercodes 03/07/0A, Bereitschaft, Freeze Frame, VIN, Mode 04; Adapter-Selbsttest | Beleg: ObdTest, AdapterCheckTest ⏸
- [ ] 4. Bluetooth-Transport (SPP, gekoppelte Geraete, BLUETOOTH_CONNECT, Ersatzweg fuer billige Nachbauten: unsicheres RFCOMM bzw. Kanal 1), Bus-Thread im ViewModel, Demo-Modus mit simuliertem SX4 | Beleg: Checks Exit 0, BusRulesTest
- [ ] 5. Oberflaeche: Verbindung, Fahrzeug, Fehler (Loeschen mit Rueckfrage und AU-Warnung), Werte, Log | Beleg: Checks Exit 0
- [ ] 6. Pixel-Durchlauf im Demo-Modus; wenn der Nutzer dabei ist, mit dem Mini-Adapter am SX4 nur lesend | Beleg: Screenshots, Protokolldatei ⏸
- [ ] 7. README und Funktionsbaum, Gesamt-Checks, /harness-abschluss | Beleg: Checks Exit 0, Pruefer BESTANDEN

## Erledigt

## Entscheidungen

## Sackgassen

## Blockiert

## Archiv (Plaene abgeschlossener Vertraege)
<!-- Ausserhalb von "## Plan", damit die Harness alte abgehakte Einheiten nicht als Haltepunkt des
     laufenden Vertrags liest. Beim Abschluss eines Vertrags seinen Plan hierher verschieben. -->
