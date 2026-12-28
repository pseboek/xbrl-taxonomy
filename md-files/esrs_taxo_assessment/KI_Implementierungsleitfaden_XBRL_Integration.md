# Implementierungsleitfaden für eine Coding-KI

## Integration der ESRS-XBRL-/iXBRL-Berichtserzeugung in ein Java-Projekt

**Stand der Bestandsaufnahme:** 13. Dezember 2026  
**Ausgangsprojekt:** `C:\Users\psebo\Desktop\FI\xbrl-taxonomy`  
**Zielgruppe:** Coding-KI und verantwortliche Softwareentwickler  
**Zweck:** Umsetzungsanleitung, keine Behauptung, dass die beschriebenen Änderungen bereits implementiert sind.

---

## 1. Auftrag an die Coding-KI

Integriere die vorhandene Berichtserzeugung so in ein bestehendes Java-Zielprojekt, dass:

1. ein vorhandenes, gegebenenfalls mehrfach verschachteltes Java-Geschäftsobjekt als Datenquelle dienen kann;
2. daraus eine XBRL-Instanz als XML und ein lesbarer iXBRL-Bericht als XHTML erzeugt werden;
3. bei entsprechender Anforderung ein interaktiver HTML-Bericht über Arelle und das iXBRL-Viewer-Plugin erzeugt werden kann;
4. Layout, Farben und Schriftarten konfigurierbar bzw. über Templates und CSS anpassbar sind;
5. die Berichte mit der festgelegten Taxonomie und dem benötigten Regelwerk validiert werden;
6. das Ergebnis nachvollziehbar getestet und mit den benötigten Ressourcen ausgeliefert wird.

**Wichtig:** XML, iXBRL-XHTML und interaktives Viewer-HTML sind unterschiedliche Artefakte. Ein valides XHTML allein beweist weder korrekte XBRL-Fakten noch die fachliche oder regulatorische Vollständigkeit des Berichts.

### Arbeitsregeln

- Untersuche das aktuelle Quell- und Zielprojekt, bevor du Änderungen vornimmst. Dieser Leitfaden beschreibt einen beobachteten Stand; prüfe ihn gegen den tatsächlich vorliegenden Code.
- Übernimm vorhandene Konventionen und nutze bestehende Komponenten, statt eine parallele Berichtspipeline zu erfinden.
- Keine Annahmen über unbekannte fachliche Daten, Taxonomiekonzepte, regulatorische Pflichten, gewünschte Designs oder Schnittstellen als Tatsachen ausgeben. Offene Entscheidungen vor Umsetzung mit den Verantwortlichen klären.
- Bestehendes JSON-Verhalten und bestehende Nutzer nicht ohne ausdrückliche Entscheidung brechen.
- Änderungsschritte klein und überprüfbar halten. Keine fremden Änderungen zurücksetzen.
- Fehler explizit melden; fehlende Werte, Validierungsprobleme und einen Viewer-Fallback nicht als erfolgreichen produktiven Bericht ausgeben.
- Keinen regulatorisch konformen Bericht versprechen, nur weil ein technischer Test erfolgreich ist. Das Zielregelwerk und die fachliche Freigabe müssen gesondert feststehen.
- Kein Commit, Merge, Deployment oder Herunterladen externer Abhängigkeiten ohne entsprechende Autorisierung bzw. Projektvorgaben.

---

## 2. Voraussetzungen und vorab zu klärende Entscheidungen

### 2.1 Angaben zum Zielprojekt

Vor der Implementierung klären und dokumentieren:

| Entscheidung | Erforderliche Angaben |
|---|---|
| Zielcode | Repository, Modul, Build-Werkzeug, Java-Version und Betriebsumgebung |
| Datenquelle | Repräsentative Java-Klassen bzw. datenschutzkonforme Beispieldaten, Objektlebenszyklus und fachliche Verantwortliche |
| Berichtsumfang | Benötigte Datenpunkte, Berichtsperioden, Gesellschaften, Sprachen und Layouts |
| Ausgabe | XML, iXBRL-XHTML, Viewer-HTML, Validierungsprotokolle und gewünschte Bereitstellung |
| Zielregime | Verbindliche Taxonomieversion, korrekter Einstiegspunkt, anwendbares Regelwerk und etwaige Annahmestellenanforderungen |
| Arelle | Version, Plattform, Installations-/Betriebsmodell, Plugin und Umgang mit nicht verfügbaren Tools |
| Design | Farben, Schriftarten, Logo, Layoutvorlagen, mobile Ansicht, Druck und Barrierefreiheit |
| Betrieb | Batch oder API, Ausgabeort, Parallelität, Berechtigungen, Aufbewahrung und Fehlerbehandlung |

Wenn das Zielprojekt oder das Quellobjekt noch nicht vorliegt, keine fiktive Integration als abgeschlossen deklarieren. Mit repräsentativen Testobjekten vorbereiten und die fehlenden Informationen als Blocker ausweisen.

### 2.2 Technische Mindestprüfung

Das Ausgangsprojekt verwendet gemäß `pom.xml` **Java 25** und **Maven 3.9 oder neuer**. Das bedeutet nicht, dass die Lösung ohne Prüfung auf älteren Java-Versionen läuft. Falls das Zielprojekt eine andere Java-Version nutzt, Kompatibilität der Sprache, des Bytecodes, der Abhängigkeiten und der Build-Werkzeuge gesondert bewerten; die Version nicht stillschweigend herabsetzen.

Die aktuelle Konfiguration verwendet standardmäßig `SKIP_ARELLE=true`. Ein Schnelllauf ohne Arelle ist **kein Produktionsnachweis**. Für ein produktives Validierungsgate müssen Arelle tatsächlich aktiviert, sein Ergebnis ausgewertet und Fehler blockierend behandelt werden.

