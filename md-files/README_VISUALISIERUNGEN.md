# README Visualisierungen: Taxonomy Explorer lesen

Die [Dimensionsanalyse](../src/main/java/org/esrs/pipeline/visualization/DimensionalAnalysis.java) ordnet den Hypercubes Primärpositionen, Achsen, Domänen und Standardwerte zu. Das Hypercube-Inventar enthält direkte Domänenmitglieder. Für die transitive Auswertung werden auch indirekte Mitglieder ermittelt; mehrfache Pfade und Zyklen führen dabei nicht zu mehrfachen Einträgen.

Stand: 2026-12-30

Der Java-Export erzeugt 28 Fachansichten und zwei Einstiegsseiten je Profil. Die Kacheln sind nach Titel von A bis Z sortiert: in der Übersicht innerhalb jeder Themengruppe, im Master Dashboard über alle Gruppen hinweg. [Anleitung zur Erzeugung](../README.md).

- **Übersicht:** Die Themenlinks springen zu Struktur (blau), Quality (violett) und Coverage (türkis). Die Zahlen zählen vorhandene Ansichten, nicht Befunde. Die Nummern in diesem Leitfaden dienen nur der Orientierung.
- **Master Dashboard:** Suchtext und Themen kombinieren. Mehrere angekreuzte Themen werden gemeinsam angezeigt. „Filter speichern“ und „Filter laden“ arbeiten lokal im Browser.
- **Optionale Ziele:** `offline` findet das Referenznetz, das Vergleichsportal mit zwölf Einzelansichten und das Assurance Center. Fehlen Kacheln, zuerst die Python-Seiten erzeugen und dann den Java-Export wiederholen.

## Barrierefreiheits-Smoke im Offline-Browser

[browser_smoke.py](../scripts/browser_smoke.py) prüft das Startportal, den Vergleichsindex und alle zwölf Vergleichsansichten sowie je Profil Referenznetz, Übersicht, Dashboard und 28 Java-Ansichten. Nach der unten beschriebenen Erzeugung ausführen:

```powershell
python -B scripts\browser_smoke.py --output (Resolve-Path .\output).Path
```

Chromium prüft die deutsche Sprachangabe, den Seitentitel, eine benannte Hauptüberschrift und die Beschriftung sichtbarer Bedienelemente und nicht dekorativer SVG-/Canvas-Grafiken. Platzhalter allein reichen nicht als Feldbeschriftung. Auf interaktiven Seiten prüft der Test den ersten Tab-Fokus. Im Sankey öffnet Enter die Banddetails, in Disclosure Navigator und Breaking Changes schaltet die Leertaste den ersten Abschnitt um. Der Fact Builder meldet ungültige Eingaben über einen Statusbereich.

Zusätzlich prüft das lokal installierte axe-core die geladenen Ansichten einschließlich des optionalen Qualitätsdashboards nach den automatisierbaren WCAG-2.1-Regeln der Stufen A und AA. Dazu gehört der Textkontrast (mindestens 4,5:1 für normalen und 3:1 für großen Text). Bestätigte Verstöße stoppen den Test mit Regel, Selektor und Fehlerbeschreibung. `Manual review` nennt einen Beispielselektor für Regeln, die axe nicht abschließend bewerten kann.

Ein zweiter Kontrastdurchlauf prüft die dunkle Schrift der Java-Seiten vor dem dunkelsten Verlaufston und die helle Schrift des Startportals vor dem hellsten Ton. Für Assurance, Breaking Changes und Datatype Explorer öffnet der Test vorübergehend die Scrollbereiche, damit verdeckte Zellen messbar werden. Die Teststile werden anschließend entfernt. Auch unentscheidbare Kontraste im zweiten Durchlauf führen zum Fehler. Bei Änderungen an den Verlaufsfarben die Testfarben mitprüfen.

Für die Treemap prüft der Browserlauf alle acht Kachelfarben gegen weiße Schrift (mindestens 4,5:1). Beim Überfahren wird der Rand stärker, ohne den Text abzublenden. Für eine manuelle Nachprüfung mit Tab und Enter in der Assurance-Navigation die Ansicht wechseln, die Datentabelle fokussieren und mit Bild-ab scrollen. In „External Schemas“ dem ersten Sprunglink per Enter folgen. Sichtbaren Fokus und erreichbare Ziele in beiden Profilen prüfen.

Mit `--reports-only` gelten die gemeinsamen Prüfungen auch für die Assurance-Startansichten, mit `--exports-only` für OIM- und Paket-Dashboards (jeweils zusätzliche Ausgaben erforderlich). Die Prüfungen sind kein WCAG-Konformitätsnachweis. Insbesondere wechselnde Zustände, Farbverläufe, Canvas-Inhalte, vollständige Fokusreihenfolge und Screenreader-Bedienung manuell kontrollieren.

## Visuelle Regressionstests

