# Kapitel 1: Grundlagen, Spezifikationen & Lernpfad für XBRL und iXBRL

## 1. Zentrale Spezifikationen & Quellen

Die technischen Standards für XBRL und Inline XBRL (iXBRL) werden von **XBRL International** entwickelt und auf dem offiziellen Spezifikationsportal gepflegt. Ergänzend dazu gelten im europäischen und deutschen Raum verbindliche regulatorische Vorgaben.

### Offizielle Basis-Spezifikationen (XBRL International)
* **Verzeichnis aller Standards:** [XBRL Specifications Plattform](https://specifications.xbrl.org/specifications.html)
* **XBRL 2.1:** Regelt die grundlegende XML-Syntax für Taxonomien (Metadaten) und Instanzdokumente (Fakten). Abrufbar unter [XBRL 2.1 Specification](http://www.xbrl.org/specification/xbrl-2.1/rec-2003-12-31/xbrl-2.1-rec-2003-12-31+corrected-errata-2013-02-20.html).
* **XBRL Dimensions 1.0:** Definiert mehrdimensionale Strukturen (Tabellen, Achsen und Hypercubes).
* **Calculations 1.1:** Spezifiziert mathematische Summen- und Validierungsregeln zwischen Fakten.
* **Open Information Model (OIM) 1.0:** Bietet ein syntaxunabhängiges Datenmodell als Basis für **xBRL-JSON** und **xBRL-CSV**. Übersicht unter [OIM-Spezifikationsseite](https://specifications.xbrl.org/spec-group-index-open-information-model.html).
* **Taxonomy & Report Packages 1.0:** Legt die standardisierte ZIP-Paketierung und Metadatenstruktur für den Austausch von Taxonomien und Berichten fest.
* **Zentrale Registries:** Verzeichnisse für Datentypen, Einheiten (z. B. Währungen) und Formelfunktionen unter [XBRL Registries Übersicht](https://specifications.xbrl.org/spec-group-index-registries.html).

### Spezifikationen für Inline XBRL (iXBRL)
* **Inline XBRL 1.1 (Part 0 & Part 1):** Besteht aus dem einführenden Primer und der verbindlichen technischen Spezifikation für alle `ix:`-Elemente und Attribute. Bündelung unter [Inline XBRL Spezifikationsseite](https://specifications.xbrl.org/spec-group-index-inline-xbrl.html).
* **Transformation Registry:** Regelt die automatische Umwandlung menschenlesbarer Zahlen- und Datumsformate im HTML-Text in standardisierte XBRL-Datentypen.

### Europäische & Deutsche Anwendungsquellen (ESEF, HGB, E-Bilanz)
* **ESMA ESEF Reporting Manual:** Konkretisiert die Anwendung von iXBRL, Report Packages und Calculations 1.1 für europäische Jahresfinanzberichte. Abrufbar als [ESMA ESEF Reporting Manual (PDF)](https://www.esma.europa.eu/sites/default/files/library/esma32-60-254_esef_reporting_manual.pdf).
* **ESEF-Taxonomie & Conformance Suites:** Informationen und Testfälle auf dem [ESMA ESEF Portal](https://www.esma.europa.eu/policy-activities/corporate-disclosure/european-single-electronic-format).
* **XBRL Deutschland e.V.:** Informationen zur deutschen Jurisdiktion und zu HGB-Taxonomien unter [XBRL Deutschland](https://de.xbrl.org/was-ist-xbrl/weitere-links/).
* **Bundesanzeiger / Unternehmensregister:** Technische Einreichungskriterien für ESEF- und HGB-Berichte auf der [Publikations-Plattform](https://www.publikations-plattform.de/order/ESEF_Einreichungkriterien_Standards_en.PDF).

---

## 2. Empfohlener Lernpfad (Top-Down-Ansatz)

**Projektpraxis OIM:** Nach der Berichtserzeugung im Projektstamm
`python -B scripts/assurance/export_oim.py output/2026-08-30/report-instance.xml`
ausführen. Weitere XML-Instanzen können als zusätzliche Argumente folgen.
Im Unterordner `oim` liegen xBRL-JSON, xBRL-CSV mit Metadaten und der offline
nutzbare `report-oim.html` (OIM Data Explorer mit Text- und Einheitenfilter).
Arelle prüft die XML-OIM-Kompatibilität und liest beide Formate offline zurück.
Nur bei übereinstimmenden Fakten einschließlich Anzahl, Kontext, Wert und
Genauigkeit werden Dateien veröffentlicht. Relative Taxonomiepfade beibehalten.
Nach einem Fehler bleiben frühere Exporte gegebenenfalls bestehen.

Für den Einstieg empfiehlt sich ein praxisorientierter Top-Down-Ansatz: Zuerst das Datenmodell an einem realen Bericht verstehen, bevor man in die XML-Spezifikationen einsteigt.

1. **Grundkonzepte trennen (Tag 1–2):**
   * *Taxonomie:* Das Wörterbuch mit Konzepten, Datentypen, Berechnungsregeln und mehrsprachigen Labels.
   * *Instanzdokument:* Die eigentlichen Fakten verknüpft mit Konzept, Zeitraum (Context) und Einheit (Unit).
   * *Inline XBRL (iXBRL):* Die Einbettung dieser Fakten in ein menschenlesbares XHTML-Dokument.
2. **Echte Berichte inspizieren (Tag 3–4):**
   * Ein reales ESEF-ZIP-Paket eines börsennotierten Unternehmens herunterladen.
   * Das Paket im Open-Source-Tool **Arelle** oder in einem Browser-basierten Inline XBRL Viewer öffnen und einzelne Zahlen anklicken, um Konzept, Kontext und Einheit zu prüfen.
3. **Spezifikationen gezielt lesen (Woche 2):**
   * Fokus auf *Inline XBRL 1.1 Primer (Part 0)*, *XBRL Dimensions 1.0* und das *Open Information Model (OIM)*.
4. **Regulatorische Praxisregeln verstehen (Woche 3):**
   * Im *ESMA ESEF Reporting Manual* gezielt die Vorgaben zu **Anchoring**, **Block-Tagging** und Vorzeichen/Gewichtungen (*Calculations 1.1*) durcharbeiten.
5. **Eigene Tests und Validierung (Ab Woche 4):**
   * Eine minimale XHTML-Datei mit zwei `ix:`-Tags bauen und in **Arelle** gegen eine öffentliche Taxonomie validieren.

### Einstiegswege nach Zielsetzung
* **Fachlich / Accounting:** Einstieg über das ESEF Reporting Manual, bestehende Geschäftsberichte und Taxonomie-Browser.
* **Technisch / Softwareentwicklung:** Einstieg über das Open Information Model (OIM), XBRL 2.1, `xBRL-JSON` und Arelle (Python).
* **Steuern / Meldewesen (DE):** Einstieg über den E-Bilanz-Leitfaden, die HGB-Taxonomie und ELSTER-Vorgaben.

---

## 3. Zusammenfassung der offiziellen XBRL-Entwicklerseiten

* **Entwickler-Leitfaden ([XBRL Getting Started for Developers](https://www.xbrl.org/the-standard/how/getting-started-for-developers/)):** Warnt davor, XBRL als simples XML zu unterschätzen oder sich in den Spezifikationen zu verlieren. Empfiehlt ausdrücklich, bestehende Bibliotheken zu integrieren, Mappings wegen regelmäßiger Taxonomie-Updates nicht hartzucodieren und konsequent testgetrieben gegen Conformance Suites zu entwickeln.
* **Architektur-Überblick ([The XBRL Standard](https://specifications.xbrl.org/)):** Gliedert das Ökosystem in sechs Bereiche: *XBRL Essentials*, *Defining Reporting Requirements*, *Validation*, *Presentation*, *XBRL & Big Data* sowie *Transactional Reporting* (XBRL Global Ledger).
* **Spezifikations-Index & 2026er Releases ([XBRL Specifications](https://specifications.xbrl.org/specifications.html)):** Listet 15 verabschiedete Standards (*Recommendations*) sowie laufende Entwicklungen (z. B. digitale Signaturen). Wichtige Releases aus 2026 umfassen eine überarbeitete Fassung von **Inline XBRL 1.1** (Juli 2026), die **xBRL-CSV Table Constraints** und **Project Tavi** (September 2026), den Kandidaten-Entwurf **Taxonomy Packages 1.1** (September 2026) sowie den Architektur-Leitfaden für ISO-Währungs- und Ländercode-Taxonomien (November 2026).
