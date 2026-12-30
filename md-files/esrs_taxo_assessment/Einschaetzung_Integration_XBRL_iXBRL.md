# Einschätzung: Integration der XBRL-/iXBRL-Berichtserzeugung

## Kurzfazit

Alle drei Vorhaben sind grundsätzlich gut machbar:

1. **Integration in ein anderes Java-Projekt:** gut machbar, mit mittlerem Integrations- und Betriebsaufwand.
2. **Verschachteltes Java-Objekt als Datenquelle:** gut machbar, wenn ein Adapter die Quelldaten in ein internes Berichtsmodell überführt.
3. **Anpassung von Layout, Schriftarten und Farben:** sehr gut machbar; die Darstellung ist bereits über ein XHTML-Template und eine separate CSS-Datei angelegt.

Der größte fachliche Aufwand liegt nicht im Styling, sondern im korrekten Mapping der Daten auf die XBRL-Taxonomie und in der Validierung des erzeugten Berichts. Ein zusätzlicher technischer Punkt ist Arelle: Die XML- und iXBRL-XHTML-Erzeugung erfolgt in Java, der interaktive HTML-Viewer wird derzeit jedoch über Arelle als externen Prozess erzeugt.

---

## 1. Integration in ein anderes Java-Projekt

### Was aktuell erzeugt wird

Die Pipeline erzeugt drei unterschiedliche Artefakte:

1. **XBRL-XML** – wird in Java mit einem XML-Writer geschrieben.
2. **iXBRL-XHTML** – Java bettet Fakten in ein XHTML-Template ein.
3. **Interaktive HTML-Berichtssicht** – wird über das Arelle-iXBRL-Viewer-Plugin exportiert.

Die Verarbeitung wird durch den `ReportingPipelineOrchestrator` koordiniert. XML-Serialisierung, Template-Rendering, iXBRL-Einbettung, Validierung und Viewer-Export sind als getrennte Komponenten umgesetzt.

### Was bei einer Integration mit übernommen werden muss

- Java-Komponenten und ihre Maven-Abhängigkeiten.
- Die passende ESRS-Taxonomie und ihre Dateien.
- Mapping- und Layoutdateien.
- XHTML-Template und zugehörige CSS-/JavaScript-Dateien.
- Arelle samt passendem Viewer-Plugin, falls Validierung und interaktive Viewer-Ausgabe ebenfalls benötigt werden.
- Konfiguration der Pfade und Befehle für die Zielumgebung.

Das Projekt setzt laut Maven-Konfiguration Java 25 und Maven 3.9 oder neuer voraus. Diese Laufzeitvoraussetzungen müssten zum Zielprojekt passen oder bewusst angepasst werden.

### Wichtige Abhängigkeit: Arelle

Die XBRL-XML-Datei und das iXBRL-XHTML werden von Java erzeugt. Die interaktive HTML-Ansicht wird derzeit dagegen durch den `IxbrlViewerExporter` als separater Arelle-Prozess erzeugt. Wenn Arelle in der Zielumgebung nicht verfügbar ist, kann dieser Schritt nicht unverändert ausgeführt werden. Der vorhandene Fallback ist eine Ersatzdatei und kein gleichwertiger interaktiver Bericht.

Auch die Validierung gegen die Taxonomie ist für produktive Berichte wichtig. Für die Verteilung von Arelle und mitgelieferten Komponenten sollten zusätzlich deren Lizenz- und Verteilungsbedingungen geprüft werden.

### Versionierung und Ressourcen

Taxonomie, Mappingdateien, Template und Namespace-Konfiguration müssen zusammenpassen. Der XBRL-Writer enthält beispielsweise ESRS-Namespaces der Taxonomieversion 2023-12-22. Ein Wechsel der Taxonomieversion kann daher Anpassungen an mehreren Stellen erfordern und sollte nicht nur als Austausch der Taxonomie-Dateien behandelt werden.

Das iXBRL-XHTML referenziert außerdem CSS relativ zum Ausgabepfad. Die CSS-Datei und weitere Assets müssen im erzeugten Berichtspaket an den erwarteten Stellen vorhanden sein. Das gilt auch für Pfade, die auf die Taxonomie verweisen.

### Maven-Bibliothek verwenden

`mvn package` erzeugt `target/esrs-xbrl-java-pipeline-1.0.0.jar`. Für ein separates Maven-Projekt das Artefakt samt POM über `mvn install` lokal installieren oder aus dem eigenen Artefakt-Repository beziehen:

```xml
<dependency>
    <groupId>org.esrs</groupId>
    <artifactId>esrs-xbrl-java-pipeline</artifactId>
    <version>1.0.0</version>
</dependency>
```

