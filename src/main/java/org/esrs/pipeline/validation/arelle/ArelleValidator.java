package org.esrs.pipeline.validation.arelle;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.esrs.pipeline.model.ValidationIssue;

public class ArelleValidator {
    private final List<String> command;
    private final Duration timeout;
    private final String disclosureSystem;
    private final String logFormat;
    private final String internetConnectivity;

    public ArelleValidator(String command) {
        this(command, null, null, null);
    }

    public ArelleValidator(String command, String disclosureSystem, String logFormat) {
        this(command, disclosureSystem, logFormat, null);
    }

    public ArelleValidator(String command, String disclosureSystem, String logFormat, String internetConnectivity) {
        this(List.of(command), disclosureSystem, logFormat, internetConnectivity, Duration.ofMinutes(5));
    }

    ArelleValidator(List<String> command, String disclosureSystem, String logFormat, String internetConnectivity, Duration timeout) {
        this.command = List.copyOf(command);
        this.timeout = timeout;
        this.disclosureSystem = disclosureSystem;
        this.logFormat = logFormat;
        this.internetConnectivity = internetConnectivity;
    }

    public List<ValidationIssue> validate(Path reportFile, Path taxonomyPackageRoot, Path logFile) throws IOException, InterruptedException {
        Path directory = logFile.toAbsolutePath().getParent();
        Files.createDirectories(directory);
        Files.deleteIfExists(logFile);
        List<String> cmd = new ArrayList<>(command);
        cmd.add("--file");
        cmd.add(reportFile.toString());
        cmd.add("--validate");
        cmd.add("--utr");

        if (disclosureSystem != null && !disclosureSystem.isBlank()) {
            cmd.add("--disclosureSystem");
            cmd.add(disclosureSystem);
        }

        cmd.add("--packages");
        cmd.add(taxonomyPackageRoot.toString());
        cmd.add("--logFile");
        cmd.add(logFile.toString());
        cmd.add("--logFileMode");
        cmd.add("w");

        if (logFormat != null && !logFormat.isBlank()) {
            cmd.add("--logFormat");
            cmd.add(logFormat);
        }

        if (internetConnectivity != null && !internetConnectivity.isBlank()) {
            cmd.add("--internetConnectivity=" + internetConnectivity);
        }

        Path output = Files.createTempFile(directory, "arelle-stdout-", ".txt");
        try {
            return run(cmd, logFile, output);
        } finally {
            Files.deleteIfExists(output);
        }
    }

    private List<ValidationIssue> run(List<String> cmd, Path logFile, Path output) throws IOException, InterruptedException {
        Process process;
        try {
            process = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(output.toFile()).start();
        } catch (IOException e) {
            return List.of(new ValidationIssue("ERROR", "ARELLE_EXEC", "Arelle command failed to start: " + e.getMessage()));
        }

        try {
            if (!process.waitFor(timeout)) {
                return List.of(new ValidationIssue("ERROR", "ARELLE_TIMEOUT", "Arelle exceeded " + timeout + "."));
            }
        } finally {
            if (process.isAlive()) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly().waitFor(Duration.ofSeconds(5));
            }
        }

        String processOutput;
        try (InputStream inputStream = Files.newInputStream(output)) {
            processOutput = new String(inputStream.readNBytes(4096), StandardCharsets.UTF_8);
        }

        int code = process.exitValue();
        List<ValidationIssue> parsed = new ArrayList<>(new ValidationReportParser().parse(logFile));

        if (code != 0) {
            parsed.add(0, new ValidationIssue(
                "ERROR",
                "ARELLE_EXIT",
                "Arelle exited with code " + code + ". Output: " + compact(processOutput)
            ));
            return parsed;
        }

        if (hasCode(parsed, "ARELLE_LOG_MISSING") || hasCode(parsed, "ARELLE_LOG_EMPTY")) {
            parsed.add(0, new ValidationIssue(
                "ERROR",
                "ARELLE_EVIDENCE_MISSING",
                "Arelle returned success but did not provide parseable validation evidence in log output."
            ));
        }

        if (!processOutput.isBlank()) {
            parsed.add(new ValidationIssue("INFO", "ARELLE_STDOUT", compact(processOutput)));
        }
        return parsed;
    }

    private boolean hasCode(List<ValidationIssue> issues, String code) {
        for (ValidationIssue issue : issues) {
            if (code.equalsIgnoreCase(issue.code())) {
                return true;
            }
        }
        return false;
    }

    private String compact(String input) {
        String normalized = input.replaceAll("\\s+", " ").trim();
        if (normalized.length() <= 400) {
            return normalized;
        }
        return normalized.substring(0, 400) + "...";
    }
}
