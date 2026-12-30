package org.esrs.pipeline.validation.arelle;

import org.esrs.pipeline.model.ValidationIssue;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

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
    void timesOutWhileProcessHoldsOutputOpen() throws Exception {
        var issues = fakeValidator("hang", Duration.ofMillis(300))
            .validate(Path.of("report.xhtml"), Path.of("."), Path.of("target", "timeout.log"));
        assertTrue(issues.stream().anyMatch(i -> "ARELLE_TIMEOUT".equals(i.code()) && "ERROR".equals(i.severity())));
    }

    private ArelleValidator fakeValidator(String mode, Duration timeout) {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        return new ArelleValidator(List.of(java, "-cp", System.getProperty("java.class.path"),
            ArelleValidatorTest.class.getName(), mode), null, null, null, timeout);
    }

    public static void main(String[] args) throws InterruptedException {
        System.out.println("[info] validated in 6,00 secs - report.xhtml");
        if ("hang".equals(args[0])) {
            Thread.sleep(10000);
        }
    }
}