Der [Bildvergleich](../scripts/visual_regression.py) prüft den ersten sichtbaren Bereich von 19 Seiten: Portal, Sankey, Sunburst, Treemap, Dimension Chord, Fact Builder, Report Coverage sowie je Profil iXBRL-Bericht, Dashboard, Graph, Baum, externe Schemas und Impact Heatmap. Er ergänzt die Funktionstests, nicht jede Zeile langer Tabellen oder jeden Interaktionszustand ist im Bild zu sehen.

Für vergleichbare Bilder unter Windows die Testabhängigkeiten und Chromium installieren und die Beispielausgaben wie im CI-Job `offline-views` in einem frischen Checkout erzeugen. Zusätzliche Assurance-Kacheln, eigene Berichte, andere Schriftarten oder geänderte externe Schemas können sichtbare Abweichungen verursachen.

```powershell
python -m pip install -r requirements-test.txt
python -m playwright install chromium --only-shell
python -B scripts\reference_network.py
python -B scripts\esrs_views.py
$env:SKIP_ARELLE = "true"
$env:SKIP_TAXONOMY_VISUALIZATION = "false"
foreach ($profile in "set1", "draft") {
    $env:PIPELINE_PROFILE = $profile
    mvn -B compile exec:java
    if ($LASTEXITCODE -ne 0) { throw "Export fehlgeschlagen: $profile" }
}
python -B scripts\esrs_views.py
python -B scripts\start_portal.py
python -B scripts\visual_regression.py
```

Chromium rendert offline mit 1280 × 900 Pixeln, Skalierung 1, deutscher Sprache und hellem Farbschema. Ein Pixel zählt als verändert, wenn mindestens ein RGB-Kanal um mehr als 32 Stufen abweicht. Mehr als 0,3 % veränderte Pixel pro Bild, fehlende Referenzen oder geänderte Bildgrößen lassen den Test fehlschlagen. Unter `target/visual-diffs/` bzw. im CI-Artefakt `visual-diffs` stehen das aktuelle Bild, soweit vorhanden die Referenz und bei gleicher Größe ein markiertes Differenzbild.

Nur bei beabsichtigten Änderungen mit `python -B scripts\visual_regression.py --update` die [Referenzbilder](../scripts/visual-baselines) neu erzeugen. Vor dem Commit die geänderten PNGs prüfen und den normalen Vergleich erneut ausführen. Ausschließlich die mitgelieferten Beispieldaten verwenden, keine eigenen Berichtsdaten versionieren.

## Uebersichtsdiagramm

Fuer eine schnelle visuelle Einordnung:

![Taxonomy-Explorer Uebersicht](../files/diagram.png)

## Externe Schemas

Die [Schemaanalyse](../src/main/java/org/esrs/pipeline/visualization/ExternalSchemaAnalysis.java) ermittelt die Referenzen und erstellt das Inventar für Typen, Importbeziehungen und Substitution Groups. Lokale XSD-Dateien werden dafür pro Analyse nur einmal eingelesen. Nicht lesbare lokale Schemas werden mit einer Warnung übersprungen. Die Verfügbarkeit externer Schemas kann das Inventar beeinflussen.

Die Ansicht `taxonomy-visualization-external-schemas.html` ist eine tabellarische Analyse der referenzierten externen XBRL-Schemata. Die Substitution-Group-Tabelle zeigt Element, Zielgruppe, Typ, Namespace und Abstrakt-Status und kann nach Gruppe, Text und jeder Spalte gefiltert bzw. sortiert werden.

## Alphabetisches Verzeichnis

Nach einem Pipeline-Lauf liegen die Java-Seiten nach Spezifikationsdatum getrennt unter
`output/<datum>/`, zum Beispiel `output/2023-12-22/` und `output/2026-08-30/`. Die
optionalen Offline-Seiten werden zusätzlich aus den Python-Ausgaben eingebunden. Wenn
alle optionalen Ziele vorhanden sind, zeigen Übersicht und Dashboard insgesamt 43
Karten. Die zwei Einstiegsseiten (Übersicht und Dashboard) sind selbst keine
Fachkarten.

### Java-Seiten (30 Dateien)

Die 28 Fachansichten und zwei Einstiegsseiten sind nach dem angezeigten Titel sortiert.