---

## 3. Ist-Stand der Ausgangsbasis

### 3.1 Datenfluss

```text
JSON-Datei
  -> ApiIngestionService
  -> ReportEnvelope: Unternehmen, Zeitraum, Faktenliste
  -> MappingRegistry + Mapping-/Taxonomieprüfung
  -> ContextBuilder + FactBuilder
  -> XbrlInstanceWriter              -> report-instance.xml
  -> IxbrlTemplateRenderer
  -> IxbrlEmbeddingService           -> report-ixbrl.xhtml
  -> Arelle-Validierung              -> Validierungsprotokolle
  -> Arelle-iXBRLViewerPlugin        -> report-interaktiv.html
```

Zusätzlich kann der Orchestrator Taxonomie-Visualisierungen erzeugen. Diese sind von der eigentlichen Berichtserzeugung zu unterscheiden und sollten nur übernommen bzw. aktiviert werden, wenn das Zielprojekt sie benötigt.

### 3.2 Zentrale Dateien im Ausgangsprojekt

Alle folgenden Pfade sind **relativ zum Ausgangsprojekt**, sofern nicht anders angegeben.

| Bereich | Relevante Dateien |
|---|---|
| Einstieg und Koordination | `src/main/java/org/esrs/pipeline/EsrsPipelineApplication.java`, `orchestration/ReportingPipelineOrchestrator.java` |
| JSON-Aufnahme | `src/main/java/org/esrs/pipeline/api/ApiIngestionService.java` |
| Datenmodell | `src/main/java/org/esrs/pipeline/model/ReportEnvelope.java`, `ReportingEntity.java`, `ReportingPeriod.java`, `DisclosureFact.java`, `DimensionSelection.java`, `ValidationIssue.java` |
| Mapping | `src/main/java/org/esrs/pipeline/mapping/MappingRegistry.java`, `MappingEntry.java`, `MappingTaxonomyValidator.java`, `MappingScopeValidator.java` |
| Kontext und Fakten | `src/main/java/org/esrs/pipeline/xbrl/context/ContextBuilder.java`, `ContextKey.java`, `xbrl/fact/FactBuilder.java`, `XbrlFact.java`, `xbrl/unit/UnitCatalog.java` |
| XBRL-XML | `src/main/java/org/esrs/pipeline/xbrl/serializer/XbrlInstanceWriter.java` |
| iXBRL | `src/main/java/org/esrs/pipeline/ixbrl/template/IxbrlTemplateRenderer.java`, `ixbrl/embedding/IxbrlEmbeddingService.java` |
| Arelle und Viewer | `src/main/java/org/esrs/pipeline/validation/arelle/ArelleValidator.java`, `ValidationReportParser.java`, `ixbrl/viewer/IxbrlViewerExporter.java` |
| Konfiguration | `pom.xml`, `src/main/java/org/esrs/pipeline/config/PipelineConfig.java`, `src/main/resources/pipeline-defaults.properties` |
| Layout | `templates/report-base.xhtml`, `templates/assets/report.css`, `templates/assets/report.js`, `mapping/report-layout-map.json` |
| Taxonomie und Mappings | `specifications/ESRS Set 1 XBRL Taxonomy/`, `mapping/map-esrs-2023-12-22.json`, dessen importierte Dateien unter `mapping/domains/`, gegebenenfalls `mapping/scopes/esrs-full-scope.json` |
| Beispiel und Tests | `src/main/resources/testdata/fictive-esrs-input.json`, Tests unter `src/test/java/org/esrs/pipeline/` |
| Qualitätsprüfung | `.github/workflows/ci-xbrl-ixbrl-java.yml`, `scripts/run-strict-production-gate.ps1`, `pom.xml` |

**Hinweis zu Mappings:** Die Hauptdatei importiert mehrere Dateien unter `mapping/domains/`. Nur die Hauptdatei zu kopieren reicht nicht. Die `fromPath`-Variante der Registry löst relative Imports auf; die vorhandene `fromResource`-Variante liest dagegen nur die Mappings aus dem eigenen Stream. Eine Umstellung auf Classpath-Ressourcen muss diese Differenz ausdrücklich behandeln und testen.

### 3.3 Beobachtete Einschränkungen und Risiken

