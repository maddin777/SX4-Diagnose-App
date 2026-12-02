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
ziel: Die App ist am echten Mitschnitt vom SX4 (02.12.2026, Mini-Adapter) festgemacht - Protokolldateien tragen SX4 im Namen, ein Abspieltest prueft die App zeilengenau gegen den echten Lauf, Simulator und Meldungen entsprechen dem echten Adapter und Wagen
ergebnis: ein Commit pro Einheit auf main, installierbare app-debug.apk, README/Funktionsbaum mit dem am Auto bestaetigten Stand
scope:
  - app/**
  - README.md
  - SX4-Diagnose-App_Funktionsbaum.md
nie:
  - local.properties
  - "**/build/**"
fertig_wenn:
  - Neue Protokolldateien heissen "SX4-Diagnose_<Datum>_<Uhrzeit>_<bt|demo>.txt", aeltere "log_"-Dateien bleiben in der App sichtbar und teilbar; Zeitstempel im Protokoll zaehlen ab Verbindungsbeginn (jetzt rot - Dateien heissen log_..., Zeit ab App-Start, z. B. 3269.902)
  - RealSx4ReplayTest spielt den Mitschnitt log_2026-12-02_12-08-54-710_bt.txt komplett ab (Verbinden, Fahrzeug lesen, Selbsttest, Fehler lesen, 7 Live-Durchlaeufe): die App sendet Zeile fuer Zeile dieselben Befehle wie am Auto und rechnet die Werte richtig um (z. B. 1287 1/min, 29 C, Lambda 1,003, 14,6 V; Bereitschaft Kat/Sonde offen; keine Fehler; 0A und VIN nicht unterstuetzt) (jetzt rot - Test fehlt)
  - Simulatorprofil "OBD II Mini" nach dem Mitschnitt (v1.5, AT@1 bekannt, ATIGN/ATCS nur "OK", ATPPS '?'); der Selbsttest meldet Befehle, die nur "OK" statt eines Werts liefern; Demo nutzt standardmaessig dieses Profil
  - SimulatedSx4 liefert wie der echte Wagen keine Fahrgestellnummer; die App zeigt dann "vom Fahrzeug nicht geliefert" statt "NO DATA"; VIN-Dekodierung bleibt per Test gegen ein Testfahrzeug belegt
  - Am Pixel gesehen (Screenshots): Log-Reiter mit SX4-Dateinamen, Fahrzeug-Reiter mit VIN-Hinweis, Selbsttest im Demo mit Mini-Profil
  - README und Funktionsbaum markieren, was am echten SX4 bestaetigt ist (Bluetooth SPP, CAN 11/500, Bereitschaft, Fehler lesen, Live-Werte, Selbsttest) und was weiter offen ist (Loeschen am Auto, Freeze Frame mit echtem Fehler)
checks:
  - set "JAVA_HOME=D:\Tools\jdk-17.0.21+9" && set "ANDROID_HOME=D:\Android\Sdk" && .\gradlew.bat testDebugUnitTest assembleDebug --console=plain
haltepunkte: keine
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

- Vertrag 2 (Entwurf 2026-12-02): Mitschnitt vom ersten echten Lauf am SX4 einarbeiten. Vertrag 1 ist erledigt
  (Plan im Archiv von PROGRESS.md).
- Vertrag 1 von mehreren. Spaeter eigene Vertraege: CSV-Aufzeichnung + Dashboard; Wartungsbuch
  (Suzuki-Intervalle aus dem Serviceheft des Nutzers); Fehlerhilfe mit Klartexten; Suzuki-eigene
  Steuergeraete nur lesend erkunden. Komfortfunktionen/Codierung: nicht geplant.
- Am echten Auto wird waehrend der Entwicklung kein Mode 04 (Fehler loeschen) gesendet,
  ausser der Nutzer sagt es ausdruecklich.
- Fehlercodes in Vertrag 1 nur mit Einordnung aus der Codestruktur (z. B. P03xx = Zuendung/Aussetzer),
  keine vollstaendige Klartextliste.
- Code aus der T4-App darf kopiert und angepasst werden; die T4-App selbst wird nicht geaendert.
