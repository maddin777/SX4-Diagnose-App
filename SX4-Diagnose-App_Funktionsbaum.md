# SX4-Diagnose-App: Funktionsübersicht

**Fahrzeug:** Suzuki SX4, 1. Generation, Typ EY, Variante A21S, 1.6 VVT Benziner **M16A** (88 kW), Schaltgetriebe,
Frontantrieb, Euro 5, EZ 19.12.2013
**Protokoll:** Standard-OBD-II (SAE J1979) über einen ELM327. Busprotokoll ISO 15765-4 CAN 11 Bit/500 kBit/s,
Motorsteuergerät an 7E8 – am 02.12.2026 mit dieser App am Auto bestätigt.
**Hardware:** ELM327-kompatibler Adapter über Bluetooth Classic (SPP). Vorhanden: blauer „OBD II Mini“-Nachbau
(meldet „ELM327 v1.5“, hält sich an E0/L0/S0, ATPPS abgelehnt, ATIGN/ATCS nur „OK“; am SX4 bewährt). Bei Problemen: vLinker MC+ oder OBDLink.
**Vorbild:** T4-Diagnose-App (Protokolldateien, Demo-Modus, Bus-Thread, Haltepunkte).

Legende: ✅ fertig (Verträge 1 bis 7) · 🧪 nur gegen Simulation geprüft · 📱 am Pixel im Demo gesehen ·
🚗 am echten SX4 bestätigt · ⏳ späterer Vertrag · ⛔ bewusst nicht geplant

---

## 1. Grundlagen und Grenzen

| Thema | Lage beim SX4 |
|---|---|
| OBD-II / EOBD | Pflicht für Benziner in der EU seit 2001, beim SX4 2013 vorhanden. Gelesen wird nur das, was J1979 vorschreibt: Motorsteuergerät (7E8). |
| Suzuki-eigene Steuergeräte (ABS, Airbag, Karosserie) | Über Standard-OBD nicht erreichbar. Lesend erkunden ist ein eigener, späterer Vertrag; schreibend ⛔. |
| ELM327-Nachbauten | Melden oft „v1.5“ oder „v2.1“, kennen manche AT-Befehle nicht, halten sich nicht an ATE0/ATS0. Die App rechnet damit; der Selbsttest zeigt, was der Adapter kann. Ohne Kopfzeilen (ATH1) ist ein Adapter ungeeignet. |
| Bluetooth-Tempo | Eine OBD-Anfrage dauert über Bluetooth etwa 30–100 ms. 18 Live-Werte ergeben grob 1 Durchlauf pro Sekunde; weniger Werte auswählen = schneller. |
| Fehler löschen (Mode 04) | Setzt den AU-Bereitschaftsstatus zurück. Nur mit Rückfrage; am echten Auto während der Entwicklung nur nach Absprache. |

## 2. Funktionsbaum

### 2.1 Verbindung
- 2.1.1 ✅ 🧪 📱 Demo-Modus (simulierter SX4, wahlweise mit schlechtem Nachbau)
- 2.1.2 ✅ 🚗 Bluetooth-Berechtigung, gekoppelte Geräte, Auswahl gemerkt
- 2.1.3 ✅ 🚗 Verbinden über SPP (am SX4 beim ersten Versuch); Ausweichwege unsicheres SPP und Kanal 1 ungetestet
- 2.1.4 ✅ 🧪 🚗 Init-Folge, robuste Antwortauswertung (Nachbau-Eigenheiten und Neusynchronisieren nur 🧪)
- 2.1.5 ✅ 🧪 📱 🚗 Adapter-Selbsttest (Kennung, abgelehnte Befehle, „nur OK“-Befehle, Eigenheiten, Urteil)
- 2.1.6 ✅ Abspieltest mit echtem Mitschnitt vom SX4 (`RealSx4ReplayTest`, 02.12.2026)
- 2.1.7 ✅ 📱 Demo-Adapter „OBD II Mini“ antwortet wie der echte (im Abspieltest verglichen)

