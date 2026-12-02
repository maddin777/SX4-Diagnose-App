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
ziel: Die App rechnet zusaetzlich die vom SX4 gemeldeten PIDs 03, 2E, 43, 45, 47, 49, 4A, 4C um, und die Live-Werte im Reiter "Werte" lassen sich als CSV-Datei aufzeichnen (eine Zeile je Durchlauf, Spalten wie in der App, deutsches Excel), dazu berechneter Momentanverbrauch aus der Luftmasse; Aufzeichnungen werden im Reiter gelistet, geteilt und geloescht - nach dem Muster der T4-App
ergebnis: ein Commit pro Einheit auf main, installierbare app-debug.apk, README/Funktionsbaum mit Stand
scope:
  - app/**
  - README.md
  - SX4-Diagnose-App_Funktionsbaum.md
nie:
  - local.properties
  - "**/build/**"
fertig_wenn:
  - Umrechnung nach SAE J1979 fuer 03 Regelkreisstatus als Text mit Deutung ("geregelt - warm, Lambdaregelung aktiv", "ungeregelt - Kaltstart/Warmlauf", "ungeregelt - Schub (Einspritzung aus) oder Volllast", "ungeregelt - Fehler, Fehlerspeicher lesen", "geregelt, aber Sondenfehler"), 2E Tankentlueftung soll %, 43 absolute Last %, 45 relative Drosselklappe %, 47 Drosselklappe B %, 49/4A Gaspedal D/E %, 4C Drosselklappe soll %; Test gegen von Hand gerechnete Rohbytes (jetzt rot - werden nicht umgerechnet); im Reiter Werte waehlbar und in der CSV; am echten SX4 unbestaetigt, bis der Adapter wieder dran ist
  - CsvRecordingTest prueft das Format - UTF-8 mit BOM, Semikolon, Dezimalkomma, Kopfzeile "Zeit [s];Uhrzeit;<Wert> [Einheit];...", eine Zeile je Durchlauf, Spalten ab Start fest (PID 34 ergibt zwei Spalten Lambda und Sondenstrom), leere Zelle wenn ein Wert in einem Durchlauf fehlt, Felder mit Semikolon/Anfuehrungszeichen escaped (jetzt rot - Test fehlt)
  - Berechneter Verbrauch (l/h, bei Fahrt auch l/100 km) aus Luftmasse (PID 10) und Lambda (PID 34, sonst 1,0) mit Kraftstoff-Kennwerten als Konstanten im Code; Test gegen von Hand gerechnete Beispiele (Stand, Fahrt, Schubabschaltung, Luftmasse fehlt) (jetzt rot)
  - Aufzeichnung laeuft nur zusammen mit "Live" und ueber den Bus-Thread; Dateien "SX4-Aufzeichnung_<Datum>_<Uhrzeit>_<bt|demo>.csv" in einem eigenen Ordner, die letzten 30 bleiben, Datei ohne Datenzeile wird verworfen; Test mit dem simulierten SX4 und mit dem echten Mitschnitt (RealSx4ReplayTest-Daten) ergibt eine lesbare CSV
  - Reiter Werte: Aufnahme starten/stoppen, Anzeige Dauer und Zeilen, Bildschirm bleibt waehrend der Aufnahme an, Liste der Aufzeichnungen mit Teilen und Loeschen (Rueckfrage)
  - Am Pixel im Demo-Modus gesehen (Screenshots): Aufnahme, Liste, Datei geteilt bzw. Inhalt per adb geprueft
  - README und Funktionsbaum beschreiben Aufzeichnung, Spalten, Verbrauchsrechnung und ihre Genauigkeit
checks:
  - set "JAVA_HOME=D:\Tools\jdk-17.0.21+9" && set "ANDROID_HOME=D:\Android\Sdk" && .\gradlew.bat testDebugUnitTest assembleDebug --console=plain
haltepunkte: 2, 4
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
