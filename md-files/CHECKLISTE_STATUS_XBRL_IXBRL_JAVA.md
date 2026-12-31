# Checkliste und Statusbericht: XBRL/iXBRL Java-Umsetzung

Stand: 2026-12-31

„Erfuellt“ bezeichnet eine vorhandene Implementierung oder Prüfung, nicht das Ergebnis eines bestimmten CI-Laufs. Für eine Freigabe die Ergebnisse zum konkreten Commit prüfen.

## Zweck

Die Checkliste gibt den Soll-/Ist-Stand für diese Bereiche wieder:

- XBRL-Instanzierung und iXBRL-XHTML-Erzeugung,
- Arelle-Validierung und interaktiver Viewer-Export,
- ESRS-Set-1- und Revised-Draft-Profile,
- Taxonomie-, Vergleichs- und Assurance-Visualisierungen,
- Java-, Maven- und Python-Qualitätsgates.

## Statuslegende

- `Erfuellt`: Implementierung und reproduzierbarer Prüfpfad sind vorhanden.
- `Teilweise`: Technischer Kern ist vorhanden, der fachliche oder betriebliche Umfang ist begrenzt.
- `Offen`: Funktion oder Abdeckung ist noch nicht vorhanden.

## A. Dokumentationsabdeckung

| Bereich | Hauptdokument | Status | Hinweis |
| --- | --- | --- | --- |
| Projektstruktur | `PROJEKTSTRUKTUR.md` | Erfuellt | Set-1-Inventar und technische Struktur |
| Technische Grundlagen | `TECHNISCHE_GRUNDLAGEN.md` | Erfuellt | XML, XSD, Namespaces, Linkbases und XBRL-Grundlagen |
| Glossar | `GLOSSAR_XBRL_ESRS.md` | Erfuellt | Fach- und Technikbegriffe mit Set-1-Beispielen |
| Implementierungsleitfaden | `IMPLEMENTIERUNGSLEITFADEN_JAVA_XBRL_ESRS.md` | Erfuellt | Architektur, Ist-Stand, Betrieb und Ausbaurichtungen |
| KI-Arbeitsanweisung | `KI_INSTRUKTIONEN_XBRL_JAVA25.md` | Erfuellt | Wartungs- und Erweiterungsauftrag für die bestehende Pipeline |
| Visualisierungsleitfaden | `README_VISUALISIERUNGEN.md` | Erfuellt | 30 Java-Dateien und 15 optionale Zielseiten |
| Revised Draft | `REVISED_ESRS_TAXONOMY_PROJEKTUEBERBLICK.md` | Erfuellt | Paket, Profil, Mapping und Validierung |
| Arelle-/Tag-Ableitung | `ANLEITUNG_IX_TAG_*` | Erfuellt | Manuelle und CLI-gestützte Ableitung für Set 1 |
| Start, Maven und Templates | `ANLEITUNG_START_MAVEN_TESTS_TEMPLATE.md` | Erfuellt | Lokaler Betrieb, Gates und konsistente Vorlagen |

## B. Profile und Taxonomiepakete

| Thema | Status | Evidenz |
| --- | --- | --- |
| ESRS Set 1 Paket und beide Entry Points | Erfuellt | `specifications/ESRS Set 1 XBRL Taxonomy/` |
| Revised ESRS Draft Paket | Erfuellt | `specifications/Revised-ESRS-Draft-XBRL-Taxonomy-September-2026/` |
| Profilgetrennte Inputs und Mappings | Erfuellt | `PipelineConfig`, `pipeline-defaults.properties` |
| Set-1-Ausgabeordner `2023-12-22` | Erfuellt | `output/2023-12-22/` |
| Draft-Ausgabeordner `2026-08-30` | Erfuellt | `output/2026-08-30/` |
| Getrennte Mapping-Scopes | Erfuellt | `esrs-full-scope.json`, `esrs-draft-scope.json` |
| Draft-Formeln | Teilweise | Das lokale Paket enthält keine separaten Formula-Linkbases. |

## C. Implementierungsstand im Repository

