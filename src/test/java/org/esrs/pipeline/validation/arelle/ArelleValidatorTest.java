package org.esrs.pipeline.validation.arelle;

import org.esrs.pipeline.model.ValidationIssue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArelleValidatorTest {
    @Test
    void shouldReturnExecutionErrorWhenCommandIsMissing() throws Exception {
        ArelleValidator validator = new ArelleValidator("missing-arelle-command-xyz");
        Path reportFile = Path.of("dummy-report.xml");
        Path logFile = Path.of("target", "missing-command.log");

        List<ValidationIssue> issues = validator.validate(reportFile, Path.of("."), logFile);
        assertTrue(issues.stream().anyMatch(i -> "ARELLE_EXEC".equals(i.code())));
    }

    @Test
    void staleLogAndStdoutCannotProveValidation() throws Exception {
        Path log = Path.of("target", "stale.log");
        Files.writeString(log, "[info] validated in 6,00 secs - report.xhtml");
        var issues = fakeValidator("stdout", Duration.ofSeconds(15)).validate(Path.of("report.xhtml"), Path.of("."), log);
        assertFalse(Files.exists(log));
        assertTrue(issues.stream().anyMatch(i -> "ARELLE_EVIDENCE_MISSING".equals(i.code()) && "ERROR".equals(i.severity())));
        assertTrue(issues.stream().anyMatch(i -> "ARELLE_STDOUT".equals(i.code())));
    }

    @Test
    void acceptsCompletedLogWithConfiguredOptionsAndNoStdout(@TempDir Path root) throws Exception {
        var validator = new ArelleValidator(fakeCommand("complete"), "esef", "%(message)s", "offline",
            Duration.ofSeconds(15));
        var issues = validator.validate(Path.of("report.xhtml"), root, root.resolve("validation.log"));

        assertEquals(List.of(new ValidationIssue("INFO", "ARELLE", "[info] validated in 1 secs")), issues);
    }

    @Test
    void nonzeroExitOverridesCompletedLogAndBoundsDiagnostics(@TempDir Path root) throws Exception {
        var validator = new ArelleValidator(fakeCommand("failure"), " ", "", " ", Duration.ofSeconds(15));
        var issues = validator.validate(Path.of("report.xhtml"), root, root.resolve("validation.log"));

        assertEquals("ARELLE_EXIT", issues.getFirst().code());
        assertEquals("ERROR", issues.getFirst().severity());
        assertTrue(issues.getFirst().message().contains("code 7"));
        assertTrue(issues.getFirst().message().endsWith("x".repeat(400) + "..."));
        assertTrue(issues.stream().anyMatch(i -> "ARELLE".equals(i.code())));
    }

    @Test
    void timesOutWhileProcessHoldsOutputOpen() throws Exception {
        var issues = fakeValidator("hang", Duration.ofMillis(300))
            .validate(Path.of("report.xhtml"), Path.of("."), Path.of("target", "timeout.log"));
        assertTrue(issues.stream().anyMatch(i -> "ARELLE_TIMEOUT".equals(i.code()) && "ERROR".equals(i.severity())));
    }

    private ArelleValidator fakeValidator(String mode, Duration timeout) {
        return new ArelleValidator(fakeCommand(mode), null, null, null, timeout);
    }

    private List<String> fakeCommand(String mode) {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        return List.of(java, "-cp", System.getProperty("java.class.path"), ArelleValidatorTest.class.getName(), mode);
    }

    public static void main(String[] args) throws Exception {
        if ("complete".equals(args[0]) || "failure".equals(args[0])) {
            List<String> options = List.of(args);
            Path log = Path.of(args[options.indexOf("--logFile") + 1]);
            Files.writeString(log, "[info] validated in 1 secs");
            if ("failure".equals(args[0])) {
                if (options.contains("--disclosureSystem") || options.contains("--logFormat")
                    || options.stream().anyMatch(s -> s.startsWith("--internetConnectivity"))) {
                    throw new IllegalArgumentException("Unexpected blank options");
                }
                System.err.println("x".repeat(450));
                System.exit(7);
            }
            assertEquals("esef", args[options.indexOf("--disclosureSystem") + 1]);
            assertEquals("%(message)s", args[options.indexOf("--logFormat") + 1]);
            assertTrue(options.contains("--internetConnectivity=offline"));
            assertTrue(options.contains("--utr"));
            return;
        }
        System.out.println("[info] validated in 6,00 secs - report.xhtml");
        if ("hang".equals(args[0])) {
            Thread.sleep(10000);
        }
    }
}
