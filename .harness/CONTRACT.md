# Vertrag

Wird vor der Arbeit geschrieben (Skill `/harness-vertrag`), nicht danach. Der Plan dazu
steht in `.harness/PROGRESS.md` unter "Plan".
Status: `entwurf` | `aktiv` | `erledigt` | `inaktiv`.
- `entwurf`: Planungsphase - die Harness sperrt alle Aenderungen ausser an `.harness/`.
- `aktiv`: nur nach Freigabe durch den Nutzer (die Harness fragt beim Umschalten nach);
  Scope-Wand und Check-Gate greifen.
Den Block unten liest die Harness maschinell: `schluessel: wert` oder `schluessel:` mit
`- eintrag`-Zeilen darunter.

```harness
status: erledigt
ziel: Jede CSV-Aufnahme enthaelt alle vom SX4 gemeldeten Live-PIDs plus Verbrauch (sichtbare Seite und Kontext schnell, der Rest reihum), und zu Beginn und Ende jeder Aufnahme liest die App lesend die Fehler (Mode 03, 07, 0A, Freeze Frame, PID 01 Bereitschaft) - Ergebnis im Trace-Log und als ein BEFUND-Eintrag je Aufnahme im Wartungsbuch (nicht im Demo-Modus), nie Mode 04
ergebnis: ein Commit pro Einheit auf main, installierbare app-debug.apk, README/Funktionsbaum mit Stand
scope:
  - app/**
  - README.md
  - SX4-Diagnose-App_Funktionsbaum.md
nie:
  - local.properties
  - "**/build/**"
  - ../T4-Diagnose-App/**
  - ../Kamiq-Diagnose-App/**
fertig_wenn:
  - Aufnahme-Spalten = alle livePids des Fahrzeugs plus Verbrauch, unabhaengig von Dashboard-Seite oder Werte-Auswahl; Test (jetzt rot - recordingPids ist heute die Auswahl, der Fahrt 05.12. fehlten 06/07/15)
  - Reine Abfrage-Planung (RecordingSchedule) mit Test - schneller Satz (Auswahl/Seite + 05/0C/0D + 10/34) jede Runde, Rest reihum k=4 je Runde, jeder Rest-PID spaetestens alle ceil(Rest/4) Runden, nie doppelt in einer Runde; ohne Aufnahme genau die Auswahl wie heute (jetzt rot - gibt es nicht). Live-Liste und Dashboard zeigen weiter nur die Auswahl (kein Flackern durch Rest-PIDs)
  - Reiner Bericht-Baustein (FaultScanReport) mit Test - Trace-Zeilen und Wartungsbuch-Text fuer: keine Fehler, Fehler (gespeichert/anstehend/permanent je Steuergeraet), Teilfehler, Endscan fehlt mit Hinweis; Eintrag Art BEFUND, km = currentKm oder leer (jetzt rot - gibt es nicht)
  - Fehlerscan Start im selben Bus-Block wie das Oeffnen der CSV (vor der ersten Zeile); Endscan bei Stopp/Anhalten/Beenden, solange die Sitzung lebt; bei Trennen, Adapter weg oder Fehler kein Endscan, nur Hinweis. Test gegen den Simulator mit mitgeschnittenen Befehlen: Start und Ende einer Aufnahme senden 03, 07, 0A, 02xx und 0101 - und keinen Befehl 04
  - Wartungsbuch-Eintrag geht ueber einen prozessweiten Speicher, den Wartungs- und Diagnose-ViewModel gemeinsam nutzen (kein Ueberschreiben durch den jeweils anderen Stand); Test mit zwei Schreibern auf eine Datei. Demo-Modus schreibt keinen Eintrag (Test der Entscheidungsfunktion)
  - Am Pixel im Demo-Modus: Aufnahme ueber eine Dashboard-Seite, die gezogene CSV hat alle Spalten und jede Spalte mindestens einen Wert (ausser l/100 km und Sonde-2-Kurzzeit-Korrektur, die der stehende Simulator immer leer laesst - Nutzer 05.12.2026); Trace zeigt Start- und Endscan; Wartungsbuch unveraendert (Eintragszahl vor/nach gleich); Screenshot
  - README und Funktionsbaum beschreiben Abfrageplan mit erwarteten Raten, Fehlerscan, Wartungsbuch-Eintrag und Grenzen (am SX4 nicht belegt)
checks:
  - set "JAVA_HOME=D:\Tools\jdk-17.0.21+9" && set "ANDROID_HOME=D:\Android\Sdk" && .\gradlew.bat testDebugUnitTest assembleDebug --console=plain
haltepunkte: 1, 5
```

