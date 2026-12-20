# ESRS Set1 XBRL Taxonomy - Java 25 Pipeline

[![CI](https://github.com/pseboek/xbrl-taxonomy/actions/workflows/ci-xbrl-ixbrl-java.yml/badge.svg?branch=main)](https://github.com/pseboek/xbrl-taxonomy/actions/workflows/ci-xbrl-ixbrl-java.yml)

Stand: 2026-12-11

> Status-Quelle: GitHub Actions und die zugehörigen Build-Artefakte. Diese Werte sind die autoritative Quelle für Build-, Validierungs- und Release-Status. Die README-Informationen werden nicht separat gepflegt, sondern aus dem laufenden CI/Build-Prozess abgeleitet.

Dieser Repository-Stand spiegelt die aktuellen Änderungen auf `main` wider, inklusive aktueller Visualisierungs- und Import-Optimierungen. Der Ordner `output/` ist ein klar abgegrenzter Build-/Artifact-Bereich und enthält ausschließlich generierte Laufzeitdateien wie XBRL-Instanzen, iXBRL-Ausgaben und Visualisierungs-HTMLs.

Dieses Repository enthält:

- das lokale EFRAG ESRS Set-1 Taxonomiepaket,
- zusätzlich die Revised ESRS Draft XBRL Taxonomy 2026 als parallel nutzbare Spezifikation,
- eine Java-25/Maven-Referenzpipeline zur Erzeugung von XBRL und iXBRL,
- Arelle-basierte Validierung,
- einen iXBRL-Viewer-Export für eine interaktive HTML-Sicht,
- eine aktuelle Taxonomie-Visualisierungs-Suite mit mehreren HTML-Ansichten,
- Dokumentation und Checklisten unter `md-files/`.

Die Übersicht zur neuen Spezifikation liegt unter
[`md-files/REVISED_ESRS_TAXONOMY_PROJEKTUEBERBLICK.md`](md-files/REVISED_ESRS_TAXONOMY_PROJEKTUEBERBLICK.md). Sie beschreibt Paketstruktur, technische Eckdaten, Unterschiede zur bisherigen ESRS Set 1 Taxonomy, den geplanten Parallelbetrieb, die Eignung der Visualisierungen sowie die Arelle-Prüfung.

Die bisherige Taxonomie bleibt unverändert erhalten. Die neue Fassung wird separat mit eigenem Mapping, passendem `schemaRef` und getrennten Output-Artefakten behandelt. Standard für Pipeline- und Taxonomievalidierung ist Arelle **2.48.1**. Die Version kann mit `ARELLE_VERSION` gewechselt und mit `ARELLE_CMD` explizit überschrieben werden.

## Architekturdiagramm

Zur schnellen Orientierung ist ein statisches Diagramm im Repository hinterlegt:

![Projektdiagramm](files/diagram.png)

## Aktueller Projektstand

Der Ordner `output/` ist bewusst ein Build-/Artifact-Bereich. Die Ergebnisse sind nach Taxonomieversion getrennt: Set 1 liegt unter `output/2023-12-22/`, der Revised Draft unter `output/2026-08-30/`. Ein lokaler Lauf kann dort generierte Ergebnisse hinterlassen; diese gelten als Artefakte und nicht als Quellcode des Projekts.

Beispiele für generierte Dateien unter `output/2023-12-22/` und `output/2026-08-30/` sind:

- `report-instance.xml`
- `report-ixbrl.xhtml`
- `report-interaktiv.html`
- `taxonomy-visualization.html` als zentrale Startseite
- die einzelnen Visualisierungsansichten wie `taxonomy-visualization-tree.html`, `graph`, `layer`, `matrix`, `flow`, `hypercube`, `dashboard` und weitere Analyseviews.

## Offline-Referenznetze

`python scripts/reference_network.py` (Python 3.10+, nur Standardbibliothek) erzeugt unabhängig vom Maven-Lauf zwei eigenständige HTML-Seiten:

- `output/2023-12-22/taxonomy-reference-network.html` – ESRS Set 1
- `output/2026-08-30/taxonomy-reference-network.html` – Revised ESRS Draft

Die Seiten lassen sich direkt im Browser öffnen. Grundlage sind alle XML- und XSD-Dateien unter `META-INF/` und `xbrl.efrag.org/` der offiziellen Pakete, ohne Download-Caches. Interne Verweise werden über relative Pfade und den XML-Katalog auf Dateien aufgelöst, externe HTTP(S)-URLs inklusive Fragmenten bleiben einzeln sichtbar. URI-Kennungen (z. B. Rollen und Namensräume) sind separat filterbar. Eine Verbindung bündelt alle Vorkommen je Quelle und Ziel.

Die Suche und der Domainfilter zeigen Treffer mit ihren direkten Nachbarn innerhalb der aktiven Knotentypen. Ein Klick auf einen Knoten oder Listeneintrag zeigt alle eingehenden und ausgehenden Verweise unabhängig von den Filtern, inklusive Häufigkeiten. Mit „Übersicht“ geht es zur gefilterten Ansicht zurück. Erst das Öffnen einer externen URL benötigt eine Netzwerkverbindung.

## ESRS-Vergleichsportal

`python scripts/esrs_views.py` (Python 3.10+, Standardbibliothek) erzeugt `output/comparison/index.html` und eigenständige Offline-Seiten für beide Taxonomien. Der Einstieg verlinkt alle verfügbaren Ansichten. Die nummerierten Skripte unter `templates/esrs/` teilen eine HTML-Vorlage; ihre erste Zeile enthält Titel, Beschreibung und zusätzlich benötigte Datenfelder.

Der Java-Visualisierungsexport verlinkt das versionsspezifische Referenznetz, das Vergleichsportal und die zwölf Vergleichsansichten in `taxonomy-visualization.html` und `taxonomy-visualization-dashboard.html`, sofern die Ziele bereits vorliegen. Nach erstmaliger Erzeugung der Offline-Seiten den Export für beide Versionen wiederholen. Im Dashboard findet die Suche `offline` alle diese Karten.

Das Evolution Dashboard vergleicht Paketkennzahlen und gruppiert XSD-Elemente nach Art, Typ, Periode oder Standard. Standardzuordnungen aus Rollen und Referenzen können mehrfach vorkommen; ein Rückgang technischer Elemente ist kein Maß für entfallene Berichtspflichten.

Concept 360° verbindet XSD-Deklarationen, Labels, direkte Beziehungen, Referenzen, Formula-Fundstellen und Projektfelder. Vorhandene `output/<datum>/report-instance.xml` werden beim Generieren eingebettet; die Seiten können also Berichtsdaten enthalten. Fehlende Instanzen werden gekennzeichnet.

Migration Sankey: gemeinsame Projektfelder haben Vorrang vor Kandidaten mit gleichem lokalem Namen oder eindeutigem Draft-Label derselben Elementart. Die Bänder zählen Zuordnungen, keine bestätigten Änderungen der Berichtspflicht. Ohne Treffer bleibt die Migration offen.

Sunburst: synchroner Drill-down nach Themenbereich, erstem Standard, Angabe, Typ und Element. Die Gewichtung kann auf Datenpunkte, Dimensionen, Mapping, Facts oder Referenzen umgestellt werden. Mehrfachzuordnungen werden für die Flächen nur einmal gezählt.

Die Treemap zeigt dieselbe Hierarchie als proportional geteilte Flächen je Taxonomie. Die absoluten Zahlen stehen an den Kacheln und in der Ergebnisliste.

Disclosure Navigator: nach Quelle und Angabe gruppierte Paragraphen mit Original-URLs, Projektfeldern und Instanzwerten. Set 1 und Draft verwenden `Number` und `Section` für ESRS-Referenzen in unterschiedlicher Reihenfolge.

Breaking Changes vergleicht technische Eigenschaften und lokal auflösbare Dimensions- und Enumeration-Members für Migrationspaare. Das ist eine Prüfliste, keine vollständige DTS-Validierung; externe Members und kombinierte Dimensionsbedingungen erfordern Arelle.

Fact Builder erstellt eine XML-Vorschau für einen einzelnen Datenpunkt. Lokale Achsen, typisierte Werte und Enumeration-Members dienen der Eingabehilfe. Die angebotenen Einheiten sind Beispiele, externe Domains werden nicht nachgeladen. Die Vorschau ersetzt keine Arelle-Prüfung.

Datatype & Unit Explorer: Vergleich der nicht abstrakten Items nach Typ, Kategorie oder Periodentyp. Die Einheitenansicht zählt dagegen einzelne Instanz-Facts.

Dimension Chord zählt für jedes Paar lokaler Achsen die gemeinsamen Hypercube-Rollen-Kombinationen. Klicks auf Knoten und Linien filtern die zugehörigen Netze.

Report Coverage: Der Trichter verknüpft Mapping, `requiredFields` der Projekt-Scopes, `fictive-esrs-input.json` bzw. `fictive-esrs-input-draft.json` und die lokale Instanz. Die Instanz wird zusätzlich unabhängig vom Beispiel-Scope gezählt. Die Werte belegen keine regulatorische Vollständigkeit.

Arelle Results liest beim Generieren `arelle-xbrl.log` und `arelle-ixbrl.log` aus beiden Ausgabeordnern. Laufzeiten und Meldungen stammen aus diesen lokalen Dateien, nicht aus einem neuen Validierungslauf. Unbekannte Codes bleiben unklassifiziert. Vor Weitergabe auf vertrauliche Log- und Berichtsdaten prüfen.

## Assurance mit Arelle

Nach Erzeugung beider Beispielberichte: `python -B scripts/assurance/run.py` mit Python 3.12 und `arelle-release==2.48.1`. Optional `--date 2026-08-30`, `--output <Ausgabewurzel>` und wiederholt `--package <lokales Taxonomiepaket>`. Arelle arbeitet offline; die erforderlichen Taxonomien müssen im Cache oder als Pakete vorliegen. Strukturierte Meldungen samt Original-Logs stehen unter `output/<datum>/assurance/results.json`. Nur vertrauenswürdige lokale Eingaben verwenden. Ergebnisse können vertrauliche Berichts- und Pfaddaten enthalten.

Die Offline-Ansicht `output/<datum>/assurance/index.html` enthält Filter, Suche, JSON-Export, Modell-, Fact- und DTS-Explorer. Der nächste Java-Visualisierungsexport nimmt das Center in Übersicht und Dashboard auf. Die Prüfung ist eine zusätzliche Analyse, kein Ersatz für den Produktions-Gate oder eine regulatorische Freigabe.

ESEF: zusätzlich `tinycss2` installieren. Mit `--date <ESRS-Datum> --esef <lokales Paket> --profile esef-2024` wird ein separates Filing durch `validate/ESEF` geprüft. Das Datum wählt den ESRS-Vergleichsbericht, **nicht** das regulatorische Jahr. Zulässige Profile über `arelleCmdLine --plugins validate/ESEF --disclosureSystem help --disablePersistentConfig` bestimmen. Keine Übertragung der IFRS-Regeln auf ESRS. Leere Berechnungslisten bedeuten keine auswertbaren Beziehungen im geladenen DTS, nicht bestandene Prüfungen.

`--extension <Namespace-URI>` je Emittentenschema ergänzen, um direkte wider-narrower-Beziehungen in beiden Richtungen und die Verwendung der Erweiterungen zu prüfen. Ohne Namespace wird keine Extension-Klassifikation geraten.

ESEF-Conformance: `--suite <entpackter lokaler Testindex.xml> --date <Datum> --profile <Profil>` führt die Suite mit dem ESEF-Plugin aus. Soll/Ist und Status pro Variante sind von der Filing-Prüfung getrennt. Ohne Testsuite keine Konformitätsaussage.

Interne Plausibilität: `--rules <JSON>` ersetzt die versionierten Beispiele in `scripts/assurance/rules.json`. Je ESRS-Datum sind `minimum` mit `limit` und `sum` mit `parts` (Liste lokaler Konzeptnamen) möglich. Summen setzen eindeutige Komponenten, identische Entity, Periode, Dimensionen und Einheit voraus und berücksichtigen Rundungsintervalle.

Optionaler Prüfplan: `--date 2026-08-30 --inputs scripts/assurance/synthetic.json` zeigt ausdrücklich synthetische Beispieldaten. Eigene JSON-Dateien müssen zum Datum passen. `disclosures` enthält Standard, Angabe, Paragraph, lokales Konzept und dokumentierte Anwendbarkeit (`anwendbar`, `nicht anwendbar`, `nicht wesentlich`, `Übergang`, `freiwillig`, `offen`). Keine automatische Ableitung einer Berichtspflicht.

`topics` im Prüfplan liefert IRO, Verantwortliche und beide Wesentlichkeitswerte von 0 bis 5. Die interaktive Matrix verknüpft diese mit Planzeilen desselben Standards.

`article8` prüft pro KPI (Turnover/CapEx/OpEx) die Summe gegenseitig ausschließender Tätigkeitsbeträge in einer Währung und die importierten DNSH-/Mindestschutzangaben für als konform klassifizierte Aktivitäten. Kein Nachweis der technischen Bewertungskriterien.

Für den IFRS-Abgleich zusätzlich zum ESEF-Filing im Prüfplan `pairs` als Liste von Objekten mit `esrs` (lokaler Name), `ifrs` (Clark-Name `{Namespace}Konzept`) und optionaler absoluter `tolerance` angeben. Nur fachlich vergleichbare Beträge auswählen. Abweichende Aspekte führen zur manuellen Prüfung, nicht zu automatischer Umrechnung.

Jeder abgeschlossene Lauf ergänzt `assurance/history/` um eine UTC-Zusammenfassung. Prüfpläne mit `"synthetic": true` landen separat unter `assurance/synthetic/`, einschließlich eigener Historie und gekennzeichneter HTML-Seite.

`assurance/evidence/<Run-ID>.json` archiviert je Lauf Ergebnisse, Regelkonfiguration, Git-Revision, Arelle-Version und Prüfsummen lokaler Eingaben. Es handelt sich nicht um ein revisionssicheres Archiv. Remote-URIs ohne lokalen Dateipfad sind nicht gehasht; Originaldateien und vollständige Suite separat sichern.

Issue Workbench: Status, Zuständigkeit und Kommentare im Browser bearbeiten, Filter aufheben und JSON exportieren. Beim nächsten Öffnen über den Dateiimport wieder einlesen. Die Zuordnung nutzt eine ID aus Datum, Kategorie und vollständigem Befund; geänderte Befunde erhalten neue IDs. Bearbeitung verändert die Prüfnachweise nicht.

Regression vergleicht Befund-IDs und Anzahlen mit dem letzten archivierten Lauf desselben Profils und Modulumfangs. `--fail-on-new` liefert bei fehlender Baseline oder neuen/häufigeren Befunden Exit 2. Auch ein fehlgeschlagener Vergleich wird archiviert; das ist kein Freigabe-Gate für unverändert bestehende Fehler. Tests: `python -B -m unittest discover -s scripts/assurance`.

Der druckbare Managementbericht ist die Startansicht des Centers. Die Kennzahlen zählen Meldungen, Fact-Vorkommen, Konfliktgruppen und Abgleich-Differenzen (auch unterschiedliche Mehrfachauszeichnungen). Über „Details“ gelangt man zur jeweiligen Auswertung. Nicht geprüfte Module werden nicht als bestanden gewertet.

## Ziele des Projekts

Die Pipeline erzeugt aus strukturierten Eingabedaten:

1. `output/<datum>/report-instance.xml` (XBRL Instanz),
2. `output/<datum>/report-ixbrl.xhtml` (iXBRL Bericht),
3. `output/<datum>/report-interaktiv.html` (Viewer-Ausgabe),
4. `output/<datum>/taxonomy-visualization.html` (Visualisierungs-Index),
5. `output/<datum>/taxonomy-visualization-tree.html` (Tree View),
6. `output/<datum>/taxonomy-visualization-graph.html` (Graph View),
7. `output/<datum>/taxonomy-visualization-layer.html` (Layer View),
8. `output/<datum>/taxonomy-visualization-matrix.html` (Matrix View),
9. `output/<datum>/taxonomy-visualization-flow.html` (Flow View),
10. `output/<datum>/taxonomy-visualization-hypercube.html` (Hypercube View),
11. `output/<datum>/taxonomy-visualization-hypercube-3d.html` (Hypercube 3D View),
12. `output/<datum>/taxonomy-visualization-coverage.html` (Coverage View),
13. `output/<datum>/taxonomy-visualization-enumeration.html` (Enumeration View),
14. `output/<datum>/taxonomy-visualization-reference.html` (Reference View),
15. `output/<datum>/taxonomy-visualization-calculation.html` (Calculation View),
16. `output/<datum>/taxonomy-visualization-intersection.html` (Intersection View),
17. `output/<datum>/taxonomy-visualization-validation.html` (Validation View),
18. `output/<datum>/taxonomy-visualization-allocation.html` (Allocation View),
19. `output/<datum>/taxonomy-visualization-stats.html` (Stats View),
20. `output/<datum>/taxonomy-visualization-complexity.html` (Complexity View),
21. `output/<datum>/taxonomy-visualization-impact-heatmap.html` (Impact Heatmap View),
22. `output/<datum>/taxonomy-visualization-hypercube-dimension-inventory.html` (Hypercube Dimension Inventar),
23. `output/<datum>/taxonomy-visualization-mapping-flow.html` (Mapping Flow View),
24. `output/<datum>/taxonomy-visualization-concept-backlog.html` (Concept Backlog View),
25. `output/<datum>/taxonomy-visualization-scope-period-analysis.html` (Scope & Period Analysis),
26. `output/<datum>/taxonomy-visualization-rule-coverage-matrix.html` (Rule Coverage Matrix),
27. `output/<datum>/taxonomy-visualization-intersection-risk.html` (Intersection Risk View),
28. `output/<datum>/taxonomy-visualization-traceability-matrix.html` (Traceability Matrix View),
29. `output/<datum>/taxonomy-visualization-dimension-cooccurrence.html` (Dimension Co-Occurrence View),
30. `output/<datum>/taxonomy-visualization-default-member-quality.html` (Default Member Quality View),
31. `output/<datum>/taxonomy-visualization-enum-domain-validity.html` (Enum Domain Validity View),
32. `output/<datum>/taxonomy-visualization-dashboard.html` (Master Dashboard),
33. `output/<datum>/arelle-xbrl.log` und `output/<datum>/arelle-ixbrl.log` (Validierungslogs).

## Voraussetzungen

Empfohlen auf Windows:

- Java 25
- Maven 3.9+
- PowerShell 7+ oder Windows PowerShell
- Arelle 2.48.1 unter `arelle/arelle-win-2.48.1/arelleCmdLine.exe` oder `arelleCmdLine` im PATH

Optional/empfohlen fuer strikte Produktionstests:

- iXBRL Viewer Plugin 1.5.11 fuer Arelle
- Python-Paket `bottle` (wird vom Viewer-Plugin benoetigt)

Beispiel:

```powershell
python -m pip install --user "arelle-release==2.48.1" "ixbrl-viewer==1.5.11" bottle
```

## Schnellstart

Lokaler Schnelllauf (nicht produktionsreif, Arelle deaktiviert):

```powershell
mvn test
$env:SKIP_ARELLE = "true"
$env:FAIL_ON_VALIDATION_ISSUES = "false"
mvn exec:java
```

Produktionstauglicher Lauf (strikte Validierung, Arelle aktiv):

```powershell
./scripts/run-strict-production-gate.ps1 -ArelleVersion "2.48.1"
```

Produktionstauglicher Lauf fuer den Revised ESRS Draft:

```powershell
$env:PIPELINE_PROFILE = "draft"
./scripts/run-strict-production-gate.ps1 -ArelleVersion "2.48.1"
```

Das Draft-Profil waehlt Eingabedaten, Mapping, Mapping-Scope, Taxonomie und Output gemeinsam aus. Damit
werden Mischkonfigurationen aus Set-1-Mapping und Draft-Taxonomie verhindert. Einzelne Pfade koennen weiterhin
ueber `PIPELINE_*`-Umgebungsvariablen ueberschrieben werden.

Nur eine Taxonomiespezifikation validieren:

```powershell
./scripts/validate-taxonomy.ps1 `
  -TaxonomyRoot "specifications/Revised-ESRS-Draft-XBRL-Taxonomy-September-2026" `
  -EntryPoint "specifications/Revised-ESRS-Draft-XBRL-Taxonomy-September-2026/xbrl.efrag.org/taxonomy/esrs/2026-08-30/esrs.xsd" `
  -ArelleVersion "2.48.1"
```

Standard-CI-Validierung (vollständig, nicht optional):

```powershell
mvn -B verify
```

> Wichtig: Der lokale Schnelllauf dient nur der schnellen Iteration. Der strikte Lauf blockiert bei Arelle-Fehlern. Der Viewer-Export bleibt ein separater gatepflichtiger Schritt und setzt ein kompatibles iXBRL-Viewer-Plugin voraus.

## Visualisierungen erzeugen

Die Taxonomie-Visualisierungen werden bei einem normalen Pipeline-Lauf automatisch geschrieben. Fuer die lokale Erzeugung reicht meist:

```powershell
$env:SKIP_ARELLE = "true"
mvn exec:java
```

Danach findest du die Set-1-Dateien unter `output/2023-12-22/`. Draft-Visualisierungen liegen unter `output/2026-08-30/`:

- `taxonomy-visualization.html` als Startseite/Index
- `taxonomy-visualization-tree.html` fuer Hierarchie + Drilldown
- `taxonomy-visualization-graph.html` fuer den interaktiven Dependency-Graph
- `taxonomy-visualization-layer.html` fuer Layer-Analyse mit aufklappbaren Unterelementen
- `taxonomy-visualization-matrix.html` fuer Konzept- und Mapping-Analyse
- `taxonomy-visualization-flow.html` fuer die Prozess-/Journey-Sicht
- `taxonomy-visualization-hypercube.html` fuer dimensionale Analyse (Hypercubes, Achsen, Domains, Member)
- `taxonomy-visualization-hypercube-3d.html` fuer interaktive 3D-Navigation durch Hypercubes und Dimensionen
- `taxonomy-visualization-coverage.html` fuer Abdeckungsanalyse (Mapping/Layout/Enumeration/Dimensionen)
- `taxonomy-visualization-enumeration.html` fuer Enumeration-Domaenen und Allowed Values
- `taxonomy-visualization-reference.html` fuer Konzept-zu-ESRS-Referenzen (Traceability)
- `taxonomy-visualization-calculation.html` fuer Calculation- und Formula-Dependency-Analyse
- `taxonomy-visualization-intersection.html` fuer Dimensionspaar-Kombinationen je Hypercube
- `taxonomy-visualization-validation.html` fuer Rule-Dependency-Analyse (Formula-Dateien -> Konzepte)
- `taxonomy-visualization-allocation.html` fuer Section-zu-Placeholder-zu-Konzept-Zuordnung
- `taxonomy-visualization-stats.html` fuer Linkbase-Edge-Statistik und Struktur-Hinweise
- `taxonomy-visualization-complexity.html` fuer gewichtete Komplexitaetsanalyse je Konzept
- `taxonomy-visualization-impact-heatmap.html` fuer Konzept-x-Section-Impactanalyse mit filterbarer Heatmap-Tabelle
- `taxonomy-visualization-hypercube-dimension-inventory.html` fuer filterbare Inventarsicht je Hypercube-Achse (Domains, Members, Defaults)
- `taxonomy-visualization-mapping-flow.html` fuer Feld-zu-Konzept-zu-Hypercube-Flowanalyse mit Filtern
- `taxonomy-visualization-concept-backlog.html` fuer priorisierte Konzept-Backlog-Analyse
- `taxonomy-visualization-scope-period-analysis.html` fuer Sicht auf Section/Periode/Einheit
- `taxonomy-visualization-rule-coverage-matrix.html` fuer Formula-Datei-zu-Konzept-Abdeckung
- `taxonomy-visualization-intersection-risk.html` fuer Risiko-Ranking von Dimensionspaaren
- `taxonomy-visualization-traceability-matrix.html` fuer Referenz/Feld/Placeholder-Traceability
- `taxonomy-visualization-dimension-cooccurrence.html` fuer Analyse haeufiger Dimensionspaarungen
- `taxonomy-visualization-default-member-quality.html` fuer Default-Member-Qualitaetschecks
- `taxonomy-visualization-enum-domain-validity.html` fuer Domain- und Allowed-Value-Uebersicht
- `taxonomy-visualization-external-schemas.html` fuer externe Schema-Namespaces, Typen und Substitution Groups
- `taxonomy-visualization-dashboard.html` als zentraler Einstieg mit globaler Suche/Filterung

Der aktuelle Explorer liefert derzeit 29 HTML-Ansichten plus die zentrale Startseite:

1. Tree: Presentation-Hierarchie mit Drilldown
2. Graph: Interaktiver Abhaengigkeitsgraph (Sample) aus Linkbase-Kanten
3. Layer: Linkbase-Layer (Dateien/Kanten) + externe HREF-Samples
4. Matrix: Konzeptindex + Layout-Zuordnung
5. Flow: Reporting-Flow von Datensammlung bis Disclosure
6. Hypercube: Dimensionale Struktur (all/notAll, Dimensionen, Domains, Member)
7. Hypercube 3D: Raeumliche Navigation mit Zoom/Orbit und Interaktionsdetails
8. Coverage: Abdeckungsanalyse je Konzept (Mapping/Layout/Enumeration/Dimensionen)
9. Enumeration: Browser fuer Domains, Allowed Values und Taxonomie-Infos (enum2:item/set)
10. Reference: Traceability von Konzepten zu ESRS-/Regulations-Referenzen
11. Calculation: Impact-Analyse fuer Calculation-Kanten und Formula-Konzeptverwendungen
12. Intersection: Dimensionspaar-Analyse pro Hypercube (A x B Kombinationen)
13. Validation: Regelabhaengigkeiten aus Formula-Dateien und Konzept-Mentions
14. Allocation: Template-/Placeholder-Zuordnung je Section mit Konzeptbezug
15. Stats: Struktur- und Qualitaetssicht auf Linkbase-Kanten, Top-Knoten und Randknoten
16. Complexity: Scoring fuer Konzeptkomplexitaet (Dimensionen, Enumeration, Calculation, Formula)
17. Impact Heatmap: Priorisierung von Konzept-Section-Paaren nach Impact-Score (Mappings, Dimensionen, Enumeration, Placeholder)
18. Hypercube Dimension Inventar: Filterbare Achseninventarliste fuer Hypercubes mit Domain/Member/Default-Kennzahlen
19. Mapping Flow: Sankey-orientierte Flows Feld -> Konzept -> Hypercube als filterbare Tabelle
20. Concept Backlog: Priorisierte Konzeptliste nach Risiko- und Abdeckungsindikatoren
21. Scope & Period: Analyse je Section, Periode und Einheit mit Mapping-Signalen
22. Rule Coverage Matrix: Formula-Datei x Konzept mit Mapping-Abdeckung
23. Intersection Risk: Risiko-Ranking fuer dimensionsbasierte Kombinationsraume
24. Traceability Matrix: Konzept-zu-Referenz-zu-Feld-Zuordnung in Tabellenform
25. Dimension Co-Occurrence: Haeufigkeitsanalyse von Dimensionspaaren ueber Hypercubes
26. Default Member Quality: Status je Dimension fuer fehlende/mehrfache Defaults
27. Enum Domain Validity: Enumeration-Domain-Konsistenz und Value-Transparenz
28. External Schemas: Filterbare und sortierbare Tabellen fuer Namespaces, XSD-Typen, Substitution Groups, Import-/Include-Matrix, Typ-Rankings und Facet-/Enumeration-Analyse
29. Master Dashboard: Zentrale Hub-Seite mit globaler Suche und Themenfiltern
30. Indexseite: zentrale Landingpage mit Verlinkung aller Analyseansichten

## Visualisierungen lesen und verstehen

Die ausfuehrliche Leseanleitung fuer Tree, Graph, Layer, Matrix, Flow und Hypercube liegt in:

- `md-files/README_VISUALISIERUNGEN.md`

Die Doku enthaelt auch Beispiele und Mermaid-Diagramme zur Hypercube-Interpretation.

Wenn du den vollen End-to-End-Lauf mit Tests und Validierung willst, nutze alternativ:

```powershell
./scripts/run-strict-production-gate.ps1 -ArelleVersion "2.48.1"
```

## Strict Production Gate

Fuer einen harten End-to-End-Gate mit Tests, Arelle-Validierung und Viewer-Pflicht:

```powershell
./scripts/run-strict-production-gate.ps1 -ArelleVersion "2.48.1"
```

Dieses Skript setzt:

- `SKIP_ARELLE=false`
- `FAIL_ON_VALIDATION_ISSUES=true`
- `REQUIRE_VIEWER_PLUGIN=true`

und beendet den Lauf mit Fehlercode ungleich 0 bei jedem Gate-Fehler.

## Wichtige Umgebungsvariablen

- `ARELLE_CMD`: Kommando/Pfad zur Arelle CLI
- `SKIP_ARELLE`: `true|false`
- `FAIL_ON_VALIDATION_ISSUES`: `true|false`
- `REQUIRE_VIEWER_PLUGIN`: `true|false`
- `IXBRL_VIEWER_PLUGIN`: Optionaler expliziter Plugin-Pfad
- `ARELLE_LOG_FORMAT`: Optionales Arelle-Logformat

## Daten, Mapping, Templates

Zentrale Projektdateien:

- `src/main/resources/testdata/fictive-esrs-input.json`
- `mapping/map-esrs-2023-12-22.json`
- `mapping/map-esrs-2026-08-30.json`
- `mapping/scopes/esrs-draft-scope.json`
- `mapping/report-layout-map.json`
- `src/main/resources/testdata/fictive-esrs-input-draft.json`
- `templates/report-base.xhtml`
- `templates/assets/report.css`
- `templates/assets/report.js`
- `output/<datum>/taxonomy-visualization.html` — Indexseite mit Links auf getrennte Visualisierungsansichten.
- `output/<datum>/taxonomy-visualization-tree.html` — Baumansicht aus der Presentation-Linkbase.
- `output/<datum>/taxonomy-visualization-graph.html` — interaktive Graphansicht (Layer-Toggles, Zoom/Pan, Suche/Fokus, Themenfarben, Nachbarschafts-Highlight).
- `output/<datum>/taxonomy-visualization-layer.html` — Layer-Übersicht mit aufklappbaren Unterelementen.
- `output/<datum>/taxonomy-visualization-matrix.html` — analytische Matrixsicht für Konzepte und Mapping.
- `output/<datum>/taxonomy-visualization-flow.html` — Prozesssicht entlang des Reporting-Flows.
- `output/<datum>/taxonomy-visualization-hypercube.html` — Dimensionensicht mit Hypercubes, Achsen, Domains, Default-Members und Domain-Members.
- `output/<datum>/taxonomy-visualization-hypercube-3d.html` — interaktive 3D-Dimensionensicht mit voller Stage-Breite, Orbit und Fokus auf Cube/Dimension.
- `output/<datum>/taxonomy-visualization-coverage.html` — Abdeckungssicht je Konzept (Layout/Enumeration/Dimensionen).
- `output/<datum>/taxonomy-visualization-enumeration.html` — Enumeration-Sicht mit Domain-/Allowed-Value-Informationen.
- `output/<datum>/taxonomy-visualization-reference.html` — Referenzsicht fuer Konzept-zu-Norm-Traceability.
- `output/<datum>/taxonomy-visualization-calculation.html` — Dependency-Sicht fuer Calculation-Kanten und Formula-Mentions.
- `output/<datum>/taxonomy-visualization-intersection.html` — Dimensionspaar-Sicht mit Kombinationen pro Hypercube.
- `output/<datum>/taxonomy-visualization-validation.html` — Validation-Rule-Sicht mit Formula-Dateien und referenzierten Konzepten.
- `output/<datum>/taxonomy-visualization-allocation.html` — Zuordnungssicht Section -> Placeholder -> Feld -> Konzept.
- `output/<datum>/taxonomy-visualization-stats.html` — Statistiksicht auf Layer, Kantenanteile und Knotengrade.
- `output/<datum>/taxonomy-visualization-complexity.html` — Komplexitaetssicht mit Risiko-Score je Konzept.
- `output/<datum>/taxonomy-visualization-impact-heatmap.html` — Heatmap-Sicht fuer Konzept-Section-Impact mit Filterung nach Section und Mindestscore.
- `output/<datum>/taxonomy-visualization-hypercube-dimension-inventory.html` — Inventarsicht pro Hypercube-Dimension mit Filtern fuer Members, Defaults und typed-axis-Indikator.
- `output/<datum>/taxonomy-visualization-mapping-flow.html` — Flow-Sicht fuer Feld-zu-Konzept-zu-Hypercube-Pfade mit Section- und Dimensionsfiltern.
- `output/<datum>/taxonomy-visualization-concept-backlog.html` — priorisierte Backlog-Sicht je Konzept mit Risikoindikatoren.
- `output/<datum>/taxonomy-visualization-scope-period-analysis.html` — Analyse von Periode und Einheit je Reporting-Section.
- `output/<datum>/taxonomy-visualization-rule-coverage-matrix.html` — Matrixsicht Formula-Dateien zu referenzierten Konzepten.
- `output/<datum>/taxonomy-visualization-intersection-risk.html` — Risikoanalyse fuer Dimensionspaar-Kombinationen.
- `output/<datum>/taxonomy-visualization-traceability-matrix.html` — Matrix fuer Referenzen, Felder und Placeholders je Konzept.
- `output/<datum>/taxonomy-visualization-dimension-cooccurrence.html` — Sicht auf haeufig gemeinsam auftretende Dimensionen.
- `output/<datum>/taxonomy-visualization-default-member-quality.html` — Qualitaetsansicht fuer Default-Member pro Dimension.
- `output/<datum>/taxonomy-visualization-enum-domain-validity.html` — Enumerations-Domain-Validitaet mit Allowed-Value-Signalen.
- `output/<datum>/taxonomy-visualization-dashboard.html` — zentraler Dashboard-Einstieg fuer alle Visualisierungsansichten.

Hinweise:

- Das Mapping steuert Konzept, Typ, Zeitraum, Einheit und Dimensionen.
- Das Draft-Mapping deckt die direkt gegen die Revised-Taxonomie pruefbaren Felder des Draft-Beispielberichts ab.
  Nicht belegbare Set-1-Zuordnungen werden nicht automatisch uebernommen.
- Das Template liefert die XHTML/iXBRL-Basisstruktur.
- Das Layout-Mapping verknuepft Template-Placeholder mit Eingabefeldern.
- `PIPELINE_PROFILE=draft` setzt das versionskonsistente Draft-Profil; ohne Profil bleibt Set 1 der Standard.

## Build- und Testbefehle

```powershell
mvn clean
mvn compile
mvn test

# Lokaler Schnelllauf, Arelle deaktiviert
$env:SKIP_ARELLE = "true"
$env:FAIL_ON_VALIDATION_ISSUES = "false"
mvn exec:java

# Produktionsreifer Lauf, Arelle aktiv und Gate blockiert bei Fehlern
./scripts/run-strict-production-gate.ps1 -ArelleVersion "2.48.1"

# Produktionsreifer Draft-Lauf
$env:PIPELINE_PROFILE = "draft"
./scripts/run-strict-production-gate.ps1 -ArelleVersion "2.48.1"

# Standard-CI-/Verify-Gate (nicht optional)
mvn -B verify
```

Einzeltests:

```powershell
mvn -Dtest=FactBuilderTest test
mvn -Dtest=FactBuilderTest#shouldRejectInvalidNumericValue test
```

## Release- und Operations-Checkliste

Vor jedem Release oder produktionsnahen Snapshot gilt:

1. `mvn clean verify`
2. Strict-Gate ausfuehren: `./scripts/run-strict-production-gate.ps1 -ArelleVersion "2.48.1"`
3. Arelle-Validierung separat pruefen und Ergebnis dokumentieren
4. Viewer-Plugin-Check durchfuehren (`REQUIRE_VIEWER_PLUGIN=true`)
5. Snapshot/Artefakte archivieren, z. B. exportierte HTML-/XML-Ausgaben und Validierungslogs unter `output/`
6. Build-Status und Coverage erfassen, z. B. Maven-Report, Surefire-/Jacoco-Ergebnisse sowie Fail/Pass-Status dokumentieren

Empfohlener Release-Flow:

```powershell
mvn clean verify
./scripts/run-strict-production-gate.ps1 -ArelleVersion "2.48.1"
$env:SKIP_ARELLE = "false"
$env:FAIL_ON_VALIDATION_ISSUES = "true"
$env:REQUIRE_VIEWER_PLUGIN = "true"
mvn exec:java
```

Wichtige Release-Merkmale:

- alle Build-Gates muessen gruen sein
- Arelle-Validierung darf nicht nur loggen, sondern muss den Releasepfad blockieren
- Viewer-Plugin muss fuer produktionsnahe Ausgaben verifiziert sein
- Artefakte werden nach einem erfolgreichen Lauf zeitstempel- oder snapshot-gebunden archiviert
- Coverage und Build-Status werden im Release-Dokument oder im CI-Artifact mitgeliefert

## Projektstruktur (Kurz)

- `src/main/java/org/esrs/pipeline/`: Pipeline-Code
- `src/test/java/org/esrs/pipeline/`: Unit-/Integrationstests
- `mapping/`: Feld-zu-Konzept-Mapping und Layout-Mapping
- `templates/`: XHTML-Template und Assets
- `specifications/ESRS Set 1 XBRL Taxonomy/`: lokale Set-1-Taxonomie
- `specifications/Revised-ESRS-Draft-XBRL-Taxonomy-September-2026/`: lokale Revised-Draft-Taxonomie
- weitere Spezifikationen werden jeweils als separates Paket unter `specifications/<paket>/` mit eigener Version, Mapping-Datei, Ausgabe und optionaler Validierungskonfiguration aufgenommen
- `scripts/`: Hilfsskripte
- `md-files/`: fachliche und technische Dokumentation

## Dokumentation

Alle Projektleitdokumente liegen in `md-files/`, insbesondere:

- `md-files/README_VISUALISIERUNGEN.md`
- `md-files/IMPLEMENTIERUNGSLEITFADEN_JAVA_XBRL_ESRS.md`
- `md-files/CHECKLISTE_STATUS_XBRL_IXBRL_JAVA.md`
- `md-files/ANLEITUNG_START_MAVEN_TESTS_TEMPLATE.md`
- `md-files/TECHNISCHE_GRUNDLAGEN.md`
- `md-files/PROJEKTSTRUKTUR.md`
- `md-files/GLOSSAR_XBRL_ESRS.md`
- `md-files/KI_INSTRUKTIONEN_XBRL_JAVA25.md`

## Bekannte Betriebsregeln

- In Strict-Mode ist Viewer-Fallback nicht erlaubt.
- Arelle-Logs werden pro Lauf ueberschrieben (deterministische Fehleranalyse).
- Die ESRS-Namespace-Verwendung ist auf die Taxonomie abgestimmt.
- Bei Mapping-Erweiterungen immer Tests und Strict-Gate erneut ausfuehren.

## Typischer Entwicklungsablauf

1. Mapping/Testdaten/Template anpassen
2. `mvn test`
3. `./scripts/run-strict-production-gate.ps1 -ArelleVersion "2.48.1"`
4. Ergebnisse in `output/` pruefen
5. Aenderungen committen/taggen

## Lizenz- und Quellenhinweis

Die Taxonomieinhalte stammen aus EFRAG ESRS Taxonomy Packages. Details stehen in der jeweiligen `META-INF/taxonomyPackage.xml` und im versionierten `xbrl.efrag.org/`-Baum innerhalb des Pakets unter `specifications/`.