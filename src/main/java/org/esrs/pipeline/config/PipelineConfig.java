package org.esrs.pipeline.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;

public record PipelineConfig(
    Path root,
    Path inputJson,
    Path mappingFile,
    Path templateFile,
    Path layoutMap,
    Path outputDir,
    Path taxonomyRoot,
    Path mappingScopeFile,
    String arelleVersion,
    String arelleCommand,
    boolean skipArelle,
    boolean failOnValidationIssues,
    boolean requireViewerPlugin,
    boolean enforceMappingScope,
    String arelleDisclosureSystem,
    String arelleLogFormat,
    String arelleInternetConnectivity,
    String ixbrlViewerPlugin,
    boolean skipTaxonomyVisualization
) {
    public static PipelineConfig load(Path root) throws IOException {
        return load(root, System.getenv());
    }

    static PipelineConfig load(Path root, Map<String, String> env) throws IOException {
        Properties defaults = loadDefaults();
        String profile = get(defaults, env, "pipeline.profile", "PIPELINE_PROFILE");
        if (!"set1".equalsIgnoreCase(profile) && !"draft".equalsIgnoreCase(profile)) {
            throw new IllegalArgumentException("PIPELINE_PROFILE must be set1 or draft, got: " + profile);
        }
        String prefix = "draft".equalsIgnoreCase(profile) ? "pipeline.draft." : "pipeline.";

        Path resolvedRoot = root.toAbsolutePath().normalize();
        Path inputJson = resolvedRoot.resolve(getForProfile(defaults, env, prefix, "inputJson", "PIPELINE_INPUT_JSON"));
        Path mappingFile = resolvedRoot.resolve(getForProfile(defaults, env, prefix, "mappingFile", "PIPELINE_MAPPING_FILE"));
        Path templateFile = resolvedRoot.resolve(getForProfile(defaults, env, "pipeline.", "templateFile", "PIPELINE_TEMPLATE_FILE"));
        Path layoutMap = resolvedRoot.resolve(getForProfile(defaults, env, "pipeline.", "layoutMap", "PIPELINE_LAYOUT_MAP"));
        Path outputDir = resolvedRoot.resolve(getForProfile(defaults, env, prefix, "outputDir", "PIPELINE_OUTPUT_DIR"));
        Path taxonomyRoot = resolvedRoot.resolve(getForProfile(defaults, env, prefix, "taxonomyRoot", "PIPELINE_TAXONOMY_ROOT"));
        Path mappingScopeFile = resolvedRoot.resolve(
            getForProfile(defaults, env, prefix, "mappingScopeFile", "PIPELINE_MAPPING_SCOPE_FILE")
        );

        String arelleVersion = get(defaults, env, "pipeline.arelle.version", "ARELLE_VERSION");
        String arelleCommand = resolveArelleCommand(resolvedRoot, defaults, env, arelleVersion);
        boolean skipArelle = getBoolean(defaults, env, "pipeline.arelle.skip", "SKIP_ARELLE");
        boolean failOnValidationIssues = getBoolean(defaults, env, "pipeline.validation.failOnIssues", "FAIL_ON_VALIDATION_ISSUES");
        boolean requireViewerPlugin = getBoolean(defaults, env, "pipeline.viewer.requirePlugin", "REQUIRE_VIEWER_PLUGIN");
        boolean enforceMappingScope = getBoolean(defaults, env, "pipeline.mappingScope.enforce", "ENFORCE_MAPPING_SCOPE");
        boolean skipTaxonomyVisualization = getBoolean(defaults, env, "pipeline.visualization.skip", "SKIP_TAXONOMY_VISUALIZATION");

        String disclosureSystem = get(defaults, env, "pipeline.arelle.disclosureSystem", "ARELLE_DISCLOSURE_SYSTEM");
        String logFormat = get(defaults, env, "pipeline.arelle.logFormat", "ARELLE_LOG_FORMAT");
        String internetConnectivity = get(defaults, env, "pipeline.arelle.internetConnectivity", "ARELLE_INTERNET_CONNECTIVITY");
        String viewerPlugin = get(defaults, env, "pipeline.viewer.plugin", "IXBRL_VIEWER_PLUGIN");

        return new PipelineConfig(
            resolvedRoot,
            inputJson,
            mappingFile,
            templateFile,
            layoutMap,
            outputDir,
            taxonomyRoot,
            mappingScopeFile,
            arelleVersion,
            arelleCommand,
            skipArelle,
            failOnValidationIssues,
            requireViewerPlugin,
            enforceMappingScope,
            toNullable(disclosureSystem),
            toNullable(logFormat),
            toNullable(internetConnectivity),
            toNullable(viewerPlugin),
            skipTaxonomyVisualization
        );
    }

    public void validate() {
        if (!skipArelle && (arelleCommand == null || arelleCommand.isBlank())) {
            throw new IllegalArgumentException("ARELLE_CMD must be configured when SKIP_ARELLE=false.");
        }

        if (requireViewerPlugin && (ixbrlViewerPlugin == null || ixbrlViewerPlugin.isBlank())) {
            throw new IllegalArgumentException("IXBRL_VIEWER_PLUGIN must be configured when REQUIRE_VIEWER_PLUGIN=true.");
        }

        if (failOnValidationIssues && !skipArelle && (arelleCommand == null || arelleCommand.isBlank())) {
            throw new IllegalArgumentException("FAIL_ON_VALIDATION_ISSUES requires a valid ARELLE_CMD when Arelle is enabled.");
        }

        if (root == null || !root.toFile().exists()) {
            throw new IllegalArgumentException("Root path does not exist: " + root);
        }
    }

    private static Properties loadDefaults() throws IOException {
        Properties properties = new Properties();
        try (InputStream in = PipelineConfig.class.getResourceAsStream("/pipeline-defaults.properties")) {
            if (in == null) {
                throw new IOException("Missing configuration resource: /pipeline-defaults.properties");
            }
            properties.load(in);
        }
        return properties;
    }

    private static String get(Properties defaults, Map<String, String> env, String key, String envName) {
        String envValue = env.get(envName);
        if (envValue != null) {
            return envValue;
        }
        return defaults.getProperty(key);
    }

    private static String getForProfile(Properties defaults,
                                        Map<String, String> env,
                                        String prefix,
                                        String key,
                                        String envName) {
        String envValue = env.get(envName);
        if (envValue != null) {
            return envValue;
        }
        return defaults.getProperty(prefix + key, defaults.getProperty("pipeline." + key));
    }

    private static boolean getBoolean(Properties defaults, Map<String, String> env, String key, String envName) {
        String value = get(defaults, env, key, envName);
        return value != null && !value.isBlank() && Boolean.parseBoolean(value);
    }

    private static String resolveArelleCommand(Path root,
                                               Properties defaults,
                                               Map<String, String> env,
                                               String version) {
        if (env.containsKey("ARELLE_CMD")) {
            return env.get("ARELLE_CMD");
        }

        String configuredCommand = defaults.getProperty("pipeline.arelle.command");
        if (configuredCommand != null && !configuredCommand.isBlank()) {
            return configuredCommand;
        }

        String resolvedVersion = version == null || version.isBlank() ? "2.48.1" : version.trim();
        Path bundledCommand = root.resolve("arelle")
            .resolve("arelle-win-" + resolvedVersion)
            .resolve("arelleCmdLine.exe");
        return Files.isRegularFile(bundledCommand)
            ? bundledCommand.toAbsolutePath().normalize().toString()
            : "arelleCmdLine";
    }

    private static String toNullable(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value;
    }
}