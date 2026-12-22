# SX4-Diagnose-App

<!-- harness:start (von claude-harness verwaltet; Projektkarte darf angepasst werden) -->
## Harness

Grundsatz: Ein Prompt ist eine Bitte, die Harness ist eine Tatsache. Was hier steht,
wird soweit moeglich von Hooks erzwungen (`.harness/hooks/`).

**Projektkarte** - Details liegen neben dem Code, nicht hier. Lies die passende Datei,
wenn du in dem Bereich arbeitest:

| Thema | Datei |
|---|---|
| Fahrzeug | Suzuki SX4 1. Generation, Typ EY, Variante A21S, 1.6 VVT Benziner (M16A, 88 kW), Schaltgetriebe, Frontantrieb, Euro 5, EZ 19.12.2013 |
| Architektur, Stand, Bauen | `README.md` |
| Funktionsumfang, Ausbaustufen | `SX4-Diagnose-App_Funktionsbaum.md` |
| Vorbild | `D:\Documents\Programmierung\T4-Diagnose-App` (KW1281/K-Line). Uebernehmbar: Trace-Log, CSV, Dashboard-Ideen, Wartungsbuch, Simulations-Ansatz. Neu: ELM327 + OBD-II statt KW1281 |
| Adapter | ELM327-kompatibel ueber Bluetooth Classic (SPP). Vorhanden: blauer "OBD II Mini"-Nachbau, Qualitaet unbekannt; Empfehlung bei Problemen vLinker MC+ |
| Protokoll / Bus | ELM327-Schicht + OBD-II-Dienste (SAE J1979); alle Adapter-Zugriffe nur ueber einen Bus-Thread im ViewModel |
| Tests ausfuehren | `$env:JAVA_HOME='D:\Tools\jdk-17.0.21+9'; $env:ANDROID_HOME='D:\Android\Sdk'; .\gradlew.bat testDebugUnitTest` - prueft nur gegen den simulierten ELM327/SX4, nicht gegen das Auto |
| Vorsicht | Fehler loeschen (Mode 04) setzt den AU-Bereitschaftsstatus zurueck: nur mit Rueckfrage in der App und am echten Auto nur nach Absprache mit dem Nutzer. Keine schreibenden Zugriffe auf Suzuki-Steuergeraete (Karosserie, Komfort) ohne eigenen Vertrag |
| Nie anfassen | `local.properties`, `build/` - zusaetzlich in `.harness/config.json` `geschuetzt` |

**Arbeitsweise**
1. **Vertrag und Plan zuerst, Freigabe durch den Nutzer.** Aufgabe ab ca. 20 Minuten oder mit
   Schreibzugriff auf Wichtiges: erst `/harness-vertrag` - Vertrag (ziel, scope, nie, fertig_wenn,
   checks) und Plan entwerfen, dem Nutzer vorlegen, Korrekturen einarbeiten, erst nach seinem
   ausdruecklichen OK aktivieren. Im Entwurf sperrt die Harness alle Aenderungen ausser an `.harness/`.
2. **Stand in Dateien.** Nach jeder fertigen Einheit `.harness/PROGRESS.md` pflegen
   (Aktuell, Plan abhaken, Erledigt, Entscheidungen, Sackgassen, Blockiert) und - wenn das Projekt
   git nutzt - committen, zuletzt abhaken. Planaenderungen unter "Entscheidungen" begruenden und
   dem Nutzer nennen. Bei `haltepunkte` im Vertrag: nach einer Haltepunkt-Einheit berichten und
   auf "weiter" warten (die Harness sperrt bis dahin).
3. **Fertig heisst belegt.** Beleg ist nur, was rot werden kann: Exit-Code von Tests,
   Typpruefung, Lint, Build, Screenshot-Vergleich. "Sollte jetzt gehen" ist kein Beleg.
   Bei aktivem Vertrag prueft das Stop-Gate die Checks selbst.
4. **Bauen und Pruefen trennen.** Vor dem Abschluss `/harness-abschluss`: ein separater
   Pruefer-Agent (`harness-pruefer`) sucht nach Fehlern, bei riskantem Code zusaetzlich
   `harness-stille-fehler` nach verschluckten.
5. **Ausgaenge.** Derselbe Fehler zweimal -> aufhoeren, unter "Blockiert" eintragen, Nutzer fragen.
   Keine endlosen Reparaturschleifen. Rueckfragen mitten in einer Vertragsaufgabe moeglichst
   ueber AskUserQuestion stellen (beendet den Zug nicht); haelt das Stop-Gate eine bewusste
   Pause an, das kurz sagen und ohne weitere Aenderung erneut beenden.
6. **Waende respektieren.** Verweigert ein Hook eine Aktion, nicht ueber Umwege
   (sed, echo >, Kopie, anderes Tool) ausweichen - Nutzer fragen.
7. **Fehler werden Harness.** Ging etwas schief: `/harness-fehler` - Ursache als fehlende
   Sicht, fehlendes Werkzeug oder fehlender Check einordnen und die Harness aendern, nicht nur den Lauf.
<!-- harness:end -->
