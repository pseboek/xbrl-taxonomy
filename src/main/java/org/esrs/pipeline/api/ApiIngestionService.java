package org.esrs.pipeline.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.esrs.pipeline.model.ReportEnvelope;
import org.esrs.pipeline.validation.InputSchema;

import java.io.IOException;
import java.nio.file.Path;

public class ApiIngestionService {
    private final ObjectMapper objectMapper;

    public ApiIngestionService() {
        this.objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule());
    }

    public ReportEnvelope loadFromJson(Path inputPath) throws IOException {
        return objectMapper.treeToValue(InputSchema.REPORT.read(inputPath), ReportEnvelope.class);
    }
}