1. **Eingang:** Der öffentliche Orchestrator lädt aktuell eine JSON-Datei. Ein verschachteltes Java-Objekt kann noch nicht direkt über diese Einstiegsschnittstelle übergeben werden.
2. **Dateiorientierung:** Template, Layout-Mapping, Mapping und Ausgaben sind derzeit überwiegend über `Path` angebunden. Ein JAR allein enthält nicht automatisch alle externen Ressourcen.
3. **Taxonomieversion:** `XbrlInstanceWriter` und Template enthalten ESRS-Namespaces der Version 2023-12-22. Der Orchestrator wählt den Schema-Pfad aus festen Kandidaten; daraus folgt keine generelle Mehrversionsfähigkeit. Namespace, `schemaRef`, Mapping und tatsächlich verwendeter Einstiegspunkt müssen zusammenpassen.
4. **iXBRL-Platzhalter:** Das Embedding indiziert Fakten nach `field` und überschreibt dabei frühere Fakten mit demselben Feld. Unterschiedliche Dimensionen oder Perioden können so im einzelnen Platzhalter nicht eindeutig ausgewählt werden. Die Vollfaktentabelle verarbeitet dagegen die Liste. Wiederholte Angaben sind daher gezielt zu behandeln.
5. **Kontexte:** `ReportEnvelope` enthält einen globalen Zeitraum. `ContextBuilder` nutzt diesen Zeitraum und das im Mapping definierte Instant-/Duration-Verhalten. Unterschiedliche Vergleichsperioden je Fakt sind damit nicht ohne Erweiterung ausdrückbar. Die vorhandene Dimensionsprüfung vergleicht die definierten und gelieferten Dimensionen exakt; flexible Dimensionskombinationen nicht voraussetzen.
6. **Units:** `UnitCatalog.resolve` fällt bei nicht bekannten Einheiten derzeit auf `xbrli:pure` zurück. Das darf für eine produktive Integration nicht unbemerkt eine unbekannte fachliche Einheit ersetzen.
7. **Escaping:** `IxbrlTemplateRenderer` ersetzt Metadaten direkt im XHTML-String; `IxbrlEmbeddingService` baut Inline-Fakten teils per String-Konkatenation. Dynamische Text- und Attributwerte müssen kontextgerecht escaped und auf unzulässige XML-Zeichen geprüft werden.
8. **Template-Annahmen:** Der Header wird durch Suche nach exakt `<body>` eingefügt. Ein Template mit Attributen am Body kann diese Annahme verletzen. Platzhalterprüfung und XML-/XHTML-Struktur müssen robust sein.
9. **Fehlende Fakten:** Ein nicht gefundener gemappter Platzhalter wird aktuell zu `N/A`. Ob dies zulässig ist, ist fachlich zu entscheiden; Pflichtangaben dürfen nicht stillschweigend verschwinden.
10. **Viewer-Fallback:** Bei fehlgeschlagenem Export wird eine Ersatz-HTML-Datei geschrieben. Sie ist kein interaktiver Viewer. Bei `SKIP_ARELLE=true` entsteht ebenfalls nur ein Stub.
11. **Assets:** Das Template verweist relativ auf `assets/report.css` und `assets/report.js`. Die Berichtserzeugung muss die Dateien für das gewählte Ausgabepaket zuverlässig bereitstellen; nicht allein auf eine bestehende lokale Ordnerstruktur vertrauen.
12. **Skalierung:** Das Embedding arbeitet mit vollständigen Strings und mehrfachen Ersetzungen. Große Berichte können erhöhten Speicherverbrauch verursachen; mit repräsentativen Daten messen, bevor Optimierungen zugesagt werden.

Diese Punkte sind Prüf- und gegebenenfalls Umsetzungsaufgaben, keine Aussage, dass jede Erweiterung des Standards bereits unterstützt wird.

---

## 4. Zielarchitektur

```text
Java-Fachobjekt (Zielprojekt)
    -> projektspezifischer Adapter
    -> validiertes internes Berichtsmodell
    -> versioniertes Mapping + Taxonomieprofil
    -> Kontexte und Fakten
        -> XBRL-XML
        -> XHTML-Template + Layout-Mapping -> iXBRL-XHTML + Assets
    -> echte Arelle-Validierung der benötigten Artefakte
    -> optional Arelle-Viewer-Export
    -> strukturiertes Ergebnis + Protokolle + Freigabestatus
```

### 4.1 Verantwortlichkeiten

- **Zielprojekt:** beschafft fachliche Daten und legt ein konsistentes Berichtssnapshot fest.
- **Adapter:** übersetzt Quellobjekte explizit in das vereinbarte interne Modell, ohne XML oder CSS zu erzeugen.
- **Mapping-/Taxonomieschicht:** bestimmt Konzepte, Einheiten, Periodentypen, Dimensionen und zulässige Werte.
- **Kernpipeline:** erzeugt Kontexte, Fakten sowie XBRL-/iXBRL-Artefakte.
- **Darstellung:** Template, Layout-Mapping, Styles und Assets.
- **Validierung und Viewer:** Arelle als separater, über Konfiguration gesteuerter externer Prozess.
- **Aufrufer:** entscheidet über Freigabe, Archivierung und Bereitstellung; ein erfolgreich gestarteter Prozess genügt nicht.

### 4.2 Empfohlene Java-Schnittstelle

Die konkrete API an Konventionen und Java-Version des Zielprojekts anpassen. Beispiel als **Entwurf**, nicht als bereits vorhandene Implementierung:

```java
public interface ReportGenerator<S> {
    GenerationResult generate(S source, GenerationOptions options)
        throws ReportGenerationException;
}
```

Das Ergebnis sollte mindestens eindeutig enthalten:

- Pfade oder explizit vereinbarte Datenstreams für die tatsächlich erzeugten Dateien;
- Validierungsstatus je Artefakt, inklusive `NOT_RUN`, `PASSED` oder `FAILED`;
- strukturierte Fehler und Warnungen;
- Viewer-Status wie `NOT_REQUESTED`, `SUCCESS` oder `FAILED`, nicht nur den Dateinamen;
- verwendete Taxonomie-, Mapping-, Template- und Validatorversion sowie den validierten Einstiegspunkt;
- Informationen, welche Ressourcen zusammen mit dem Bericht benötigt werden.

Eigene Fehlerklassen nur einführen, wenn sie zu den Konventionen des Zielprojekts passen. Es ist auch möglich, das vorhandene `PipelineResult` behutsam zu erweitern. Ein erfolgreicher Dateischreibvorgang darf nicht als erfolgreiche Validierung interpretiert werden.

---

## 5. Umsetzungsphase A: Bestandsaufnahme und Referenzlauf

### Aufgaben

1. Git-Status beider Projekte und vorhandene Projektanweisungen prüfen.
2. Java-, Maven- und bei Bedarf Arelle-/Plugin-Version sowie Betriebssystem ermitteln.
3. Testbestand, vorhandene Ausgaben, Mapping-Imports und Taxonomiepaket prüfen.
4. Bestehende Tests vor Änderungen ausführen und Fehlermeldungen als Baseline dokumentieren.
5. Relevante Testdaten und erwartete Ergebnisse auswählen. Das vorhandene Beispiel-XHTML ist eine Referenz für Struktur und Darstellung, nicht automatisch ein regulatorischer Qualitätsnachweis.
6. Prüfen, ob lokale Ressourcen, externe Referenzen und Arelle-Plugins in der Zielumgebung tatsächlich vorhanden sind.

