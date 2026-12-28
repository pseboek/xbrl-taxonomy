# Kapitel 2: CSRD, EFRAG-Taxonomie & Regulatorischer Zeitplan

## 1. Besonderheiten der CSRD- / ESRS-Taxonomie im Vergleich zu Finanz-XBRL

Obwohl technisch dieselben Basisspezifikationen (Inline XBRL 1.1, XBRL 2.1, Dimensions) gelten, unterscheidet sich die ESRS-Taxonomie architektonisch deutlich von klassischen Finanz-Taxonomien wie IFRS oder HGB:

* **Massive Textlastigkeit & granulares Tagging:** Während im Finanzbereich primär Zahlenwerte ausgezeichnet werden und Anhangsangaben meist nur grob per Block-Tagging erfasst sind, dominieren in den ESRS qualitative Texte (Richtlinien, Strategien, Prozesse, Ziele). Neben groben Kapitel-Tags (*Level-1 Textblocks*) verlangt die Taxonomie feingranulare Einzel-Tags für Sätze, Ja/Nein-Abfragen (*Boolean*), Auswahllisten (*Enumerations*) sowie physische Einheiten (Tonnen CO₂e, MWh, m³).
* **Komplexe Mehrdimensionalität (Hypercubes):** Nachhaltigkeitsdaten werden oft gleichzeitig nach mehreren Achsen aufgeschlüsselt (z. B. Treibhausgasemissionen nach Scope 1/2/3, den 15 Scope-3-Kategorien, Treibhausgasart und geografischem Standort).
* **Fokus auf XBRL Formulas statt Calculations:** Da bei Nachhaltigkeitskennzahlen (z. B. Intensitätswerten, Durchschnittswerten oder qualitativen Angaben) einfache Summenregeln nach *Calculations 1.1* oft nicht greifen, spielen komplexe Konsistenzprüfungen über *XBRL Formulas* eine deutlich größere Rolle.
* **Verortung im Lagebericht & Artikel 8 EU-Taxonomie:** Die CSRD-Angaben sitzen im (Konzern-)Lagebericht statt im Konzernabschluss und sind im selben XHTML-Berichtspaket mit den Meldebögen zu Artikel 8 der EU-Taxonomie-Verordnung (Umsatz-, CapEx- und OpEx-Quoten) verknüpft.

---

## 2. Unterschiede zwischen ESRS Set 1 (2024) und dem September-Draft 2026

Nach der Verabschiedung der vereinfachten *Revised ESRS* im Zuge der EU-Omnibus-Reform (Delegierte Verordnung (EU) 2026/1563 vom 3. Juli 2026) hat EFRAG am 17. September 2026 einen komplett überarbeiteten Taxonomie-Entwurf veröffentlicht:

| Merkmal | ESRS Set 1 XBRL Taxonomy (2024) | Revised ESRS Draft XBRL Taxonomy (Sept. 2026) |
| :--- | :--- | :--- |
| **Veröffentlichung** | 30. August 2024 (finaler Technical Advice) | 17. September 2026 (Konsultation bis 11. Nov. 2026) |
| **Rechtsgrundlage** | ESRS Set 1 (VO (EU) 2023/2772) | Revised ESRS (VO (EU) 2026/1563) |
| **Umfang & Dateigröße** | Über 1.100 Datenpunkte (ZIP-Paket: ca. 1,8 MB) | **Ca. 70 % weniger Gesamtdatenpunkte** und **61 % weniger Pflichtdatenpunkte** (ZIP-Paket: 204 KB) |
| **Entry Points** | `esrs_all.xsd` und `esrs_cor.xsd` | `https://xbrl.efrag.org/taxonomy/esrs/2026-08-30/esrs.xsd` |
| **XBRL-Validierungsregeln** | Integriert (Pflichtangaben- & Vorzeichenchecks) | **Nicht enthalten** (auf eine spätere Welle verschoben) |
| **Status** | Veraltet (wird nicht in ESEF übernommen) | Basis für die finale Übergabe an ESMA Ende 2026 |