| Titel | Kategorie | Datei im Datumsordner |
| --- | --- | --- |
| Allocation | Coverage | `taxonomy-visualization-allocation.html` |
| Calculation | Quality | `taxonomy-visualization-calculation.html` |
| Complexity | Quality | `taxonomy-visualization-complexity.html` |
| Concept Backlog | Quality | `taxonomy-visualization-concept-backlog.html` |
| Coverage | Coverage | `taxonomy-visualization-coverage.html` |
| Default Member Quality | Quality | `taxonomy-visualization-default-member-quality.html` |
| Dimension Co-Occurrence | Struktur | `taxonomy-visualization-dimension-cooccurrence.html` |
| Enum Domain Validity | Quality | `taxonomy-visualization-enum-domain-validity.html` |
| Enumeration | Quality | `taxonomy-visualization-enumeration.html` |
| External Schema References | Quality | `taxonomy-visualization-external-schemas.html` |
| Flow | Struktur | `taxonomy-visualization-flow.html` |
| Graph | Struktur | `taxonomy-visualization-graph.html` |
| Hypercube | Struktur | `taxonomy-visualization-hypercube.html` |
| Hypercube 3D | Struktur | `taxonomy-visualization-hypercube-3d.html` |
| Hypercube Dimension Inventar | Quality | `taxonomy-visualization-hypercube-dimension-inventory.html` |
| Impact Heatmap | Coverage | `taxonomy-visualization-impact-heatmap.html` |
| Intersection | Struktur | `taxonomy-visualization-intersection.html` |
| Intersection Risk | Quality | `taxonomy-visualization-intersection-risk.html` |
| Layer | Struktur | `taxonomy-visualization-layer.html` |
| Mapping Flow | Coverage | `taxonomy-visualization-mapping-flow.html` |
| Master Dashboard | Einstieg | `taxonomy-visualization-dashboard.html` |
| Matrix | Coverage | `taxonomy-visualization-matrix.html` |
| Reference | Coverage | `taxonomy-visualization-reference.html` |
| Rule Coverage Matrix | Coverage | `taxonomy-visualization-rule-coverage-matrix.html` |
| Scope & Period | Coverage | `taxonomy-visualization-scope-period-analysis.html` |
| Stats | Struktur | `taxonomy-visualization-stats.html` |
| Traceability Matrix | Coverage | `taxonomy-visualization-traceability-matrix.html` |
| Tree | Struktur | `taxonomy-visualization-tree.html` |
| Übersicht | Einstieg | `taxonomy-visualization.html` |
| Validation | Quality | `taxonomy-visualization-validation.html` |

### Optionale Offline-Seiten (15 Ziele)

Die optionalen Ziele sind ebenfalls alphabetisch sortiert. Die
`../comparison/`-Pfade sind relativ zu den Datumsordnern `2023-12-22/` und
`2026-08-30/`.

| Titel | Kategorie | Datei |
| --- | --- | --- |
| Arelle Results | Quality | `../comparison/taxonomy-arelle-results.html` |
| Breaking Changes | Quality | `../comparison/taxonomy-breaking-changes.html` |
| Concept 360° | Struktur | `../comparison/taxonomy-concept-explorer.html` |
| Datatype & Unit Explorer | Struktur | `../comparison/taxonomy-datatype-explorer.html` |
| Dimension Chord | Struktur | `../comparison/taxonomy-dimension-chord.html` |
| Disclosure Navigator | Coverage | `../comparison/taxonomy-disclosure-navigator.html` |
| ESRS Taxonomy Explorer | Struktur | `../comparison/index.html` |
| Evolution Dashboard | Struktur | `../comparison/taxonomy-evolution-dashboard.html` |
| Fact Builder | Quality | `../comparison/taxonomy-fact-builder.html` |
| Migration Sankey | Coverage | `../comparison/taxonomy-migration-sankey.html` |
| Referenznetz | Struktur | `taxonomy-reference-network.html` |
| Report Coverage | Coverage | `../comparison/taxonomy-report-coverage.html` |
| Sunburst Explorer | Struktur | `../comparison/taxonomy-sunburst.html` |
| Treemap | Struktur | `../comparison/taxonomy-treemap.html` |
| Validation & Assurance Center | Quality | `assurance/index.html` |

Diese Verzeichnisse bilden die Karten in Übersicht und Dashboard vollständig ab.
Die nachfolgenden Abschnitte dienen als Leseanleitung für die Fachansichten.

## Lesestrategie (allgemein)

Für jede Ansicht gilt: erst Scope und Datenquelle prüfen, dann Struktur oder Kennzahlen lesen und zuletzt die fachliche Aussage ableiten. Zahlen aus Samples, Vergleichen und Offline-Seiten sind technische Analysewerte, keine regulatorische Vollständigkeits- oder Konformitätsfeststellung.

## 1) Allocation

**Was die Ansicht zeigt:**

- Die Zuordnung von Section zu Placeholder, Feld und Taxonomiekonzept.
- Eine Section-Zusammenfassung mit der Anzahl zugehöriger Placeholders.

**Wie man sie liest:**

1. Mit der Section-Zusammenfassung die fachlichen Schwerpunkte bestimmen.
2. In der Tabelle nach Placeholders ohne Feld oder Konzept filtern.

**Beispiel:** Eine Section mit vielen Placeholders, aber mehreren Zeilen ohne Konzeptbezug weist auf eine unvollständige Template-Integration hin.

## 2) Arelle Results

**Was die Ansicht zeigt:**

- Optionales Vergleichsziel für lokale `arelle-xbrl.log`- und `arelle-ixbrl.log`-Ergebnisse.

**Wie man sie liest:**

1. Prüfe Meldungstext, Code und Profil direkt; die Seite startet keinen neuen Arelle-Lauf.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein neuer Fehlercode im iXBRL-Lauf muss nicht derselbe Fehler wie ein XBRL-Fehler sein und sollte getrennt bewertet werden.

## 3) Breaking Changes

**Was die Ansicht zeigt:**