### Betroffene bzw. zu prüfende Dateien

- `pom.xml`, `README.md`, `src/main/resources/pipeline-defaults.properties`
- `src/main/resources/testdata/fictive-esrs-input.json`
- `output/2023-12-22/report-ixbrl.xhtml` – generiertes Referenzartefakt, nicht als Template bearbeiten
- `mapping/map-esrs-2023-12-22.json` und alle importierten Dateien
- `templates/report-base.xhtml`, `templates/assets/`
- `src/test/java/org/esrs/pipeline/`

### Beispielbefehle im Ausgangsprojekt unter PowerShell

```powershell
git status --short
java -version
mvn -version
mvn -B test
```

Wenn ein Tool fehlt oder Tests bereits scheitern, Ursache protokollieren und nicht als erfolgreiche Baseline darstellen. Keine automatische Installation ohne Freigabe bzw. ohne Notwendigkeit.

### Abschlusskriterium

Dokumentierte Ausgangsbasis mit bekannten Fehlern, Zielversionen und Liste der tatsächlich benötigten Komponenten; keine Änderung an produktiven Daten.

---

## 6. Umsetzungsphase B: Komponenten und Ressourcen integrieren

### Aufgaben

1. Abhängigkeitsgraph vom Orchestrator bis zum Writer/Renderer prüfen; benötigte Klassen als bestehendes oder neues Modul bereitstellen.
2. Maven-/Gradle-Abhängigkeiten im Zielprojekt sauber einbinden. Logging-Backend nicht unnötig erzwingen, falls das Zielprojekt bereits eines bereitstellt.
3. Bestehende JSON-Einstiegsschnittstelle erhalten. Eine gemeinsame Verarbeitungsfunktion schaffen, die ein bereits aufgebautes `ReportEnvelope` verarbeitet; JSON-Aufnahme und Objektadapter nutzen denselben Kern.
4. Konfiguration für Taxonomie, Mapping, Template, Layout-Mapping, Assets, Ausgabeort und gegebenenfalls Arelle/Plugin explizit übergeben. Relative Pfade und Arbeitsverzeichnis nicht stillschweigend voraussetzen.
5. Alle Mapping-Imports mitliefern und ihre Auflösung im gewählten Bereitstellungsmodell prüfen. Bei Classpath-Verwendung Importauflösung gezielt implementieren oder Dateien kontrolliert extern bereitstellen.
6. Schreibrechte, Dateinamen und Ablage festlegen. Pro Lauf einen isolierten Ausgabeort vorsehen; niemals veraltete Ausgaben eines vorherigen Laufs als neues Ergebnis werten.
7. Schema- und Asset-Referenzen als gültige URIs und relativ zum gewählten Paket prüfen. Insbesondere Leerzeichen, Sonderzeichen, unterschiedliche Windows-Laufwerke sowie spätere Verlagerung des Pakets beachten. Gegebenenfalls ein anderes, zum Zielregime passendes Referenz- bzw. Packaging-Modell festlegen.
8. Optionale Visualisierungen und Viewer nicht ungefragt zu Pflichtbestandteilen der Kernbibliothek machen.

### Betroffene Dateien

- `pom.xml` und Build-Datei des Zielprojekts
- `src/main/java/org/esrs/pipeline/orchestration/ReportingPipelineOrchestrator.java`
- `src/main/java/org/esrs/pipeline/config/PipelineConfig.java`
- `src/main/resources/pipeline-defaults.properties`
- `src/main/java/org/esrs/pipeline/mapping/MappingRegistry.java`
- `mapping/map-esrs-2023-12-22.json`, `mapping/domains/`, gegebenenfalls Scope-Datei
- `specifications/ESRS Set 1 XBRL Taxonomy/`
- `templates/report-base.xhtml`, `templates/assets/`, `mapping/report-layout-map.json`
- gegebenenfalls `EsrsPipelineApplication.java` und die Start-/Deployment-Konfiguration des Zielprojekts

### Abschlusskriterium

Ein Testlauf aus dem Zielprojekt kann die benötigten Ressourcen ohne Abhängigkeit vom zufälligen aktuellen Arbeitsverzeichnis auflösen. Das bisherige JSON-Szenario funktioniert weiterhin oder eine bewusst vereinbarte Migration ist dokumentiert.

---

## 7. Umsetzungsphase C: Adapter für das Java-Fachobjekt

### Aufgaben

1. Quellklassen und fachliches Datenmodell untersuchen; keine Feldnamen oder Typen erraten.
2. Eine nachvollziehbare Mappingtabelle erstellen: Quellobjektpfad, Bedeutung, Mapping-Key, Datentyp, Einheit, Zeitraum, Dimensionen, Optionalität und fachlicher Verantwortlicher.
3. Pro Quellwert das vorhandene `DisclosureFact`-Modell befüllen, soweit es den fachlichen Fall korrekt ausdrückt. Bei Bedarf Modell und Verarbeitung gemeinsam erweitern, statt Informationen stillschweigend wegzulassen.
4. `BigDecimal` für dezimale Geschäftswerte verwenden; Konvertierung in ein erwartetes, sprachunabhängiges Format bewusst durchführen. Keine Geld-/Emissionswerte über `double` approximieren.
5. Datumswerte explizit und ohne unbeabsichtigte Zeitzonenverschiebung behandeln. Mapping-Periodentyp und reale Berichtsperiode müssen zur Taxonomie passen.
6. Fehlende Werte unterscheiden: fachlich nicht vorhanden, nicht anwendbar, Nullwert, leerer Text und expliziter Nil-Fakt sind nicht identisch. `__NIL__` ist im aktuellen Code ein internes Sentinel; es nicht ohne Prüfung der fachlichen und taxonomischen Zulässigkeit verwenden.
7. Pflichtfelder und zulässige Werte vor der Serialisierung prüfen. Fehler mit Quellpfad und Mapping-Key ausgeben, ohne sensible Fachdaten unnötig zu loggen.
8. Listen und mehrfach vorkommende Fakten nicht durch ein eindimensionales `Map<field, fact>` verlieren. Bei Mehrfachvorkommen Auswahl anhand einer stabilen Identität einschließlich Kontext, Dimension und gegebenenfalls Periode ermöglichen. Bei nicht unterstützten Fällen explizit fehlschlagen statt den letzten Eintrag zu verwenden.
9. Falls Vergleichsperioden oder unterschiedliche Entity-/Periodenkontexte pro Fakt nötig sind, Modell, Kontextbildung, Mapping und beide Ausgabeformate gemeinsam erweitern und testen.

