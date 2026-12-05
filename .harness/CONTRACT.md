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
ziel: Live-Abfrage, CSV-Aufnahme und Dashboard-Fahrtwerte laufen weiter, wenn der Bildschirm ausgeht oder die App im Hintergrund ist - ueber einen Vordergrunddienst mit Benachrichtigung ("SX4 Diagnose: Aufnahme laeuft, 123 Zeilen", Knopf Beenden) und Wake-Lock, solange abgefragt wird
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
  - Der echte Fahrt-Mitschnitt vom 04.12.2026 (SX4-Aufzeichnung_2026-12-04_13-56-38-680_bt.csv, 490 Zeilen) liegt als Testresource; RecordingGaps (rein JVM) findet darin die Luecken ab 667 s und das Ende bei 772,6 s; Test gegen diese Werte (jetzt rot - es gibt keine Lueckenauswertung)
  - Vordergrunddienst (foregroundServiceType connectedDevice) laeuft genau solange Live laeuft, haelt einen Partial-Wake-Lock und zeigt eine Benachrichtigung mit Stand (Abfrage / Aufnahme mit Zeilenzahl) und Knopf "Beenden"; Start und Stopp hangen an einer reinen Entscheidungsfunktion mit Test (jetzt rot - es gibt keinen Dienst); Manifest-Berechtigungen FOREGROUND_SERVICE, FOREGROUND_SERVICE_CONNECTED_DEVICE, WAKE_LOCK, POST_NOTIFICATIONS (Abfrage ab Android 13 beim ersten Start)
  - Am Pixel im Demo-Modus: Aufnahme starten, Bildschirm aus (Power-Taste), mindestens 5 Minuten warten, wieder an - die CSV hat keine Luecke ueber 3 s; die gezogene Datei liegt als Testresource und RecordingGaps belegt das im Test; Screenshot der Benachrichtigung
  - Trennen, Fehler, "Beenden" in der Benachrichtigung und Schliessen der App beenden Dienst, Wake-Lock und Aufnahme
  - README und Funktionsbaum beschreiben das Verhalten, die Benachrichtigung und was weiter nicht geht (App wischen beendet alles; Stromsparmodus/Hersteller-Akkubegrenzung)
checks:
  - set "JAVA_HOME=D:\Tools\jdk-17.0.21+9" && set "ANDROID_HOME=D:\Android\Sdk" && .\gradlew.bat testDebugUnitTest assembleDebug --console=plain
haltepunkte: 2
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