| Deliverable | Status | Evidenz und Bemerkung |
| --- | --- | --- |
| Java-25-/Maven-Projekt | Erfuellt | `pom.xml`, Enforcer, Tests, Checkstyle, PMD, SpotBugs und JaCoCo (mindestens 95 % Zeilen und 75 % Zweige); PIT für Kontext- und Faktaufbau |
| Mapping-Registry und Domain-Imports | Erfuellt | `MappingRegistry` und `mapping/domains/` |
| Mapping-Taxonomie-Validierung | Erfuellt | `MappingTaxonomyValidator` |
| Mapping-Scope-Validierung | Erfuellt | `MappingScopeValidator` |
| XBRL-Instanz | Erfuellt | `XbrlInstanceWriter` erzeugt `report-instance.xml` |
| iXBRL-Template und Embedding | Erfuellt | Renderer und `IxbrlEmbeddingService` erzeugen `report-ixbrl.xhtml` |
| Dynamische Vollfaktentabelle | Erfuellt | `{{facts:all}}` im Template-Workflow |
| Arelle-Validierung | Erfuellt | `ArelleValidator` prüft XBRL und iXBRL |
| Arelle-iXBRL-Viewer | Erfuellt | `IxbrlViewerExporter` ruft `--save-viewer` auf und verwirft unbrauchbare Exporte |
| Deterministischer Viewer-Fallback | Erfuellt | Im nicht-strikten Modus verfügbar; im Strict-Modus als Fehler markiert |
| Java-Taxonomievisualisierung | Erfuellt | 28 Fachansichten plus Übersicht und Dashboard |
| Vergleichsportal | Erfuellt | zwölf Python-generierte Offline-Ansichten unter `output/comparison/` |
| Referenznetz | Erfuellt | zwei eigenständige Python-Auswertungen |
| Assurance Center | Erfuellt | Arelle-, Modell-, Fact-, DTS- und Issue-Auswertung |
| ESEF-Referenzlauf | Erfuellt | `scripts/assurance/esef_reference.py` |
| Produktive API-Anbindung | Teilweise | `ApiIngestionService` liest derzeit lokale JSON-Dateien; kein produktiver API-Client ist vorgesehen |

## D. Pflichtartefakte

### Spezifikation und Konfiguration

- [x] Set-1-Taxonomiepaket
- [x] Revised-Draft-Taxonomiepaket
- [x] Profilkonfiguration und profilbezogene Standardwerte
- [x] Versionierte Mapping-Dateien
- [x] Profilbezogene Mapping-Scopes
- [x] Layout-Mapping

### Berichtserzeugung

- [x] `templates/report-base.xhtml`
- [x] `templates/assets/report.css`
- [x] `templates/assets/report.js`
- [x] `report-instance.xml`
- [x] `report-ixbrl.xhtml`
- [x] `report-interaktiv.html`
- [x] `arelle-xbrl.log`
- [x] `arelle-ixbrl.log`

### Analysen

- [x] 30 Java-Visualisierungsdateien pro Profil
- [x] `output/comparison/index.html` und zwölf Vergleichsansichten
- [x] `taxonomy-reference-network.html` pro Profil
- [x] `assurance/index.html` und strukturierte Ergebnisse
- [x] ESEF-Referenzartefakte unter `output/esef-2025/`

## E. Qualitäts- und Abnahmestatus

| Kriterium | Status | Nachweis |
| --- | --- | --- |
| Java-Build und statische Analyse | Erfuellt | `mvn -B verify` |
| XBRL-Validierung | Erfuellt | Strict-Gate mit Arelle 2.48.1 |
| iXBRL-Validierung | Erfuellt | Strict-Gate für beide Profile |
| Viewer-Konvertierung | Erfuellt | `ixbrl-viewer==1.5.11`, `--save-viewer` und Nutzbarkeitsprüfung |
| Taxonomievalidierung beider Pakete | Automatisiert | CI-Matrix `taxonomy-validation` |
| Semantischer Vergleich beider Beispielpaare | Automatisiert | `scripts/assurance/check_roundtrip.py` nach beiden Strict-Läufen |
| Interaktionen in den Offline-Ansichten | Teilweise automatisiert | `offline-views`: 76 Seiten einschließlich Startportal und aller 56 Java-Fachansichten; `strict-arelle-gate`: zwei iXBRL-Berichte, zwei Viewer, drei Assurance Center und vier Exportseiten |
| Python-Assurance-Tests | Erfuellt | `python -B -m unittest discover -s scripts/assurance -v` |
| Profiltrennung | Erfuellt | getrennte Inputs, Mappings, Scopes, Taxonomien und Output-Ordner |
| Fachliche Vollständigkeit des Set-1-Mappings | Teilweise | Alle als Datenpunkt klassifizierten Konzepte haben technische Zuordnungen, aber nur ein Teil gehört zum Beispiel-Scope. |
| Fachliche Vollständigkeit des Draft-Mappings | Teilweise | nur gegen die Taxonomie belegbare Felder des Draft-Beispiels |
| Regulatorische oder fachliche Freigabe | Offen | technische Gates sind kein CSRD-, ESRS- oder ESEF-Freigabenachweis |