### Betroffene Dateien

- Neu im Zielprojekt: projektspezifischer Adapter und dessen Tests; Name und Pfad anhand der Zielarchitektur wählen.
- `src/main/java/org/esrs/pipeline/model/ReportEnvelope.java`
- `src/main/java/org/esrs/pipeline/model/ReportingEntity.java`
- `src/main/java/org/esrs/pipeline/model/ReportingPeriod.java`
- `src/main/java/org/esrs/pipeline/model/DisclosureFact.java`
- `src/main/java/org/esrs/pipeline/model/DimensionSelection.java`
- `src/main/java/org/esrs/pipeline/api/ApiIngestionService.java`
- `src/main/java/org/esrs/pipeline/orchestration/ReportingPipelineOrchestrator.java`
- bei Erweiterungen: `ContextBuilder.java`, `ContextKey.java`, `FactBuilder.java`, `IxbrlEmbeddingService.java` und zugehörige Tests

Nicht jede genannte Datei muss geändert werden. Entscheidend ist, dass alle direkt betroffenen Schnittstellen konsistent bleiben.

### Abschlusskriterium

Ein repräsentatives verschachteltes Objekt erzeugt nachweisbar dieselben fachlichen Fakten wie ein entsprechender JSON-Referenzfall. Ein Test mit mindestens zwei Vorkommen desselben Fachfelds stellt sicher, dass kein Vorkommen verloren geht oder falsch platziert wird.

---

## 8. Umsetzungsphase D: Taxonomie, Mapping und fachliche Korrektheit

### Aufgaben

1. Gewünschte Taxonomieversion und den für das konkrete Zielregelwerk vorgesehenen Einstiegspunkt mit den Fachverantwortlichen festlegen. Den aktuellen `schemaRef` nicht ungeprüft als universell richtig ansehen.
2. Konzept-QNames einschließlich Namespace-URI gegen die gewählte Taxonomie prüfen. Prefixe allein sind keine eindeutige fachliche Identität.
3. Für jeden Mapping-Key Typ, Periodenart, Einheiten, Dezimalstellen, Dimensionen, Enumerationen und etwaige Pflichtangaben festlegen und nachprüfen.
4. Bestehende Scope- und Taxonomieprüfung benutzen, ihre tatsächliche Prüftiefe verstehen und nicht als Ersatz für Arelle bzw. fachliche Prüfung betrachten.
5. Unbekannte Einheiten explizit ablehnen oder nur nach bewusst definierter Regel behandeln. Keine lautlose Umdeutung in `xbrli:pure`.
6. Bei Einheitenkonvertierungen den Zahlenwert und die ausgewiesene Einheit gemeinsam korrekt ändern; ein reines Umbenennen ist keine Konvertierung.
7. Vorzeichen, Skalierung und `decimals` fachlich festlegen. `decimals` beschreibt Präzision und ist nicht einfach eine Anzeigeformatierung.
8. Vorgaben für explicit/typed dimensions, Enumerationen, nil-Werte und Textblöcke aus dem tatsächlich gewählten Regelwerk prüfen. Nicht unterstützte Fälle klar ablehnen.
9. Mapping- und Taxonomieversionen gemeinsam versionieren; Änderungen mit erwarteten Beispielwerten und Negativtests absichern.

### Betroffene Dateien

- `mapping/map-esrs-2023-12-22.json`, `mapping/domains/`, `mapping/scopes/esrs-full-scope.json`
- `src/main/java/org/esrs/pipeline/mapping/MappingRegistry.java`, `MappingEntry.java`, `MappingTaxonomyValidator.java`, `MappingScopeValidator.java`
- `src/main/java/org/esrs/pipeline/xbrl/context/ContextBuilder.java`
- `src/main/java/org/esrs/pipeline/xbrl/fact/FactBuilder.java`
- `src/main/java/org/esrs/pipeline/xbrl/unit/UnitCatalog.java`
- `src/main/java/org/esrs/pipeline/xbrl/serializer/XbrlInstanceWriter.java`
- `src/main/java/org/esrs/pipeline/ixbrl/embedding/IxbrlEmbeddingService.java`
- `templates/report-base.xhtml` und Taxonomiepaket, wenn Namespaces oder Einstiegspunkt angepasst werden

### Abschlusskriterium

Für den vereinbarten Berichtsumfang sind Zuordnungen fachlich freigegeben, versioniert und getestet. Nicht unterstützte oder unbekannte Konzepte, Einheiten und Dimensionen erzeugen einen nachvollziehbaren Fehler.

---

## 9. Umsetzungsphase E: XHTML/iXBRL und Design

### Aufgaben