- Optionaler Vergleich technischer Eigenschaften, lokaler Members, Typen und Mappings.

**Wie man sie liest:**

1. Als Migrations-Checkliste verwenden; externe Members und komplexe Bedingungen weiterhin mit Arelle prüfen.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein geänderter Datentyp bei gleichem lokaler Namen kann einen Mapping-Anpassungsbedarf anzeigen, ist aber noch kein Nachweis einer geänderten Berichtspflicht.

## 4) Calculation

**Was die Ansicht zeigt:**

- Zeigt Calculation-Kanten, Formel-Fundstellen und Auswirkungen je Konzept.

**Wie man sie liest:**

1. Konzepte mit hohem Grad und vielen Formula-Mentions sind bevorzugte Regressionstest-Kandidaten.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein Konzept mit mehreren Summation- und Formula-Beziehungen sollte bei einer Typ- oder Mapping-Änderung zuerst regressionsgetestet werden.

## 5) Complexity

**Was die Ansicht zeigt:**

- Bewertet Konzepte anhand von Dimensionen, Enumeration, Calculation-Grad und Formula-Mentions.

**Wie man sie liest:**

1. Vergleiche den Gesamtscore mit seinen Bestandteilen, statt nur den höchsten Score zu übernehmen.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein hoher Score kann durch viele Formeln oder durch komplexe Dimensionierung entstehen; beide Fälle brauchen unterschiedliche Tests.

## 6) Concept 360°

**Was die Ansicht zeigt:**

- Optionaler Vergleich von Schemaelement, Label, Beziehungen, Referenzen, Projektfeldern und Facts.

**Wie man sie liest:**

1. Vorhandene Berichtsinstanzen werden eingebettet; fehlende Instanzen werden gekennzeichnet.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein Konzept mit Label und Referenz, aber ohne Projektfeld, ist technisch vorhanden, jedoch im Reporting-Setup noch nicht abgebildet.

## 7) Concept Backlog

Der Link „Coverage“ springt zur Zeile des Konzepts. „Traceability“ erscheint nur für Konzepte mit Mapping oder Referenzeintrag.

Im Backlog und in der Impact Heatmap enthält der TSV-Export nur die gefilterten Zeilen. Die letzte Spalte enthält die angezeigte Feldliste ohne Navigationslinks, der Impact-Score ist numerisch.

**Was die Ansicht zeigt:**

- Priorisiert Mapping-, Layout- und Dimensionslücken pro Konzept.

**Wie man sie liest:**

1. Nutze die Reihenfolge als Arbeitsliste und prüfe bei jedem Eintrag den konkreten Lückentyp.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein vollständig gemapptes Konzept kann trotzdem im Backlog erscheinen, wenn sein Layout- oder Dimensionsbezug fehlt.

## 8) Coverage

**Was die Ansicht zeigt:**

- Stellt Mapping, Layout, Enumeration und Dimensionen je Konzept gegenüber.

**Wie man sie liest:**

1. Beginne bei fehlender Layout-Zuordnung und unterscheide Integrationslücken von Sample-Grenzen.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein gemapptes Konzept ohne Layout ist technisch vorbereitet, aber im aktuellen Berichtstemplate noch nicht sichtbar.

## 9) Datatype & Unit Explorer

**Was die Ansicht zeigt:**

- Optionaler Vergleich nicht abstrakter Items nach Datentyp, Kategorie, Periode und Einheit.

**Wie man sie liest:**

1. Einheitssummen beziehen sich auf Instanz-Facts, nicht auf alle Taxonomiekonzepte.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Viele monetäre Konzepte bedeuten nicht automatisch viele Berichtsfacts; die Einheitenansicht zählt nur tatsächlich vorhandene Werte.

## 10) Default Member Quality

**Was die Ansicht zeigt:**

- Prüft Default-Member je Dimension auf Vollständigkeit und Konsistenz.

**Wie man sie liest:**

1. Fehlende oder unerwartete Defaults vor Kontext- und Aggregationslogik untersuchen.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein NA-Default kann ohne expliziten Member in einen Aggregatkontext fallen; dies ist in abhängigen Auswertungen zu berücksichtigen.

## 11) Dimension Chord

**Was die Ansicht zeigt:**

- Optionales Netz gemeinsamer lokaler Achsen in Hypercube-Rollen.

**Wie man sie liest:**

1. Knoten- oder Linienauswahl zeigen die zugehörigen Dimensionsnetze und Kombinationen.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Eine breite Verbindung zwischen ScopeAxis und GeographyAxis zeigt viele gemeinsame Rollen und damit einen Bedarf an kombinierten Kontexttests.

## 12) Dimension Co-Occurrence

**Was die Ansicht zeigt:**

- Zählt Dimensionspaare über alle Hypercubes hinweg.

**Wie man sie liest:**

1. Häufige Paare eignen sich für übergreifende Kontext- und Regressionstests.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein häufiges Dimensionspaar sollte über mehrere Hypercubes hinweg mit denselben Kontexttests abgesichert werden.

## 13) Disclosure Navigator