## F. CI-Gates

Der Workflow `.github/workflows/ci-xbrl-ixbrl-java.yml` enthält aktuell:

1. Dokumentations-, Schema-, Generator- und Assurance-Tests sowie einen separaten Offline-Browsertest,
2. Set-1- und Draft-Taxonomievalidierung mit Arelle 2.48.1,
3. schnellen Java- und Pipeline-Lauf ohne Arelle für beide Profile,
4. strikten Arelle- und Viewer-Lauf für Set 1,
5. strikten Arelle- und Viewer-Lauf für den Revised Draft,
6. semantischen Vergleich der Berichte und Kontrolle der Faktenanzahl,
7. PIT für Kontext- und Faktaufbau (95 % Mutation Score, 90 % Zeilen), Python-Coverage (93 % kombiniert, 90 % separat für `supplementary.py`),
8. exakten Arelle-Versionsvergleich, Signaturtests, OIM-Abgleich, Report Packages und Extension-Prüfung,
9. automatisierte WCAG-Prüfungen, 19 Screenshotvergleiche und Laufzeit-/Speichergrenzen,
10. JaCoCo-, Build-Status- und Qualitätsdashboard-Artefakte. Das Dashboard fasst die Ergebnisse zusammen; es ersetzt keine Prüfung.

Der strikte Viewer-Anteil ist damit nicht optional. Lokal kann weiterhin ein nicht-strikter
Fallback erzeugt werden; `run-strict-production-gate.ps1` setzt
`REQUIRE_VIEWER_PLUGIN=true`.

## G. Verbleibende fachliche Ausbauschritte

1. Mapping-Scopes ausschließlich nach fachlich dokumentierten Anforderungen erweitern.
2. Draft-Mapping nicht aus Set-1-Feldern ableiten, ohne Konzept-, Dimensions- und Typgleichheit zu prüfen.
3. Draft-Formula-Analysen weiterhin als nicht vorhanden oder eingeschränkt kennzeichnen, solange das Paket keine Formula-Linkbases enthält.
4. Neue Taxonomien mit eigenem Mapping, Scope, Paket-Entry-Point und CI-Matrixeintrag ergänzen.
5. Validierungsergebnisse und Viewerdateien als technische Nachweise behandeln, nicht als regulatorische Freigabe.

## H. Kurzfazit

Die technische Referenzpipeline ist für beide Profile implementiert und in CI abgesichert.
XBRL, iXBRL, Arelle-Validierung, Viewer-Export, 30 Java-Visualisierungen, zwölf
Vergleichsansichten, Referenznetz und Assurance Center sind reproduzierbare Artefakte.
Offen bleibt vor allem die fachlich kontrollierte Erweiterung der Mappings; offen ist
außerdem ausdrücklich jede regulatorische oder fachliche Freigabe.

## I. Typisierte Dimensionen und Vergleichsperioden

`src/test/resources/report-chapter3.json` und `mapping-chapter3.json` im selben Ordner
bilden das Scope-3-Beispiel aus [Kapitel 3](xbrl/Kapitel_03_iXBRL_Markup_und_Extensions.md)
mit einer expliziten und fünf typisierten Achsen ab. Der Wert `145000` ist bereits in
t CO₂e angegeben (im Kapitel: `145` mit `scale="3"`). Ein zweiter Fakt zeigt das Vorjahr.

- Im Mapping steht je Achse entweder `member` oder `typedDomain`, etwa
  `{"axis":"esrs:GeographyTypedAxis","typedDomain":"esrs:esrs_TYP"}`.
  Im Fakt steht dazu `{"axisQname":"esrs:GeographyTypedAxis","typedDomainQname":"esrs:esrs_TYP","typedValue":"Europa"}`.
  `typedValue` ist Text, kein XML. Set 1 verwendet je nach Achse `esrs:TYP` oder
  `esrs:LIT` (ein Link-Identifier ohne Komma), der Draft `esrs:esrs_TYP`.
  Die Prüfung gegen das lokale Kernschema vergleicht die Element-ID mit `xbrldt:typedDomainRef`.
  Die Zulässigkeit der Kombination im Hypercube prüft Arelle.
