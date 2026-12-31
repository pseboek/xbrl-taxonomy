**Ja, die bestehende GitHub Action lässt sich vollständig in eine Jenkins-Pipeline überführen.** Das Projekt ist dafür bereits sehr gut vorbereitet, weil ein Großteil der eigentlichen Build-, Test- und Validierungslogik unabhängig von GitHub Actions in Java, Maven, Python und PowerShell implementiert ist.

Ich würde sogar einen Schritt weitergehen und das Projekt so aufstellen, dass es **weitgehend unabhängig von der eingesetzten CI/CD-Plattform** betrieben werden kann.

Damit könnte dasselbe Projekt beispielsweise privat mit GitHub Actions und im Unternehmen mit Jenkins betrieben werden, ohne die eigentliche Verarbeitungslogik doppelt pflegen zu müssen.

---

# 1. Analyse der bestehenden GitHub Action

Ich habe mir die aktuelle [ci-xbrl-ixbrl-java.yml](../.github/workflows/ci-xbrl-ixbrl-java.yml) angesehen.

Sie enthält acht Jobs mit unterschiedlichen Aufgaben.

| GitHub-Actions-Job | Aufgabe | Jenkins-kompatibel |
|---|---|---|
| `assurance-tests` | Dokumentation, Schemas, Python-Tests, Assurance | ✅ |
| `offline-views` | HTML-Visualisierungen, Chromium, visuelle Regressionstests | ✅ |
| `python-coverage` | Zusammenführung und Prüfung der Python-Testabdeckung | ✅ |
| `taxonomy-validation` | Validierung der beiden EFRAG-Taxonomien | ✅ |
| `local-fast-path` | Java-Tests, Mutationstests und Beispielberichte | ✅ |
| `pipeline-benchmark` | Performance- und Ressourcenprüfungen | ✅ |
| `strict-arelle-gate` | Vollständige Berichtserzeugung und Arelle-Validierung | ✅ |
| `quality-dashboard` | Zusammenfassung der Qualitätsergebnisse | ✅ |

**Alle acht Jobs können grundsätzlich in Jenkins abgebildet werden.**

Auch folgende Funktionen müssen dabei nicht verloren gehen:

- Parallele Ausführung
- Automatische Builds bei Git-Änderungen
- Pull-Request-Prüfungen
- Manuelle Ausführung
- Testberichte
- Coverage-Auswertungen
- Mutationstests
- Performance-Benchmarks
- Browser-Tests
- Screenshot-Vergleiche
- Veröffentlichung von Build-Artefakten
- Quality Gates
- Historisierung der Ergebnisse

---

# 2. Was bereits unabhängig von GitHub Actions funktioniert

Das Projekt besitzt bereits zahlreiche wiederverwendbare Skripte.

| Bestehende Datei | Funktion |
|---|---|
| [pom.xml](../pom.xml) | Java-Build, Tests und Qualitätsprüfungen |
| [run-strict-production-gate.ps1](../scripts/run-strict-production-gate.ps1) | Vollständige Produktionsprüfung |
| [validate-taxonomy.ps1](../scripts/validate-taxonomy.ps1) | Taxonomievalidierung |
| [assert-arelle-version.ps1](../scripts/assert-arelle-version.ps1) | Arelle-Versionsprüfung |
| [benchmark-pipeline.ps1](../scripts/benchmark-pipeline.ps1) | Performance-Tests |
| [quality-dashboard.ps1](../scripts/quality-dashboard.ps1) | Qualitätsdashboard |
| [check_docs.py](../scripts/check_docs.py) | Dokumentationsprüfung |
| [browser_smoke.py](../scripts/browser_smoke.py) | Browser-Funktionstests |
| [visual_regression.py](../scripts/visual_regression.py) | Visuelle Regressionstests |
| [check_roundtrip.py](../scripts/assurance/check_roundtrip.py) | Vergleich von XBRL und iXBRL |
| [export_oim.py](../scripts/assurance/export_oim.py) | OIM-Export und Verifikation |
| [report_package.py](../scripts/report_package.py) | Berichtspaket |

Jenkins muss diese Skripte im Wesentlichen nur aufrufen und die Ergebnisse auswerten.

Beispielsweise funktioniert folgender Befehl unabhängig davon, ob er lokal, durch Jenkins oder durch GitHub Actions ausgeführt wird:

```powershell
mvn -B verify
```

Gleiches gilt für:

```powershell
$env:PIPELINE_PROFILE = "draft"

.\scripts\run-strict-production-gate.ps1 `
    -ArelleCmd "arelleCmdLine"
```

Die eigentliche fachliche XBRL-Verarbeitung muss daher für eine Jenkins-Migration grundsätzlich nicht neu entwickelt werden.

---

# 3. GitHub Actions und Jenkins im direkten Vergleich

| GitHub Actions | Jenkins |
|---|---|
| Workflow-YAML | `Jenkinsfile` |
| Job | Stage bzw. paralleler Ausführungszweig |
| Step | Step |
| Runner | Agent |
| `windows-latest` | Windows-Agent mit Label |
| `actions/checkout` | `checkout scm` |
| `actions/setup-java` | Jenkins Tool Configuration oder vorinstalliertes JDK |
| `actions/setup-python` | Vorinstalliertes Python oder verwaltete Umgebung |
| `actions/upload-artifact` | `archiveArtifacts` |
| `actions/download-artifact` | `stash` / `unstash` innerhalb eines Builds |
| `needs` | Stage-Abhängigkeiten |
| `matrix` | `matrix` oder `parallel` |
| GitHub Secrets | Jenkins Credentials |
| Repository Variables | Environment / Parameters |
| `workflow_dispatch` | Build with Parameters |
| `push` | Webhook oder SCM Polling |
| `pull_request` | Multibranch Pipeline |
| `timeout-minutes` | `timeout` |
| `if: always()` | `post { always { ... } }` |
| `if: failure()` | `post { failure { ... } }` |
| GitHub-Actions-Cache | Agent-Cache oder Repository Manager |

Es handelt sich hauptsächlich um eine Umstellung der **Orchestrierung**, nicht der fachlichen Anwendung.

---

# 4. Wie könnte eine Jenkins-Pipeline aussehen?

Im Projekt würde eine zusätzliche Datei `Jenkinsfile` im Hauptverzeichnis angelegt werden.

Eine vereinfachte Variante könnte folgendermaßen aussehen:

```groovy
pipeline {

    agent {
        label 'windows-xbrl'
    }

    options {
        timestamps()
        disableConcurrentBuilds()
        timeout(time: 120, unit: 'MINUTES')
        buildDiscarder(logRotator(numToKeepStr: '30'))
    }

    environment {
        ARELLE_CMD = 'arelleCmdLine'
        SKIP_TAXONOMY_VISUALIZATION = 'true'
    }

    stages {

        stage('Environment') {
            steps {
                pwsh '''
                    java -version
                    mvn -version
                    python --version
                    python -m pip install -r requirements-test.txt
                '''
            }
        }

        stage('Java Tests') {
            steps {
                pwsh 'mvn -B verify'
            }
        }

        stage('Documentation') {
            steps {
                pwsh 'python -B -Werror scripts/check_docs.py'
            }
        }

        stage('Assurance Tests') {
            steps {
                pwsh '''
                    python -B -m unittest discover -s scripts -v
                    if ($LASTEXITCODE -ne 0) {
                        exit $LASTEXITCODE
                    }

                    python -B -m unittest discover -s scripts/assurance -v
                '''
            }
        }

        stage('Mutation Tests') {
            steps {
                pwsh '''
                    mvn -B -ntp -Ppitest test-compile pitest:mutationCoverage
                '''
            }
        }

        stage('ESRS Set 1') {
            environment {
                PIPELINE_PROFILE = 'set1'
            }
            steps {
                pwsh '''
                    ./scripts/run-strict-production-gate.ps1 `
                        -ArelleCmd $env:ARELLE_CMD
                '''
            }
        }

        stage('Revised ESRS Draft') {
            environment {
                PIPELINE_PROFILE = 'draft'
            }
            steps {
                pwsh '''
                    ./scripts/run-strict-production-gate.ps1 `
                        -ArelleCmd $env:ARELLE_CMD
                '''
            }
        }

        stage('XBRL Roundtrip') {
            steps {
                pwsh '''
                    python -B scripts/assurance/check_roundtrip.py
                '''
            }
        }

        stage('Performance Benchmark') {
            steps {
                pwsh '''
                    ./scripts/benchmark-pipeline.ps1 -CheckLimits
                '''
            }
        }
    }

    post {
        always {
            junit allowEmptyResults: true,
                testResults: 'target/surefire-reports/*.xml'

            archiveArtifacts(
                artifacts: 'target/site/jacoco/**,' +
                           'target/pit-reports/**,' +
                           'target/benchmarks/**,' +
                           'output/**',
                allowEmptyArchive: true,
                fingerprint: true
            )
        }
    }
}
```

Das ist ein **vereinfachter Konzeptentwurf**, noch keine vollständige oder getestete Migration des bestehenden Workflows.

Für eine vollständige Überführung müssten zusätzlich unter anderem Taxonomievalidierung, Browser-Tests, OIM-Prüfungen, Signaturtests, Coverage-Zusammenführung, Dashboard und die verbindlichen Artefaktprüfungen integriert werden.

---

# 5. Meine Empfehlung: CI/CD-unabhängige Projektarchitektur

Ich würde nicht einfach die komplette GitHub-Action-YAML in ein großes Jenkinsfile übersetzen.

Das würde bedeuten, dass zukünftig zwei umfangreiche Pipeline-Definitionen parallel gepflegt werden müssten.

Stattdessen würde ich die tatsächliche Ausführungslogik in gemeinsame Skripte auslagern.

## 5.1 Vorgeschlagene Projektstruktur

```text
xbrl-taxonomy/
│
├── .github/
│   └── workflows/
│       └── ci-xbrl-ixbrl-java.yml
│
├── Jenkinsfile
│
├── ci/
│   ├── run-ci.ps1
│   ├── prepare-environment.ps1
│   ├── run-java-tests.ps1
│   ├── run-python-tests.ps1
│   ├── run-mutation-tests.ps1
│   ├── run-taxonomy-validation.ps1
│   ├── run-browser-tests.ps1
│   ├── run-strict-validation.ps1
│   ├── run-performance-tests.ps1
│   ├── merge-coverage.ps1
│   └── publish-results.ps1
│
├── scripts/
├── mapping/
├── specifications/
├── templates/
├── src/
├── pom.xml
└── README.md
```

Die zusätzlichen Skripte würden nur benötigt, soweit die entsprechenden Abläufe nicht bereits in den bestehenden Skripten gekapselt sind.

## 5.2 Einheitliche Ausführung

### Lokal auf dem Entwicklerrechner

```powershell
.\ci\run-ci.ps1 -Mode Full
```

### Jenkins

```groovy
stage('Full Validation') {
    steps {
        pwsh './ci/run-ci.ps1 -Mode Full'
    }
}
```

### GitHub Actions

```yaml
- name: Full Validation
  shell: pwsh
  run: ./ci/run-ci.ps1 -Mode Full
```

### Andere CI/CD-Plattformen

```powershell
.\ci\run-ci.ps1 -Mode Full
```

Damit würde überall dieselbe fachliche Prüfungslogik ausgeführt werden.

Die jeweilige CI/CD-Plattform wäre nur noch zuständig für:

- Bereitstellung der Ausführungsumgebung
- Git-Checkout
- Zeitliche Steuerung
- Parallelisierung
- Berechtigungen
- Verwaltung von Zugangsdaten
- Veröffentlichung der Ergebnisse
- Benachrichtigungen

---

# 6. Unterschiedliche Ausführungsprofile

Ich würde zusätzlich verschiedene CI-Ausführungsmodi vorsehen.

Diese wären unabhängig von den bestehenden ESRS-Taxonomieprofilen.

| Ausführungsmodus | Inhalt | Einsatz |
|---|---|---|
| `Quick` | Kompilierung und schnelle Unit-Tests | Lokale Entwicklung |
| `Standard` | Java, Python, statische Analyse | Feature-Branch |
| `Full` | Sämtliche funktionalen Prüfungen | Pull Request |
| `Strict` | Arelle, XBRL, iXBRL, Viewer, Roundtrip | Produktivfreigabe |
| `Nightly` | Vollständige Prüfungen inklusive Benchmark und Mutationstests | Nachtlauf |
| `Taxonomy` | Ausschließlich Taxonomieanalysen | Neue EFRAG-Version |
| `Reports` | Berichtsgenerierung und Validierung | Berichtserstellung |

Beispielsweise:

```powershell
.\ci\run-ci.ps1 `
    -Mode Strict `
    -Profile draft
```

Oder:

```powershell
.\ci\run-ci.ps1 `
    -Mode Taxonomy `
    -Profile set1