**Was die Ansicht zeigt:**

- Optionale, nach Quelle und Angabe gruppierte Sicht auf Paragraphen, Projektfelder und Instanzwerte.

**Wie man sie liest:**

1. Referenzspalten beider Taxonomien werden gemäß ihrer ursprünglichen Reihenfolge ausgewertet.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein ESRS-Paragraph kann auf mehrere Projektfelder zeigen, während nur einige davon bereits einen Fact in der lokalen Instanz besitzen.

## 14) Enum Domain Validity

**Was die Ansicht zeigt:**

- Bündelt Enumeration-Domains mit Nutzungs- und Allowed-Value-Signalen.

**Wie man sie liest:**

1. Domains und Werte gegen Mapping, Konzeptdefinition und Typisierung abgleichen.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Eine Domain, die gemappt ist, aber keine Allowed Values liefert, sollte vor der Eingabevalidierung bereinigt werden.

## 15) Enumeration

**Was die Ansicht zeigt:**

- Zeigt Concepts mit Mapping-Domain, Allowed Values und enum2-Hinweisen.

**Wie man sie liest:**

1. Eine gepflegte Domain ohne Allowed Values ist ein Hinweis auf eine fehlende Eingabevalidierung.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Eine Enumeration-Domain mit einem neuen Mapping-Wert muss bei Begriff, Allowed Values und Linkrole konsistent ergänzt werden.

## 16) ESRS Taxonomy Explorer

**Was die Ansicht zeigt:**

- Optionales Portal für alle zwölf Vergleichsansichten von Set 1 und Revised Draft.

**Wie man sie liest:**

1. Hier beginnen, wenn die Fragestellung profilübergreifend ist.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Für Typänderungen wird der Datatype & Unit Explorer, für konkrete Konzeptmigration der Migration Sankey gewählt.

## 17) Evolution Dashboard

**Was die Ansicht zeigt:**

- Optionaler Kennzahlenvergleich der beiden Taxonomiepakete.

**Wie man sie liest:**

1. Mehrfachzuordnungen und technische Elementzahlen sind keine Maße für entfallene Berichtspflichten.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein Rückgang abstrakter XSD-Elemente kann eine technische Umstrukturierung sein und keinen direkten Rückgang an Disclosure-Pflichten bedeuten.

## 18) External Schema References

**Was die Ansicht zeigt:**

- Listet externe XBRL-Schemata, Typen, Substitution Groups und Beziehungen.

**Wie man sie liest:**

1. Tabellenfilter nach Namespace, Gruppe oder Element für die Abhängigkeitsanalyse verwenden.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** xbrldt:hypercubeItem lässt sich als externe abstrakte Grundlage eines Hypercubes nachweisen, auch wenn es nicht im ESRS-Hauptschema deklariert ist.

## 19) Fact Builder

**Was die Ansicht zeigt:**

- Optionale XML-Vorschau für einzelne XBRL-Facts mit lokalen Achsen, Members und Einheiten.

**Wie man sie liest:**

1. Die Vorschau ersetzt keine vollständige Arelle-DTS- oder Formularprüfung.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein dimensionaler Fact für eine Country-Achse braucht sowohl den passenden Member als auch eine kompatible Fact-Einheit und Periode.

## 20) Flow

**Was die Ansicht zeigt:**

- Zeigt den Reporting-Weg von Eingabe über Mapping und Semantik bis Disclosure.

**Wie man sie liest:**

1. Hohe Verdichtung an Übergängen kann auf Validierungs- oder Datenqualitäts-Engpässe hinweisen.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Viele Input-Felder, die auf wenige Konzepte laufen, bilden einen möglichen Engpass für Datenqualität und Fehlersuche.

## 21) Graph

Die [Graphsteuerung](../src/main/resources/org/esrs/pipeline/visualization/dependency-graph.js) ist eine Java-Ressource. Nach Änderungen `mvn compile` ausführen und die Ansicht neu erzeugen. Der Export bettet das Skript in die HTML-Datei ein; der Browser benötigt keine separate JavaScript-Datei für den Graphen.

Die Suche priorisiert direkte Treffer innerhalb der ausgewählten Layer. Gibt es im Kantensample keinen Treffer, bleibt der Graph leer. „Suche löschen“ stellt die Ansicht der ausgewählten Layer wieder her.

**Was die Ansicht zeigt:**

- Interaktiver Dependency-Graph aus Linkbase-Kanten mit Layer-Filtern.

**Wie man sie liest:**

1. Knoten fokussieren, direkte Nachbarn lesen und Knotengrad nicht automatisch als fachliche Wichtigkeit interpretieren.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein Konzept mit hohem Knotengrad ist ein technischer Hub; fachlich relevant wird es erst nach Prüfung von Layer, Richtung und Nachbarn.

## 22) Hypercube

**Was die Ansicht zeigt:**

- Zeigt Primary Items, Hypercubes, Achsen, Domains, Members, Defaults und `all`/`notAll`-Beziehungen.

**Wie man sie liest:**