### 2.2 Fahrzeug
- 2.2.1 ✅ 🧪 📱 🚗 Protokoll (ATDPN). Fahrgestellnummer (Mode 09 PID 02): der SX4 liefert keine – Anzeige „vom Fahrzeug nicht geliefert“
- 2.2.2 ✅ 🧪 📱 🚗 Unterstützte PIDs (Bitmasken 0100/0120/0140/0160 …, über alle Steuergeräte)
- 2.2.3 ✅ 🧪 📱 🚗 AU-Bereitschaft (PID 01, Benziner): Motorkontrollleuchte, Fehleranzahl, Prüfprogramme vorhanden/fertig
- 2.2.4 ⏳ Kalibrierungs-ID, Steuergerätename (Mode 09 PID 04/0A)

### 2.3 Fehler
- 2.3.1 ✅ 🧪 📱 🚗 Gespeichert (03), anstehend (07) – am SX4 gelesen, keine Fehler; permanent (0A) vom SX4 nicht unterstützt; P/C/B/U nur 🧪
- 2.3.2 ✅ 🧪 📱 Einordnung aus der Codestruktur (z. B. P04xx = zusätzliche Abgasüberwachung, P1xxx = herstellerspezifisch)
- 2.3.3 ✅ 🧪 📱 Freeze Frame (Mode 02, Rahmen 0) mit auslösendem Fehler – am SX4 nur die Abfrage (kein Freeze Frame gespeichert)
- 2.3.4 ✅ 🧪 📱 Löschen (Mode 04) nur nach Lesen, mit AU-Warnung und Pflicht-Haken – am Auto nie gesendet
- 2.3.5 ⏳ Fehlerklartexte und Hilfe (eigener Vertrag)
- 2.3.6 ✅ 🧪 📱 Fehlerscan bei Start und Ende jeder Aufnahme (03, 07, 0A, Freeze Frame, PID 01; nur lesen, nie 04), Zusammenfassung im Protokoll – am SX4 noch nicht

### 2.4 Live-Werte
- 2.4.1 ✅ 🧪 📱 🚗 Nur gemeldete PIDs, Auswahl, Durchläufe/s (am SX4: 18 Werte, ≈ 1,8–2 s je Durchlauf, im Mittel ~100 ms je Wert)
- 2.4.2 ✅ 🧪 🚗 Umrechnung 04, 05, 06–09, 0B, 0C, 0D, 0E, 0F, 10, 11, 14–1B, 1F, 21, 2F, 30, 31, 33, 34, 42, 46
  (am SX4 für 04–07, 0C–11, 15, 1F, 21, 30, 31, 33, 34, 42 aus echten Rohbytes nachgerechnet, die übrigen nur 🧪)
- 2.4.3 ✅ 🧪 📱 Weitere vom SX4 gemeldete PIDs: 03 Regelkreis (als Satz mit Deutung), 2E Tankentlüftung, 43 absolute Last,
  45/47 Drosselklappe, 49/4A Gaspedal, 4C Drosselklappe soll – am Auto noch nie gelesen; 13 und 1C (fest) bewusst nicht
- 2.4.4 ✅ 🧪 📱 🚗 CSV-Aufzeichnung (`SX4-Aufzeichnung_…csv`, Zeile je Durchlauf, deutsches Excel), Liste, Teilen, Löschen – am SX4 eine Fahrt aufgenommen (04.12.2026)
- 2.4.4b ✅ 🧪 📱 Aufnahme immer mit allen gemeldeten Werten plus Verbrauch: sichtbare Seite und Kontext/Verbrauch jede Runde, die übrigen reihum (4 je Runde) – am Pixel 32 Spalten, Zeile ≈ 1 s, übrige jede 5. Zeile; am SX4 gerechnet 1,0–1,9 s je Zeile, übrige alle 4–7,5 s (README), noch nicht gefahren
- 2.4.4a ✅ 🧪 📱 Abfrage und Aufnahme laufen bei ausgeschaltetem Bildschirm weiter (Vordergrunddienst, Benachrichtigung mit „Beenden“) – am Pixel 5:34 min ohne Lücke belegt, am SX4 laut Auswertung der Fahrt vom 05.12. (Planungssitzung) ohne Lücke – Datei nicht im Projekt, im Test nicht belegt, daher ohne 🚗. Grenzen: Wegwischen aus der Übersicht beendet alles; Energiesparmodus und Hersteller-Akkubegrenzung können eingreifen; Wach-Halter höchstens 6 h; nur unter Android 17 geprüft
- 2.4.5 ✅ 🧪 📱 Verbrauch berechnet aus Luftmasse und Lambda (Super E5, Schubabschaltung, l/h und l/100 km), Schätzung ±10 %
- 2.4.6 ✅ 🧪 📱 Dashboard (Vollbild, Hoch/Quer, Aufnahme) mit 6 Seiten, je Seite nur deren Werte – am SX4 noch nicht:
  Motor · Verbrauch · Gemisch und Abgas · Last und Zündung · Elektrik und Umgebung · AU-Bereitschaft