```

Das wäre gerade im Hinblick auf die zuvor besprochene Integration weiterer EFRAG-Taxonomien sinnvoll.

Die heute bestehenden verpflichtenden Qualitätsprüfungen sollten dabei nicht unbemerkt entfallen. Eine Aufteilung auf unterschiedliche Ausführungszeitpunkte müsste bewusst festgelegt werden.

---

# 7. Welche Infrastruktur benötigt Jenkins?

## 7.1 Jenkins-Agent

Für den ersten Schritt würde ich einen Windows-basierten Jenkins-Agent empfehlen, da die bestehende GitHub Action ausschließlich Windows-Runner verwendet.

| Software | Anforderung |
|---|---|
| Betriebssystem | Windows Server bzw. geeigneter Windows-Agent |
| Java | JDK 25, vorzugsweise Temurin |
| Maven | Projektkompatible Maven-Version |
| Python | 3.12 |
| PowerShell | 7.3 oder neuer |
| Arelle | 2.48.1 |
| Arelle iXBRL Viewer Plugin | Kompatible Version |
| Playwright | Gemäß Projektabhängigkeiten |
| Chromium | Passende Playwright-Version |
| Git | Unternehmensstandard |

Als anfängliche Dimensionierung für einen dedizierten Agent würde ich Folgendes ansetzen:

| Ressource | Empfehlung |
|---|---|
| CPU | 4–8 vCPU |
| RAM | 16–32 GB |
| Festplatte | 50–100 GB |
| Agent-Ausführung | Zunächst ein gleichzeitiger Build |

Das sind Planungswerte, keine gemessenen Mindestanforderungen des Projekts.

## 7.2 Jenkins-Plugins

Je nach vorhandener Unternehmensinstallation wären folgende Plugins sinnvoll:

| Plugin | Aufgabe |
|---|---|
| Pipeline | Pipeline-Ausführung |
| Pipeline: Declarative | Deklarative Jenkinsfiles |
| Git | Repository-Zugriff |
| Credentials Binding | Sichere Bereitstellung von Zugangsdaten |
| JUnit | Darstellung der Testergebnisse |
| Coverage | Darstellung von Coverage-Ergebnissen |
| HTML Publisher | Veröffentlichung von HTML-Berichten |
| Warnings Next Generation | Ergebnisse statischer Codeanalysen |
| Timestamper | Zeitangaben in Build-Logs |
| Pipeline: Nodes and Processes | Ausführung von PowerShell und weiteren Prozessen |
| GitHub Branch Source | Optional bei GitHub als Repository |

Nicht alle Plugins sind zwingend notwendig. Insbesondere in regulierten Unternehmen würde ich die Anzahl zusätzlicher Plugins möglichst gering halten und nur freigegebene Versionen verwenden.

---

# 8. Können die HTML-Berichte direkt über Jenkins veröffentlicht werden?

**Ja. Das wäre sogar ein großer Vorteil für das Projekt.**

Jenkins kann nicht nur Build-Artefakte zum Download bereitstellen, sondern auch HTML-Auswertungen veröffentlichen.

Beispielsweise:

```groovy
publishHTML(target: [
    reportDir: 'output',
    reportFiles: 'index.html',
    reportName: 'ESRS Reporting Portal',
    keepAll: true,
    alwaysLinkToLastBuild: true,
    allowMissing: false
])
```

Damit könnten unter anderem folgende Ergebnisse bereitgestellt werden:

| Bericht | Jenkins-Veröffentlichung |
|---|---|
| ESRS-Startportal | ✅ |
| Taxonomievisualisierungen | ✅ |
| Taxonomievergleich | ✅ |
| Interaktiver iXBRL-Bericht | ✅ mit geeigneter Hosting-Konfiguration |
| Assurance Center | ✅ |
| Mapping Coverage | ✅ |
| Quality Dashboard | ✅ |
| JaCoCo-Report | ✅ |
| Python Coverage | ✅ |
| PIT Mutation Report | ✅ |
| Benchmark-Ergebnisse | ✅ |
| Screenshot-Differenzen | ✅ |
| XBRL-Instanzen | ✅ Download |
| Berichtspakete | ✅ Download |

### Wichtiger Hinweis zu JavaScript

Jenkins beschränkt aus Sicherheitsgründen die Ausführung von JavaScript in veröffentlichten HTML-Build-Artefakten.

Da die vorhandenen Visualisierungen und der iXBRL-Viewer JavaScript verwenden, würde ich dafür eine getrennte, freigegebene Auslieferungsumgebung vorsehen, beispielsweise:

- Jenkins Resource Root URL auf einer separaten Domain
- Interner Webserver
- IIS
- Nginx
- Unternehmensinternes Reporting-Portal

Ich würde nicht die globalen Sicherheitseinstellungen von Jenkins abschwächen, nur damit die HTML-Berichte funktionieren.

---

# 9. Was muss im bestehenden Projekt konkret angepasst werden?

Bei der Analyse sind mir einige GitHub-spezifische Punkte aufgefallen.

## 9.1 Quality Dashboard

Das bestehende [quality-dashboard.ps1](../scripts/quality-dashboard.ps1#L13) verwendet unter anderem:

```powershell
$env:QUALITY_JOBS
$env:GITHUB_RUN_NUMBER
$env:GITHUB_SHA
```

In Jenkins existieren stattdessen beispielsweise:

```powershell
$env:BUILD_NUMBER
$env:GIT_COMMIT
$env:BRANCH_NAME
$env:BUILD_URL
```

Ich würde die Übergabe auf eine neutrale Struktur umstellen.

```json
{
  "provider": "Jenkins",
  "buildNumber": "142",
  "branch": "main",
  "commit": "78db251",
  "jobs": {
    "java-tests": {
      "result": "success"
    },
    "taxonomy-validation": {
      "result": "success"
    },
    "strict-arelle-gate": {
      "result": "success"
    }
  }
}
```

Damit könnte dasselbe Dashboard sowohl lokal als auch unter Jenkins und GitHub Actions verwendet werden.

## 9.2 Build-Status

Aktuell erzeugt der Workflow einen Build-Status mit einem ausdrücklichen Verweis auf GitHub Actions.

Dieser sollte zukünftig dynamisch die tatsächliche Ausführungsplattform nennen.

## 9.3 Zusammenführung der Python Coverage

Die bestehende GitHub Action übergibt drei Coverage-Dateien zwischen verschiedenen Jobs.

In Jenkins könnte dies über `stash` und `unstash` erfolgen.

```groovy
stash(
    name: 'coverage-unit',
    includes: 'coverage-data.unit'
)
```

Anschließend:

```groovy
unstash 'coverage-unit'
unstash 'coverage-views'
unstash 'coverage-reports'

pwsh '''
    python -m coverage combine `
        coverage-data.unit `
        coverage-data.views `
        coverage-data.reports
'''
```

Die vorhandenen Grenzwerte bleiben erhalten.

## 9.4 Parallele Ausführung

GitHub Actions verwendet für die einzelnen Jobs isolierte Runner.

Bei Jenkins muss darauf geachtet werden, dass parallele Ausführungen nicht gleichzeitig in dieselben Arbeitsverzeichnisse schreiben.

Das betrifft insbesondere die generierten Ausgaben, Maven-Build-Ergebnisse, Coverage-Dateien und Arelle-Caches.

Daher sollten parallele Stages getrennte Workspaces oder isolierte Agents verwenden.

## 9.5 Performance-Benchmarks

Die aktuellen Performance-Grenzwerte müssen auf der unternehmenseigenen Jenkins-Infrastruktur überprüft werden.

Ein virtueller Jenkins-Agent mit gemeinsam genutzten CPU-Ressourcen kann andere Laufzeiten aufweisen als ein GitHub-Runner.

Die Grenzwerte sollten nicht einfach entfernt, sondern anhand reproduzierbarer Referenzmessungen überprüft werden.

---

# 10. Was ist, wenn das Unternehmen keinen Internetzugriff erlaubt?

Auch das lässt sich grundsätzlich abbilden.

Gerade in Banken, Versicherungen und anderen regulierten Unternehmen ist das ein wichtiger Punkt.

Die aktuelle Pipeline benötigt für die erstmalige Einrichtung verschiedene externe Abhängigkeiten.

| Abhängigkeit | Unternehmensinterne Alternative |
|---|---|
| Maven Central | Nexus oder Artifactory |
| Python PyPI | Interner PyPI-Proxy oder Wheel-Repository |
| Java-Download | Interne Softwareverteilung |
| Arelle | Internes Python-Paketrepository |
| Arelle Viewer Plugin | Intern bereitgestelltes Plugin |
| Playwright Chromium | Interner Browser-Download bzw. vorinstallierter Browser |
| EFRAG-Taxonomien | Internes versioniertes Taxonomiearchiv |
| Externe XBRL-Schemas | Lokaler Taxonomiekatalog bzw. kontrollierter Arelle-Cache |
| GitHub | Internes GitHub Enterprise, GitLab oder Bitbucket |
| Jenkins-Plugins | Intern freigegebene Plugin-Verteilung |

Eine vollständig abgeschottete Ausführung ist damit grundsätzlich möglich, muss aber einschließlich aller externen Taxonomieabhängigkeiten und Browser-Komponenten einmal gezielt offline getestet werden.

**Jenkins selbst löst die Abhängigkeit vom Internet nicht automatisch.**

---

# 11. Welche Alternativen zu GitHub Actions und Jenkins gibt es?

## 11.1 Übersicht

| Plattform | On-Premises | Pipeline as Code | Eignung für das Projekt |
|---|---|---|---|
| **Jenkins** | ✅ | Jenkinsfile | Sehr hoch |
| **GitLab CI/CD Self-Managed** | ✅ | YAML | Sehr hoch |
| **Azure DevOps Server** | ✅ | YAML / klassische Pipelines | Sehr hoch |
| **Bamboo** | ✅ | Bamboo Specs | Hoch |
| **TeamCity** | ✅ | Kotlin DSL | Hoch |
| **Tekton** | ✅ | YAML | Hoch bei Kubernetes |
| **GoCD** | ✅ | YAML / JSON mit Plugins | Gut |
| **Buildbot** | ✅ | Python | Gut |
| **Woodpecker CI** | ✅ | YAML | Gut |
| **Lokale PowerShell-Pipeline** | ✅ | PowerShell | Sehr hoch für einfache Ausführung |
| **Windows Aufgabenplanung** | ✅ | Skriptgesteuert | Gut für periodische Läufe |

## 11.2 Jenkins

**Vorteile:**

- Sehr flexibel
- Vollständig unternehmensintern betreibbar
- Umfangreiche Integration in bestehende Infrastruktur
- Sehr gute Java- und Maven-Unterstützung
- Windows- und Linux-Agents
- Unternehmensinterne Berechtigungsmodelle
- Keine Abhängigkeit von GitHub Actions

**Nachteile:**

- Administrationsaufwand
- Plugin-Management
- Regelmäßige Sicherheitsupdates
- Eigene Agent-Infrastruktur erforderlich

**Empfehlung:** Wenn Jenkins im Unternehmen bereits etabliert ist, wäre das meine erste Wahl.

## 11.3 GitLab CI/CD Self-Managed

GitLab bietet eine sehr gute Kombination aus:

- Git-Repositories
- Merge Requests
- CI/CD
- Artefaktverwaltung
- Paketverwaltung
- Berechtigungen
- Reporting

Die YAML-basierte Definition ist GitHub Actions recht ähnlich.

**Empfehlung:** Besonders interessant, wenn das Unternehmen bereits GitLab verwendet.

## 11.4 Azure DevOps Server

Für stark Microsoft-orientierte Unternehmen ist Azure DevOps Server ebenfalls eine gute Alternative.

Vorteile sind insbesondere:

- On-Premises-Betrieb
- Windows-Integration
- PowerShell-Unterstützung
- Self-hosted Agents
- Freigabeprozesse
- Integration in bestehende Microsoft-Infrastrukturen

**Empfehlung:** Besonders bei vorhandener Azure-DevOps-Server-Infrastruktur.

## 11.5 TeamCity

TeamCity ist insbesondere für Java-Projekte interessant.

Es bietet umfangreiche Funktionen für:

- Maven
- Testhistorien
- Build-Abhängigkeiten
- Build-Artefakte
- Coverage
- Parametrisierte Builds
- Build-Konfigurationen als Code

**Empfehlung:** Gute Alternative, wenn eine kommerziell unterstützte Build-Plattform bevorzugt wird.

---

# 12. Ist überhaupt eine CI/CD-Plattform notwendig?

**Nein.**

Das ist ein wichtiger Punkt für die zukünftige Verwendung des Projekts.

Die Berichtserzeugung sollte vollständig unabhängig von einer CI/CD-Plattform funktionieren.

Es wäre beispielsweise möglich, die Anwendung ausschließlich über PowerShell zu starten.

```powershell
.\run-report.ps1 `
    -Profile draft `
    -Input "C:\Reporting\input.json" `
    -Template "C:\Reporting\Nachhaltigkeitsbericht.docx" `
    -Output "C:\Reporting\2026" `
    -Validate
```

Das wäre ein möglicher zukünftiger Aufruf nach Umsetzung der zuvor besprochenen Word-Integration.

Eine solche Verarbeitung könnte über verschiedene Systeme gestartet werden:

| Ausführung | Möglich |
|---|---|
| Entwicklerrechner | ✅ |
| Manueller PowerShell-Aufruf | ✅ |
| Windows Aufgabenplanung | ✅ |
| Jenkins | ✅ |
| GitLab CI/CD | ✅ |
| Unternehmensinterne Batchsteuerung | ✅ |
| Control-M | ✅ |
| Automic | ✅ |
| Java-Anwendung | ✅ |
| Spring-Boot-Anwendung | ✅ |
| REST-Service | ✅ |
| Docker-Container | ✅ nach Vorbereitung |
| Kubernetes Job | ✅ nach Vorbereitung |

Insbesondere Control-M und Automic könnten für den späteren produktiven Betrieb in größeren Unternehmen interessant sein.

---

# 13. Trennung zwischen Softwareentwicklung und produktiver Berichtserstellung

Im Hinblick auf die geplante Weiterentwicklung des Projekts würde ich zwei Prozesse klar voneinander trennen.

## Prozess A – Softwareentwicklung und Qualitätssicherung

Verantwortlich: IT / Entwicklung

Ausführung beispielsweise über Jenkins:

1. Quellcode auschecken
2. Java kompilieren
3. Unit-Tests ausführen
4. Statische Codeanalyse
5. Coverage überprüfen
6. Mutationstests ausführen
7. Taxonomien validieren
8. Synthetische Beispielberichte erzeugen
9. Browser-Tests durchführen
10. Softwarepaket erstellen
11. Softwarepaket freigeben

Ergebnis wäre beispielsweise ein versioniertes Java-Artefakt.

```text
xbrl-reporting-engine-1.4.0.jar
```

## Prozess B – Produktive Berichtserstellung

Verantwortlich: Fachabteilung / Reporting / Betrieb

1. Freigegebene Anwendungsversion auswählen
2. Freigegebene Taxonomieversion auswählen
3. Word-Berichtsvorlage bereitstellen
4. Unternehmensdaten aus dem Vorsystem laden
5. XBRL und iXBRL erzeugen
6. Arelle-Validierung durchführen
7. Fachliche Prüfungen durchführen
8. Prüfprotokolle erstellen
9. Vier-Augen-Freigabe durchführen
10. Bericht archivieren bzw. bereitstellen

Für diesen zweiten Prozess muss weder Maven noch ein Git-Checkout auf dem Produktionssystem notwendig sein, sofern die Anwendung und ihre Laufzeitabhängigkeiten entsprechend paketiert werden.

**Ich würde echte Unternehmens- und Berichtsdaten nicht durch die normale Entwicklungs-CI verarbeiten lassen.** Dafür sollte es eine getrennte, kontrollierte Produktionsumgebung geben.

---

# 14. Aufwand für die Migration des bestehenden Projekts

Auf Basis des aktuellen Workflows würde ich folgenden groben Aufwand schätzen.

Voraussetzung ist eine bereits vorhandene und administrierte Jenkins-Infrastruktur.

| Aufgabe | Geschätzter Aufwand |
|---|---:|
| Jenkinsfile-Grundstruktur | 0,5–1 PT |
| Windows-Agent und Abhängigkeiten | 1–2 PT |
| Maven- und Java-Prüfungen | 0,5–1 PT |
| Python- und Assurance-Tests | 0,5–1 PT |
| Taxonomievalidierung | 0,5–1 PT |
| Arelle und Viewer-Integration | 1–2 PT |
| Browser- und Regressionstests | 1–2 PT |
| Coverage und Artefakte | 1–2 PT |
| Quality Dashboard | 0,5–1 PT |
| Parallelisierung und Fehlerbehandlung | 1–2 PT |
| Dokumentation und Vergleichsläufe | 1–2 PT |
| **Gesamt** | **ca. 9–17 PT** |

PT = Personentage.