1. Ein Design anhand konkreter Vorgaben erstellen: Schriftfamilie, Farbpalette, Überschriften, Tabellen, Logo, Abstände und Druckansicht.
2. Bestehendes Template und CSS gezielt ändern. Wenn mehrere Designs benötigt werden, eine klare, überprüfbare Template-/Asset-Auswahl vorsehen; keine unbegrenzte Theme-Engine ohne Anforderung bauen.
3. Die Zuordnung von Darstellung und Fakten über das Layout-Mapping pflegen. Neue Berichtsfelder benötigen neben CSS auch korrekte Platzhalter und fachliches Mapping.
4. XML-konformes XHTML erzeugen; Namespaces, `ix:header`, Kontext- und Einheitenreferenzen sowie Inline-Fakten erhalten.
5. Metadaten, Faktentexte und Attribute kontextgerecht escapen. XML-ungültige Zeichen erkennen; keine ungeprüften HTML-/Script-Fragmente als vertrauenswürdigen Inhalt übernehmen. Rich Text nur mit einer ausdrücklich definierten, sicheren Policy unterstützen.
6. Das Einfügen des Headers und Auflösen von Platzhaltern strukturell zuverlässig machen; fehlende oder unbekannte Platzhalter melden. Pflichtfakten nicht unbemerkt durch `N/A` ersetzen.
7. Falls sichtbare Zahlen lokalisiert dargestellt werden, passende iXBRL-Transformationen, Vorzeichen und Skalierung nach tatsächlich geltender Spezifikation verwenden und mit Arelle prüfen; Anzeige nicht einfach ändern, wenn sich dadurch der extrahierte Faktenwert ändert.
8. Prüfen, dass `assets/report.css`, `assets/report.js` und gegebenenfalls Fonts/Bilder im Ausgabepaket erreichbar sind. Nutzungsrechte für Fonts und Logos prüfen. Externe Ressourcen nur einsetzen, wenn Betrieb und Zielregime dies erlauben.
9. Den iXBRL-Bericht und die tatsächliche Viewer-Ausgabe visuell prüfen: Desktop, relevante kleinere Bildschirmgröße, Tabellenüberläufe und gegebenenfalls Druck.
10. Bei wiederholter Darstellung desselben Fakts und Vollfaktentabelle die daraus resultierenden XBRL-Fakten sowie eventuelle Duplikatregeln des Zielregimes testen.

### Betroffene Dateien

- `templates/report-base.xhtml`
- `templates/assets/report.css`
- `templates/assets/report.js`, falls funktional benötigt
- gegebenenfalls zusätzliche lizenzierte Dateien unter `templates/assets/`
- `mapping/report-layout-map.json`
- `src/main/java/org/esrs/pipeline/ixbrl/template/IxbrlTemplateRenderer.java`
- `src/main/java/org/esrs/pipeline/ixbrl/embedding/IxbrlEmbeddingService.java`
- gegebenenfalls Ausgabepaket-/Asset-Bereitstellung im Orchestrator
- `src/test/java/org/esrs/pipeline/ixbrl/template/TemplateDataConsistencyTest.java` und neue gezielte Renderer-/Embedding-Tests

### Abschlusskriterium

Das XHTML lässt sich als XML parsen; alle benötigten Inline-Fakten und Assets sind vorhanden; Sonderzeichen verändern die extrahierten Werte nicht; ein Designwechsel verändert keine fachlichen Fakten. Das Ergebnis ist visuell geprüft und mit dem erforderlichen Regelwerk validiert.

---

## 10. Umsetzungsphase F: Arelle, Viewer und Fehlerbehandlung

### Aufgaben

1. Arelle und, falls benötigt, das iXBRL-Viewer-Plugin in einer zur Zielplattform passenden Version bereitstellen. Externe Programme und deren Lizenzen/Betrieb nicht als Maven-Abhängigkeit missverstehen.
2. XML und iXBRL-XHTML tatsächlich validieren. Taxonomiepaket, Einstiegspunkt, Offline-/Netzwerkverhalten, Plugins und Disclosure-System für das Zielregelwerk konfigurieren.
3. Exit-Code, maschinenlesbare Validierungsergebnisse und Fehlermeldungen auswerten. Kein Erfolg, wenn der Prozess nicht gestartet werden konnte oder notwendige Prüfungsergebnisse fehlen.
4. Klare Statuswerte für nicht angefordert, nicht ausgeführt, bestanden und fehlgeschlagen verwenden. Bei notwendiger Validierung darf `SKIP_ARELLE=true` nicht zu einem freigabefähigen Ergebnis führen.
5. Viewer nur erzeugen, wenn er angefordert ist. Fehlender Viewer oder Fallback muss als Fehler ausgewiesen werden, wenn der Viewer verbindlich verlangt ist.
6. Externe Prozesse betriebssicher ausführen: Argumente getrennt übergeben, Ausgabe lesen, Timeout und Abbruch behandeln, Exit-Code und Diagnose erfassen. Verhindern, dass alte Dateien einen fehlgeschlagenen Lauf verdecken.
7. Pro Lauf eigene temporäre und finale Pfade nutzen. Prüfen, ob das erzeugte Paket nach Verschieben noch funktioniert und keine unbeabsichtigten lokalen Pfade bzw. sensiblen Daten enthält.
8. Validierungsberichte und verwendete Versionen für die vereinbarte Nachvollziehbarkeit aufbewahren. Loggen und Aufbewahrung mit den Datenschutz- und Betriebsvorgaben abstimmen.

### Betroffene Dateien

- `src/main/java/org/esrs/pipeline/validation/arelle/ArelleValidator.java`
- `src/main/java/org/esrs/pipeline/validation/arelle/ValidationReportParser.java`
- `src/main/java/org/esrs/pipeline/ixbrl/viewer/IxbrlViewerExporter.java`
- `src/main/java/org/esrs/pipeline/orchestration/ReportingPipelineOrchestrator.java`
- `src/main/java/org/esrs/pipeline/config/PipelineConfig.java`
- `src/main/resources/pipeline-defaults.properties`
- `scripts/run-strict-production-gate.ps1`
- CI-/Deployment-Konfiguration des Zielprojekts

