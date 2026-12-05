# Fehlerlog

> Jeder Fehlschlag des Agenten wird hier zu einer Harness-Aenderung (Skill `/harness-fehler`).
> Regel: Der letzte Fehler hat einen Vertrag, ein Werkzeug, einen Check oder eine Berechtigung geaendert.

| Datum | Symptom | Sehen / Tun / Erkennen? | Harness-Teil | Aenderung |
|---|---|---|---|---|
| 2026-12-05 | Haltepunkt: "weiter"/"Freigegeben" des Nutzers wurde 3x nicht erkannt (Nutzer musste per PowerShell freigeben). Die Desktop-App schickt bei verknuepften Sitzungen einen <system-reminder>-Block vor der Nachricht (Mitschnitt: zwei Textbloecke), GO_WORDS ist am Anfang verankert | Erkennen: nein - kein Test des Hooks, keine Spur, was er bekommt | Hook + Check + Trace | common.is_release entfernt nur fuehrende Hinweisbloecke, gibt bei Nachrichten anderer Sitzungen/Agenten nie frei; nicht erkannte Nachrichten landen in trace.jsonl; Test .harness/hooks/test_user_prompt.py (13 Faelle). Nur mit simulierter Eingabe belegt - echter Beweis am naechsten Haltepunkt |