Eine erste funktionsfähige Jenkins-Pipeline mit den wichtigsten Prüfungen dürfte erheblich schneller realisierbar sein. Die Schätzung bezieht sich auf eine möglichst vollständige Funktionsgleichheit mit dem bestehenden Workflow.

Unternehmensinterne Freigabeprozesse, Firewall-Anpassungen, Softwarebereitstellungen und der Aufbau einer vollständig abgeschotteten Infrastruktur sind darin nicht enthalten.

---

# 15. Meine konkrete Empfehlung für dieses Projekt

Ich würde die Weiterentwicklung in folgender Reihenfolge durchführen:

| Phase | Maßnahme | Priorität |
|---|---|---|
| 1 | GitHub-spezifische Abhängigkeiten identifizieren und entkoppeln | Sehr hoch |
| 2 | Gemeinsame CI-Ausführungslogik in PowerShell schaffen | Sehr hoch |
| 3 | Lokale vollständige CI-Ausführung ermöglichen | Sehr hoch |
| 4 | Jenkinsfile ergänzen | Sehr hoch |
| 5 | GitHub Actions auf gemeinsame Skripte umstellen | Hoch |
| 6 | Plattformunabhängiges Quality Dashboard schaffen | Hoch |
| 7 | Ergebnisgleichheit beider Plattformen überprüfen | Sehr hoch |
| 8 | Interne Dependency-Repositories unterstützen | Hoch |
| 9 | Offline-Betrieb testen | Hoch |
| 10 | Auslieferbares Anwendungspaket erstellen | Hoch |
| 11 | Produktive Berichtserstellung von CI/CD trennen | Sehr hoch |
| 12 | Optional Containerisierung und Linux-Unterstützung | Mittel |

## Angestrebtes Zielbild

| Komponente | Technologie |
|---|---|
| Anwendung | Java 25 |
| Build | Maven |
| Fachliche Berichtserzeugung | Java |
| Berichtsvorlagen | Word / XHTML |
| Taxonomieverwaltung | Konfigurationsgetriebene Registry |
| XBRL-Validierung | Arelle |
| Ergänzende Analysen | Python |
| Automatisierung | PowerShell 7 |
| CI/CD privat | GitHub Actions |
| CI/CD Unternehmen | Jenkins |
| Dependency Management | Nexus / Artifactory |
| Berichtsauslieferung | Interner Webserver / Reporting-Portal |
| Produktive Verarbeitung | Java-Anwendung oder Unternehmens-Batchsteuerung |

---

# Fazit

**Das Projekt ist keineswegs an GitHub Actions gebunden.**

Die bestehende Implementierung bietet bereits sehr gute Voraussetzungen für eine Überführung nach Jenkins.

Ich würde allerdings nicht ausschließlich eine Jenkins-Migration durchführen, sondern eine **plattformunabhängige Build-, Test- und Validierungsarchitektur** schaffen.

Damit ergeben sich langfristig drei wesentliche Vorteile:

- **Portabilität:** Das Projekt kann in unterschiedlichen Unternehmensinfrastrukturen betrieben werden.
- **Wartbarkeit:** Die eigentliche Prüfungslogik wird nur einmal implementiert und gepflegt.
- **Unabhängigkeit:** Ein späterer Wechsel von Jenkins zu einer anderen CI/CD-Plattform hat keine unmittelbaren Auswirkungen auf die fachliche Berichtserzeugung.

Gerade zusammen mit der geplanten Unterstützung weiterer EFRAG-Taxonomien und der Word-basierten Berichtserstellung wäre das aus meiner Sicht der richtige Weg zu einer unternehmenstauglichen Reporting-Plattform.

---

**Ja, absolut.** Wenn die Jenkins-Pipeline im Unternehmen zentral vorgegeben ist und nicht angepasst werden darf, würde ich die gesamte projektspezifische Build-, Test- und Validierungslogik über Maven und die POM-Dateien steuern.

Das ist sogar eine sehr typische und sinnvolle Architektur in größeren Unternehmen, insbesondere bei zentral verwalteten Jenkins-Pipelines.

Die wichtigste Voraussetzung ist, dass Jenkins einen regulären Maven-Build ausführt und die benötigten Werkzeuge auf dem Build-Agent verfügbar bzw. zugelassen sind.

---

# 1. Grundidee: Jenkins weiß nichts von XBRL

Angenommen, im Unternehmen existiert eine zentrale Jenkins-Pipeline, die ausschließlich folgenden Befehl ausführt:

```bash
mvn clean install
```

Oder:

```bash
mvn clean verify
```

Oder:

```bash
mvn clean deploy
```

Dann kann Maven über die Projektkonfiguration selbstständig steuern, welche zusätzlichen Aufgaben ausgeführt werden.

Jenkins muss dabei weder EFRAG noch XBRL, Arelle, Python oder die Berichtsgenerierung kennen.

| Aufgabe | Verantwortlichkeit |
|---|---|
| Git-Checkout | Jenkins |
| Bereitstellung der Build-Umgebung | Jenkins / Infrastruktur |
| Aufruf von Maven | Jenkins |
| Kompilierung | Maven |
| Unit-Tests | Maven |
| Integrationstests | Maven |
| Statische Codeanalyse | Maven |
| Mutationstests | Maven |
| Python-Tests | Maven über Plugin |
| Taxonomievalidierung | Maven über Plugin |
| Arelle-Validierung | Maven über Plugin |
| Berichtsgenerierung | Maven |
| Browser-Tests | Maven über Plugin |
| Coverage-Prüfungen | Maven |
| Erstellung der Berichtspakete | Maven |
| Veröffentlichung im Artefaktrepository | Maven bei entsprechend konfiguriertem `deploy` |
| Build erfolgreich oder fehlgeschlagen | Jenkins anhand des Maven-Ergebnisses |

**Die Jenkins-Pipeline selbst muss dafür nicht verändert werden.**

---

# 2. Das bestehende Projekt ist dafür bereits sehr gut vorbereitet

Ich habe mir die bestehende [pom.xml](../pom.xml) angesehen.

Dort ist bereits ein erheblicher Teil der Qualitätssicherung direkt über Maven implementiert.

| Maven-Plugin | Aufgabe | Bereits vorhanden |
|---|---|---|
| `maven-compiler-plugin` | Java-Kompilierung | ✅ |
| `maven-enforcer-plugin` | Prüfung der Build-Umgebung | ✅ |
| `maven-surefire-plugin` | Unit-Tests | ✅ |
| `maven-failsafe-plugin` | Integrationstests | ✅ |
| `jacoco-maven-plugin` | Testabdeckung | ✅ |
| `maven-checkstyle-plugin` | Coding-Standards | ✅ |
| `maven-pmd-plugin` | Statische Codeanalyse | ✅ |
| `spotbugs-maven-plugin` | Potenzielle Programmfehler | ✅ |
| `exec-maven-plugin` | Ausführung von Java und externen Prozessen | ✅ |
| `pitest-maven` | Mutationstests | ✅ über Profil |