Das JAR enthält die JSON-Schemas und `pipeline-defaults.properties`, nicht aber sämtliche Laufzeitabhängigkeiten oder die fachlichen Ressourcen. Maven löst die Java-Abhängigkeiten auf. `PipelineConfig.load(root)` erwartet unter `root` die passenden Verzeichnisse `mapping/` (inkl. Imports und Scope), `templates/` (inkl. Assets) und `specifications/`. Die bisherigen Umgebungsvariablen gelten weiterhin, z. B. `PIPELINE_PROFILE` (`set1` oder `draft`) und `PIPELINE_OUTPUT_DIR`. Pro parallelem Lauf ein eigenes Ausgabeverzeichnis verwenden.

```java
import org.esrs.pipeline.api.ReportGenerator;
import org.esrs.pipeline.config.PipelineConfig;

// root: Path, report: ReportEnvelope
var generator = new ReportGenerator(PipelineConfig.load(root));
var result = generator.generate(report);
System.out.println(result.ixbrlPath());
```

`PipelineResult` liefert auch `xbrlPath()`, `interactiveHtmlPath()`, `validationIssues()` und `viewerFallbackUsed()`. Bei `SKIP_ARELLE=true` (Standard) gibt es nur eine HTML-Ersatzseite und den Hinweis `ARELLE_SKIPPED`. Der Aufrufer behandelt `IOException`, `InterruptedException`, ungültige Eingaben (`IllegalArgumentException`) und das ggf. blockierende Validierungsergebnis (`IllegalStateException`).

---

## 2. Verschachteltes Java-Objekt als Datenquelle

### Aktueller Datenfluss

Der CLI- und Dateieinstieg lädt weiterhin JSON. Die Java-Fassade nimmt direkt ein `ReportEnvelope` an, ohne die konfigurierte Eingabedatei zu lesen oder eine JSON-Datei zu schreiben. Beide Wege prüfen dasselbe Schema `schemas/report-input.schema.json` und nutzen anschließend dieselben Mapping-, Scope-, Taxonomie-, Fakten- und Ausgabeschritte. Das Modell enthält:

- Berichtseinheit und Berichtszeitraum,
- eine Liste von Fakten,
- pro Fakt den Mapping-Key, den Wert sowie gegebenenfalls Dimensionen, Einheit und Dezimalstellen.

Die nachfolgenden Schritte arbeiten bereits mit diesem internen Modell und nicht direkt mit einer JSON-Struktur.

### Empfohlener Weg

`org.esrs.pipeline.api.ReportAdapter<T>` ist eine funktionale Schnittstelle. `generator.generate(company, adapter)` ruft `adapter.adapt(company)` auf und validiert dessen Ergebnis wie ein direkt übergebenes `ReportEnvelope`. Das ausführbare [Java-Beispiel](../../src/test/java/org/esrs/pipeline/api/CompanyReportExample.java) summiert Energieverbräuche mehrerer Standorte mit `BigDecimal`, weist fehlende Pflichtwerte zurück und lässt optionale Emissionen bei fehlender Angabe aus. Das erste Programmargument ist das Ressourcenverzeichnis `root`.

Für jedes relevante Feld muss fachlich festgelegt werden:

- welcher Mapping-Key bzw. welches XBRL-Konzept gemeint ist,
- ob der Wert numerisch, Text oder Enumeration ist,
- zu welchem Zeitraum und Kontext der Wert gehört,
- welche Einheit und Dimensionen gelten,
- wie optionale, fehlende oder wiederholt vorkommende Werte behandelt werden,
- wie Zahlen, Datumswerte und Enumerationen normalisiert werden.

Eine explizite Adapter-/Mapping-Schicht ist meist besser nachvollziehbar und testbar als eine generische Reflexionslösung, die beliebige Objektpfade automatisch durchläuft.

### Einschätzung

Die technische Umstellung ist voraussichtlich überschaubar, sofern das Quellobjekt alle notwendigen Informationen enthält. Der Hauptaufwand liegt in der fachlich korrekten Zuordnung und in Tests für Sonderfälle. Die Verschachtelung an sich ist kein wesentliches Hindernis.

---

## 3. Layout, Schriftarten und Farben

Für das Standardtemplate kann die Fassade ein optionales `org.esrs.pipeline.api.CorporateDesign` übernehmen:

```java
var design = new CorporateDesign("Open Sans", "#202122", "#ffffff", "#0044aa");
var generator = new ReportGenerator(config, design);
var result = generator.generate(company, adapter);
```