1. Erst Hypercube und Primary Binding lesen, danach Domain und Default, zuletzt die Members.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** AdequateWagesByCountryTable kann eine Country-Achse mit leerer Domain und zugleich eine Mitarbeiterachse mit aktivem NA-Default enthalten.

## 23) Hypercube 3D

Die Suche nach Hypercube oder Dimension filtert Szene und Tabelle gemeinsam. Ausgeblendete Objekte lassen sich nicht auswählen. Die Tabelle zeigt bis zu 120 Treffer, absteigend nach Member-Anzahl.

**Was die Ansicht zeigt:**

- Räumliche Navigation durch Hypercube-, Dimensions- und Memberstrukturen.

**Wie man sie liest:**

1. Hypercube oder Dimension anklicken, Details vergleichen und die Suche zum Kamerafokus verwenden.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein Hypercube mit vielen umliegenden Dimensionspunkten ist meist komplexer und sollte bei Kontexttests priorisiert werden.

## 24) Hypercube Dimension Inventar

**Was die Ansicht zeigt:**

- Filterbare Inventarliste der Cube-Achsen mit Domain-, Member- und Default-Zahlen.

**Wie man sie liest:**

1. Geeignet, um Dimensionslücken und asymmetrisch modellierte Cubes schnell zu finden.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Eine Cube-Achse ohne Default oder Members sollte gegenüber einer vergleichbaren, vollständig gepflegten Achse untersucht werden.

## 25) Impact Heatmap

„Coverage“ springt zum jeweiligen Konzept, „Reference“ direkt zum Nachweis, sofern eine Referenz vorliegt.

**Was die Ansicht zeigt:**

- Filterbare Konzept-zu-Section-Heatmap mit Impact-Signalen.

**Wie man sie liest:**

1. Hohe Zellwerte als Priorisierungsimpuls nutzen, anschließend den konkreten Mapping- und Dimensionskontext prüfen.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Eine hohe Zelle zeigt Priorität; anschließend sind Mapping, Placeholder und Dimensionen der betroffenen Konzept-Section-Kombination zu prüfen.

## 26) Intersection

**Was die Ansicht zeigt:**

- Berechnet paarweise Dimensionskombinationen und Member-Anzahlen je Hypercube.

**Wie man sie liest:**

1. Große Produkte aus A × B kennzeichnen komplexere Kontext- und Testfälle.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Eine Kombination aus acht Scope-Members und fünf Geography-Members erzeugt 40 theoretische Kontextkombinationen.

## 27) Intersection Risk

**Was die Ansicht zeigt:**

- Priorisiert Dimensionspaare anhand abgeleiteter Risikowerte.

**Wie man sie liest:**

1. Kombinationen mit hohem Risiko bei Release- und Regressionstests zuerst absichern.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein Dimensionspaar mit sehr vielen Kombinationen und unvollständigen Defaults erhält höhere Priorität für Release-Tests.

## 28) Layer

**Was die Ansicht zeigt:**

- Gruppiert Dateien und Kanten nach technischen Linkbase-Layern.

**Wie man sie liest:**

1. Bei unerwarteten Beziehungen zuerst die Herkunft und den Layer-Kontext prüfen.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Eine fachlich unplausible Kante kann aus der Definition-Linkbase statt der erwarteten Presentation-Linkbase stammen.

## 29) Mapping Flow

**Was die Ansicht zeigt:**

- Verfolgt Datenfeld → Konzept → Hypercube in einer filterbaren Tabelle.

**Wie man sie liest:**

1. Brüche in dieser Kette markieren fehlende oder problematische Zuordnungen.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Fehlt zwischen Feld und Konzept das Hypercube, kann ein dimensionales Feld ohne ausreichende Kontextzuordnung vorliegen.

## 30) Master Dashboard

**Was die Ansicht zeigt:**

- Zentraler Sucheinstieg mit kombinierbaren Themenfiltern und lokal gespeicherten Filtern.

**Wie man sie liest:**

1. Die Karten werden nach vorhandenem Ziel, Suchtext und ausgewählten Themen ein- oder ausgeblendet.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Mit Suche nach offline und gleichzeitiger Auswahl von Quality werden nur vorhandene optionale Quality-Ziele angezeigt.

## 31) Matrix

**Was die Ansicht zeigt:**

- Stellt Konzeptindex, Mapping-Felder und Layout-Zuordnung gegenüber.

**Wie man sie liest:**

1. Fehlende und mehrfache Zuordnungen als Integrationshinweise prüfen.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein Konzept ohne Layout-Zuordnung ist ein Integrationshinweis; ein Konzept mit mehreren Feldern kann eine bewusste Mehrfachabbildung sein.

## 32) Migration Sankey

**Was die Ansicht zeigt:**

- Optionaler Vergleich der Zuordnungen zwischen Set 1 und Revised Draft.

**Wie man sie liest:**

1. Bänder zählen Kandidaten und Projektfeld-Zuordnungen, keine bestätigten regulatorischen Änderungen.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein gemeinsames Projektfeld erzeugt eine stärkere Zuordnung als ein Kandidat, der nur zufällig denselben lokalen Namen trägt.

