package org.esrs.pipeline.ixbrl.viewer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IxbrlViewerExporterTest {
    private static final String VIEWER = "<script type=\"application/x.ixbrl-viewer+json\">{\"facts\": {\"id\": {}}}</script>";

    @TempDir
    Path directory;

    @Test
    void missingExecutableProducesReadableFallback() throws Exception {
        Path source = Files.writeString(directory.resolve("report.xhtml"), "<ix:nonFraction/>");
        Path output = directory.resolve("viewer.html");
        var result = new IxbrlViewerExporter(directory.resolve("missing").toString()).export(source, output);
        assertTrue(result.fallbackUsed());
        assertEquals(-1, result.processExitCode());
        assertTrue(result.reason().contains("Failed to start"));
        assertTrue(Files.readString(output).contains("Source: report.xhtml"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"empty", "plain"})
    void replacesUnusableViewerEvenAfterSuccessfulExit(String mode) throws Exception {
        var result = export(mode, Duration.ofSeconds(10));
        assertEquals(0, result.processExitCode());
        assertTrue(result.fallbackUsed());
        assertTrue(result.reason().contains("unusable payload"));
        assertTrue(Files.readString(directory.resolve("viewer.html")).contains("Viewer export fallback"));
    }

    @Test
    void offlineExportFindsBundledScriptBesidePluginInitializer() throws Exception {
        Path plugin = Files.createFile(directory.resolve("__init__.py"));
        Files.createFile(Files.createDirectories(directory.resolve("viewer/dist")).resolve("ixbrlviewer.js"));
        var result = export("offline", Duration.ofSeconds(10), plugin.toString(), "offline");
        assertFalse(result.fallbackUsed(), result.reason());
        assertEquals(VIEWER, Files.readString(directory.resolve("viewer.html")));
    }

    @Test
    void successfulExitWithoutOutputCannotReusePreviousViewer() throws Exception {
        Files.writeString(directory.resolve("viewer.html"), VIEWER);
        var result = export("noop", Duration.ofSeconds(10));
        assertTrue(result.fallbackUsed());
        assertEquals(0, result.processExitCode());
        assertTrue(Files.readString(directory.resolve("viewer.html")).contains("Viewer export fallback"));
    }

    @Test
    void verbosePluginCanFinishAndPublishViewer() throws Exception {
        var result = export("verbose", Duration.ofSeconds(10));
        assertFalse(result.fallbackUsed(), result.reason());
        assertEquals(VIEWER, Files.readString(directory.resolve("viewer.html")));
    }

    @Test
    void timeoutStopsPluginAndReplacesPartialOutput() throws Exception {
        var result = export("hang", Duration.ofSeconds(2));
        assertTrue(result.fallbackUsed());
        assertEquals(-1, result.processExitCode());
        assertTrue(result.reason().contains("timed out"));
        assertTrue(Files.readString(directory.resolve("viewer.html")).contains("Viewer export fallback"));
        long pid = Long.parseLong(Files.readString(directory.resolve("pid")));
        assertFalse(ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false));
    }

    private IxbrlViewerExporter.ViewerExportResult export(String mode, Duration timeout) throws Exception {
        return export(mode, timeout, null, null);
    }

    private IxbrlViewerExporter.ViewerExportResult export(String mode, Duration timeout,
                                                          String plugin, String connectivity) throws Exception {
        var command = List.of(ProcessHandle.current().info().command().orElseThrow(),
            "-cp", Path.of(FakePlugin.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString(),
            FakePlugin.class.getName(), mode);
        Path source = Files.writeString(directory.resolve("report.xhtml"), "<ix:nonNumeric/>");
        return new IxbrlViewerExporter(command, plugin, connectivity, timeout).export(source, directory.resolve("viewer.html"));
    }

    public static class FakePlugin {
        public static void main(String[] args) throws Exception {
            Path output = Path.of(args[List.of(args).indexOf("--save-viewer") + 1]);
            switch (args[0]) {
                case "empty" -> Files.writeString(output, VIEWER.replace("{\"id\": {}}", "{}"));
                case "plain" -> Files.writeString(output, "<html>no viewer</html>");
                case "offline" -> {
                    var options = List.of(args);
                    var script = output.resolveSibling("viewer/dist/ixbrlviewer.js");
                    if (options.contains("--internetConnectivity=offline") && options.contains("--viewer-url")
                            && Path.of(args[options.indexOf("--viewer-url") + 1]).equals(script)) {
                        Files.writeString(output, VIEWER);
                    }
                }
                case "verbose" -> {
                    System.out.print("x".repeat(1_000_000));
                    System.err.print("y".repeat(1_000_000));
                    Files.writeString(output, VIEWER);
                }
                case "hang" -> {
                    Files.writeString(output.resolveSibling("pid"), Long.toString(ProcessHandle.current().pid()));
                    Files.writeString(output, VIEWER);
                    Thread.sleep(30_000);
                }
            }
        }
    }
}
