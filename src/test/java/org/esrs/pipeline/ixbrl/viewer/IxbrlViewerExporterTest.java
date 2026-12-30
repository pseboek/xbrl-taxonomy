package org.esrs.pipeline.ixbrl.viewer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
        var command = List.of(ProcessHandle.current().info().command().orElseThrow(),
            "-cp", Path.of(FakePlugin.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString(),
            FakePlugin.class.getName(), mode);
        Path source = Files.writeString(directory.resolve("report.xhtml"), "<ix:nonNumeric/>");
        return new IxbrlViewerExporter(command, null, null, timeout).export(source, directory.resolve("viewer.html"));
    }

    public static class FakePlugin {
        public static void main(String[] args) throws Exception {
            Path output = Path.of(args[List.of(args).indexOf("--save-viewer") + 1]);
            switch (args[0]) {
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