## 33) Reference

**Was die Ansicht zeigt:**

- Verknüpft Taxonomiekonzepte mit ESRS-Referenzen, Mapping-Feldern und Placeholders.

**Wie man sie liest:**

1. Referenzlisten pro Konzept für Nachweis, Scope-Änderung und Implementierung nutzen.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein Konzept mit ESRS-Referenzen in E1-6 und einer weiteren Disclosure ist bei Scope-Änderungen besonders zu testen.

## 34) Referenznetz

**Was die Ansicht zeigt:**

- Optionales Offline-Netz aller XML-, XSD- und externen Verweise eines Pakets.

**Wie man sie liest:**

1. Suche und Domainfilter zeigen Treffer mit direkten Nachbarn; externe URLs werden erst beim Öffnen abgerufen.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Vom XML-Katalog aus können Eingangsdatei, lokales XSD, externe URL und Fragmentziel als zusammenhängender Pfad nachvollzogen werden.

## 35) Report Coverage

**Was die Ansicht zeigt:**

- Optionaler Trichter von Mapping und Scope zu Beispiel-Input und lokaler Instanz.

**Wie man sie liest:**

1. Technische Abdeckung ersetzt keine Bewertung regulatorischer Vollständigkeit.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein Field kann im Scope und Mapping vorhanden sein, aber im lokalen Faktbestand fehlen; dann liegt ein technischer Coverage-, nicht zwingend ein Steuerungsfehler vor.

## 36) Rule Coverage Matrix

**Was die Ansicht zeigt:**

- Zeigt die Matrix aus Formula-Datei × Konzept mit Mapping-Hinweisen.

**Wie man sie liest:**

1. Nutze leere und stark belegte Zeilen für gezielte Regel- und Regressionstests.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Eine stark belegte Formeldatei-Konzept-Zeile markiert einen möglichen Validierungs-Hotspot; eine leere Zelle ist nur im Kontext der Regeldatei zu bewerten.

## 37) Scope & Period

**Was die Ansicht zeigt:**

- Analysiert Reporting-Section, Periodentyp und Einheit.

**Wie man sie liest:**

1. Prüfe, ob Scope, Zeitraum und Datentyp zum vorgesehenen Berichtsfeld passen.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein instant-Konzept darf nicht mit einem duration-Kontext kombiniert werden, nur weil dasselbe Feld im Mapping vorhanden ist.

## 38) Stats

**Was die Ansicht zeigt:**

- Zeigt Layer-Verteilung, Kantenanteile und Knoten-Hubs.

**Wie man sie liest:**

1. Source-only und Target-only Knoten als sampleabhängige Randbereiche interpretieren.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein Knoten mit sehr hohem Degree verdient End-to-End-Tests, besitzt aber nicht automatisch eine höhere fachliche Priorität.

## 39) Sunburst Explorer

**Was die Ansicht zeigt:**

- Optionaler synchroner Drill-down nach Thema, Standard, Angabe, Typ und Element.

**Wie man sie liest:**

1. Die Gewichtung kann zwischen Datenpunkten, Dimensionen, Mapping, Facts und Referenzen wechseln.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein Wechsel der Gewichtung von Referenzen auf Facts verändert die Flächengröße, nicht die zugrunde liegende Themenhierarchie.

## 40) Traceability Matrix

**Was die Ansicht zeigt:**

- Verbindet Konzept, Referenz, Mapping-Feld und Placeholder.

**Wie man sie liest:**

1. Filter nach fehlenden Gliedern nutzen, um Nachweis- oder Integrationslücken zu lokalisieren.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Eine Zeile mit Konzept und Referenz, aber ohne Feld und Placeholder, weist auf eine fachlich belegte, im Template noch nicht umgesetzte Kette hin.

## 41) Tree

**Was die Ansicht zeigt:**

- Zeigt die Presentation-Hierarchie mit rollenweise geöffnetem Drill-down.

**Wie man sie liest:**

1. Suche berücksichtigt geschlossene Rollen; Leaf-Knoten als konkrete reportbare Positionen lesen.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein Emissionszweig mit getrennten Scope-1-, Scope-2- und Scope-3-Knoten zeigt die fachliche Untergliederung in der Präsentationshierarchie.

## 42) Treemap

**Was die Ansicht zeigt:**

- Optionaler Flächenvergleich derselben Themenhierarchie in beiden Taxonomien.

**Wie man sie liest:**

1. Flächengrößen proportional lesen und absolute Zahlen in Kacheln und Ergebnisliste kontrollieren.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Eine große Fläche zeigt die gewählte Gewichtung; die absolute Zahl daneben ist für den Vergleich entscheidend.

## 43) Übersicht

**Was die Ansicht zeigt:**

- Gruppierter Einstieg zu Struktur, Quality und Coverage mit 17, 14 beziehungsweise 12 Karten, sofern alle optionalen Ziele vorhanden sind.

**Wie man sie liest:**

