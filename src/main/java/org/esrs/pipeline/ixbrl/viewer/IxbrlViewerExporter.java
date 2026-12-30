package org.esrs.pipeline.ixbrl.viewer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public class IxbrlViewerExporter {
    private final List<String> arelleCommand;
    private final Duration timeout;
    private final String viewerPlugin;
    private final String internetConnectivity;

    public IxbrlViewerExporter(String arelleCommand) {
        this(arelleCommand, "iXBRLViewerPlugin", null);
    }

    public IxbrlViewerExporter(String arelleCommand, String viewerPlugin) {
        this(arelleCommand, viewerPlugin, null);
    }

    public IxbrlViewerExporter(String arelleCommand, String viewerPlugin, String internetConnectivity) {
        this(List.of(arelleCommand), viewerPlugin, internetConnectivity, Duration.ofMinutes(5));
    }

    IxbrlViewerExporter(List<String> arelleCommand, String viewerPlugin, String internetConnectivity, Duration timeout) {
        this.arelleCommand = List.copyOf(arelleCommand);
        this.timeout = timeout;
        this.viewerPlugin = (viewerPlugin == null || viewerPlugin.isBlank()) ? "iXBRLViewerPlugin" : viewerPlugin;
        this.internetConnectivity = internetConnectivity;
    }

    public ViewerExportResult export(Path ixbrlXhtml, Path htmlOutput) throws IOException, InterruptedException {
        Files.createDirectories(htmlOutput.toAbsolutePath().getParent());
        String sourceContent = Files.readString(ixbrlXhtml, StandardCharsets.UTF_8);
        boolean sourceHasInlineFacts = sourceContent.contains("<ix:nonFraction") || sourceContent.contains("<ix:nonNumeric");

        List<String> cmd = new ArrayList<>(arelleCommand);
        cmd.add("--plugins");
        cmd.add(viewerPlugin);
        cmd.add("--file");
        cmd.add(ixbrlXhtml.toString());
        cmd.add("--save-viewer");
        cmd.add(htmlOutput.toString());
        Path viewerScript = resolveBundledViewerScript();
        if (viewerScript != null) {
            cmd.add("--viewer-url");
            cmd.add(viewerScript.toString());
        }
        if (internetConnectivity != null && !internetConnectivity.isBlank()) {
            cmd.add("--internetConnectivity=" + internetConnectivity);
        }

        int code = -1;
        boolean fallback = false;
        String reason = "";

        if (Files.isRegularFile(htmlOutput)) {
            Files.delete(htmlOutput);
        }
        try {
            Process process = new ProcessBuilder(cmd)
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start();
            try {
                if (process.waitFor(timeout)) {
                    code = process.exitValue();
                } else {
                    reason = "Viewer export timed out after " + timeout;
                }
            } finally {
                if (process.isAlive()) {
                    process.descendants().forEach(ProcessHandle::destroyForcibly);
                    process.destroyForcibly().waitFor(Duration.ofSeconds(5));
                }
            }
        } catch (IOException e) {
            fallback = true;
            reason = "Failed to start viewer export command: " + e.getMessage();
        }

        if (code != 0 || !Files.isRegularFile(htmlOutput)) {
            fallback = true;
            if (reason.isBlank()) {
                reason = code == 0 ? "Viewer export produced no output."
                    : "Viewer plugin not available or export command returned code " + code;
            }
        } else {
            String viewerHtml = Files.readString(htmlOutput, StandardCharsets.UTF_8);
            if (!isUsableViewerOutput(viewerHtml, sourceHasInlineFacts)) {
                fallback = true;
                reason = "Viewer export produced unusable payload (missing viewer JSON or empty fact payload).";
            }
        }

        if (fallback) {
            // Fallback artifact keeps the pipeline deterministic when the plugin is unavailable.
            Files.writeString(
                htmlOutput,
                "<!doctype html><html><head><meta charset=\"utf-8\"><title>Viewer Export Fallback</title></head>"
                    + "<body><h1>Viewer export fallback</h1><p>Arelle iXBRL viewer export failed or produced unusable output.</p>"
                    + "<p>Source: " + ixbrlXhtml.getFileName() + "</p></body></html>",
                StandardCharsets.UTF_8
            );
        }

        return new ViewerExportResult(fallback, code, reason);
    }

    private Path resolveBundledViewerScript() {
        Path configuredPlugin = Path.of(viewerPlugin);
        Path pluginDirectory = Files.isDirectory(configuredPlugin)
            ? configuredPlugin
            : configuredPlugin.getFileName().toString().equalsIgnoreCase("__init__.py")
                ? configuredPlugin.getParent()
                : null;
        if (pluginDirectory == null) {
            return null;
        }

        Path viewerScript = pluginDirectory.resolve("viewer").resolve("dist").resolve("ixbrlviewer.js");
        return Files.isRegularFile(viewerScript) ? viewerScript.toAbsolutePath().normalize() : null;
    }

    private boolean isUsableViewerOutput(String html, boolean sourceHasInlineFacts) {
        if (!html.contains("application/x.ixbrl-viewer+json")) {
            return false;
        }
        if (sourceHasInlineFacts && html.contains("\"facts\": {}")) {
            return false;
        }
        return true;
    }

    public record ViewerExportResult(boolean fallbackUsed, int processExitCode, String reason) {
    }
}
