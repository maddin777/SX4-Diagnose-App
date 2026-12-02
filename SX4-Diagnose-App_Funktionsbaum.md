# SX4-Diagnose-App: Funktionsübersicht

**Fahrzeug:** Suzuki SX4, 1. Generation, Typ EY, Variante A21S, 1.6 VVT Benziner **M16A** (88 kW), Schaltgetriebe,
Frontantrieb, Euro 5, EZ 19.12.2013
**Protokoll:** Standard-OBD-II (SAE J1979) über einen ELM327. Busprotokoll sehr wahrscheinlich ISO 15765-4 CAN
11 Bit/500 kBit/s – mit dieser App am Auto noch nicht bestätigt.
**Hardware:** ELM327-kompatibler Adapter über Bluetooth Classic (SPP). Vorhanden: blauer „OBD II Mini“-Nachbau
(Chip unbekannt, Car Scanner verbindet sich damit). Bei Problemen: vLinker MC+ oder OBDLink.
**Vorbild:** T4-Diagnose-App (Protokolldateien, Demo-Modus, Bus-Thread, Haltepunkte).

Legende: ✅ fertig (Vertrag 1) · 🧪 nur gegen Simulation geprüft · 📱 am Pixel im Demo gesehen ·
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
- 2.1.2 ✅ Bluetooth-Berechtigung, gekoppelte Geräte, Auswahl gemerkt – am Handy noch nicht ausgeführt
- 2.1.3 ✅ Verbinden mit Ausweichwegen (SPP, unsicheres SPP, Kanal 1) – ungetestet
- 2.1.4 ✅ 🧪 Init-Folge, robuste Antwortauswertung, Neusynchronisieren nach Zeitüberschreitung
- 2.1.5 ✅ 🧪 📱 Adapter-Selbsttest (Kennung, abgelehnte Befehle, Eigenheiten, Urteil)
- 2.1.6 ⏳ Abspieltest mit echtem Mitschnitt vom SX4

### 2.2 Fahrzeug
- 2.2.1 ✅ 🧪 📱 Fahrgestellnummer (Mode 09 PID 02), Protokoll (ATDPN)
- 2.2.2 ✅ 🧪 📱 Unterstützte PIDs (Bitmasken 0100/0120/0140/0160 …, über alle Steuergeräte)
- 2.2.3 ✅ 🧪 📱 AU-Bereitschaft (PID 01, Benziner): Motorkontrollleuchte, Fehleranzahl, Prüfprogramme vorhanden/fertig
- 2.2.4 ⏳ Kalibrierungs-ID, Steuergerätename (Mode 09 PID 04/0A)

### 2.3 Fehler
- 2.3.1 ✅ 🧪 📱 Gespeichert (03), anstehend (07), permanent (0A), P/C/B/U
- 2.3.2 ✅ 🧪 📱 Einordnung aus der Codestruktur (z. B. P04xx = zusätzliche Abgasüberwachung, P1xxx = herstellerspezifisch)
- 2.3.3 ✅ 🧪 📱 Freeze Frame (Mode 02, Rahmen 0) mit auslösendem Fehler
- 2.3.4 ✅ 🧪 📱 Löschen (Mode 04) nur nach Lesen, mit AU-Warnung und Pflicht-Haken
- 2.3.5 ⏳ Fehlerklartexte und Hilfe (eigener Vertrag)

### 2.4 Live-Werte
- 2.4.1 ✅ 🧪 📱 Nur gemeldete PIDs, Auswahl, Durchläufe/s
- 2.4.2 ✅ 🧪 Umrechnung 04, 05, 06–09, 0B, 0C, 0D, 0E, 0F, 10, 11, 14–1B, 1F, 21, 2F, 30, 31, 33, 34, 42, 46
- 2.4.3 ⏳ Weitere vom SX4 gemeldete PIDs: 03 (Regelkreis), 13, 1C, 2E, 43, 45, 47, 49, 4A, 4C
- 2.4.4 ⏳ CSV-Aufzeichnung und Dashboard für die Fahrt (eigener Vertrag)

### 2.5 Protokoll
- 2.5.1 ✅ 📱 Jede Verbindung als Datei (TX/RX mit Zeitstempel), teilen, gespeicherte Sitzungen

### 2.6 Wartung
- 2.6.1 ⏳ Wartungsbuch mit Suzuki-Intervallen aus der Bedienungsanleitung (Normal- und Extremplan, Klasse 1 Benziner) – eigener Vertrag

### 2.7 Nicht geplant
- ⛔ Komfortfunktionen, Codierung, schreibende Zugriffe auf Suzuki-Steuergeräte

## 3. Ausbaustufen

| Stufe | Inhalt | Stand |
|---|---|---|
| 1 | OBD-II-Grundversion (Vertrag 1) | fertig gegen Simulation und im Demo; erster Lauf am Auto offen |
| 2 | CSV-Aufzeichnung, Dashboard | geplant |
| 3 | Wartungsbuch (Suzuki-Intervalle) | geplant |
| 4 | Fehlerhilfe mit Klartexten | geplant |
| 5 | Suzuki-eigene Steuergeräte nur lesend erkunden | Idee |