- 2.4.7 ✅ 🧪 📱 Deutung jedes Werts mit Stufe und Farbe; Grenzwerte allgemeines OBD-Wissen, für den SX4 unverifiziert (README)
- 2.4.8 ✅ 🧪 Fahrtwerte (Zeit, Strecke, Ø l/100 km, min/max) – nie mit echter Fahrt
- 2.4.9 ⏳ Eingelegter Gang (Übersetzungen/Reifengröße fehlen)
- 2.4.10 ⛔ Öltemperatur, Öldruck, Tankfüllstand, Außentemperatur, km-Stand – meldet der SX4 über OBD nicht

### 2.5 Protokoll
- 2.5.1 ✅ 📱 🚗 Jede Verbindung als Datei `SX4-Diagnose_<Datum>_<Uhrzeit>_<bt|demo>.txt` (TX/RX, Zeit ab Verbindungsbeginn), teilen, gespeicherte Sitzungen

### 2.6 Wartung
- 2.6.1 ✅ 🧪 📱 Wartungsplan nach dem Bordbuch (S. 8-3 bis 8-6, Benziner, Takt 15.000 km / 12 Monate), 28 Punkte + HU/AU (Gesetz); Herkunft je Intervall und Abweichungen in README „Woher die Wartungsintervalle stammen“
- 2.6.1a ✅ 🧪 Einmalige Neuwagen-Prüfungen (Handbremse, Getriebeöl nach 15.000 km) als erledigter Hinweis – Wagen hat ~117.000 km
- 2.6.2 ✅ 🧪 📱 Extreme Fahrbedingungen A–H einzeln, Ausstattung (Zündkerzen, Kühlmittel, Getriebeöl, Trommelbremsen)
- 2.6.3 ✅ 🧪 📱 Fälligkeiten (km oder Monate, Wechsel zählt als Prüfung, Erstintervalle), Intervalle änderbar (dann Quelle „eigene Angabe“)
- 2.6.4 ✅ 🧪 📱 Historie, km-Stand von Hand, lokal gespeichert
- 2.6.5 ✅ 🧪 Sicherung in Google Drive (`SX4-Wartungsbuch.md`, 📱 gespeichert und wiederhergestellt), Export per Mail mit CSV (Versand am Gerät nicht ausgeführt)
- 2.6.6 ⏳ Befund aus der Fehlerkarte ins Wartungsbuch (mit der Fehlerhilfe)
- 2.6.7 ✅ 🧪 📱 Je Aufnahme ein Befund „Fehlerscan Aufnahme: …“ mit Start- und Endscan (ohne Endscan: Grund); nicht im Demo-Modus (📱: Wartungsbuch blieb unverändert); ein gemeinsamer Speicher für Wartungs-Tab und Diagnose; Drive sofort bzw. beim nächsten Öffnen des Reiters Wartung (auch nach Neustart der App); App wegwischen während der Aufnahme: kein Eintrag (📱: Prozess sofort beendet) – am SX4 noch kein Eintrag

### 2.7 Nicht geplant
- ⛔ Komfortfunktionen, Codierung, schreibende Zugriffe auf Suzuki-Steuergeräte

## 3. Ausbaustufen

| Stufe | Inhalt | Stand |
|---|---|---|
| 1 | OBD-II-Grundversion (Verträge 1 und 2) | fertig; am SX4 lesend gelaufen (02.12.2026), Löschen am Auto nie |
| 2 | CSV-Aufzeichnung (Vertrag 4), Dashboard (Vertrag 5), Bildschirm aus (Vertrag 6), alle Werte und Fehlerscan (Vertrag 7) | fertig; am SX4 eine Fahrt aufgenommen (04.12., vor Vertrag 6/7), Dashboard und Vertrag 7 am SX4 noch nicht |
| 3 | Wartungsbuch (Suzuki-Intervalle aus dem Bordbuch) | fertig (Vertrag 3) |
| 4 | Fehlerhilfe mit Klartexten | geplant |
| 5 | Suzuki-eigene Steuergeräte nur lesend erkunden | Idee |