`haltepunkte`: `keine` | `jede_einheit` | Einheitsnummern (`2, 4`). Nach einer
Haltepunkt-Einheit (im Plan abgehakt) sperrt die Harness weitere Aenderungen, bis der
Nutzer mit "weiter" (oder ja/ok/passt/los) antwortet.

<!--
Beispiel:
status: aktiv
ziel: /v1-Endpunkte auf /v2 umstellen, Antworten in snake_case
ergebnis: ein Commit pro Endpunkt
scope:
  - api/routes/**
  - tests/api/**
nie:
  - db/**
  - auth/**
fertig_wenn:
  - jeder Endpunkt hat einen v2-Test, der vorher rot war und jetzt gruen ist
  - komplette Testsuite gruen
checks:
  - pytest -q
haltepunkte: jede_einheit
-->

## Notizen

- Vertrag 7 (Entwurf 2026-12-05): Auftrag ueber die Planungssitzung "Suzuki SX4 2013 Daten-App" (Nutzerwunsch): alle
  Werte aufnehmen, Fehlerscan bei Start/Ende der Aufnahme. Nutzerentscheidungen (PROGRESS, 715b805): Wartungsbuch-Eintrag
  immer, auch "keine Fehler"; einer je Aufnahme mit Start- und Endscan; Endscan unmoeglich -> nur Start + Hinweis.
  T4 und Kamiq bekommen dasselbe in eigenen Sitzungen - Loesung moeglichst gleich halten, hier NICHT aendern.
- Vertrag 6 (Entwurf 2026-12-04): Echtfahrt-Aufnahme brach nach Bildschirm aus ab (Zeilenabstand ab 14:08:02 von
  1,5 s auf 3-7 s, Ende 14:09:31 bei 86 km/h). Ursache: Abfrage laeuft nur im ViewModel ohne Vordergrunddienst ->
  Android drosselt und friert die App ein. T4- und Kamiq-App haben dasselbe Muster (kein Service, kein Wake-Lock);
  die werden hier NICHT geaendert (eigene Projekte, eigene Vertraege).
- Vertrag 5 (Entwurf 2026-12-02): Dashboard mit Deutung jedes Werts (Nutzerwunsch). Vertraege 1-4 erledigt.
  Vorbild: T4-App de.t4diag.dash (Dashboard.kt: Seiten, Grenzwerte, Kacheln) und ui/DashboardScreen, ui/DashGauges.
  Skizze in PROGRESS unter Material.
- Vertrag 4 (Entwurf 2026-12-02): CSV-Aufzeichnung der Live-Werte. Vertraege 1-3 erledigt. Vorbild: T4-App
  de.t4diag.rec.CsvRecording (CsvFormat, LiveRecorder) und TraceFileStore mit prefix/suffix/header=null.
  Dashboard: als eigener Vertrag 5 nach diesem (Nutzer 02.12.2026, Skizze in PROGRESS unter Material). Dafuer die bisher nicht umgerechneten PIDs 03, 2E, 43, 45, 47,
  49, 4A, 4C in diesen Vertrag (Nutzerfrage). Der Simulator beantwortet sie schon.
- Vertrag 3 (Entwurf 2026-12-02): Wartungsbuch. Vertraege 1 und 2 erledigt (Plaene im Archiv von PROGRESS.md).
  Quelle der Intervalle: Fotos aus dem Bordbuch des Nutzers (S. 8-3 bis 8-6, Takt 15 000 km), 02.12.2026, Abschrift in
  PROGRESS.md unter "Material". Die frueheren ManualsLib-Screenshots (S. 7-x, Takt 20 000 km) gelten NICHT fuer diesen Wagen. Vorbild-Code: T4-App de.t4diag.wartung (Model, MaintenancePlan, MaintenanceJson, MaintenanceExport,
  WartungViewModel, ui/WartungTab, ui/WartungSync) - kopieren und anpassen, T4-App nicht aendern.
- Vertrag 2 (2026-12-02): Mitschnitt vom ersten echten Lauf am SX4 eingearbeitet.
- Vertrag 1 von mehreren. Spaeter eigene Vertraege: CSV-Aufzeichnung + Dashboard; Wartungsbuch
  (Suzuki-Intervalle aus dem Serviceheft des Nutzers); Fehlerhilfe mit Klartexten; Suzuki-eigene
  Steuergeraete nur lesend erkunden. Komfortfunktionen/Codierung: nicht geplant.
- Am echten Auto wird waehrend der Entwicklung kein Mode 04 (Fehler loeschen) gesendet,
  ausser der Nutzer sagt es ausdruecklich.
- Fehlercodes in Vertrag 1 nur mit Einordnung aus der Codestruktur (z. B. P03xx = Zuendung/Aussetzer),
  keine vollstaendige Klartextliste.
- Code aus der T4-App darf kopiert und angepasst werden; die T4-App selbst wird nicht geaendert.