### Abschlusskriterium

Ein erfolgreicher Produktionslauf enthält echte Validierungsnachweise für die vereinbarten Artefakte. Bei fehlendem Arelle, Timeout, Validierungsfehler oder erforderlichem, fehlgeschlagenem Viewer wird die Freigabe zuverlässig verhindert.

---

## 11. Teststrategie und konkrete Abnahmekriterien

### 11.1 Unit- und Komponentenprüfungen

| Bereich | Mindestfälle |
|---|---|
| Adapter | verschachtelte Werte, fehlender optionaler Wert, fehlendes Pflichtfeld, mehrere Listenwerte, leere Liste |
| Fakten | bekannte und unbekannte Mapping-Keys, Typfehler, Enumerationen, Nil nur bei Zulässigkeit |
| Zahlen | negative Werte, große Zahlen, Nachkommastellen, Null, keine unbeabsichtigte Rundung oder Locale-Abhängigkeit |
| Zeit | Instant und Duration, ungültiger Zeitraum, bei Anforderung Vergleichsperioden |
| Dimensionen | passende Auswahl, ungültige Achse/Member-Kombination, Mehrfachvorkommen desselben Felds |
| Units | gültige einfache und zusammengesetzte Einheit, unbekannte Einheit führt zu Fehler |
| Renderer | `&`, `<`, `>`, Anführungszeichen, Unicode, XML-ungültige Zeichen, kein unaufgelöster Pflichtplatzhalter |
| Assets | CSS und gegebenenfalls JS/Fonts nach Ausgabe am referenzierten Pfad vorhanden |
| Arelle | fehlendes Programm, nicht vorhandener Plugin, Exit-Fehler, fehlende Nachweise, Timeout |
| Ergebnisstatus | Übersprungene Validierung und Fallback niemals als validierter Viewer-Erfolg |

Bestehende Tests gezielt erweitern:

- `src/test/java/org/esrs/pipeline/xbrl/context/ContextBuilderTest.java`
- `src/test/java/org/esrs/pipeline/xbrl/fact/FactBuilderTest.java`
- `src/test/java/org/esrs/pipeline/xbrl/serializer/XbrlInstanceWriterTest.java`
- `src/test/java/org/esrs/pipeline/mapping/MappingRegistryTest.java`
- `src/test/java/org/esrs/pipeline/mapping/MappingScopeValidatorTest.java`
- `src/test/java/org/esrs/pipeline/ixbrl/template/TemplateDataConsistencyTest.java`
- `src/test/java/org/esrs/pipeline/validation/arelle/ArelleValidatorTest.java`
- `src/test/java/org/esrs/pipeline/validation/arelle/ValidationReportParserTest.java`
- `src/test/java/org/esrs/pipeline/orchestration/ReportingPipelineOrchestratorTest.java`
- Neue Adapter- und Embedding-Tests an den passenden Stellen des Zielprojekts.

### 11.2 End-to-End-Abnahme

1. Einen fachlich freigegebenen, datenschutzkonformen Testfall als Quellobjekt und als äquivalenten JSON-Fall bereitstellen.
2. Beide durch denselben fachlichen Kern ausführen. Semantisch vergleichen: Konzept-Namespace und -Name, Wert, Entity, Zeitraum, Dimensionen, Einheit und Präzision.
3. XML und XHTML mit einem XML-Parser auf Wohlgeformtheit prüfen. Für XHTML auf korrekte Namensräume und Referenzen achten.
4. XML und iXBRL mit Arelle unter dem vereinbarten Taxonomieprofil und Regelwerk validieren. Fehler, Warnungen und deren Behandlung dokumentieren.
5. Die aus iXBRL extrahierten Fakten mit der XBRL-Instanz **semantisch** vergleichen. Berücksichtigen, ob bewusst mehrfach dargestellte Fakten zulässige Duplikate ergeben; nicht auf Reihenfolge oder automatisch vergebene Kontext-IDs vergleichen.
6. Viewer, falls angefordert, tatsächlich erzeugen und öffnen. Testen, dass Fakten interaktiv vorhanden sind; bloße Existenz der HTML-Datei reicht nicht.
7. Berichtspaket an einen anderen Ort kopieren und dort erneut Referenzen/Assets sowie die vereinbarte Validierung prüfen.
8. Negativfälle durchspielen: falsche Taxonomie, fehlende Mapping-Datei, unbekannte Einheit, mehrfaches Feld, nicht erreichbares Arelle, defektes Template und fehlendes CSS.
9. Einen repräsentativen großen Bericht ausführen; Laufzeit, Speicher und Dateigröße messen und gegen vorher vereinbarte Zielwerte bewerten. Keine unbegründeten Leistungszusagen.

**Gesamtabnahme nur dann erfolgreich**, wenn die für den konkreten Auftrag vereinbarten Artefakte erzeugt, fachlich geprüft, tatsächlich validiert und die relevanten Tests bestanden sind. Ein lokaler Stub oder übersprungene Prüfung ist kein Ersatz.

---

## 12. Befehle und Prüfmodi im Ausgangsprojekt

Die folgenden Befehle setzen das Ausgangsprojekt als aktuelles Arbeitsverzeichnis voraus und müssen für das Zielprojekt gegebenenfalls angepasst werden.

### Schnelle, gezielte Tests

```powershell
mvn -B "-Dtest=FactBuilderTest,ContextBuilderTest,ReportingPipelineOrchestratorTest" test
```

