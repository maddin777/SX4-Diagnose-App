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
ziel: Android-App "SX4 Diagnose" liest ueber einen ELM327-Bluetooth-Adapter Standard-OBD-II aus dem Suzuki SX4 (EY, M16A) - Fahrgestellnummer, Protokoll, Fehler mit Freeze Frame, AU-Bereitschaft und Live-Werte - mit Demo-Modus und Protokoll-Log
ergebnis: ein Commit pro Einheit auf main, installierbare app-debug.apk, README mit ehrlichem Stand
scope:
  - app/**
  - gradle/**
  - build.gradle.kts
  - settings.gradle.kts
  - gradle.properties
  - gradlew
  - gradlew.bat
  - .gitignore
  - README.md
  - SX4-Diagnose-App_Funktionsbaum.md
  - CLAUDE.md
nie:
  - local.properties
  - "**/build/**"
fertig_wenn:
  - Gradle-Projekt de.sx4diag baut, testDebugUnitTest und assembleDebug Exit 0 (jetzt rot - es gibt noch kein Projekt)
  - ELM327-Schicht mit Tests gegen simulierten Adapter - Init-Folge (ATZ, ATE0, ATL0, ATS0, ATH1, ATSP0), Prompt '>', SEARCHING..., NO DATA, UNABLE TO CONNECT, CAN ERROR, BUS INIT ERROR, '?', Zeitueberschreitung, Mehrfachrahmen (ISO-TP mit Kopfzeilen), mehrere antwortende Steuergeraete; dazu typische Eigenheiten billiger Nachbauten (Echo trotz ATE0, unbekannte AT-Befehle, Leerzeilen)
  - OBD-II-Dienste mit Tests gegen Beispielbytes nach SAE J1979 - unterstuetzte PIDs aus den Bitmasken 0100/0120/0140/0160, Umrechnung der Mode-01-PIDs 04, 05, 06-09, 0B, 0C, 0D, 0E, 0F, 10, 11, 14-1B, 1F, 2F, 33, 42, 46 (angezeigt wird nur, was der Wagen als unterstuetzt meldet), Mode 03/07/0A Fehlercodes (P/C/B/U), PID 01 Bereitschaft fuer Benziner, Mode 02 Freeze Frame, Mode 09 Fahrgestellnummer, Mode 04 nur ueber Rueckfrage-Pfad
  - Adapter-Selbsttest in der App (ATI, AT@1, ATDPN, welche Befehle mit '?' abgelehnt werden) mit Test gegen sauberen und gegen schlechten simulierten Adapter
  - Bluetooth Classic (SPP) mit Auswahl gekoppelter Geraete und Laufzeit-Berechtigung, ein Bus-Thread fuer alle Adapterzugriffe
  - Reiter Verbindung, Fahrzeug, Fehler, Werte, Log; Fehler loeschen nur nach Rueckfrage mit Warnung zum AU-Bereitschaftsstatus; Demo-Modus mit simuliertem SX4 (plausible M16A-Werte, ein gespeicherter und ein anstehender Fehler)
  - Am Pixel im Demo-Modus durchgeklickt (Screenshots); mit dem echten Adapter am SX4 nur lesend, wenn der Nutzer dabei ist - sonst in README und PROGRESS als offen vermerkt
  - README und Funktionsbaum beschreiben Stand, Bauen, Adaptertest und was nur gegen die Simulation geprueft ist
checks:
  - set "JAVA_HOME=D:\Tools\jdk-17.0.21+9" && set "ANDROID_HOME=D:\Android\Sdk" && .\gradlew.bat testDebugUnitTest assembleDebug --console=plain
haltepunkte: 3, 6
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

- Vertrag 1 von mehreren. Spaeter eigene Vertraege: CSV-Aufzeichnung + Dashboard; Wartungsbuch
  (Suzuki-Intervalle aus dem Serviceheft des Nutzers); Fehlerhilfe mit Klartexten; Suzuki-eigene
  Steuergeraete nur lesend erkunden. Komfortfunktionen/Codierung: nicht geplant.
- Am echten Auto wird waehrend der Entwicklung kein Mode 04 (Fehler loeschen) gesendet,
  ausser der Nutzer sagt es ausdruecklich.
- Fehlercodes in Vertrag 1 nur mit Einordnung aus der Codestruktur (z. B. P03xx = Zuendung/Aussetzer),
  keine vollstaendige Klartextliste.
- Code aus der T4-App darf kopiert und angepasst werden; die T4-App selbst wird nicht geaendert.
