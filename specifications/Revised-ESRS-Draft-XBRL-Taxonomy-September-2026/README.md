# Technische Analyse der Revised ESRS Draft XBRL Taxonomy

Stand der Analyse: 10.12.2026 (erneuter Lauf mit dem Paket-Build vom 18.09.2026)
Einstiegspunkt: [`xbrl.efrag.org/taxonomy/esrs/2026-08-30/esrs.xsd`](xbrl.efrag.org/taxonomy/esrs/2026-08-30/esrs.xsd)

Arelle 2.48.1 validiert den Einstiegspunkt erfolgreich. Die reproduzierbare Projektvalidierung erfolgt über `scripts/validate-taxonomy.ps1` mit expliziter Paket- und Entry-Point-Angabe.

## Kurzfazit

Das lokale Paket ist eine statische XBRL-Taxonomie mit einem zentralen Konzeptschema, fünf direkt eingebundenen Linkbases und einem OASIS-XML-Catalog. Die Taxonomie ist deutlich größer als die sechs Dateien im Einstiegspfad vermuten lassen: Über die neun Imports des Hauptschemas, deren Imports, Linkbase-Referenzen, NACE, die internationale Ländercodeliste und fachliche Referenzseiten wurden rekursiv 313 externe Ressourcen adressiert.

Die statische Integritätsprüfung der lokalen XBRL-Beziehungen findet keine ungelösten ESRS-Fragmentziele und keine unbekannten `from`-/`to`-Labels. Gegenüber der separat aufbewahrten fehlerhaften Paketfassung unterscheiden sich inhaltlich nur `taxonomyPackage.xml` (Build-/Veröffentlichungsdatum) und die `schemaLocation` in `esrs-reference.xml`; die übrigen sechs Paketdateien sind nach Normalisierung der Zeilenenden gleich. Die Konzept- und Linkbase-Kennzahlen bleiben daher unverändert.