### Konsequenzen des September-Drafts 2026 für die Praxis
1. **Fehlende Validierungsregeln:** Da der September-Entwurf keine XBRL-Assertions enthält und der frühere Paragraph 29 (ESRS 1) gestrichen wurde, prüfen Standard-Validatoren (wie Arelle) zunächst nur die **technische XML/iXBRL-Konformität** (Syntax, Datentypen, zulässige Dimensionen), aber keine inhaltliche Vollständigkeit. Software-Anbieter und Prüfer müssen eigene Plausibilitätsprüfungen ergänzen oder die Ergänzungen der ESMA abwarten.
2. **Strukturelle Bereinigung:** Tief verschachtelte Tabellendefinitionen, doppelte Text-Tags und zahlreiche kleinteilige Boolean-Abfragen wurden gestrafft; zudem wurden die Namenskonventionen strenger an die internationalen XBRL-Architekturrichtlinien und die ISSB-Standards (IFRS S1/S2) angepasst.
3. **Technical Explanatory Note (Sept. 2026, 505 KB):** Beschreibt die technische Ableitung aus der *August 2026 Draft List of Datapoints*, enthält jedoch noch keine verbindlichen Tagging-Regeln (diese erlässt die ESMA). In der Konsultation (u. a. durch DAI und EACB) wurde insbesondere das Fehlen neuer illustrativer Beispielberichte (*Annex 2*) zum Zusammenspiel von groben Kapitel-Tags (*Level-1*) und feingranularen Datenpunkten angemerkt.

---

## 3. Regulatorischer Zeitplan bis zur verbindlichen Einführung

Die Veröffentlichung der EFRAG-Taxonomie löst noch **keine** unmittelbare Pflicht zum digitalen Tagging aus. Der weitere Fahrplan:

* **Bis Ende 2026:** EFRAG übergibt nach Auswertung der Konsultation den finalen *Technical Advice* zur Revised ESRS XBRL-Taxonomie an die ESMA und die EU-Kommission.
* **Q1 2027:** Die ESMA startet die öffentliche Konsultation zum überarbeiteten technischen Regulierungsstandard (**ESEF RTS**) inklusive konkreter Tagging- und Validierungsregeln für die Nachhaltigkeitsberichterstattung.
* **19. März 2027:** Frist für die EU-Mitgliedstaaten (inkl. Deutschland), die geänderten CSRD-Schwellenwerte aus der Omnibus-Richtlinie (> 1.000 Mitarbeitende und > 450 Mio. € Umsatz) in nationales Recht umzusetzen.
* **Im Laufe 2027 / ab 2028:** Die EU-Kommission verabschiedet den finalen ESMA-RTS per Delegiertem Rechtsakt zur Änderung der ESEF-Verordnung (VO (EU) 2019/815). Erst ab dessen Inkrafttreten wird das digitale iXBRL-Tagging rechtsverbindlich.

---

## 4. Maßgebliche EFRAG-Quellen

* **EFRAG Digital Reporting Portal:** [EFRAG Digital Reporting with XBRL](https://www.efrag.org/en/sustainability-reporting/esrs-workstreams/digital-reporting-with-xbrl)
* **Konsultationsseite Revised ESRS XBRL Taxonomy:** [EFRAG Exposure Draft Consultation](https://www.efrag.org/en/projects/esrs-xbrl-taxonomy/exposure-draft-consultation)
* **Stellungnahmen aus der Praxis:** [DRSC Stellungnahme](https://www.drsc.de/app/uploads/2026/11/261111_XBRL-Taxonomie_CL.pdf), [DAI Stellungnahme](https://www.dai.de/fileadmin/user_upload/Revised_ESRS_Draft_XBRL_Taxonomy_September_2026_Public_Consultation_Survey.pdf) und [EACB Stellungnahme](https://v3.globalcube.net/clients/eacb/content/medias/eacb_response_efrag_xbrl_taxonomy_for_revised_esrs_20261110.pdf)