1. Die Zahlen zählen verfügbare Ansichten; sie sind weder Befunde noch Taxonomieelemente.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Struktur · 17, Quality · 14 und Coverage · 12 sind Kartenzahlen nach verfügbaren Zielen, nicht 43 Prüf- oder Fehlerbefunde.

## 44) Validation

**Was die Ansicht zeigt:**

- Zeigt Formula-Dateien, darin verwendete Konzepte und Konzept-Hotspots.

**Wie man sie liest:**

1. Änderungen an häufig referenzierten Konzepten gegen mehrere Disclosure-Kontexte testen.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein Konzept, das in mehreren Formula-Dateien erwähnt wird, sollte bei einer Änderung gegen alle betroffenen Disclosure-Kontexte regressionsgetestet werden.

## 45) Validation & Assurance Center

**Was die Ansicht zeigt:**

- Optionale Ergebnis- und Prüfoberfläche für Arelle, Modelle, Facts und DTS.

**Wie man sie liest:**

1. Meldungen und Berichtsdaten können vertraulich sein; Ergebnisse sind zusätzliche Analysen, kein Freigabegate.
2. Vergleiche auffällige Werte anschließend mit der zugehörigen Quelle, Tabelle oder Beziehung.

**Beispiel:** Ein fehlerfreies synthetisches Modell belegt nur den geprüften Testfall; die Managementansicht darf nicht mit einer vollständigen regulatorischen Freigabe verwechselt werden.

### Sieben Detailansichten im Assurance Center

Nach der Berichtserzeugung `python -B scripts\assurance\run.py` ausführen und
`output\<Datum>\assurance\index.html` lokal öffnen. Suche und Status-/Quellenfilter
steuern Grafik, Tabelle und JSON-Export gemeinsam. Die Auswahl innerhalb einer Grafik
ändert nur das hervorgehobene Detail. Die Tabelle enthält auch die vollständigen QNames.
Alle Bedienelemente sind per Tastatur erreichbar. Fehlende Eingaben („Nicht geprüft“)
sind von einer ausgewerteten, aber leeren Datenmenge zu unterscheiden.

- **Typed Dimension Explorer:** Achse wählen, Domain-Element, konkreten Textwert,
  Kontext, Zeitraum und Fact-Anzahl vergleichen. Explizite Member erscheinen hier nicht.
- **Transformation Inspector:** Vorkommen wählen und Inline-Rohtext, Attribute
  (etwa `format`, `sign`, `scale`) und von Arelle gelesenen Wert nebeneinander prüfen.
- **Context Timeline:** Balken zeigen Zeiträume mit exklusivem Ende, Punkte Stichtage.
  Kontext aufklappen, um Entity und Dimensionen zu sehen. `forever` hat keine Zeitposition.
- **Extension & Anchoring Graph:** Mit `--date`, `--esef`, `--profile` und wiederholt
  `--extension <Namespace>` erzeugen. Pfeile führen vom weiteren zum engeren Konzept.
  Weitere Extensions können als Zentrum gewählt werden. Ohne direkten Anchor ist eine
  fachliche Prüfung nötig, nicht automatisch ein Fehler festgestellt.
- **Calculation Waterfall:** Gewicht × Wert verändert den laufenden Stand. Grün zeigt
  Zuwachs, Rot Abzug, Blau die gemeldete Summe. Fehlende oder mehrdeutige Beiträge
  bleiben offen; nur bei vollständigen Daten das Rundungsintervall beurteilen.
- **Tagging Overlay:** Zeilenmarke auswählen (H = `ix:hidden`), um den markierten
  Rohtext mit benachbartem Text bzw. Tabellenzelle, Quelldatei, Kontext und extrahiertem
  Wert zu sehen. Die Ansicht gibt die Markup-Reihenfolge wieder, nicht die CSS-Position.
- **Sprachvergleich DE ↔ EN:** Die normale iXBRL-Datei ist die DE-Seite, eine
  zusätzliche lokale XBRL- oder iXBRL-Datei die EN-Seite. Beispiel:

  ```powershell
  python -B scripts\assurance\run.py --date 2026-08-30 --compare-en .\berichte\report-en.xhtml
  ```

  Der Abgleich gruppiert nach Konzept, Entity, Periode, Dimensionen und Einheit,
  nicht nach Kontext-ID oder Sprache. `languages` in `results.json` enthält beide
  Seiten samt Fundstellen und `differences` für fehlende Facts, Anzahl, Text/Wert,
  Nil/Genauigkeit oder unerwartetes `xml:lang`. `delta` ist EN minus DE bei einem
  eindeutigen gültigen numerischen Wertepaar. Andere Einheiten ergeben getrennte
  Gruppen. Ein unterschiedlicher Text ist kein Urteil über die Übersetzung. Auch
  Wiederholungen in Zusammenfassung und Tabelle zählen. Die zusätzliche Quelle
  `EN` geht in Fact Explorer, Befunde und Nachweise ein, aber nicht in den normalen
  XBRL↔iXBRL-Abgleich. Nur vertrauenswürdige lokale Dateien verwenden.