Die Parameter sind eine lokale Schriftfamilie (mit `sans-serif` als Ersatz), Text-, Hintergrund- und Akzentfarbe (jeweils `#RRGGBB`). Freies CSS, URLs und Schriftdateien werden nicht entgegengenommen. Nur die Ausgabekopie von `assets/report.css` wird ergänzt. Das Template muss diese Datei referenzieren; Quell- und Ausgabeverzeichnis getrennt halten. `new ReportGenerator(config)` kopiert wieder das unveränderte Stylesheet, auch nach einem gestalteten Lauf. XBRL und iXBRL bleiben inhaltlich und byteweise unverändert.

Das Berichtstemplate bindet bereits eine externe CSS-Datei ein. Farben, Schriftarten, Abstände und Tabellenstile können deshalb weitgehend unabhängig von der XBRL-Logik angepasst werden. Corporate Colors, Überschriften, Tabellen, Seitenränder und responsive Darstellung sind typische CSS-Änderungen.

Bei Schriftarten ist zu entscheiden, ob Systemschriften ausreichen oder ob eine Schriftart mit dem Bericht ausgeliefert bzw. eingebettet werden soll. Bei einer mitgelieferten Schriftart sind Lizenzbedingungen und Unterstützung in den Zielbrowsern zu prüfen.

### Zu beachten

- CSS und andere Assets müssen relativ zum erzeugten XHTML erreichbar sein.
- Nach dem Arelle-Viewer-Export ist zu prüfen, ob Stylesheets und Pfade in der resultierenden HTML-Datei korrekt funktionieren.
- Styling darf die Inline-XBRL-Tags, Fakten, Kontexte und Referenzen nicht verändern.
- Das Ergebnis muss weiterhin valides XHTML/iXBRL sein und sollte nach Layoutänderungen erneut validiert werden.

### Datenwerte und XHTML-Escaping

Der Renderer maskiert dynamische Metadaten und das Embedding gibt Fakten als XML-Text aus. Zeichen wie `&` oder `<` dürfen in der Datenquelle nicht zusätzlich vormaskiert werden. Formatiertes XHTML als Wert erfordert eine gesonderte Verarbeitung.

### Einschätzung

Layout und Styling sind die einfachsten der drei Erweiterungen. Die Hauptarbeit besteht in der Umsetzung des gewünschten Designs und im visuellen Test des XHTML sowie der interaktiven Viewer-Ausgabe.

---

## 4. Betroffene Dateien nach Umsetzungsschritt

Die folgenden Pfade beziehen sich auf das derzeitige Repository. Bei einer Integration in ein anderes Java-Projekt würden die benötigten Dateien übernommen oder in dort passende Modulpfade verschoben. Die genaue Liste kann sich nach der gewünschten Zielarchitektur und danach ändern, ob der Arelle-Viewer benötigt wird.

### Schritt A: Java-Pipeline in das Zielprojekt integrieren

**Java-Code für Orchestrierung und Erzeugung**

- `src/main/java/org/esrs/pipeline/orchestration/ReportingPipelineOrchestrator.java`
- `src/main/java/org/esrs/pipeline/xbrl/serializer/XbrlInstanceWriter.java`
- `src/main/java/org/esrs/pipeline/xbrl/context/ContextBuilder.java`
- `src/main/java/org/esrs/pipeline/xbrl/context/ContextKey.java`
- `src/main/java/org/esrs/pipeline/xbrl/fact/FactBuilder.java`
- `src/main/java/org/esrs/pipeline/xbrl/fact/XbrlFact.java`
- `src/main/java/org/esrs/pipeline/xbrl/unit/UnitCatalog.java`
- `src/main/java/org/esrs/pipeline/ixbrl/template/IxbrlTemplateRenderer.java`
- `src/main/java/org/esrs/pipeline/ixbrl/embedding/IxbrlEmbeddingService.java`
- `src/main/java/org/esrs/pipeline/ixbrl/viewer/IxbrlViewerExporter.java` – nur, wenn der Viewer-Export benötigt wird
- `src/main/java/org/esrs/pipeline/validation/arelle/ArelleValidator.java` – nur, wenn Arelle-Validierung benötigt wird
- `src/main/java/org/esrs/pipeline/validation/arelle/ValidationReportParser.java` – für die Auswertung von Arelle-Berichten
- `src/main/java/org/esrs/pipeline/config/PipelineConfig.java`
- Klassen unter `src/main/java/org/esrs/pipeline/model/`
- Klassen unter `src/main/java/org/esrs/pipeline/mapping/`

**Build, Konfiguration und Eingabedateien**

- `pom.xml`
- `src/main/resources/pipeline-defaults.properties`
- `mapping/map-esrs-2023-12-22.json`
- `mapping/report-layout-map.json`
- gegebenenfalls `mapping/scopes/esrs-full-scope.json`
- passende Taxonomiedateien unter `specifications/`
- Arelle-Installation und Viewer-Plugin, falls benötigt