- Optional überschreibt `facts[].period` die Berichtsperiode, etwa
  `{"startDate":"2025-01-01","endDate":"2025-12-31","instant":false}`.
  Beginn nach Ende und Widersprüche zum Periodentyp des Mappings sind unzulässig.
  Ohne Überschreibung gelten wie bisher die Daten des Berichts und der Periodentyp
  des Mappings. Für Stichtage zählt nur `endDate`. Achsen dürfen nicht doppelt vorkommen;
  ihre Reihenfolge ist für die Kontextidentität unerheblich, typisierte Werte dagegen nicht.

Nach einem Strict-Lauf mit gefülltem Arelle-Cache sind beide Ausgaben lokal prüfbar:

```powershell
mvn "-Dtest=TypedContextTest" test
arelleCmdLine --file target\chapter3\report.xbrl --workOffline --validate --utr --validationExitCode
arelleCmdLine --file target\chapter3\report.xhtml --workOffline --validate --utr --validationExitCode
```

## J. Abdeckung der Beispielprofile

Stand 31.12.2026. Die Tabelle zählt **Konzepte**, keine Berichtspflichten. Je Zelle: **Datenpunkte / davon mit Mapping / davon im Projekt-Scope**. Ein Konzept kann über Präsentationsrollen oder Referenzen mehreren Standards zugeordnet sein. Die Gesamtzeile zählt jedes Konzept nur einmal.

| Standard | Set 1 | Revised Draft |
| --- | ---: | ---: |
| ESRS 1 | 11 / 11 / 0 | 1 / 0 / 0 |
| ESRS 2 | 277 / 277 / 7 | 116 / 1 / 1 |
| E1 | 325 / 325 / 11 | 101 / 8 / 8 |
| E2 | 126 / 126 / 3 | 19 / 0 / 0 |
| E3 | 121 / 121 / 5 | 11 / 2 / 2 |
| E4 | 206 / 206 / 5 | 13 / 0 / 0 |
| E5 | 121 / 121 / 2 | 19 / 0 / 0 |
| S1 | 293 / 293 / 11 | 78 / 1 / 1 |
| S2 | 154 / 154 / 12 | 15 / 0 / 0 |
| S3 | 154 / 154 / 14 | 17 / 0 / 0 |
| S4 | 148 / 148 / 12 | 12 / 0 / 0 |
| G1 | 128 / 128 / 5 | 25 / 1 / 1 |
| Ohne Standardzuordnung | 0 / 0 / 0 | 17 / 0 / 0 |
| **Gesamt** | **1.217 / 1.217 / 37** | **444 / 13 / 13** |

Die [Vergleichsauswertung](../scripts/esrs_views.py) zählt nicht abstrakte `xbrli:item` als Datenpunkte. Zur Kontrolle `python -B scripts\esrs_views.py` ausführen und `output/comparison/taxonomy-report-coverage.html` nach Standard filtern. Für den Draft bleiben 431 Datenpunkte ohne Mapping. Ein fehlendes Mapping ist keine Aussage zur Wesentlichkeit.

Auf **Feldebene** enthält Set 1 nach Imports 1.218 Zuordnungen. 38 Pflichtfelder beziehen sich auf 37 Konzepte. Alle 38 haben Beispielwerte und Layout-Platzhalter. Zwei weitere Felder zu Vorperiodenfehlern erscheinen nur in der vollständigen Faktentabelle. Beim Draft sind alle 13 Pflichtfelder im Beispiel und Layout enthalten. Der [Regressionstest](../scripts/test_schemas.py) prüft diese Beziehungen für beide Profile.

Vor einer Scope-Erweiterung Anwendbarkeit und Quelle dokumentieren, Konzept, Datentyp, Einheit, Zeitraum und Dimensionen fachlich bestätigen und erst danach Mapping, Scope, Beispieldaten und gegebenenfalls Layout gemeinsam ändern. Anschließend Strict-Gate und Roundtrip erneut ausführen.
