# Spezifikationspakete

Jede XBRL-Spezifikation wird als eigenstaendiges Paket in einem Unterverzeichnis gespeichert:

```text
specifications/<paketname>/
  META-INF/taxonomyPackage.xml
  META-INF/catalog.xml
  xbrl.efrag.org/taxonomy/.../<datum>/
```

Die kanonischen Paketdateien sowie Paket-README und Reproduktionsskripte bleiben versioniert. Grosse lokal erzeugte Referenzdownloads unter `downloads/` und `downloads-txt/` sowie Vergleichsordner mit dem Suffix `_bug/` werden von Git ignoriert; sie lassen sich bei Bedarf reproduzieren und sollen nicht in Pushes landen.

Fuer eine neue Spezifikation sind zusaetzlich erforderlich:

1. ein versionsbezogenes Mapping unter `mapping/map-esrs-<datum>.json`,
2. ein passender Mapping-Scope und gegebenenfalls eigene Testdaten,
3. ein Output-Verzeichnis `output/<datum>/`,
4. eine Matrixzeile im Job `taxonomy-validation` der CI,
5. eine Dokumentation von Entry Point, Namespace, Publikationsdatum und Formula-Verfuegbarkeit.

Validierung eines beliebigen Pakets:

```powershell
./scripts/validate-taxonomy.ps1 `
  -TaxonomyRoot "specifications/<paketname>" `
  -EntryPoint "specifications/<paketname>/<pfad-zum-entry-point.xsd>" `
  -ArelleVersion "2.48.1"
```

`ARELLE_VERSION` waehlt lokal eine gebuendelte Version. `ARELLE_CMD` kann einen expliziten Pfad angeben. Die Taxonomievalidierung prueft vor dem Lauf, dass die gestartete Arelle-Version der erwarteten Version entspricht.