**Ausgabe-Artefakte, die im Zielprojekt erzeugt werden**

- `report-instance.xml`
- `report-ixbrl.xhtml`
- `report-interaktiv.html` – sofern der Arelle-Viewer-Export aktiviert ist
- Arelle-Validierungsprotokolle, sofern Validierung aktiviert ist

### Schritt B: Verschachteltes Java-Objekt als Eingabe anbinden

Im Zielprojekt genügt ein eigener `ReportAdapter<T>` mit Tests für die fachliche Zuordnung. Berichtsmodell, CLI und Einbettung müssen dafür nicht geändert werden. Die Tests `ReportGeneratorTest` und `ReportingPipelineOrchestratorTest` decken die Fassade und den bisherigen Dateieinstieg ab.

### Schritt C: Layout, Farben und Schriftarten anpassen

**Direkt betroffene Dateien**

- `src/main/java/org/esrs/pipeline/api/CorporateDesign.java` und `src/main/java/org/esrs/pipeline/ixbrl/template/IxbrlTemplateRenderer.java` – kontrollierte CSS-Ergänzung; für die oben gezeigte Nutzung sind keine Templateänderungen nötig
- `templates/report-base.xhtml`
- `templates/assets/report.css`
- `templates/assets/report.js` – nur, falls interaktive Darstellungsfunktionen geändert werden
- gegebenenfalls `mapping/report-layout-map.json`, falls neben dem Design auch die Zuordnung von Fakten zu Berichtselementen geändert wird

**Prüf- und Ausgabepunkte**

- CSS-/Font-Assets im Ausgabepaket und deren relative Pfade
- erzeugtes `report-ixbrl.xhtml`
- erzeugtes `report-interaktiv.html`, falls der Arelle-Viewer genutzt wird
- `src/test/java/org/esrs/pipeline/ixbrl/template/TemplateDataConsistencyTest.java`
- ein End-to-End- oder Integrationstest, der XHTML-Erzeugung und Arelle-Validierung abdeckt

### Schritt D: Validierung und Produktivsetzung

**Voraussichtlich betroffene Dateien und Ressourcen**

- `src/main/java/org/esrs/pipeline/validation/arelle/ArelleValidator.java`
- `src/main/java/org/esrs/pipeline/ixbrl/viewer/IxbrlViewerExporter.java`
- `src/main/java/org/esrs/pipeline/config/PipelineConfig.java`
- `src/main/resources/pipeline-defaults.properties`
- passende Arelle- und Taxonomieversionen
- Tests unter `src/test/java/org/esrs/pipeline/validation/arelle/`
- CI-Konfiguration, zum Beispiel `.github/workflows/ci-xbrl-ixbrl-java.yml`

Dieser Schritt stellt sicher, dass nicht nur die Dateien erzeugt werden, sondern dass die XBRL-/iXBRL-Inhalte zur gewählten Taxonomie passen und die benötigten externen Tools in der Zielumgebung verfügbar sind.

---

## 5. Empfohlene Reihenfolge

1. **Zielumfang festlegen:** XML, iXBRL-XHTML, Validierung und/oder interaktiver Viewer.
2. **Taxonomie- und Mappingversion festlegen:** die Versionen müssen zusammenpassen.
3. **Java-Integration vorbereiten:** die Erzeugungslogik als klar abgegrenztes Modul mit versionierten Ressourcen bereitstellen.
4. **Datenadapter implementieren:** das verschachtelte Quellobjekt in das interne Berichtsmodell überführen.
5. **Escaping und Datenvalidierung absichern:** Sonderzeichen, fehlende Werte, Zahlen und Enumerationen testen.
6. **Layout anpassen:** Template und CSS ändern und die Assets korrekt mit ausliefern.
7. **End-to-End validieren:** XML und iXBRL mit Arelle prüfen; Viewer-Ausgabe und Darstellung in der Zielumgebung kontrollieren.

## Gesamtbewertung

| Vorhaben | Aufwandseinschätzung | Hauptvoraussetzung |
|---|---|---|
| Integration in ein anderes Java-Projekt | Mittel | Abhängigkeiten, Ressourcen und Arelle-Betrieb klären |
| Verschachteltes Java-Objekt als Datenquelle | Niedrig bis mittel | Fachlich eindeutiger Adapter auf das interne Modell |
| Layout, Schriften und Farben | Niedrig | CSS und Assets korrekt ausliefern und Ergebnis prüfen |

Die Vorhaben sind damit insgesamt realistisch. Für eine belastbare Umsetzung sollten Taxonomieversion, Mapping, Datenadapter, XHTML-Ausgabe und Arelle-Validierung gemeinsam betrachtet werden.