Der Resolver hat 305 von 313 externen Original-URLs geladen. Acht Original-URLs bleiben direkt unerreichbar; für alle acht liegen offizielle Ersatzfassungen im Downloadbestand. Sieben EU-Rechtsakte wurden aus dem EU Publications Office CELLAR geladen, und für den veralteten EFRAG-Datenschutz-Link wurde die aktuelle offizielle [Privacy Policy](https://www.efrag.org/en/privacy-policy) gespeichert. Eine der sieben Rechtsquellen war auf Türkisch angefragt; CELLAR stellte dafür nur die englische Fassung bereit. Originalstatus und Ersatz-URL sind getrennt dokumentiert.

## Erzeugte Ergebnisse

| Ergebnis | Zweck |
|---|---|
| [`downloads/`](downloads/) | Downloadbestand einschließlich lokaler Kopien, Analysemanifeste und offizieller Ersatzfassungen |
| [`downloads/manifest.csv`](downloads/manifest.csv) | Vollständige Liste jeder eindeutigen Ressource, Status, Zielpfad, Größe, SHA-256 und Fehler |
| [`downloads/fallback-sources.csv`](downloads/fallback-sources.csv) | Zuordnung der acht nicht direkt erreichbaren Original-URLs zu offiziellen Ersatzfassungen |
| [`downloads/fallbacks/`](downloads/fallbacks/) | Sieben EU-Rechtsakte aus CELLAR und die aktuelle EFRAG-Datenschutzerklärung |
| [`downloads/reference-edges.csv`](downloads/reference-edges.csv) | Alle 10.977 eindeutigen Referenzkanten mit Quelle, Rohwert und aufgelöstem Ziel |
| [`downloads/technical-analysis.json`](downloads/technical-analysis.json) | Maschinenlesbare technische Gesamtanalyse |
| [`downloads/integrity-findings.csv`](downloads/integrity-findings.csv) | Prüffeststellungen zu ungelösten Locator- und Arc-Zielen |
| [`downloads-txt/`](downloads-txt/) | Getrennte Kopie des Downloadbestands; jede Datei endet auf `.txt` |
| [`downloads-txt/copied-files.csv.txt`](downloads-txt/copied-files.csv.txt) | Zuordnung der in der Kopie erhaltenen Dateien |
| [`downloads-txt/removed-duplicates.csv.txt`](downloads-txt/removed-duplicates.csv.txt) | Entfernte, bytegleiche Duplikate und jeweilige Referenzdatei |
| [`resolve-taxonomy-references.ps1`](resolve-taxonomy-references.ps1) | Reproduzierbarer rekursiver Referenzresolver |
| [`analyze-taxonomy.ps1`](analyze-taxonomy.ps1) | Reproduzierbare strukturelle Taxonomieanalyse |
| [`create-downloads-txt-copy.ps1`](create-downloads-txt-copy.ps1) | Erstellung und Deduplizierung von `downloads-txt` |

## Dateistruktur des Pakets

Das lokale Paket enthält acht XML/XSD-Dateien mit zusammen 3.090.268 Byte:

```text
META-INF/
  catalog.xml
  taxonomyPackage.xml
xbrl.efrag.org/taxonomy/esrs/2026-08-30/
  esrs.xsd
  label-en.xml
  esrs-reference.xml
  esrs-presentation.xml
  esrs-definition.xml
  esrs-calculation.xml
```

Die Paketmetadaten deklarieren:

- Bezeichner: `https://xbrl.efrag.org/taxonomy/esrs/2026-08-30/build/2026-09-18`
- Version: `2026-08-30`
- Veröffentlichungsdatum: `2026-09-18`
- aktiven Einstiegspunkt `esrs.xsd`
- einen auskommentierten, nicht vorhandenen `esrs-core.xsd`-Einstieg
- EFRAG als Herausgeber

`catalog.xml` enthält eine OASIS-XML-Catalog-Umleitung von
`https://xbrl.efrag.org/taxonomy/esrs/2026-08-30/` auf die lokale Verzeichnisstruktur. Dadurch kann ein XBRL-Prozessor externe ESRS-URIs ohne ständigen Netzwerkzugriff auf lokale Dateien abbilden.

## Rekursive Auflösung

Aufgelöst wurden unter anderem folgende Referenzarten:

- `xs:import`, `xs:include` und `xs:redefine` über `schemaLocation`
- Paare aus `xsi:schemaLocation`
- `xlink:href` einschließlich XPointer-Fragmenten
- Paket-`href`-Attribute
- XML-Catalog- und DTD-Verweise
- URL-Inhalte in XBRL-Referenzelementen wie `ref:URI`
- relative Referenzen, absolut aufgelöst gegen ihre jeweilige Quelldatei
- rekursive Imports und Linkbase-Verweise in heruntergeladenen XSD/XML-Dateien

Nicht als Dokumentreferenzen behandelt wurden reine Bezeichner wie:

- XML-Namespace-URIs
- `roleURI`
- `arcroleURI`
- XBRL-Linkrollen als bloße Identifikatoren

Wenn derselbe Bezeichner allerdings zugleich in einem tatsächlichen `href` oder einer `schemaLocation` vorkam, wurde er als Dokument heruntergeladen. Namespace- und Rollen-Identifikatoren werden somit nicht fälschlich als beliebige Webseiten gecrawlt.

### Umfang

- 321 eindeutige Ressourcen
- 313 externe Ressourcen
- 8 lokale Paketressourcen
- 10.977 eindeutige Referenzkanten
- 34 externe XML-Dokumente, die wiederum weitere Referenzen enthalten
- 25 heruntergeladene oder adressierte Schema-Dokumente insgesamt
- 329.844.463 Byte erfolgreich geladene externe Antworten der Original-URLs
- 19.490.508 Byte offizielle Ersatzfassungen für die acht nicht direkt erreichbaren Original-URLs

## Direkte Abhängigkeiten von `esrs.xsd`

Das Hauptschema importiert neun Schemata:

1. `http://www.xbrl.org/2003/xbrl-instance-2003-12-31.xsd`
2. `http://www.xbrl.org/2003/xbrl-linkbase-2003-12-31.xsd`
3. `http://www.xbrl.org/2003/xlink-2003-12-31.xsd`
4. `http://www.xbrl.org/2005/xbrldt-2005.xsd`
5. `https://www.xbrl.org/2020/extensible-enumerations-2.0.xsd`
6. `https://www.xbrl.org/dtr/type/2024-01-31/types.xsd`
7. `https://www.xbrl.org/taxonomy/int/country/current/elts.xsd`
8. `https://www.xbrl.org/taxonomy/int/country/current/entry-en.xsd`
9. `https://xbrl.efrag.org/taxonomy/nace/2026-05-01/nace-codes.xsd`

Direkt werden außerdem fünf lokale Linkbases referenziert:

- `label-en.xml`
- `esrs-reference.xml`
- `esrs-presentation.xml`
- `esrs-calculation.xml`
- `esrs-definition.xml`

## Rekursiv gefundene Schemakette

Neben den neun direkten Imports wurden unter anderem folgende Standards und wiederverwendeten Taxonomie-Schemata gefunden:

- W3C XML Attribute Schema `xml.xsd`
- XBRL 2.1 Instance-, Linkbase-, XL- und XLink-Schemata
- Dimensions-Schema `xbrldt-2005.xsd`
- Referenzschema `ref-2006-02-27.xsd`
- Generic-Link- und Generic-Label-Schemata
- XBRL Taxonomy Package Schema
- LRR-Rollen und -Property-Schemata
- Extensible Enumerations 2.0
- Calculation 1.1
- DTR-Typen in den Versionen 2020, 2022 und 2024
- Country-Code-/Label-/Property-Schemata
- NACE 2026-Schema mit Definition-, Label- und Referenz-Linkbases
- die online veröffentlichten ESRS-Hauptdateien und Linkbases

Die vollständige URL- und Speicherpfadzuordnung steht in [`downloads/manifest.csv`](downloads/manifest.csv); dort ist auch jede rekursiv gefundene XML-/XSD-Datei einzeln auffindbar.

## Konzeptmodell

`esrs.xsd` definiert 1.058 Konzepte:

| Kennzahl | Wert |
|---|---:|
| nicht abstrakte Konzepte | 447 |
| abstrakte Konzepte | 611 |
| `nillable="true"` | 1.056 |
| Enumerationskonzepte | 25 |
| Rollentypen | 103 |
| Dauer-Kontexte (`duration`) | 1.048 |
| Zeitpunkt-Kontexte (`instant`) | 7 |
| Konzepte ohne Periodentyp | 3 |

Substitution Groups:

| Typ | Anzahl |
|---|---:|
| `xbrli:item` | 950 |
| `xbrldt:hypercubeItem` | 60 |
| `xbrldt:dimensionItem` | 45 |
| `link:part` | 2 |
| ohne Substitution Group | 1 |

Die häufigsten Datentypen sind:

- 376 × `dtr-types:domainItemType`
- 253 × `xbrli:stringItemType`
- 206 × `dtr-types:textBlockItemType`
- 40 × `dtr-types:percentItemType`
- 37 × `xbrli:booleanItemType`
- 23 × `xbrli:integerItemType`
- 21 × `xbrli:monetaryItemType`
- 20 × `dtr-types:massItemType`
- 17 × `dtr-types:ghgEmissionsItemType`
- 17 × `xbrli:decimalItemType`

Technisch ist die Taxonomie damit stark auf Domains, Textblöcke, Dimensionsmodelle und ESRS-spezifische Enumerationselemente ausgerichtet.

## Linkbase-Analyse

| Linkbase | Locator-Vorkommen | eindeutige ESRS-Ziele | Ressourcen | Arcs | Extended Links |
|---|---:|---:|---:|---:|---:|
| `label-en.xml` | 1.055 | 1.055 | 1.055 | 1.055 | 1 |
| `esrs-reference.xml` | 429 | 429 | 579 | 579 | 1 |
| `esrs-presentation.xml` | 836 | 780 | 0 | 781 | 71 |
| `esrs-definition.xml` | 1.511 | 1.044 | 0 | 1.435 | 60 |
| `esrs-calculation.xml` | 12 | 12 | 0 | 9 | 2 |

### Labels

1.055 der 1.058 Schemaelement-IDs besitzen einen englischen Label-Locator. Die drei Elemente ohne Standardlabel sind:

- `esrs_ConditionalityOrAlternativePresentation`
- `esrs_DatapointId`
- `esrs_TYP`

Dabei handelt es sich um technische Schema-/Part-Elemente, nicht um drei offensichtlich vergessene betriebliche Berichtskonzepte.

### Referenzen

429 Konzepte werden durch die Referenz-Linkbase adressiert. 579 Referenzressourcen und 579 Concept-to-Reference-Arcs erzeugen teilweise mehrere Norm- oder Wissenshub-Verweise für dasselbe Konzept.

### Präsentation

Die Präsentations-Linkbase umfasst 71 Extended Links und 781 Parent-Child-Beziehungen. Sie bildet somit 71 aktive ESRS-Rollen beziehungsweise Berichtsabschnitte als Präsentationshierarchie ab.

### Definition und Dimensionen

Die Definition-Linkbase enthält 60 Extended Links und 1.435 Dimensions-Arcs:

- 1.243 `domain-member`
- 83 `hypercube-dimension`
- 60 `all`
- 29 `dimension-domain`
- 20 `dimension-default`

Das Größenverhältnis zeigt, dass die Taxonomie stark dimensionsbasiert modelliert ist. Wiederholte Locator-Labels pro Datei sind in Definition-/Präsentationsstrukturen zu erwarten, da dieselben Konzepte in mehreren Extended Links erneut auftreten können.

### Berechnungen

Die Berechnungs-Linkbase enthält nur zwei Extended Links und neun `summation-item`-Arcs nach Calculation 1.1. Sie bildet insbesondere:

- die Aufteilung des Gesamtenergieverbrauchs in erneuerbare, nukleare und fossile Quellen
- Arbeitnehmerzahlen nach Beschäftigungsart
- Vergleichswerte zum Periodenende und Periodendurchschnitt

Die geringe Zahl der Berechnungen bedeutet nicht, dass nur wenige Konzepte prüfbar sind; der größte Teil der ESRS-Taxonomie ist narrativ, dimensional oder durch andere XBRL-Regeln validierbar.

## Integritätsbefunde

- 0 ESRS-Locator-Fragmente zeigen auf unbekannte IDs.
- 0 Arc-Endpunkte zeigen auf unbekannte Locator-/Resource-Labels.
- 0 doppelte Konzept-IDs im ESRS-Hauptschema.
- Alle erfolgreich geladenen rekursiven XSDs waren XML-wohlgeformt.

Das ist eine syntaktische und referenzielle statische Prüfung. Eine vollständige XBRL-Validierung mit Arelle oder einem vergleichbaren DTS-Prozessor wurde nicht behauptet; insbesondere Assertions, Formelregeln, Semantik des Presentation-/Definition-Netzwerks und Calculation-Validierungen hängen vom vollständigen XBRL-Prozessor ab.

## Externe Quellen

Verteilung der 313 externen URLs:

| Host | Anzahl |
|---|---:|
| `knowledgehub.efrag.org` | 266 |
| `www.xbrl.org` | 26 |
| `xbrl.efrag.org` | 10 |
| `eur-lex.europa.eu` | 7 |
| `www.efrag.org` | 2 |
| `www.iso.org` | 1 |
| `www.w3.org` | 1 |

### Warum mehrere Dateien gleich aussehen

Die Knowledge-Hub-Seiten wie `.../delegated-act/9/a.html` und `.../delegated-act/9/b.html` sind servergerenderte Angular-/HTML-Dokumente mit derselben umfangreichen Anwendungshülle, Navigation, CSS-, SVG- und Übersetzungsdaten. Deshalb wirken sie bei einem schnellen Textvergleich sehr ähnlich.

Sie sind jedoch nicht bytegleich. Beispielsweise haben die untersuchten ESRS-2-Seiten unterschiedliche:

- Seitentitel wie `9. (a)` und `9. (b)`
- kanonische URLs
- fachliche Beschreibungstexte
- HTML-Metadaten
- Abschnittsinhalte

SHA-256 und Bytegröße stehen für jede URL im Manifest. Echte inhaltliche Duplikate wurden deshalb ausschließlich über identische Datei-Hashes bestimmt und nicht anhand der optischen Ähnlichkeit.

### Zahlen und fehlende Dateierweiterungen

Die URL-Segmente `9`, `9/a` oder `9/b` sind Teile der Original-URL und keine zufällig vergebenen Dateinamen. Die finale Ablage erhält deshalb:

- `9.html` für einen Endpunkt ohne Dateierweiterung
- `9/a.html` für den Unterabschnitt `a`
- `9/b.html` für den Unterabschnitt `b`
- den Originalnamen für Schemata, z. B. `xlink-2003-12-31.xsd`

Diese Regel vermeidet Kollisionen, bei denen eine Ressource gleichzeitig als Endpunkt (`9`) und als Verzeichnis für Unterseiten (`9/a`) existiert. Die frühere generische Zielbenennung wurde vollständig durch diese sprechenden Namen ersetzt.

## Nicht direkt erreichbare Original-URLs und Ersatzfassungen

Im direkten Abruf scheiterten acht Original-URLs: sieben EUR-Lex-Adressen und `https://www.efrag.org/About/PrivacyPolicy` (HTTP 404). Die Originalstatus und Fehlermeldungen bleiben in [`downloads/manifest.csv`](downloads/manifest.csv) erhalten.

Für alle acht Quellen wurde eine offizielle Ersatzfassung geladen und in [`downloads/fallback-sources.csv`](downloads/fallback-sources.csv) mit CELEX-/Original-URL, tatsächlicher Bezugs-URL, Dateityp, Größe und SHA-256 dokumentiert:

- Sieben EU-Rechtsakte wurden als XHTML aus dem EU Publications Office CELLAR bezogen. Für `32022R1288` war die verlinkte türkische Ausgabe nicht verfügbar; gespeichert ist die englische Fassung desselben Rechtsakts.
- Der veraltete EFRAG-Link wurde durch die aktuelle offizielle [EFRAG Privacy Policy](https://www.efrag.org/en/privacy-policy) ersetzt.

Damit sind die referenzierten Inhalte lokal verfügbar; bei der EFRAG-Seite und der türkischen EUR-Lex-URL handelt es sich ausdrücklich um aktuelle beziehungsweise sprachliche Ersatzfassungen, nicht um den exakten Inhalt der ursprünglichen URL. Diese externen Abruffehler ändern die statischen Integritätsbefunde des lokalen Taxonomiepakets nicht.

## TXT-Kopie und Duplikate

Die getrennte Kopie [`downloads-txt/`](downloads-txt/) wurde aus 327 Dateien des Downloadordners erzeugt. Für jede erhaltene Quelldatei wurde die relative Ordnerstruktur beibehalten und die Endung `.txt` angehängt, also beispielsweise:

```text
downloads/web/www.xbrl.org/http/2003/xlink-2003-12-31.xsd
    -> downloads-txt/web/www.xbrl.org/http/2003/xlink-2003-12-31.xsd.txt
```

Ergebnis:

- 321 einzigartige Dateien in der TXT-Kopie
- 6 byteidentische Duplikate entfernt
- 6 Duplikatgruppen
- ursprünglicher [`downloads/`](downloads/) unverändert erhalten

Entfernt wurden sechs identische Online-ESRS-Kopien, deren Inhalte bytegleich mit den bereits lokal vorhandenen Hauptdateien waren.

Je eine repräsentative Kopie jeder Gruppe bleibt erhalten, die Zuordnung aller entfernten Pfade steht in [`downloads-txt/removed-duplicates.csv.txt`](downloads-txt/removed-duplicates.csv.txt). In der ursprünglichen Arbeitskopie bleibt jede URL mit Inhalt separat nachvollziehbar; die Deduplizierung gilt nur für `downloads-txt`.

## Technische Risiken und Empfehlungen

1. **Netzwerkabhängigkeit:** Fachliche Referenzen und Standardschemata sind nicht im Originalpaket vorhanden; ohne Cache oder XML-Catalog benötigt ein Prozessor Internetzugriff.
2. **Mutables `current`:** Die Country- und Entry-Schemata verwenden `/current/`, wodurch sich eine erneut geladene DTS über die Zeit ändern kann. Für reproduzierbare Validierung sollte auf eine datierte Version gepinnt werden.
3. **Alte und neue XBRL-Versionen gemischt:** Das Paket nutzt unter anderem XBRL 2.1, Calculation 1.1 und DTR 2024 gemeinsam; ein Validator muss diese Erweiterungen unterstützen.
4. **Sehr große Referenz-HTMLs:** 266 Knowledge-Hub-Seiten erzeugen den Hauptteil des Downloadvolumens. Ein Reporting-Prozess sollte diese als fachliche Referenzen behandeln, nicht als ausführbare Taxonomieabhängigkeiten.
5. **Abgebrochene oder blockierte Quellen:** Acht Original-URLs waren nicht direkt abrufbar. Die zugehörigen offiziellen Ersatzfassungen und ihre abweichende URL beziehungsweise Sprache sind separat dokumentiert.
6. **`esrs-core.xsd` fehlt:** Der alternative Package-Einstieg ist auskommentiert und die Datei ist nicht vorhanden. Eine Erzeugung der Core-Variante ist daher nicht aus diesem Paket allein ableitbar.
7. **Deduplizierung nur per Hash:** Bytegleiche HTML-Seiten wurden entfernt. Semantisch ähnliche, aber nicht bytegleiche Seiten bleiben bewusst als einzelne Referenzen bestehen.

## Reproduktion

```powershell
.\resolve-taxonomy-references.ps1
.\analyze-taxonomy.ps1
.\create-downloads-txt-copy.ps1
```

Ein zweiter Resolver-Lauf verwendet vorhandene, nicht leere Downloads als Cache und lädt nur neue beziehungsweise fehlende Ressourcen. Der TXT-Ordner wird bei jedem Aufruf vollständig neu aus `downloads` aufgebaut.
