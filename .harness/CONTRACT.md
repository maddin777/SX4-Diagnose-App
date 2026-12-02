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
ziel: Reiter "Wartung" fuer den SX4 - Wartungsplan nach dem Bordbuch des Nutzers (S. 8-3 bis 8-6, Klasse 1 Benziner, Takt 15 000 km / 12 Monate, extreme Fahrbedingungen A-H einzeln waehlbar) mit Faelligkeiten nach km oder Monaten (was zuerst kommt), Wartungshistorie zum Pflegen, Sicherung als Datei in Google Drive und Export per Mail - nach dem Muster der T4-App
ergebnis: ein Commit pro Einheit auf main, installierbare app-debug.apk, README/Funktionsbaum mit Stand
scope:
  - app/**
  - README.md
  - SX4-Diagnose-App_Funktionsbaum.md
nie:
  - local.properties
  - "**/build/**"
fertig_wenn:
  - Jeder Wartungspunkt des Bordbuchs fuer Klasse 1 (S. 8-3/8-4 Motor, Zuendung, Kraftstoffanlage, Abgasregelung, Bremsen, Chassis/Karosserie; ohne Diesel-, Automatik- und reine 4WD-Zeilen) steht im Code mit Pruefen/Wechseln, km- und Monatsintervall, Sonderregeln wie im Heft (Kuehlmittel blau erstmals 150 000 km/96 Mon., dann 75 000/48; Lenkung bzw. Getriebeoel erste Pruefung nach 15 000 km) und Seitenangabe; ein Wechsel zaehlt auch als Pruefung; die extremen Fahrbedingungen A-H (S. 8-5/8-6) sind einzeln waehlbar und verkuerzen nur die Punkte mit passendem Code; dazu HU/AU alle 24 Monate (Gesetz) (jetzt rot - es gibt kein Wartungsmodell)
  - MaintenancePlanTest rechnet Faelligkeiten gegen von Hand gerechnete Beispiele (km oder Monate, was zuerst kommt; erster Wechsel vs. Folgeintervall; Wechsel setzt Pruefung zurueck; Bedingung gewaehlt/nicht gewaehlt; "ueberfaellig/bald/ok/unbekannt") und prueft die Tabelle gegen die Spalten 15-90 tkm des Hefts (jetzt rot - Test fehlt)
  - Historie: Eintraege (Datum auch nur Monat/Jahr, km, Art, Text, Kosten, Werkstatt, erledigte Punkte) anlegen, bearbeiten, loeschen mit Rueckfrage; km-Stand von Hand (der SX4 meldet keinen Kilometerstand ueber OBD); lokal als JSON gespeichert; Intervalle in der App aenderbar
  - Sicherung "SX4-Wartungsbuch.md" in Google Drive ueber den Android-Dateidialog (lesbarer Teil + JSON-Block, "Aus Datei laden" stellt identisch wieder her) und Mail-Export mit CSV (Semikolon, Dezimalkomma, UTF-8 mit BOM), getestet wie in der T4-App
  - Am Pixel gesehen (Screenshots): Reiter Wartung mit Faelligkeiten, Eintrag anlegen, Plan umschalten, Drive-Datei gespeichert und wieder geladen
  - README und Funktionsbaum beschreiben das Wartungsbuch und woher jedes Intervall stammt
checks:
  - set "JAVA_HOME=D:\Tools\jdk-17.0.21+9" && set "ANDROID_HOME=D:\Android\Sdk" && .\gradlew.bat testDebugUnitTest assembleDebug --console=plain
haltepunkte: 1, 3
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