Gezielt weitere Tests ergänzen, etwa für den Adapter, Renderer und das Mapping. Nach Änderungen an Build, Ressourcen oder mehreren Komponenten:

```powershell
mvn -B verify
```

`verify` führt die im Projekt konfigurierten Qualitätsprüfungen aus. Der erfolgreiche Maven-Lauf beweist nicht automatisch eine produktive Arelle-Validierung, wenn diese im konkreten Lauf deaktiviert ist.

### Arelle- und Viewer-Gate

Das Repository enthält ein PowerShell-Skript für den strikten Lauf:

```powershell
.\scripts\run-strict-production-gate.ps1 -ArelleVersion "2.48.1"
```

Vorher die tatsächliche Verfügbarkeit der erwarteten Arelle-Version und des kompatiblen Viewer-Plugins sowie die zum Zielregelwerk passende Konfiguration prüfen. Das Skript setzt Arelle-Validierung und Viewer voraus; wenn der Zielumfang keinen Viewer verlangt, ein entsprechend angepasstes, weiterhin striktes Validierungsgate vorsehen, statt die Validierung pauschal abzuschalten.

Die im Projekt vorhandenen Tests mit `skipArelle=true` sind für schnelle Regressionen nützlich, beweisen aber keine echte Arelle- oder Viewer-Integration.

---

## 13. Betrieb, Sicherheit und Wartbarkeit

- **Dateiisolierung:** pro Berichtslauf eindeutige Verzeichnisse; keine Kollision paralleler Aufträge; keine Verwendung alter Dateien als Erfolgssignal.
- **Fehler und Freigabe:** Fehlerkategorien für Eingabe, Mapping, Taxonomie, Rendering, Dateisystem, Arelle und Viewer. Fehlgeschlagene Läufe nicht veröffentlichen.
- **Ressourcen:** Ausgabepaket, Assets und Schemaauflösung in derselben Umgebung und nach Verlagerung prüfen. Unkontrollierte Netzwerkzugriffe vermeiden bzw. nach Betriebsvorgaben behandeln.
- **XML-Sicherheit:** XML-Parser sicher konfigurieren; bei nicht vertrauenswürdigen Eingaben externe Entitäten und unnötige externe DTD-Auflösung unterbinden. Die erforderliche Taxonomieauflösung getrennt und kontrolliert konfigurieren.
- **HTML-Sicherheit:** dynamische Werte kontextgerecht escapen; ungeprüfte Skripte und fremdes HTML nicht in Berichte einbetten.
- **Datenschutz:** keine realen Berichtsdaten oder Geheimnisse in Testfixtures, Fehlermeldungen oder öffentlich zugänglichen Logs ablegen.
- **Abhängigkeiten:** Versionen und Lizenzen für Java-Bibliotheken, Arelle, Plugin, Fonts und andere Assets prüfen.
- **Versionen:** Taxonomie, Mapping, Template, Generator, Arelle und Plugin nachvollziehbar zusammen dokumentieren.
- **Wartung:** Änderungen an Taxonomie oder Quellobjekt durch Mapping- und Regressionstests absichern; fachliche Freigabe einholen.

---

## 14. Definition of Done

Die Aufgabe ist erst abgeschlossen, wenn:

- [ ] Zielprojekt, Datenobjekt, Berichtsumfang, Taxonomieprofil und Ausgabeumfang sind geklärt.
- [ ] Das Java-Fachobjekt wird explizit und ohne stillen Informationsverlust in das Berichtsmodell übersetzt.
- [ ] Bestehender JSON-Workflow bleibt funktionsfähig oder eine abgestimmte Migration ist umgesetzt.
- [ ] Notwendige Taxonomie-, Mapping-, Template- und Asset-Dateien sind versioniert und zuverlässig erreichbar.
- [ ] XML und iXBRL werden aus demselben fachlichen Datenbestand erzeugt; Fakten und Kontexte stimmen semantisch überein.
- [ ] Wiederholte Felder, Dimensionen, Perioden und fehlende Werte sind entsprechend dem vereinbarten Umfang korrekt behandelt.
- [ ] Unbekannte Einheiten und unzulässige Werte führen zu nachvollziehbaren Fehlern.
- [ ] Layout und Fonts entsprechen den Vorgaben; alle benötigten Assets funktionieren nach Paketverlagerung.
- [ ] Dynamische Inhalte werden sicher und XML-konform ausgegeben.
- [ ] Für den Produktivfall laufen die notwendigen Arelle-Prüfungen tatsächlich und erfolgreich.
- [ ] Ein gegebenenfalls angeforderter interaktiver Viewer funktioniert; ein Stub/Fallback zählt nicht als Erfolg.
- [ ] Gezielt relevante Tests und das vereinbarte Integrations-/Qualitätsgate bestehen.
- [ ] Nicht unterstützte fachliche Fälle, verbleibende Risiken und offene Entscheidungen sind transparent dokumentiert.
- [ ] Fachlich zuständige Personen haben Mapping, Berichtsinhalte und Zielregelwerk geprüft bzw. freigegeben.

---

## 15. Erwartete Abschlussmeldung der Coding-KI

Nach der Implementierung kurz und konkret berichten:

1. Welche Funktionen tatsächlich umgesetzt wurden.
2. Welche Dateien im Quell- und Zielprojekt geändert oder neu erstellt wurden.
3. Welche Befehle ausgeführt wurden und ob sie erfolgreich waren.
4. Ob Arelle und der Viewer tatsächlich ausgeführt oder lediglich simuliert/übersprungen wurden.
5. Welches Taxonomieprofil und welcher Einstiegspunkt geprüft wurden.
6. Welche offenen Punkte, Einschränkungen oder nötigen Fachfreigaben verbleiben.

Keine Behauptung einer abgeschlossenen Integration oder regulatorischen Konformität ohne entsprechende Nachweise.
