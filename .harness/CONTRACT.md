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
ziel: Neuer Bildschirm "Dashboard" fuer die Fahrt - Seiten mit je 4-6 grossen Werten des SX4, zu JEDEM Wert eine Deutung im Klartext (z. B. Regelkreis "warm / Kaltstart", Kuehlmittel "kalt / Betriebstemperatur / heiss", Langzeit-Korrektur "unauffaellig / Falschluft? / zu fett?"), Fahrtwerte (Maximum, Durchschnitt, Durchschnittsverbrauch) und Aufnahme als CSV vom Dashboard aus - nach dem Muster der T4-App
ergebnis: ein Commit pro Einheit auf main, installierbare app-debug.apk, README/Funktionsbaum mit Stand
scope:
  - app/**
  - README.md
  - SX4-Diagnose-App_Funktionsbaum.md
nie:
  - local.properties
  - "**/build/**"
fertig_wenn:
  - Deutung fuer jeden Wert, den der SX4 meldet und die App umrechnet (26 PIDs + berechneter Verbrauch): Stufe (gut / Hinweis / Warnung / neutral) und Satz; Grenzwerte als Konstanten mit Quelle, als "allgemeines OBD-Wissen, fuer den SX4 unverifiziert" gekennzeichnet; InterpretationTest prueft jede Grenze von beiden Seiten (jetzt rot - es gibt keine Deutungen)
  - Seiten-Modell: Motor, Verbrauch, Gemisch und Abgas, Last und Zuendung, Elektrik und Umgebung, AU-Bereitschaft; jede Seite fragt nur ihre eigenen PIDs ab (plus was die Rechnung braucht), PIDs, die der Wagen nicht meldet, fallen weg; Test mit dem simulierten SX4 (jetzt rot)
  - Fahrtwerte ab Start des Dashboards: Maximum/Minimum je Wert, Durchschnittsverbrauch l/100 km aus Liter (Integral l/h ueber die Zeit) und Strecke (Integral Geschwindigkeit), Fahrzeit; Test gegen von Hand gerechnete Beispiele (jetzt rot)
  - Bildschirm: Vollbild, Seiten wischen, Kacheln mit grosser Zahl, Einheit, Deutung und Farbe der Stufe, Hoch- und Querformat, Bildschirm bleibt an, Aufnahme-Knopf (CSV aus Vertrag 4), Hinweis "nicht waehrend der Fahrt bedienen"; Aktualisierung je Seite gemessen und angezeigt
  - Am Pixel im Demo-Modus gesehen (Screenshots jeder Seite, Hoch- und Querformat)
  - README und Funktionsbaum beschreiben Seiten, Deutungen mit Grenzwerten und Herkunft, und was das Dashboard nicht kann (Oeltemperatur, Oeldruck, Tank, Aussentemperatur, km-Stand)
checks:
  - set "JAVA_HOME=D:\Tools\jdk-17.0.21+9" && set "ANDROID_HOME=D:\Android\Sdk" && .\gradlew.bat testDebugUnitTest assembleDebug --console=plain
haltepunkte: 1, 4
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
