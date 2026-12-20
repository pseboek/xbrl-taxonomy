# XHTML- und iXBRL-Struktur des Projekt-Templates

Stand: 2026-12-20

Dieses Dokument beschreibt die im Repository tatsächlich vorhandene XHTML-/iXBRL-Basis:

- `templates/report-base.xhtml`
- `src/main/java/.../ixbrl/template/`
- `src/main/java/.../ixbrl/embedding/`
- erzeugte Datei `output/<datum>/report-ixbrl.xhtml`

Es behauptet keinen Vergleich separater ESRS2-, E-, S- oder G-XHTML-Dateien. Solche
Themenberichte sind nicht als versionierte XHTML-Dateien im Repository hinterlegt.

## 1. Zwei XHTML-Zustände

### Vorlage

`templates/report-base.xhtml` ist die lesbare Berichtsvorlage. Sie enthält:

- XHTML-Root und UTF-8-Metadaten,
- Tabellen und Präsentationsbereiche,
- globale Platzhalter wie `{{entityName}}`,
- Fact-Platzhalter wie `{{fact:fieldName}}`,
- den dynamischen Platzhalter `{{facts:all}}`,
- Links auf die versionierten CSS- und JavaScript-Assets.

### Erzeugtes iXBRL

`report-ixbrl.xhtml` entsteht, indem die Vorlage gerendert und anschließend die
Taxonomiefacts eingebettet werden. Dabei werden Platzhalter durch `ix:nonFraction` oder
`ix:nonNumeric` ersetzt oder durch die dynamische Faktentabelle ergänzt.

## 2. Gemeinsame technische Schichten

```text
XHTML-Darstellung
  + Inline-XBRL-Facts (ix:*)
  + versteckte XBRL-Ressourcen (ix:resources)
  + Kontexte (xbrli:context)
  + Einheiten (xbrli:unit)
  + Taxonomie- und Profilbezug
```

### XHTML-Darstellung

Die Darstellung nutzt reguläre XHTML-Elemente wie `div`, `p`, `table`, `tr`, `td` und
`span`. Diese Elemente tragen keine XBRL-Fachbedeutung; die Fakten werden durch die
Inline-XBRL-Tags identifiziert.

### Inline-XBRL-Facts

- `ix:nonFraction`: numerische Konzepte,
- `ix:nonNumeric`: Text-, Boolean-, Date- und Enumeration-Konzepte,
- `ix:continuation`: bei mehrteiliger textlicher Darstellung,
- `ix:hidden`: technisch eingebettete, nicht sichtbar platzierte Inhalte.

Die tatsächliche Tag-Klasse ergibt sich aus Mapping, Konzepttyp und Fact-Modell. Sie darf
nicht aus dem Themenbereich E, S oder G geraten werden.

### XBRL-Ressourcen

Der Einbettungsservice ergänzt unter anderem:

- `link:schemaRef`,
- `xbrli:context`-Elemente mit Entity, Periode und gegebenenfalls Dimensionen,
- `xbrli:unit`-Elemente bei numerischen Fakten.

## 3. Wichtige Namespaces

Der konkrete Satz hängt vom Profil und den verwendeten Fakten ab. Typische Präfixe sind:

- `ix`: Inline XBRL,
- `xbrli`: XBRL-Instanzmodell,
- `xbrldi`: Dimensionen im Context,
- `link`: Linkbase-/Schema-Namespace,
- `xlink`: XLink-Attribute,
- `esrs`: profilabhängiger ESRS-Namespace,
- `iso4217`: Währungseinheiten,
- `utr`: optionale Unit-Type-Registry-Verwendung.

Das Präfix `country` ist kein fester Teil jedes Reports. Es tritt nur auf, wenn eine
verwendete Dimension oder Instanzstruktur es benötigt. Parser müssen deshalb nach
Namespace-URI beziehungsweise `QName` arbeiten und nicht nach fest verdrahteten Präfixen.

## 4. Fact-Attribute

Typische Attribute sind:

- `name`: QName des Taxonomiekonzepts,
- `contextRef`: Bezug auf den berechneten Context,
- `unitRef`: nur bei Fakttypen mit Einheit,
- `decimals` oder `precision`: Genauigkeit numerischer Facts,
- `scale`: optionale Transformation numerischer Darstellung,
- `format`: iXBRL-Transformation eines sichtbaren Werts,
- `escape`: Behandlung eingebetteten Markups bei textlichen Facts,
- `xml:lang`: Sprache textlicher Inhalte.

Der Generator schreibt diese Attribute aus Fact- und Mappingdaten. Eine Anlage nach
Thema allein ist nicht ausreichend.

## 5. Kontext und Dimensionen

Der Context enthält:

- Entity-Scheme und Entity-Identifier,
- `instant` oder `startDate`/`endDate`,
- optional `scenario`,
- optionale explizite oder typisierte Dimensionsangaben.

`contextRef` verbindet den sichtbaren oder versteckten Fact mit diesem Kontext. Gleiche
Kontexte werden durch den Context-Builder dedupliziert.

## 6. Template-Konsistenz

Die folgenden Dateien müssen zusammenpassen:

1. `src/main/resources/testdata/fictive-esrs-input.json` oder das aktive Draft-Input,
2. aktives Profil-Mapping,
3. `mapping/report-layout-map.json`,
4. Platzhalter in `templates/report-base.xhtml`,
5. Mapping-Scope des Profils.

`TemplateDataConsistencyTest` und die Mapping-/Scope-Validierung prüfen diese Kette.
Nach der Erzeugung dürfen keine unverarbeiteten `{{fact:...}}`-Marker in
`report-ixbrl.xhtml` verbleiben.

## 7. Viewer-Ausgabe

Aus dem erzeugten iXBRL-XHTML erstellt `IxbrlViewerExporter` die interaktive
`report-interaktiv.html`. Der Viewer-Aufruf verwendet:

```text
--plugins <iXBRLViewerPlugin>
--file <report-ixbrl.xhtml>
--save-viewer <report-interaktiv.html>
```

Ein erfolgreicher Export muss Viewer-JSON enthalten und darf bei vorhandenen Inline-Facts
keine leere Fact-Sammlung liefern. Im Strict-Modus ist ein Fallback ein Fehler; im
lokalen nicht-strikten Lauf darf ein gekennzeichneter Fallback erzeugt werden.

## 8. Parser-Hinweise

- Präfixe nicht fest annehmen; Namespace-URIs und QNames verwenden.
- Nicht erwartete XHTML-Elemente nicht als Ende der Faktensuche behandeln.
- Inline-Fakten können sichtbar oder in `ix:hidden` liegen.
- Continuations und Escape-Verhalten beachten.
- Contexts, Units und Facts über ihre Referenzen zusammenführen.
- Die in der aktuellen Pipeline erzeugte Datei statt hypothetischer Themen-XHTMLs als Referenz verwenden.

## 9. Verifikation

Die aktuelle Struktur wird durch diese Wege abgesichert:

- `TemplateDataConsistencyTest`,
- `ReportingPipelineOrchestratorTest`,
- Arelle-Validierung der XBRL- und iXBRL-Dateien,
- Viewer-Erzeugung und Nutzbarkeitsprüfung,
- strikte CI-Läufe für Set 1 und Revised Draft.

## 10. Grenzen

Das Template ist ein technischer Referenzbericht mit fiktiven bzw. projektdefinierten
Eingabedaten. Es belegt weder vollständige CSRD-/ESRS-Abdeckung noch die regulatorische
Eignung für eine konkrete Berichtsabgabe.
