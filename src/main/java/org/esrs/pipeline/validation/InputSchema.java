package org.esrs.pipeline.validation;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SchemaValidatorsConfig;
import com.networknt.schema.SpecVersion;

public final class InputSchema {
    private static final ObjectMapper JSON = new ObjectMapper()
        .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
        .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
        .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    private static final JsonSchemaFactory FACTORY = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012);
    private static final SchemaValidatorsConfig CONFIG = SchemaValidatorsConfig.builder()
        .formatAssertionsEnabled(true).build();

    public static final InputSchema REPORT = new InputSchema("report-input");
    public static final InputSchema MAPPING = new InputSchema("mapping");
    public static final InputSchema LAYOUT = new InputSchema("layout-map");
    public static final InputSchema SCOPE = new InputSchema("scope");

    private final JsonSchema schema;

    private InputSchema(String name) {
        String resource = "/schemas/" + name + ".schema.json";
        try (InputStream stream = InputSchema.class.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IllegalStateException("Missing bundled schema: " + resource);
            }
            schema = FACTORY.getSchema(stream, CONFIG);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load schema: " + resource, e);
        }
    }

    public JsonNode read(Path path) throws IOException {
        try (InputStream stream = Files.newInputStream(path)) {
            return read(stream, path.toString());
        }
    }

    public JsonNode read(InputStream stream, String source) throws IOException {
        JsonNode root;
        try {
            root = JSON.readTree(stream);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Invalid JSON in " + source + ": " + e.getMessage(), e);
        }
        if (root == null || root.isMissingNode()) {
            throw new IllegalArgumentException("Empty JSON document: " + source);
        }
        validate(root, source);
        return root;
    }

    public void validate(JsonNode root, String source) {
        var errors = schema.validate(root);
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("Schema validation failed for " + source + ": "
                + errors.iterator().next().getMessage());
        }
    }
}