Besonders wichtig ist das bereits vorhandene [exec-maven-plugin](../pom.xml#L246).

Damit lassen sich neben Java-Anwendungen auch externe Programme ausführen:

- PowerShell
- Python
- Arelle
- Playwright
- Weitere Kommandozeilenanwendungen

Es muss also nicht zwingend eine neue Build-Technologie eingeführt werden.

---

# 3. Der Maven-Lifecycle als vollständige Build-Pipeline

Maven besitzt bereits einen definierten Lebenszyklus, den man für diese Aufgaben nutzen kann.

| Maven-Phase | Standardaufgabe | Mögliche Erweiterung für das XBRL-Projekt |
|---|---|---|
| `validate` | Projekt validieren | Umgebung, Taxonomien, Konfigurationen prüfen |
| `initialize` | Build initialisieren | Testumgebung vorbereiten |
| `generate-sources` | Quellcode generieren | Optional Taxonomiemodelle generieren |
| `process-resources` | Ressourcen verarbeiten | Templates und Mappings prüfen |
| `compile` | Java kompilieren | Anwendung kompilieren |
| `test` | Unit-Tests | Java- und Python-Tests |
| `prepare-package` | Paket vorbereiten | Ressourcen zusammenstellen |
| `package` | JAR erstellen | Anwendung paketieren |
| `pre-integration-test` | Integrationstests vorbereiten | Taxonomien und Arelle vorbereiten |
| `integration-test` | Integrationstests | XBRL-, iXBRL- und Browser-Tests |
| `post-integration-test` | Nachbereitung | Testergebnisse zusammenführen |
| `verify` | Qualität prüfen | Coverage, Arelle, Roundtrip, Quality Gates, Berichtspakete anhängen |
| `install` | Lokal installieren | Anwendung und angehängte Artefakte installieren |
| `deploy` | Artefakte veröffentlichen | Nexus oder Artifactory |

Wenn Jenkins beispielsweise lediglich Folgendes ausführt:

```bash
mvn clean install
```

werden automatisch auch die vorangehenden Phasen bis einschließlich `verify` ausgeführt.

Damit kann ein einziger vorgegebener Maven-Aufruf nahezu die gesamte heutige GitHub Action abdecken.

## Wichtig: Welchen Maven-Befehl führt Jenkins aus?

| Jenkins-Aufruf | Ausgeführte Prüfungen |
|---|---|
| `mvn clean compile` | Nur bis einschließlich Kompilierung |
| `mvn clean test` | Bis einschließlich Unit-Tests |
| `mvn clean package` | Bis einschließlich Paketierung |
| `mvn clean verify` | Einschließlich Integrationstests und Quality Gates |
| `mvn clean install` | Zusätzlich lokale Installation |
| `mvn clean deploy` | Zusätzlich Veröffentlichung |

**Ideal wäre mindestens `mvn clean verify`.**

Falls die Unternehmenspipeline lediglich `package` ausführt, können zusätzliche Prüfungen auch an frühere Phasen gebunden werden. Dabei muss allerdings die Reihenfolge der benötigten Build-Ergebnisse berücksichtigt werden.

---

# 4. Wie können die bestehenden Python-Skripte über Maven ausgeführt werden?

Das vorhandene `exec-maven-plugin` kann entsprechend erweitert werden.

## 4.1 Dokumentationsprüfung

```xml
<execution>
    <id>check-documentation</id>
    <phase>validate</phase>
    <goals>
        <goal>exec</goal>
    </goals>
    <configuration>
        <executable>${python.executable}</executable>
        <arguments>
            <argument>-B</argument>
            <argument>-Werror</argument>
            <argument>scripts/check_docs.py</argument>
        </arguments>
    </configuration>
</execution>
```

Die entsprechende Maven-Property:

```xml
<properties>
    <python.executable>python</python.executable>
</properties>
```

Maven führt damit automatisch das bestehende [check_docs.py](../scripts/check_docs.py) aus.

Wenn das Skript einen Fehlercode zurückgibt, schlägt der Maven-Build fehl und damit auch der Jenkins-Build.

## 4.2 Python-Unit-Tests

```xml
<execution>
    <id>python-unit-tests</id>
    <phase>test</phase>
    <goals>
        <goal>exec</goal>
    </goals>
    <configuration>
        <executable>${python.executable}</executable>
        <arguments>
            <argument>-B</argument>
            <argument>-m</argument>
            <argument>unittest</argument>
            <argument>discover</argument>
            <argument>-s</argument>
            <argument>scripts</argument>
            <argument>-v</argument>
        </arguments>
    </configuration>
</execution>
```

## 4.3 XBRL-Roundtrip-Prüfung

```xml
<execution>
    <id>validate-xbrl-roundtrip</id>
    <phase>verify</phase>
    <goals>
        <goal>exec</goal>
    </goals>
    <configuration>
        <executable>${python.executable}</executable>
        <arguments>
            <argument>-B</argument>
            <argument>scripts/assurance/check_roundtrip.py</argument>
        </arguments>
    </configuration>
</execution>
```

Diese Prüfung setzt voraus, dass zuvor die beiden vollständigen Beispielberichte erzeugt wurden.

Für Jenkins ist das weiterhin ein normaler Maven-Build.

---

# 5. Können auch PowerShell-Skripte aus Maven ausgeführt werden?

Ja.

Beispielsweise die vorhandene Taxonomievalidierung über [validate-taxonomy.ps1](../scripts/validate-taxonomy.ps1).

```xml
<execution>
    <id>validate-esrs-draft-taxonomy</id>
    <phase>pre-integration-test</phase>

    <goals>
        <goal>exec</goal>
    </goals>

    <configuration>
        <executable>pwsh</executable>

        <arguments>
            <argument>-NoProfile</argument>
            <argument>-NonInteractive</argument>
            <argument>-File</argument>

            <argument>
                ${project.basedir}/scripts/validate-taxonomy.ps1
            </argument>

            <argument>-TaxonomyRoot</argument>
            <argument>${esrs.draft.root}</argument>

            <argument>-EntryPoint</argument>
            <argument>${esrs.draft.entrypoint}</argument>

            <argument>-ArelleVersion</argument>
            <argument>${arelle.version}</argument>

            <argument>-ArelleCmd</argument>
            <argument>${arelle.executable}</argument>
        </arguments>
    </configuration>
</execution>
```

Die Konfiguration könnte zentral über Maven-Properties erfolgen.

```xml
<properties>
    <arelle.version>2.48.1</arelle.version>
    <arelle.executable>arelleCmdLine</arelle.executable>

    <esrs.draft.root>specifications/Revised-ESRS-Draft-XBRL-Taxonomy-September-2026</esrs.draft.root>

    <esrs.draft.entrypoint>${esrs.draft.root}/xbrl.efrag.org/taxonomy/esrs/2026-08-30/esrs.xsd</esrs.draft.entrypoint>
</properties>
```

Damit würde die Taxonomievalidierung automatisch bei jedem entsprechenden Maven-Build ausgeführt.

---

# 6. Können die XBRL- und iXBRL-Berichte direkt über Maven generiert werden?

Ja. Auch dafür ist das Projekt bereits vorbereitet.

Die Java-Anwendung ist schon im [exec-maven-plugin](../pom.xml#L246) konfiguriert.

Ich würde für die verschiedenen Taxonomieprofile getrennte Java-Prozesse verwenden, damit sie mit unterschiedlichen Umgebungsvariablen und voneinander isoliert ausgeführt werden können.

## Beispiel für den Revised ESRS Draft

```xml
<execution>
    <id>generate-esrs-draft-report</id>
    <phase>integration-test</phase>

    <goals>
        <goal>exec</goal>
    </goals>

    <configuration>
        <executable>${java.home}/bin/java</executable>

        <arguments>
            <argument>-classpath</argument>
            <classpath/>
            <argument>
                org.esrs.pipeline.EsrsPipelineApplication
            </argument>
        </arguments>

        <environmentVariables>
            <PIPELINE_PROFILE>draft</PIPELINE_PROFILE>

            <SKIP_ARELLE>false</SKIP_ARELLE>

            <FAIL_ON_VALIDATION_ISSUES>
                true
            </FAIL_ON_VALIDATION_ISSUES>

            <REQUIRE_VIEWER_PLUGIN>
                true
            </REQUIRE_VIEWER_PLUGIN>

            <ARELLE_CMD>
                ${arelle.executable}
            </ARELLE_CMD>
        </environmentVariables>
    </configuration>
</execution>
```

Für Set 1 wird eine entsprechende zweite Ausführung mit dem Profil `set1` definiert.

Damit könnten bei einem normalen Maven-Build automatisch beide Berichte generiert und validiert werden.

Die Beispiele sind konzeptionelle POM-Ausschnitte und müssten für die vollständige Integration einschließlich Viewer-Plugin-Pfad, Versionsprüfung und Fehlerbehandlung ergänzt und getestet werden.

---

# 7. Wichtige Besonderheit im bestehenden Projekt: Rekursive Maven-Aufrufe vermeiden

Bei der Prüfung des vorhandenen Projekts ist mir ein wichtiger Punkt aufgefallen.

Das bestehende [run-strict-production-gate.ps1](../scripts/run-strict-production-gate.ps1#L60) ruft selbst bereits Maven auf:

```powershell
mvn -B verify
```

Anschließend wird die Anwendung über Maven gestartet:

```powershell
mvn -B exec:java
```

Wenn man dieses Skript unverändert an die Maven-Phase `verify` bindet, entsteht eine Endlosrekursion:

```text
mvn verify
    └── run-strict-production-gate.ps1
            └── mvn verify
                    └── run-strict-production-gate.ps1
                            └── mvn verify
                                    ...
```

Das muss bei einer Umstellung unbedingt vermieden werden.

Ich würde daher die bestehenden Skripte in zwei Verantwortlichkeiten aufteilen:

| Komponente | Verantwortung |
|---|---|
| Maven | Build, Kompilierung, Tests, Lifecycle |
| Prüfscripte | Ausschließlich fachliche Prüfungen |
| Lokales Startskript | Komfortabler Aufruf von Maven |
| Jenkins | Unveränderter Maven-Aufruf |

Auch das bestehende [benchmark-pipeline.ps1](../scripts/benchmark-pipeline.ps1#L20) startet intern Maven. Hier würde ich prüfen, ob sich der bereits erzeugte Build-Classpath wiederverwenden lässt.

**Maven sollte zukünftig die zentrale Steuerungsinstanz sein.**

---

# 8. Automatische Aktivierung eines Maven-Profils unter Jenkins

Jetzt kommt der besonders interessante Teil, wenn man die Jenkins-Pipeline überhaupt nicht verändern darf.

Normalerweise würde man ein zusätzliches Maven-Profil beispielsweise so aufrufen:

```bash
mvn clean verify -Penterprise-ci
```

Wenn man aber den Jenkins-Aufruf nicht um `-Penterprise-ci` erweitern kann, lässt sich das Profil automatisch aktivieren.

Jenkins stellt normalerweise bereits eigene Umgebungsvariablen bereit.

| Umgebungsvariable | Bedeutung |
|---|---|
| `JENKINS_URL` | URL der Jenkins-Installation |
| `BUILD_NUMBER` | Build-Nummer |
| `BUILD_URL` | URL des Builds |
| `JOB_NAME` | Job-Name |
| `WORKSPACE` | Arbeitsverzeichnis |
| `GIT_COMMIT` | Git-Commit, abhängig vom Checkout |

Diese können für die Maven-Profilaktivierung verwendet werden.

## Beispiel

```xml
<profiles>

    <profile>
        <id>enterprise-ci</id>

        <activation>
            <property>
                <name>env.JENKINS_URL</name>
            </property>
        </activation>

        <properties>
            <xbrl.strict>true</xbrl.strict>
            <xbrl.validate>true</xbrl.validate>
            <xbrl.browser.tests>true</xbrl.browser.tests>
            <xbrl.performance.tests>true</xbrl.performance.tests>
        </properties>

        <build>
            <plugins>
                <!-- Zusätzliche CI-Ausführungen -->
            </plugins>
        </build>

    </profile>

</profiles>
```

Damit ergibt sich folgendes Verhalten:

| Umgebung | Maven-Aufruf | Verhalten |
|---|---|---|
| Entwicklerrechner | `mvn clean install` | Normaler Build |
| Jenkins mit gesetzter `JENKINS_URL` | `mvn clean install` | Automatisch erweiterter CI-Build |
| Entwicklerrechner | `mvn clean install -Penterprise-ci` | Vollständiger CI-Build |
| GitHub Actions | `mvn clean verify -Penterprise-ci` | Vollständiger CI-Build |

Das funktioniert, ohne die Jenkins-Pipeline zu verändern.

Voraussetzung ist, dass die verwendete Umgebungsvariable im konkreten Jenkins-Job tatsächlich verfügbar ist und die automatische Ausführung den Unternehmensvorgaben entspricht.

Für zwingend vorgeschriebene Prüfungen würde ich allerdings nicht ausschließlich auf eine automatische Profilerkennung vertrauen. Diese sollten möglichst standardmäßig im Maven-Lifecycle verankert sein.

---

# 9. Alternative: Vollständige Prüfungen standardmäßig aktivieren

Eine weitere Möglichkeit wäre, gar keine Jenkins-spezifische Erkennung einzubauen.

Stattdessen wird der vollständige Build zum Standard.

```bash
mvn clean verify
```

Entwickler können bei Bedarf einen explizit reduzierten lokalen Build verwenden.

```bash
mvn clean verify -Pquick
```

Beispiel:

```xml
<properties>
    <skip.xbrl.validation>false</skip.xbrl.validation>
    <skip.browser.tests>false</skip.browser.tests>
    <skip.performance.tests>false</skip.performance.tests>
</properties>

<profiles>

    <profile>
        <id>quick</id>

        <properties>
            <skip.xbrl.validation>true</skip.xbrl.validation>
            <skip.browser.tests>true</skip.browser.tests>
            <skip.performance.tests>true</skip.performance.tests>
        </properties>

    </profile>

</profiles>
```

Die jeweiligen Plugin-Ausführungen müssen diese Properties entsprechend auswerten.

Der Vorteil:

- Keine Jenkins-Abhängigkeit
- Keine GitHub-Abhängigkeit
- Identisches Verhalten auf allen CI-Plattformen
- Vollständige Prüfung als Standard
- Explizite Reduzierung für lokale Entwicklung

Das wäre hinsichtlich der Plattformunabhängigkeit meine bevorzugte Lösung, sofern die benötigte Infrastruktur überall verfügbar ist und die zentralen Qualitätsvorgaben eingehalten werden.

**Achtung:** Ein Maven-Profil allein ist keine manipulationssichere Durchsetzung von Unternehmensrichtlinien. Verbindliche Freigaberegeln müssen zusätzlich durch die zentrale Build- und Repository-Governance abgesichert werden.

---

# 10. Eine oder mehrere POM-Dateien?

Beides ist möglich.

Für das Projekt sehe ich langfristig einen großen Vorteil in einer Maven-Multi-Module-Struktur.

## Variante A – Eine einzige POM-Datei

```text
xbrl-taxonomy/
├── pom.xml
├── src/
├── scripts/
├── mapping/
├── specifications/
└── templates/
```

### Vorteile

- Geringster Umbau
- Bestehende Projektstruktur bleibt erhalten
- Einfacher Einstieg
- Schnell umsetzbar

### Nachteile

- Sehr große POM-Datei
- Viele Plugin-Ausführungen
- Komplexere Abhängigkeiten zwischen Build-Schritten
- Schlechtere Trennung zwischen Anwendung und Qualitätssicherung

Für eine erste Migration wäre das vollkommen ausreichend.

## Variante B – Maven-Multi-Module-Projekt

Langfristig könnte ich mir folgende Aufteilung vorstellen:

```text
xbrl-taxonomy/
│
├── pom.xml
│
├── xbrl-core/
│   ├── pom.xml
│   └── src/
│
├── xbrl-taxonomy/
│   ├── pom.xml
│   └── src/
│
├── xbrl-reporting/
│   ├── pom.xml
│   └── src/
│
├── xbrl-word/
│   ├── pom.xml
│   └── src/
│
├── xbrl-validation/
│   ├── pom.xml
│   └── src/
│
├── xbrl-visualization/
│   ├── pom.xml
│   └── src/
│
├── xbrl-integration-tests/
│   ├── pom.xml
│   └── src/
│
├── xbrl-quality/
│   ├── pom.xml
│   └── scripts/
│
└── xbrl-distribution/
    ├── pom.xml
    └── assembly/
```

## Aufgaben der einzelnen Module

| Modul | Verantwortung |
|---|---|
| `xbrl-core` | Gemeinsame Datenmodelle und Basisfunktionen |
| `xbrl-taxonomy` | Taxonomieimport, Registry und Analyse |
| `xbrl-reporting` | XBRL- und iXBRL-Berichtserzeugung |
| `xbrl-word` | Word-Templates und Inhaltssteuerelemente |
| `xbrl-validation` | Arelle-Integration und fachliche Validierung |
| `xbrl-visualization` | HTML-Visualisierungen |
| `xbrl-integration-tests` | System- und Integrationstests |
| `xbrl-quality` | Ergänzende Qualitätsprüfungen |
| `xbrl-distribution` | Auslieferungspakete |

Jenkins würde weiterhin ausschließlich Folgendes ausführen:

```bash
mvn clean install
```

Maven würde den gesamten Reactor-Build anhand der Modulabhängigkeiten selbstständig steuern.

## Beispiel einer übergeordneten POM

```xml
<project xmlns="http://maven.apache.org/POM/4.0.0">

    <modelVersion>4.0.0</modelVersion>

    <groupId>org.esrs</groupId>
    <artifactId>xbrl-parent</artifactId>
    <version>1.0.0-SNAPSHOT</version>

    <packaging>pom</packaging>

    <modules>
        <module>xbrl-core</module>
        <module>xbrl-taxonomy</module>
        <module>xbrl-reporting</module>
        <module>xbrl-word</module>
        <module>xbrl-validation</module>
        <module>xbrl-visualization</module>
        <module>xbrl-integration-tests</module>
        <module>xbrl-quality</module>
        <module>xbrl-distribution</module>
    </modules>

    <properties>
        <maven.compiler.release>25</maven.compiler.release>
        <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
        <arelle.version>2.48.1</arelle.version>
    </properties>

</project>
```

Die einzelnen Module müssen dabei ihre tatsächlichen Abhängigkeiten explizit deklarieren. Insbesondere sollte das Qualitätsmodul erst dann arbeiten, wenn die benötigten Berichtsergebnisse vorliegen.

**Wichtig:** Eine solche Modularisierung ist für die Jenkins-Integration nicht zwingend notwendig. Ich würde sie nicht allein wegen Jenkins durchführen, sondern nur bei entsprechender fachlicher Weiterentwicklung.

---

# 11. Können benötigte Programme ebenfalls über Maven bereitgestellt werden?

Das ist der entscheidende Punkt, wenn der Jenkins-Agent nicht angepasst werden kann.

Es muss zwischen Java-Abhängigkeiten und externen Laufzeitumgebungen unterschieden werden.

| Abhängigkeit | Über Maven bereitstellbar |
|---|---|
| Java-Bibliotheken | ✅ |
| Jackson | ✅ |
| JUnit | ✅ |
| docx4j | ✅ |
| JaCoCo | ✅ |
| Checkstyle | ✅ |
| PMD | ✅ |
| SpotBugs | ✅ |
| PIT | ✅ |
| EFRAG-Taxonomiepakete | ✅ als versionierte Artefakte |
| Word-Templates | ✅ als versionierte Artefakte |
| Python-Laufzeit | ⚠️ Über freigegebene Binärpakete |
| Python-Abhängigkeiten | ⚠️ Über vorbereitete Pakete oder internes PyPI |
| Arelle | ⚠️ Über freigegebene Laufzeitpakete |
| PowerShell | ⚠️ Über freigegebene Laufzeitpakete |
| Chromium | ⚠️ Über vorbereitete Browserpakete |
| Betriebssystemabhängigkeiten | ❌ Nicht generell durch Maven lösbar |

## Beispiel: Arelle als internes Nexus-Artefakt

Das Unternehmen könnte eine freigegebene Arelle-Laufzeitumgebung in Nexus oder Artifactory bereitstellen.

Beispielsweise:

```text
de.unternehmen.reporting
    arelle-runtime
        2.48.1
            arelle-runtime-2.48.1-windows-x64.zip
            arelle-runtime-2.48.1-linux-x64.zip
```

Maven könnte diese über das `maven-dependency-plugin` beziehen und in das Build-Verzeichnis entpacken.

```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-dependency-plugin</artifactId>
    <version>3.8.1</version>

    <executions>
        <execution>
            <id>unpack-arelle-runtime</id>
            <phase>initialize</phase>

            <goals>
                <goal>unpack</goal>
            </goals>

            <configuration>
                <artifactItems>
                    <artifactItem>
                        <groupId>
                            de.unternehmen.reporting
                        </groupId>

                        <artifactId>arelle-runtime</artifactId>
                        <version>${arelle.version}</version>
                        <classifier>windows-x64</classifier>
                        <type>zip</type>

                        <outputDirectory>
                            ${project.build.directory}/tools/arelle
                        </outputDirectory>
                    </artifactItem>
                </artifactItems>
            </configuration>
        </execution>
    </executions>
</plugin>
```

Anschließend würde die Anwendung die bereitgestellte Arelle-Version verwenden.

Dieses Artefakt ist ein Architekturvorschlag und müsste vom Unternehmen zunächst erstellt, hinsichtlich Lizenzierung und Sicherheit geprüft sowie freigegeben werden.

Damit wäre keine dauerhafte Installation von Arelle auf dem Jenkins-Agent erforderlich, sofern die Ausführung solcher freigegebenen Programme zulässig ist.

---

# 12. Können auch EFRAG-Taxonomien über Maven verwaltet werden?

**Ja, und das halte ich gerade für dieses Projekt für besonders interessant.**

Damit ließe sich die zuvor besprochene Erweiterung um zukünftige EFRAG-Taxonomien mit der Maven-Architektur verbinden.

Anstatt sämtliche Taxonomiepakete dauerhaft im Anwendungsrepository abzulegen, könnten diese als versionierte Artefakte in einem internen Maven-Repository verwaltet werden.

Beispiel:

```text
Nexus / Artifactory
│
└── org.efrag.internal
    │
    ├── esrs-taxonomy
    │   ├── 2023.12.22
    │   └── 2026.08.30
    │
    ├── esrs-mapping
    │   ├── 1.0.0
    │   └── 2.0.0
    │
    └── esrs-report-template
        ├── 1.0.0
        └── 1.1.0
```

Im Projekt könnten diese Versionen zentral gesteuert werden.

```xml
<properties>
    <esrs.set1.version>2023.12.22</esrs.set1.version>
    <esrs.draft.version>2026.08.30</esrs.draft.version>

    <esrs.mapping.version>2.0.0</esrs.mapping.version>
    <esrs.template.version>1.1.0</esrs.template.version>
</properties>
```

Voraussetzung wäre die zulässige interne Bereitstellung der jeweiligen Taxonomiepakete unter Beachtung ihrer Nutzungsbedingungen.

## Vorteile

- Eindeutige Versionierung
- Reproduzierbare Builds
- Unabhängigkeit von externen Downloads
- Zentrale Freigabe
- Nachvollziehbarkeit
- Rückkehr zu alten Taxonomieversionen
- Trennung zwischen Anwendung und fachlichen Ressourcen
- Kleinere Git-Repositories

Ein neues Taxonomiepaket könnte dadurch zentral bereitgestellt werden, ohne die Jenkins-Pipeline anzupassen.

Die fachlichen Mappings und Kompatibilitätsprüfungen bleiben natürlich weiterhin erforderlich.

---

# 13. Was passiert mit den erzeugten HTML-, XHTML- und XML-Berichten?

Hier gibt es eine wichtige Einschränkung, wenn die Jenkins-Pipeline nicht angepasst werden darf.

Maven kann beliebige Dateien erzeugen. Jenkins veröffentlicht diese aber nicht automatisch als dauerhaft verfügbare Build-Artefakte oder interaktive HTML-Seiten.

Dafür gibt es mehrere Möglichkeiten.

## Möglichkeit A – Ergebnisse unter `target` ablegen

```text
target/
├── surefire-reports/
├── failsafe-reports/
├── pit-reports/
├── site/
│   └── jacoco/
│
├── esrs-reports/
│   ├── index.html
│   ├── quality.html
│   ├── 2023-12-22/
│   └── 2026-08-30/
│
└── esrs-reports.zip
```

Wenn die zentrale Jenkins-Pipeline bereits entsprechende Verzeichnisse archiviert, können diese direkt übernommen werden.

Andernfalls sind sie zunächst nur im Build-Workspace vorhanden.

## Möglichkeit B – Berichte als Maven-Artefakte veröffentlichen

Das wäre meine bevorzugte Variante, wenn Jenkins bereits `mvn clean deploy` aufruft.

Maven kann neben dem eigentlichen JAR zusätzliche Artefakte veröffentlichen.

Beispielsweise:

```text
esrs-reporting-1.0.0.jar

esrs-reporting-1.0.0-reports.zip

esrs-reporting-1.0.0-quality.zip

esrs-reporting-1.0.0-taxonomy-analysis.zip

esrs-reporting-1.0.0-distribution.zip
```

Dafür kann beispielsweise das `maven-assembly-plugin` verwendet werden.

```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-assembly-plugin</artifactId>
    <version>3.7.1</version>

    <executions>
        <execution>
            <id>create-report-archive</id>
            <phase>verify</phase>

            <goals>
                <goal>single</goal>
            </goals>

            <configuration>
                <descriptors>
                    <descriptor>
                        src/assembly/reports.xml
                    </descriptor>
                </descriptors>

                <attach>true</attach>
            </configuration>
        </execution>
    </executions>
</plugin>
```

Ein zugehöriger Assembly-Descriptor würde definieren, welche Berichte und Ressourcen in das ZIP-Archiv übernommen werden.

Bei einem entsprechend konfigurierten Maven-Deploy würden diese Artefakte anschließend automatisch zusammen mit der Anwendung veröffentlicht.

Ohne zusätzliche Jenkins-Konfiguration.

## Möglichkeit C – JUnit-kompatible Prüfberichte

Viele zentrale Jenkins-Pipelines sammeln bereits automatisch JUnit-XML-Ergebnisse ein.

Dann könnte man zusätzliche Prüfungen als Java-Integrationstests implementieren.

Beispielsweise:

```java
class TaxonomyValidationIT {

    @Test
    void validatesSet1Taxonomy() {
        // Taxonomieprüfung
    }

    @Test
    void validatesDraftTaxonomy() {
        // Taxonomieprüfung
    }

    @Test
    void validatesInlineXbrlReport() {
        // Bericht validieren
    }

    @Test
    void verifiesXbrlRoundtrip() {
        // Fakten vergleichen
    }
}
```

Die tatsächlichen Tests würden dabei die fachlichen Prüfungen durchführen und bei Abweichungen fehlschlagen.

Damit könnte Jenkins auch ohne projektspezifische Anpassungen Ergebnisse wie diese anzeigen, sofern es die Failsafe-Berichte bereits einliest:

| Test | Ergebnis |
|---|---|
| Set-1-Taxonomie | ✅ |
| Draft-Taxonomie | ✅ |
| XBRL-Validierung | ✅ |
| iXBRL-Validierung | ✅ |
| Viewer-Erzeugung | ✅ |
| Faktenvergleich | ✅ |
| OIM-Export | ✅ |
| Berichtspaket | ✅ |

Das vorhandene `maven-failsafe-plugin` bietet dafür bereits eine geeignete Grundlage.

---

# 14. Könnte man vollständig auf Python und PowerShell verzichten?

Wenn im Unternehmen ausschließlich Java und Maven auf den Jenkins-Agents zugelassen sind, würde ich diese Möglichkeit ebenfalls betrachten.

Allerdings muss hier differenziert werden.

| Funktion | Umsetzung ausschließlich mit Java |
|---|---|
| XBRL-Erzeugung | ✅ Bereits vorhanden |
| iXBRL-Erzeugung | ✅ Bereits vorhanden |
| Taxonomieanalyse | ✅ |
| XML-/XSD-Verarbeitung | ✅ |
| Word-Verarbeitung | ✅ Mit docx4j |
| HTML-Generierung | ✅ |
| Mapping-Prüfung | ✅ |
| JSON-Schema-Validierung | ✅ |
| Unit-Tests | ✅ |
| Integrationstests | ✅ |
| Coverage | ✅ |
| Mutationstests | ✅ |
| Quality Dashboard | ✅ |
| ZIP-Berichtspakete | ✅ |
| Browser-Tests | ⚠️ Playwright Java benötigt weitere Laufzeitkomponenten |
| Vollständige Arelle-Validierung | ❌ Arelle basiert auf Python |
| Arelle Viewer Plugin | ❌ Benötigt die entsprechende Arelle-Umgebung |

Für Arelle gäbe es dann drei realistische Varianten.

### Variante 1 – Freigegebene Arelle-Laufzeit

Eine portable, intern bereitgestellte Arelle-Umgebung wird durch Java als separater Prozess gestartet.

### Variante 2 – Zentraler Arelle-Validierungsservice

Ein unternehmensinterner Dienst übernimmt die Validierung.

Die Java-Anwendung könnte beispielsweise einen internen REST-Service aufrufen:

```http
POST /api/xbrl/validate
```

Dieser liefert strukturierte Ergebnisse zurück:

```json
{
  "valid": true,
  "validator": "Arelle",
  "version": "2.48.1",
  "errors": [],
  "warnings": []
}
```

Damit müsste auf dem Jenkins-Agent selbst kein Python installiert sein.

### Variante 3 – Kommerzielle XBRL-Java-Bibliothek

Alternativ könnte eine kommerzielle XBRL-Engine mit Java-API evaluiert werden.

Hier müsste allerdings geprüft werden, ob sämtliche erforderlichen XBRL-, Dimensions-, Formula-, iXBRL-, Viewer- und Validierungsfunktionen gleichwertig unterstützt werden.

Eine reine XML-Schemavalidierung wäre kein vollständiger Ersatz für Arelle.

---

# 15. Welche Teile der aktuellen GitHub Action sind ausschließlich über Maven abbildbar?

| Bestehende Funktion | Über Maven abbildbar | Jenkins-Anpassung notwendig |
|---|---|---|
| Java-Kompilierung | ✅ | Nein |
| Java-Unit-Tests | ✅ | Nein |
| Integrationstests | ✅ | Nein |
| JaCoCo | ✅ | Nein |
| Checkstyle | ✅ | Nein |
| PMD | ✅ | Nein |
| SpotBugs | ✅ | Nein |
| PIT Mutationstests | ✅ | Nein |
| Dokumentationsprüfung | ✅ | Nein* |
| Python-Tests | ✅ | Nein* |
| Taxonomievalidierung | ✅ | Nein* |
| Arelle-Validierung | ✅ | Nein* |
| XBRL-Erzeugung | ✅ | Nein |
| iXBRL-Erzeugung | ✅ | Nein |
| Viewer-Erzeugung | ✅ | Nein* |
| OIM-Export | ✅ | Nein* |
| Browser-Tests | ✅ | Nein* |
| Visuelle Regressionstests | ✅ | Nein* |
| Performance-Benchmarks | ✅ | Nein* |
| Quality Dashboard erzeugen | ✅ | Nein |
| Berichtsarchive erzeugen | ✅ | Nein |
| Nexus-Veröffentlichung | ✅ | Nein, wenn `deploy` bereits eingerichtet ist |
| Jenkins-spezifische HTML-Ansichten | ⚠️ | Gegebenenfalls |
| Separate Jenkins-Stages | ❌ | Ja |
| Jenkins-Agent-Auswahl | ❌ | Ja |
| Jenkins-Trigger | ❌ | Ja |
| Jenkins-Berechtigungen | ❌ | Ja |
| Jenkins-Artefaktaufbewahrung | ❌ | Ja |

\* Vorausgesetzt, die benötigten Laufzeitkomponenten und externen Prozesse sind verfügbar und durch das Unternehmen zugelassen.

Maven kann also die fachlichen und technischen Prüfungen übernehmen, aber nicht sämtliche administrativen Funktionen von Jenkins ersetzen.

Auch die bisherige parallele Ausführung auf mehreren isolierten GitHub-Runnern lässt sich nicht allein durch eine POM identisch nachbilden.

---

# 16. Meine Empfehlung für das konkrete Projekt

Ich würde die Architektur in drei Ausbaustufen entwickeln.

## Stufe 1 – Maven als zentrale Build-Steuerung

- Bestehende POM erweitern
- Vorhandenes `exec-maven-plugin` nutzen
- Python und PowerShell integrieren
- Taxonomievalidierungen einbinden
- Berichtsgenerierung integrieren
- Rekursive Maven-Aufrufe entfernen
- Qualitätsschwellen erhalten
- Automatisches CI-Profil vorsehen
- GitHub Actions auf Maven-Aufrufe reduzieren

**Ziel:**

```bash
mvn clean verify
```

Dieser eine Befehl führt die vollständige technische Qualitätssicherung durch.

## Stufe 2 – Unternehmensintegration

- Abhängigkeiten über Nexus oder Artifactory beziehen
- Arelle-Laufzeit zentral bereitstellen
- EFRAG-Taxonomien versionieren
- Berichte als ZIP-Artefakte bereitstellen
- Prüfungen als JUnit-Ergebnisse ausgeben
- Offline-Fähigkeit sicherstellen
- Reproduzierbare Builds gewährleisten

**Ziel:**

```bash
mvn clean deploy
```

Dieser Befehl erstellt und veröffentlicht die Anwendung inklusive freigegebener zusätzlicher Build-Artefakte.

## Stufe 3 – Fachliche Modularisierung

- Maven-Multi-Module-Projekt
- Taxonomy Registry
- Word-Integration
- Generisches Datenpunkt-Mapping
- Wiederverwendbare Reporting Engine
- Optional zentraler Arelle-Validierungsservice
- Trennung von Software-Build und produktiver Berichtserstellung

---

# 17. Welche Informationen aus dem Unternehmen wären dafür entscheidend?

Bevor ich eine konkrete Implementierung vornehmen würde, wären folgende Rahmenbedingungen wichtig:

| Frage | Warum relevant? |
|---|---|
| Welchen Maven-Befehl führt Jenkins aus? | Bestimmt die verfügbaren Lifecycle-Phasen |
| Gibt es eine verpflichtende Unternehmens-Parent-POM? | Bestimmt Plugin-Konfiguration und Vererbung |
| Welche Maven-Version wird verwendet? | Plugin-Kompatibilität |
| Welche Java-Version ist zugelassen? | Das Projekt benötigt aktuell Java 25 |
| Windows oder Linux? | PowerShell, Browser und externe Laufzeiten |
| Ist Python erlaubt? | Arelle und Assurance |
| Ist PowerShell 7 verfügbar? | Bestehende Skripte |
| Dürfen externe Prozesse gestartet werden? | `exec-maven-plugin` |
| Gibt es Nexus oder Artifactory? | Abhängigkeiten und Berichtspakete |
| Gibt es ein internes PyPI-Repository? | Python-Abhängigkeiten |
| Besteht Internetzugriff? | Externe Ressourcen |
| Werden JUnit-Berichte automatisch eingesammelt? | Darstellung der Testergebnisse |
| Werden Build-Artefakte archiviert? | Bereitstellung der erzeugten Berichte |
| Werden Tests mit `-DskipTests` deaktiviert? | Wirksamkeit der automatischen Prüfungen |
| Welche Build-Timeouts gelten? | Umfang der vollständigen Validierung |

Diese Informationen entscheiden darüber, ob eine reine POM-Erweiterung ausreicht oder ob weitere freigegebene Infrastruktur benötigt wird.

---

# Fazit

**Wenn die Jenkins-Pipeline nicht angepasst werden darf, ist Maven aus meiner Sicht der richtige Ansatz.**

Ich würde für dieses Projekt sogar bevorzugen, zunächst gar kein eigenes Jenkinsfile einzuführen.

Stattdessen sollte das Projekt so aufgebaut sein, dass es mit einem einzigen standardisierten Maven-Befehl vollständig gebaut und geprüft werden kann:

```bash
mvn clean verify
```

Oder einschließlich Veröffentlichung:

```bash
mvn clean deploy
```

Die Zielarchitektur wäre:

| Ebene | Verantwortung |
|---|---|
| Jenkins | Startet Maven und bewertet das Build-Ergebnis |
| Maven | Steuert den vollständigen Build- und Prüfprozess |
| Java | Implementiert die fachliche Reporting Engine |
| Python / Arelle | Übernimmt ergänzende Validierungen |
| EFRAG-Taxonomie | Definiert die fachliche und technische Auszeichnung |
| Word | Definiert das Berichtslayout |
| Nexus / Artifactory | Verwaltet Versionen und Auslieferungsartefakte |

Damit wäre das Projekt nicht nur unabhängig von GitHub Actions, sondern weitgehend unabhängig von **jeder konkreten CI/CD-Plattform**.

Und insbesondere müsste die zentrale Jenkins-Pipeline auch bei zukünftigen Erweiterungen um neue EFRAG-Taxonomien, Word-Vorlagen oder zusätzliche Validierungen nicht angepasst werden, solange diese innerhalb der bereits zugelassenen Build-Umgebung ausgeführt werden können.

---

**Ja, das ist weiterhin möglich.** Allerdings verändern diese Rahmenbedingungen meine Empfehlung für die zukünftige Architektur des Projekts deutlich.

Wenn die Jenkins-Pipeline nicht angepasst werden kann, der Build-Server unter Linux läuft, lediglich Python 3.9 vorhanden ist und möglicherweise kein `pip` zur Verfügung steht, würde ich das Projekt möglichst konsequent in Richtung einer **plattformunabhängigen, Maven-gesteuerten Java-Anwendung mit möglichst wenigen externen Laufzeitabhängigkeiten** weiterentwickeln.

Ich habe mir dazu noch einmal die bestehenden Konfigurationen und den Quellcode angesehen. Es gibt tatsächlich einige konkrete Punkte, die aktuell Probleme verursachen würden.

---

# 1. Bewertung der aktuellen Rahmenbedingungen

| Komponente | Aktuelles Projekt | Unternehmensserver | Bewertung |
|---|---|---|---|
| Betriebssystem | Windows | Linux | 🟡 Anpassungen erforderlich |
| Java | 25 | Unbekannt | 🔴 Unbedingt prüfen |
| Maven | Mindestens 3.9.0 | Unbekannt | 🔴 Unbedingt prüfen |
| Python | 3.12 in der CI | 3.9 | 🔴 Nicht vollständig kompatibel |
| pip | Vorhanden | Vermutlich nicht vorhanden | 🔴 Abhängigkeiten |
| PowerShell | 7.3 oder neuer | Unbekannt | 🔴 Möglicherweise nicht vorhanden |
| Arelle | 2.48.1 | Unbekannt | 🔴 Validierung |
| iXBRL Viewer Plugin | 1.5.11 | Unbekannt | 🔴 Viewer-Erzeugung |
| Chromium | Über Playwright | Unbekannt | 🟡 Browser-Tests |
| Internetzugriff | In GitHub Actions verfügbar | Unbekannt | 🟡 Abhängigkeiten |
| Jenkins-Pipeline | Nicht erforderlich | Nicht veränderbar | 🟢 Über Maven lösbar |
| Administratorrechte | Nicht vorausgesetzt | Vermutlich eingeschränkt | 🟡 Berücksichtigen |
| Nexus / Artifactory | Unbekannt | Vermutlich vorhanden | 🟢 Mögliche Lösung |

Der Wechsel von Windows nach Linux ist dabei noch das kleinere Problem.

**Die größten Herausforderungen sind die verfügbaren Laufzeitumgebungen, die externen Abhängigkeiten und die Berechtigungen des Jenkins-Agents.**

---

# 2. Was funktioniert bereits unter Linux?

Der wesentliche Teil der Anwendung ist in Java implementiert.

| Funktion | Grundsätzlich unter Linux ausführbar |
|---|---|
| Java-Kompilierung | ✅ |
| Maven-Build | ✅ |
| Java-Unit-Tests | ✅ |
| JaCoCo | ✅ |
| Checkstyle | ✅ |
| PMD | ✅ |
| SpotBugs | ✅ |
| PIT Mutationstests | ✅ |
| JSON-Verarbeitung | ✅ |
| Mapping-Verarbeitung | ✅ |
| XML-Verarbeitung | ✅ |
| XBRL-Erzeugung | ✅ |
| iXBRL-Erzeugung | ✅ |
| Java-Taxonomieanalyse | ✅ |
| Java-Visualisierungen | ✅ |
| Zukünftige Word-Verarbeitung mit docx4j | ✅ |
| Arelle-Validierung | ⚠️ Separate Linux-Laufzeit erforderlich |
| Interaktiver Arelle-Viewer | ⚠️ Separate Laufzeit erforderlich |
| Python-Assurance | ⚠️ Kompatible Python-Umgebung erforderlich |
| PowerShell-Skripte | ⚠️ PowerShell Core erforderlich |
| Browser-Tests | ⚠️ Browser und Systembibliotheken erforderlich |

Das ist eine Einschätzung der technischen Portabilität. Ein tatsächlicher Linux-Build wurde bisher nicht von mir ausgeführt.

---

# 3. Erstes konkretes Problem: Java-Version

Die bestehende [pom.xml](../pom.xml#L14) verlangt aktuell Java 25.

```xml
<maven.compiler.release>25</maven.compiler.release>
<maven.compiler.source>25</maven.compiler.source>
<maven.compiler.target>25</maven.compiler.target>
```

Zusätzlich wird über das Maven-Enforcer-Plugin in der [pom.xml](../pom.xml#L90) geprüft:

```xml
<requireJavaVersion>
    <version>[25,)</version>
</requireJavaVersion>

<requireMavenVersion>
    <version>[3.9.0,)</version>
</requireMavenVersion>
```

Falls das Unternehmen beispielsweise folgende Umgebung verwendet:

```text
Java 17
Maven 3.8.6
Python 3.9
```

würde das Projekt bereits vor der eigentlichen Kompilierung scheitern.

## Mögliche Lösungen

| Lösung | Empfehlung |
|---|---|
| Java 25 auf dem Build-Agent verfügbar machen | Sehr gut |
| Vorhandene Maven Toolchains verwenden | Sehr gut, sofern eingerichtet |
| Projekt auf Java 21 kompatibel machen | Sehr interessant |
| Projekt auf Java 17 kompatibel machen | Abhängig vom Quellcode |
| Versionsprüfungen einfach entfernen | Nicht empfehlenswert |

Ich würde unbedingt prüfen, welche Java-Version im Unternehmen tatsächlich freigegeben ist.

**Java 21 wäre beispielsweise eine interessante Zielplattform**, sofern die verwendeten Bibliotheken und Sprachfeatures dies zulassen.

Dafür müsste allerdings zunächst eine Kompatibilitätsanalyse des bestehenden Java-Quellcodes durchgeführt werden. Eine reine Änderung der Versionsnummer in der POM wäre nicht ausreichend.

---

# 4. Zweites konkretes Problem: Python 3.9

Hier gibt es bereits nachweisbare Inkompatibilitäten im bestehenden Projekt.

Die GitHub Action verwendet aktuell Python 3.12.

In [model.py](../scripts/assurance/model.py#L199) existiert beispielsweise folgender Aufruf:

```text
for fact, row in zip(facts, rows, strict=True):
```

Der Parameter `strict=True` wurde erst mit Python 3.10 eingeführt.

Unter Python 3.9 würde das zu folgendem Fehler führen:

```text
TypeError: zip() takes no keyword arguments
```

Weitere entsprechende Verwendungen befinden sich unter anderem in:

- [browser_smoke.py](../scripts/browser_smoke.py)
- [reference_network.py](../scripts/reference_network.py)
- [model.py](../scripts/assurance/model.py#L217)

Hinzu kommen die externen Python-Abhängigkeiten.

## Aktuelle Python-Abhängigkeiten

Aus [requirements.txt](../requirements.txt):

| Bibliothek | Version |
|---|---|
| arelle-release | 2.48.1 |
| ixbrl-viewer | 1.5.11 |
| bottle | 0.13.5 |
| tinycss2 | 1.5.1 |
| jsonschema | 4.21.1 |

Aus [requirements-test.txt](../requirements-test.txt):

| Bibliothek | Version |
|---|---|
| openpyxl | 3.1.5 |
| playwright | 1.62.0 |
| axe-playwright-python | 0.1.10 |
| coverage | 7.10.7 |
| pillow | 13.0.0 |

Für diese festgelegten Versionen müsste zusätzlich geprüft werden, welche Python-Versionen sie unterstützen und ob passende Linux-Binärpakete verfügbar sind.

Python 3.9 hat außerdem im Oktober 2025 sein reguläres Upstream-Supportende erreicht. Unternehmensdistributionen können zwar weiterhin eigene Sicherheitsupdates bereitstellen, die Unterstützung durch neue Python-Bibliotheken nimmt jedoch ab.

**Ich würde daher nicht versuchen, das gesamte Projekt auf Python 3.9 zurückzuentwickeln.**

Das würde langfristig zusätzliche Wartungsprobleme schaffen.

---

# 5. Drittes Problem: Kein pip vorhanden

Ein fehlendes `pip` bedeutet zunächst nur, dass Python-Pakete nicht auf dem üblichen Weg installiert werden können.

Es bedeutet nicht, dass Python-Anwendungen grundsätzlich nicht ausgeführt werden können.

Es gibt mehrere Lösungswege.

## Variante A – Eigene freigegebene Python-Laufzeit als Maven-Artefakt

Das wäre für mich eine der interessantesten Optionen.

Das Unternehmen stellt eine vollständige, geprüfte Python-Laufzeit als internes Artefakt bereit.

Beispielsweise:

```text
Nexus
└── de.unternehmen.reporting
    └── esrs-python-runtime
        └── 1.0.0
            ├── esrs-python-runtime-1.0.0-linux-x64.tar.gz
            └── esrs-python-runtime-1.0.0-windows-x64.zip
```

Das Linux-Artefakt könnte bereits enthalten:

```text
esrs-python-runtime/
├── bin/
│   ├── python3
│   └── arelleCmdLine
│
├── lib/
│   └── python3.12/
│       └── site-packages/
│           ├── arelle/
│           ├── iXBRLViewerPlugin/
│           ├── jsonschema/
│           ├── tinycss2/
│           └── ...
│
└── runtime-manifest.json
```

Maven lädt dieses Artefakt beim Build herunter und entpackt es unter dem Build-Verzeichnis.

Anschließend wird ausschließlich diese Laufzeit verwendet.

```text
target/runtime/python/bin/python3
```

Die vorhandene Python-Version 3.9 auf dem Server wäre damit für die Anwendung irrelevant.

### Vorteile

- Keine systemweite Python-Installation
- Kein systemweites pip erforderlich
- Keine Änderung der vorhandenen Python-Version
- Keine Administratorrechte für eine Systeminstallation erforderlich
- Fest definierte Abhängigkeiten
- Reproduzierbare Builds
- Offline-Betrieb mit internem Repository möglich
- Keine Änderung der Jenkins-Pipeline erforderlich

### Voraussetzungen

- Das Unternehmen erlaubt die Ausführung freigegebener Laufzeitpakete.
- Das Build-Verzeichnis erlaubt die Ausführung von Programmen.
- Das Paket ist für die verwendete Linux-Distribution und CPU-Architektur geeignet.
- Alle benötigten nativen Bibliotheken sind vorhanden oder enthalten.
- Die bereitgestellte Laufzeit ist tatsächlich relocatable, also unabhängig vom ursprünglichen Installationspfad.

**Wichtig:** Es genügt nicht, die vorhandene Windows-Python-Installation oder eine beliebige `.venv` zu kopieren und auf Linux zu entpacken. Eine solche Umgebung ist normalerweise nicht portabel.

---

# 6. Bereitstellung der Python-Laufzeit über Maven

Das könnte beispielsweise über das `maven-dependency-plugin` erfolgen.

```xml
<properties>
    <esrs.runtime.version>1.0.0</esrs.runtime.version>
</properties>
```

```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-dependency-plugin</artifactId>
    <version>3.8.1</version>

    <executions>
        <execution>
            <id>prepare-esrs-runtime</id>
            <phase>initialize</phase>

            <goals>
                <goal>unpack</goal>
            </goals>

            <configuration>
                <artifactItems>
                    <artifactItem>
                        <groupId>
                            de.unternehmen.reporting
                        </groupId>

                        <artifactId>
                            esrs-python-runtime
                        </artifactId>

                        <version>
                            ${esrs.runtime.version}
                        </version>

                        <classifier>linux-x64</classifier>
                        <type>tar.gz</type>

                        <outputDirectory>
                            ${project.build.directory}/runtime
                        </outputDirectory>
                    </artifactItem>
                </artifactItems>
            </configuration>
        </execution>
    </executions>
</plugin>
```

Anschließend können die vorhandenen Python-Skripte über das `exec-maven-plugin` ausgeführt werden.

```xml
<execution>
    <id>validate-documentation</id>
    <phase>test</phase>

    <goals>
        <goal>exec</goal>
    </goals>

    <configuration>
        <executable>${python.executable}</executable>

        <arguments>
            <argument>-B</argument>
            <argument>scripts/check_docs.py</argument>
        </arguments>
    </configuration>
</execution>
```

Die Property verweist auf die bereitgestellte Laufzeit:

```xml
<python.executable>${project.build.directory}/runtime/bin/python3</python.executable>
```

Der Jenkins-Aufruf bleibt unverändert:

```bash
mvn clean install
```

Die gezeigte Konfiguration ist ein Architekturbeispiel. Das interne Laufzeitpaket müsste zunächst erstellt, freigegeben und insbesondere hinsichtlich Ausführungsrechten und nativen Abhängigkeiten getestet werden.

---

# 7. Automatische Unterscheidung zwischen Windows und Linux

Maven kann abhängig vom Betriebssystem automatisch unterschiedliche Profile aktivieren.

Damit wäre weiterhin eine lokale Entwicklung unter Windows möglich, während Jenkins unter Linux arbeitet.

```xml
<profiles>

    <profile>
        <id>windows</id>

        <activation>
            <os>
                <family>Windows</family>
            </os>
        </activation>

        <properties>
            <runtime.classifier>windows-x64</runtime.classifier>
            <runtime.type>zip</runtime.type>

            <python.executable>${project.build.directory}/runtime/python.exe</python.executable>

            <arelle.executable>${project.build.directory}/runtime/Scripts/arelleCmdLine.exe</arelle.executable>
        </properties>
    </profile>

    <profile>
        <id>linux</id>

        <activation>
            <os>
                <name>Linux</name>
            </os>
        </activation>

        <properties>
            <runtime.classifier>linux-x64</runtime.classifier>
            <runtime.type>tar.gz</runtime.type>

            <python.executable>${project.build.directory}/runtime/bin/python3</python.executable>

            <arelle.executable>${project.build.directory}/runtime/bin/arelleCmdLine</arelle.executable>
        </properties>
    </profile>

</profiles>
```

Damit ergibt sich folgendes Verhalten:

| Eigenschaft | Windows lokal | Linux Jenkins |
|---|---|---|
| Maven-Aufruf | `mvn clean verify` | `mvn clean verify` |
| Betriebssystemerkennung | Automatisch | Automatisch |
| Python-Version | 3.12 | 3.12 |
| System-Python erforderlich | Nein | Nein |
| System-pip erforderlich | Nein | Nein |
| Arelle-Version | 2.48.1 | 2.48.1 |
| Java-Anwendung | Identisch | Identisch |
| Taxonomie | Identisch | Identisch |
| Mapping | Identisch | Identisch |

Falls ARM-basierte Linux-Server verwendet werden, müsste zusätzlich die Prozessorarchitektur berücksichtigt werden.

---

# 8. Vierter Punkt: PowerShell unter Linux

PowerShell ist grundsätzlich auch für Linux verfügbar.

Allerdings würde ich die langfristige Architektur nicht davon abhängig machen, dass auf einem Linux-Jenkins-Agent PowerShell installiert ist.

Das bestehende Projekt besitzt mehrere relevante PowerShell-Skripte:

| Skript | Zukünftige Alternative |
|---|---|
| [run-strict-production-gate.ps1](../scripts/run-strict-production-gate.ps1) | Maven-Lifecycle |
| [validate-taxonomy.ps1](../scripts/validate-taxonomy.ps1) | Java/Arelle-Adapter |
| [assert-arelle-version.ps1](../scripts/assert-arelle-version.ps1) | Java-Versionsprüfung |
| [benchmark-pipeline.ps1](../scripts/benchmark-pipeline.ps1) | Java-Integrationstest bzw. Benchmark-Modul |
| [quality-dashboard.ps1](../scripts/quality-dashboard.ps1) | Java-HTML-Generator |
| [start-portal.ps1](../scripts/start-portal.ps1) | Maven-Aufruf oder Java-Launcher |
| [package-signature.ps1](../scripts/package-signature.ps1) | Java-Signaturbibliothek mit Kompatibilitätsprüfung |

Meine Empfehlung wäre:

> PowerShell darf weiterhin als Komfortfunktion für lokale Windows-Entwickler existieren, sollte aber keine zwingende Voraussetzung für den Maven-Build oder den produktiven Betrieb sein.

Damit würde eine komplette Laufzeitabhängigkeit auf Linux entfallen.

---

# 9. Fünfter Punkt: Arelle unter Linux

Arelle ist ein besonders wichtiger Bestandteil des Projekts.

Aktuell gibt es in [PipelineConfig.java](../src/main/java/org/esrs/pipeline/config/PipelineConfig.java#L146) bereits eine Auflösung des Arelle-Kommandos.

Dabei wird unter anderem nach folgendem Windows-Programm gesucht:

```text
arelle/arelle-win-2.48.1/arelleCmdLine.exe
```

Falls dieses nicht vorhanden ist, wird auf das Kommando `arelleCmdLine` zurückgegriffen.

Positiv ist, dass bereits die Umgebungsvariable `ARELLE_CMD` unterstützt wird.

Damit könnte Maven unter Linux explizit das korrekte Kommando bereitstellen.

```xml
<environmentVariables>
    <ARELLE_CMD>${arelle.executable}</ARELLE_CMD>

    <SKIP_ARELLE>false</SKIP_ARELLE>

    <FAIL_ON_VALIDATION_ISSUES>true</FAIL_ON_VALIDATION_ISSUES>

    <REQUIRE_VIEWER_PLUGIN>true</REQUIRE_VIEWER_PLUGIN>

    <IXBRL_VIEWER_PLUGIN>${viewer.plugin.path}</IXBRL_VIEWER_PLUGIN>
</environmentVariables>
```

Das wäre ein vergleichsweise kleiner Eingriff.

Die eigentliche Herausforderung ist die reproduzierbare Bereitstellung von Arelle und des Viewer-Plugins unter Linux.

## Drei mögliche Architekturen

| Variante | Beschreibung | Bewertung |
|---|---|---|
| Lokale Arelle-Installation | Arelle wird zentral auf dem Server installiert | Gut |
| Maven-Runtime-Artefakt | Maven stellt eine freigegebene Laufzeit bereit | Sehr gut |
| Zentraler Arelle-Service | Arelle läuft auf einem separaten internen Server | Sehr gut |

Gerade die letzte Variante könnte im Unternehmensumfeld besonders interessant sein.

---

# 10. Alternative: Arelle als zentraler Unternehmensservice

Wenn auf dem Jenkins-Server grundsätzlich keine Python-Programme ausgeführt werden dürfen, könnte Arelle vollständig ausgelagert werden.

Die Java-Anwendung kommuniziert dann ausschließlich über eine interne Schnittstelle.

## Beispiel

```http
POST /api/v1/xbrl/validate
```

Eingabe:

- XBRL-Instanz
- iXBRL-Bericht
- Taxonomieprofil
- Validierungsparameter

Antwort:

```json
{
  "valid": true,
  "taxonomy": "ESRS-2026-08-30",
  "validator": "Arelle",
  "validatorVersion": "2.48.1",
  "errors": [],
  "warnings": [],
  "facts": 13
}
```

Der Service könnte zusätzlich folgende Aufgaben übernehmen:

- Taxonomievalidierung
- XBRL-Validierung
- iXBRL-Validierung
- Viewer-Erzeugung
- OIM-Konvertierung
- Roundtrip-Vergleich
- Formula-Validierung
- Verwaltung des Arelle-Caches

## Vorteile

- Kein Python auf dem Jenkins-Agent erforderlich
- Kein pip erforderlich
- Kein PowerShell erforderlich
- Zentrale Pflege der Arelle-Version
- Zentrale Verwaltung der Taxonomien
- Zentrale Protokollierung
- Wiederverwendbar für mehrere Anwendungen

## Nachteile

- Zusätzliche Serverkomponente
- Netzwerkabhängigkeit
- Authentifizierung und Berechtigungen
- Anforderungen an Verfügbarkeit
- Datenschutz bei echten Unternehmensberichten
- Getrenntes Versions- und Release-Management

Für einen produktiven Unternehmenseinsatz sollte ein solcher Service ausschließlich innerhalb der freigegebenen Infrastruktur betrieben werden.

---

# 11. Was könnte beim Wechsel von Windows nach Linux noch schiefgehen?

Hier würde ich besonders gründlich testen. Einige Fehler fallen unter Windows überhaupt nicht auf.

## 11.1 Groß- und Kleinschreibung

Windows behandelt Dateinamen standardmäßig nicht case-sensitive.

Linux unterscheidet hingegen beispielsweise:

```text
Report.xhtml
report.xhtml
REPORT.xhtml
```

Unter Windows kann folgender Zugriff funktionieren, obwohl die tatsächliche Schreibweise abweicht:

```java
Path.of("Templates", "Report-Base.xhtml");
```

Unter Linux würde er scheitern, wenn das tatsächliche Verzeichnis und die Datei kleingeschrieben sind.

Besonders betroffen sind:

- XSD-Imports
- Linkbases
- Relative Taxonomiereferenzen
- HTML-Verlinkungen
- CSS-Dateien
- JavaScript-Dateien
- Mapping-Dateien
- Bilder
- Viewer-Ressourcen

Gerade bei XBRL-Taxonomien mit zahlreichen relativen Referenzen ist das ein wichtiger Punkt.

## 11.2 Unterschiedliche Pfadtrenner

Windows:

```text
C:\Reporting\templates\report.xhtml
```

Linux:

```text
/opt/reporting/templates/report.xhtml
```

In Java sollte deshalb konsequent mit `Path` gearbeitet werden.

```java
Path template = Path.of(
    "templates",
    "report.xhtml"
);
```

Nicht:

```java
String template = "templates\\report.xhtml";
```

Für XML-Referenzen, URLs und XHTML-Links müssen wiederum standardisierte URI-Pfade verwendet werden.

## 11.3 Unterschiedliche Zeilenumbrüche

| Betriebssystem | Zeilenumbruch |
|---|---|
| Windows | CRLF |
| Linux | LF |

Das kann insbesondere folgende Bereiche beeinflussen:

- Textvergleiche
- Golden-Master-Tests
- Prüfsummen
- Signaturen
- XML-Ausgaben
- Shell-Skripte
- CSV-Dateien

Ich würde eine projektweite, gezielte `.gitattributes`-Konfiguration empfehlen.

Beispielsweise:

```gitattributes
* text=auto

*.java text eol=lf
*.py text eol=lf
*.sh text eol=lf
*.ps1 text eol=lf

*.docx binary
*.xlsx binary
*.zip binary
*.png binary
*.pdf binary
```

Unveränderte Original-Taxonomiepakete und signierte Quelldateien sollten gesondert behandelt werden, damit deren Byte-Inhalt nicht unbeabsichtigt normalisiert wird.

## 11.4 Dateiberechtigungen

Unter Linux benötigen ausführbare Dateien entsprechende Berechtigungen.

Typische Fehler:

```text
Permission denied
```

```text
Cannot run program: error=13
```

Problematisch kann insbesondere sein, dass der Jenkins-Workspace mit der Option `noexec` eingebunden ist.

Dann kann Maven zwar Dateien entpacken, aber dort keine entsprechenden nativen Programme starten.

In diesem Fall wäre eine explizit freigegebene Laufzeitinstallation oder ein separater Validierungsdienst notwendig.

Eine Maven-Konfiguration kann solche Betriebssystemrichtlinien nicht ersetzen.

## 11.5 Keine Schreibrechte im Benutzerverzeichnis

Arelle, Maven und Playwright verwenden teilweise benutzerspezifische Verzeichnisse für Caches und Konfigurationen.

Ein Jenkins-Servicekonto besitzt möglicherweise kein normales beschreibbares Home-Verzeichnis.

Mögliche Probleme:

- Arelle-Cache kann nicht erstellt werden.
- Browserinstallation schlägt fehl.
- Temporäre Dateien können nicht erzeugt werden.
- Konfigurationen werden nicht gespeichert.
- Mehrere Builds beeinflussen denselben Cache.

Ich würde die benötigten Arbeitsverzeichnisse kontrolliert und pro Build getrennt bereitstellen.

## 11.6 Unterschiedliche Zeichencodierung

Nachhaltigkeitsberichte enthalten zahlreiche Sonderzeichen.

Beispielsweise:

```text
CO₂
tCO₂e
€
Mitarbeiterinnen und Mitarbeiter
Übergangsplan
Energieintensität
```

Bei unterschiedlichen Systemeinstellungen können Darstellungs- und Verarbeitungsfehler entstehen.

In der POM sollte daher mindestens Folgendes definiert werden:

```xml
<properties>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>

    <project.reporting.outputEncoding>UTF-8</project.reporting.outputEncoding>
</properties>
```

Darüber hinaus müssen alle Dateioperationen und externen Prozesse konsistent UTF-8 verwenden.

## 11.7 Unterschiedliche Zahlenformate

| Deutschland | International / USA |
|---|---|
| `12.500,75` | `12,500.75` |
| `31.12.2026` | `12/31/2026` |
| `25,5 %` | `25.5%` |

Linux-Server verwenden häufig andere Locale-Einstellungen als deutsche Windows-Arbeitsplätze.

Bei XBRL kann ein falsch interpretierter Dezimaltrenner zu fachlich falschen Daten führen.

Deshalb würde ich konsequent unterscheiden zwischen:

- Maschinenlesbarem XBRL-Wert
- Sichtbarer Berichtsdarstellung
- iXBRL-Transformation
- Sprach- und Länderformatierung

Die Standard-Locale des Betriebssystems sollte hierfür nicht ausschlaggebend sein.

## 11.8 Zeitzonen

Ein Windows-Arbeitsplatz verwendet möglicherweise:

```text
Europe/Berlin
```

Ein Jenkins-Server dagegen:

```text
UTC
```

Das kann Auswirkungen haben auf:

- Berichtsperioden
- Erstellungsdatum
- Prüfprotokolle
- Dateinamen
- Vergleiche
- Zeitstempel
- Signaturen

Berichtsperioden sollten möglichst als explizite Datumswerte verarbeitet werden und nicht vom aktuellen Betriebssystemdatum abhängen.

---

# 12. Besondere Herausforderung: Browser-Tests unter Linux

Die vorhandene GitHub Action verwendet Playwright und Chromium für:

- Browser-Smoke-Tests
- Screenshot-Vergleiche
- Visuelle Regressionstests
- Prüfung der HTML-Visualisierungen
- Prüfung des interaktiven Viewers
- Prüfung des Assurance Centers

Diese Tests können unter Linux grundsätzlich ausgeführt werden.

Allerdings benötigt Chromium zusätzliche Systembibliotheken.

Dazu gehören je nach Distribution beispielsweise Komponenten für:

- Schriftarten
- GTK
- NSS
- Grafikverarbeitung
- Audio
- X11-Kompatibilität
- Fontconfig

Auch ein Headless-Browser benötigt entsprechende native Abhängigkeiten.

Wenn auf dem Jenkins-Server keine Installation solcher Bibliotheken erlaubt ist, reicht es nicht aus, lediglich Chromium über Maven bereitzustellen.

## Zusätzliches Problem: Screenshot-Vergleiche

Die bisherigen visuellen Referenzen wurden im Windows-basierten Workflow verwendet.

Unter Linux können sich Screenshots bereits durch unterschiedliche Schriftdarstellung unterscheiden.

| Ursache | Auswirkung |
|---|---|
| Andere Schriftarten | Abweichende Textbreiten |
| Andere Schriftglättung | Unterschiedliche Pixel |
| Andere Zeichenabstände | Zeilenumbrüche |
| Andere Browser-Version | Rendering-Abweichungen |
| Andere DPI-Einstellung | Abweichende Größen |
| Fehlende Fonts | Ersatzschriftarten |

Ich würde daher entweder:

- eine einheitliche, kontrollierte Browserumgebung verwenden oder
- getrennte, fachlich geprüfte Windows- und Linux-Referenzbilder verwalten.

Einfach die Fehlertoleranz der Screenshot-Vergleiche zu erhöhen, wäre keine gute Lösung.

---

# 13. Besondere Herausforderung: Zukünftige Word-Berichtsgenerierung unter Linux

Im Hinblick auf die vorherige Frage zur Word-Integration ist Linux grundsätzlich kein Hindernis.

Mit Java-Bibliotheken wie docx4j kann eine DOCX-Datei ohne installierte Microsoft-Word-Anwendung verarbeitet werden.

| Word-Funktion | Linux |
|---|---|
| DOCX einlesen | ✅ |
| Inhaltssteuerelemente auslesen | ✅ |
| EFRAG-Datenpunkte zuordnen | ✅ |
| Texte ersetzen | ✅ |
| Tabellen befüllen | ✅ |
| Dynamische Tabellen erzeugen | ✅ |
| Bilder verarbeiten | ✅ |
| XHTML erzeugen | ✅ |
| iXBRL erzeugen | ✅ |
| Befülltes DOCX speichern | ✅ |
| PDF erzeugen | 🟡 Zusatzaufwand |
| Identische Word-Darstellung | 🟡 Zusatzaufwand |

## Besonders wichtig: Unternehmensschriftarten

Word-Vorlagen verwenden möglicherweise:

- Arial
- Calibri
- Aptos
- Unternehmensschriftarten
- Spezielle Symbolschriftarten

Diese sind auf Linux häufig nicht vorhanden oder nicht für eine serverseitige Installation lizenziert.

Das kann Auswirkungen haben auf:

- Tabellenbreiten
- Seitenumbrüche
- Inhaltsverzeichnisse
- Kopf- und Fußzeilen
- PDF-Ausgaben
- Diagramme
- Sonderzeichen

Deshalb sollte bereits bei der Definition der Word-Vorlagen darauf geachtet werden, dass die verwendeten Schriftarten auch für den Linux-Betrieb technisch und lizenzrechtlich geeignet sind.

---

# 14. Weitere potenzielle Probleme im Unternehmensnetzwerk

Gerade bei XBRL würde ich die folgenden Punkte nicht unterschätzen.

| Problem | Mögliche Auswirkung |
|---|---|
| Kein Internetzugriff | Externe Taxonomiereferenzen fehlen |
| Unternehmensproxy | Downloads schlagen fehl |
| Unternehmenszertifikate | TLS-Verbindungen schlagen fehl |
| Unterschiedliche Java- und Python-Truststores | Java funktioniert, Python nicht |
| Kein Zugriff auf Maven Central | Plugins und Dependencies fehlen |
| Kein Zugriff auf PyPI | Python-Pakete fehlen |
| Eingeschränktes Nexus | Bestimmte Artefakttypen nicht erlaubt |
| Fehlende Plugin-Freigaben | Maven-Plugins werden blockiert |
| Virenschutz | Entpackte Programme werden blockiert |
| Keine Ausführung externer Prozesse | Arelle kann nicht gestartet werden |
| Begrenzter Speicher | Java oder Chromium bricht ab |
| Begrenzter Festplattenspeicher | Visualisierungen oder Caches scheitern |
| Build-Timeout | Vollständige Validierung wird abgebrochen |
| Nicht beschreibbares HOME | Cache- und Konfigurationsprobleme |
| Parallele Builds | Gegenseitiges Überschreiben von Dateien |
| Unterschiedliche CPU-Architektur | Native Programme starten nicht |
| Unterschiedliche glibc-Versionen | Python oder Chromium startet nicht |
| Containerbeschränkungen | Browser oder externe Prozesse scheitern |

Insbesondere bei Arelle und EFRAG-Taxonomien muss sichergestellt werden, dass tatsächlich sämtliche benötigten externen XSD- und Linkbase-Abhängigkeiten kontrolliert verfügbar sind.

Ein lokales Hauptschema allein genügt hierfür nicht unbedingt.

---

# 15. Könnte man langfristig vollständig auf Python verzichten?

**Für einen großen Teil des Projekts: ja.**

Ich würde untersuchen, welche Python-Funktionen langfristig nach Java überführt werden können.

| Aktuelle Funktion | Java-Alternative |
|---|---|
| Dokumentationsprüfung | Java-Datei- und Linkprüfung |
| JSON-Schema-Validierung | Bereits vorhandener JSON-Schema-Validator |
| Excel-Import | Apache POI |
| Word-Import | docx4j |
| HTML-Generierung | Java-Templates |
| Taxonomievergleich | Java |
| Referenznetzwerke | Java |
| Berichtspakete | Java ZIP-API |
| Quality Dashboard | Java |
| Prüfprotokolle | Java |
| Performance-Tests | Java / JMH |
| XML-Verarbeitung | Java DOM / StAX |
| HTML-Verarbeitung | jsoup |
| Browser-Tests | Playwright Java |
| Arelle-Validierung | Externe Engine oder Service |
| iXBRL Viewer Plugin | Arelle-Integration |

Der Vorteil wäre eine erheblich homogenere Technologielandschaft.

Allerdings würde ich nicht sofort sämtliche vorhandenen Python-Funktionen neu entwickeln. Die bestehende fachliche Logik und deren Prüftiefe müssten bei einer Migration erhalten bleiben.

Insbesondere die Assurance-Funktionen sind nicht einfach durch eine gewöhnliche XML-Verarbeitung zu ersetzen.

---

# 16. Eine weitere Möglichkeit: Eigene Maven-Plugins

Falls das Projekt langfristig stärker wachsen soll, könnte man auch ein eigenes XBRL-Maven-Plugin entwickeln.

Beispielsweise:

```xml
<plugin>
    <groupId>org.esrs</groupId>
    <artifactId>xbrl-maven-plugin</artifactId>
    <version>1.0.0</version>

    <executions>

        <execution>
            <id>validate-taxonomy</id>
            <phase>pre-integration-test</phase>
            <goals>
                <goal>validate-taxonomy</goal>
            </goals>
        </execution>

        <execution>
            <id>generate-reports</id>
            <phase>integration-test</phase>
            <goals>
                <goal>generate-reports</goal>
            </goals>
        </execution>

        <execution>
            <id>validate-reports</id>
            <phase>verify</phase>
            <goals>
                <goal>validate-reports</goal>
            </goals>
        </execution>

    </executions>
</plugin>
```

Das ist ein möglicher zukünftiger Eigenentwicklungsansatz, kein bereits vorhandenes Plugin.

Damit könnte man die fachlichen Funktionen direkt über Maven aufrufen.

```bash
mvn xbrl:validate-taxonomy
```

```bash
mvn xbrl:generate-reports
```

```bash
mvn xbrl:validate-reports
```

```bash
mvn xbrl:compare-taxonomies
```

Für Jenkins würde weiterhin der normale Aufruf genügen.

```bash
mvn clean verify
```

Ein eigenes Maven-Plugin würde allerdings nicht automatisch das Problem der Arelle-Laufzeit lösen.

Ich würde diesen Ansatz erst dann verfolgen, wenn mehrere Projekte dieselben XBRL-Build-Funktionen benötigen. Für das bestehende Projekt reichen zunächst die normalen Maven-Plugins.

---

# 17. Was würde ich konkret für das Unternehmen empfehlen?

Ich würde zwischen drei möglichen Zielarchitekturen unterscheiden.

## Variante A – Maven mit bereitgestellter Python-Runtime

| Komponente | Technologie |
|---|---|
| Build | Maven |
| Programmiersprache | Java |
| Python | Eigene freigegebene Runtime 3.12 |
| pip | Auf dem Jenkins-Agent nicht erforderlich |
| Arelle | Bestandteil der Runtime |
| PowerShell | Nicht erforderlich nach Umstellung |
| Browser | Separates freigegebenes Paket |
| Abhängigkeiten | Nexus / Artifactory |
| Jenkins-Anpassung | Keine |

**Vorteil:** Große Teile des vorhandenen Projekts können wiederverwendet werden.

**Nachteil:** Verwaltung betriebssystemspezifischer Laufzeitpakete.

## Variante B – Maven und Java mit zentralem Arelle-Service

| Komponente | Technologie |
|---|---|
| Build | Maven |
| Programmiersprache | Java |
| Python auf Jenkins | Nicht erforderlich nach Migration bzw. Auslagerung |
| pip auf Jenkins | Nicht erforderlich |
| PowerShell | Nicht erforderlich |
| Arelle | Zentraler Validierungsservice |
| Browser-Tests | Separate Testinfrastruktur |
| Abhängigkeiten | Maven / Nexus |
| Jenkins-Anpassung | Keine bei vorhandenen Netzwerkfreigaben |

**Vorteil:** Sehr geringe Anforderungen an den Jenkins-Agent.

**Nachteil:** Zusätzliche Unternehmensinfrastruktur und Anpassungsaufwand.

## Variante C – Vollständig integrierte Java-Lösung

| Komponente | Technologie |
|---|---|
| Build | Maven |
| Programmiersprache | Java |
| Python | Nicht erforderlich |
| pip | Nicht erforderlich |
| PowerShell | Nicht erforderlich |
| XBRL-Validierung | Geeignete Java-XBRL-Engine |
| Viewer | Eigene oder kommerzielle Java-Lösung |
| Abhängigkeiten | Maven / Nexus |

**Vorteil:** Einheitliche Technologielandschaft.

**Nachteil:** Höchster Entwicklungsaufwand, potenzielle Lizenzkosten und notwendige fachliche Gleichwertigkeitsprüfung.

---

## Vergleich der Varianten

| Kriterium | Variante A | Variante B | Variante C |
|---|---|---|---|
| Bestehenden Code wiederverwenden | Sehr hoch | Hoch | Mittel |
| Entwicklungsaufwand | Mittel | Hoch | Sehr hoch |
| Anpassung Jenkins | Nein* | Nein* | Nein* |
| System-Python erforderlich | Nein | Nein | Nein |
| System-pip erforderlich | Nein | Nein | Nein |
| Arelle bleibt erhalten | Ja | Ja | Nein |
| Offline-Betrieb | Gut | Eingeschränkt | Gut |
| Plattformunabhängigkeit | Mittel | Hoch | Sehr hoch |
| Zusätzliche Infrastruktur | Gering | Hoch | Gering |
| Lizenzkosten | Gering | Gering | Potenziell hoch |
| Kurzfristige Realisierbarkeit | Sehr gut | Mittel | Gering |

\* Vorausgesetzt, die jeweilige Lösung ist innerhalb der bestehenden Unternehmensrichtlinien zugelassen.

**Ich würde zunächst Variante A verfolgen und die Architektur so gestalten, dass später auch Variante B möglich ist.**

---

# 18. Was sollte vor der Umsetzung auf dem Linux-Server geprüft werden?

Ich würde zunächst einen einmaligen Environment-Check durch die zuständige Build-Administration durchführen lassen.

Folgende lesende Befehle liefern bereits wichtige Informationen:

### Betriebssystem

```bash
cat /etc/os-release
uname -m
```

### Java und Maven

```bash
java -version
javac -version
mvn -version
```

### Python

```bash
python3 --version
python3 -m pip --version
```

### Weitere Werkzeuge

```bash
command -v pwsh
command -v arelleCmdLine
command -v chromium
```

### Zeichencodierung

```bash
locale
```

### Linux-Laufzeitbibliothek

```bash
ldd --version
```

### Verfügbarer Speicherplatz im Workspace

```bash
df -h .
```

Darüber hinaus sollten folgende organisatorische Fragen geklärt werden:

| Nr. | Information | Priorität |
|---|---|---|
| 1 | Welche Java-Version verwendet Maven tatsächlich? | Sehr hoch |
| 2 | Welche Maven-Version wird verwendet? | Sehr hoch |
| 3 | Welchen Maven-Befehl führt Jenkins aus? | Sehr hoch |
| 4 | Gibt es eine verpflichtende Unternehmens-Parent-POM? | Sehr hoch |
| 5 | Sind externe Prozesse aus Maven erlaubt? | Sehr hoch |
| 6 | Gibt es ein internes Nexus oder Artifactory? | Sehr hoch |
| 7 | Dürfen freigegebene native Laufzeitpakete über Maven bezogen werden? | Sehr hoch |
| 8 | Dürfen Programme im Build-Workspace ausgeführt werden? | Sehr hoch |
| 9 | Welche Linux-Distribution wird eingesetzt? | Hoch |
| 10 | Ist der Agent x86-64 oder ARM64? | Hoch |
| 11 | Ist Internetzugriff erlaubt? | Hoch |
| 12 | Wie hoch ist das Build-Timeout? | Hoch |
| 13 | Welche Speichergrenzen bestehen? | Hoch |
| 14 | Werden Maven-Artefakte automatisch veröffentlicht? | Hoch |
| 15 | Werden JUnit-Ergebnisse automatisch angezeigt? | Mittel |
| 16 | Ist eine separate Validierungsumgebung vorhanden? | Mittel |

---

# 19. Empfohlene Weiterentwicklung des bestehenden Projekts

Ich würde die folgenden Arbeitspakete definieren.

| Phase | Maßnahme | Priorität |
|---|---|---|
| 1 | Kompatibilitätsanalyse Java und Maven | Sehr hoch |
| 2 | Linux-Kompatibilität des bestehenden Java-Codes prüfen | Sehr hoch |
| 3 | Windows-spezifische Pfade und Aufrufe entkoppeln | Sehr hoch |
| 4 | Maven als zentrale Build-Steuerung etablieren | Sehr hoch |
| 5 | Verpflichtende PowerShell-Abhängigkeiten entfernen | Sehr hoch |
| 6 | Plattformabhängige Runtime-Profile definieren | Sehr hoch |
| 7 | Freigegebene Python-/Arelle-Runtime vorbereiten | Sehr hoch |
| 8 | Offline-Taxonomieauflösung sicherstellen | Sehr hoch |
| 9 | Windows- und Linux-Builds vergleichen | Sehr hoch |
| 10 | Plattformunabhängige JUnit-Integrationstests entwickeln | Hoch |
| 11 | Berichtspakete als Maven-Artefakte veröffentlichen | Hoch |
| 12 | Linux-Browser-Tests evaluieren | Hoch |
| 13 | Quality Dashboard nach Java migrieren | Mittel |
| 14 | Weitere Python-Komponenten schrittweise nach Java migrieren | Mittel |
| 15 | Zentralen Arelle-Service evaluieren | Optional |

Besonders wichtig wäre mir dabei, dass die Qualitätssicherung nicht aufgrund fehlender Werkzeuge stillschweigend übersprungen wird.

Wenn beispielsweise Arelle für einen vollständigen Build vorgeschrieben ist und nicht bereitgestellt werden kann, sollte der Build ausdrücklich fehlschlagen und nicht fälschlicherweise als erfolgreich gelten.

---

# 20. Mein bevorzugtes langfristiges Zielbild

Die Mindestanforderungen an einen Unternehmens-Build-Server sollten möglichst gering sein.

| Software auf dem Jenkins-Agent | Erforderlich |
|---|---|
| Linux | ✅ |
| Git | ✅ |
| JDK | ✅ |
| Maven | ✅ |
| Zugriff auf internes Artefaktrepository | ✅ |
| System-Python | ❌ |
| System-pip | ❌ |
| PowerShell | ❌ |
| Systemweit installiertes Arelle | ❌ |
| Installiertes Microsoft Word | ❌ |
| Administratorrechte für den Build | ❌ |
| Öffentlicher Internetzugriff | ❌ |
| Angepasste Jenkins-Pipeline | ❌ |

Zusätzliche Laufzeiten müssten dafür als zugelassene, kompatible Artefakte oder über interne Dienste verfügbar sein. Für vollständige Browser-Tests kommen gegebenenfalls weitere Systemvoraussetzungen hinzu.

Der Aufruf wäre unter Windows und Linux identisch:

```bash
mvn clean verify
```

Und für die Veröffentlichung:

```bash
mvn clean deploy
```

---

# Fazit

**Ja, auch mit Linux, Python 3.9, fehlendem pip und einer unveränderbaren Jenkins-Pipeline ist das Projekt grundsätzlich realisierbar.**

Ich würde allerdings drei grundlegende Architekturentscheidungen treffen:

1. **Maven wird die zentrale und plattformunabhängige Build-Steuerung.**
2. **Java wird die primäre Technologie für möglichst alle fachlichen Report-, Analyse- und Qualitätssicherungsfunktionen.**
3. **Python und Arelle werden als kontrollierte, versionierte Laufzeit oder als interner Service bereitgestellt, unabhängig von der Systeminstallation.**

Die vorhandene Python-Version 3.9 sollte dabei möglichst überhaupt keine Rolle mehr spielen.

Der entscheidende Punkt ist letztlich nicht, ob `pip` auf dem Server installiert ist, sondern **ob das Unternehmen die Ausführung zusätzlicher freigegebener Laufzeitkomponenten erlaubt oder alternativ einen internen Validierungsdienst bereitstellen kann.**

Wenn beides nicht möglich ist, lässt sich der Java-Teil weiterhin betreiben, aber die vollständige bisherige Arelle- und Assurance-Funktionalität nicht ohne weitergehende Architekturänderungen erhalten.
