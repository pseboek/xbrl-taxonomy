package org.esrs.pipeline.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.esrs.pipeline.model.ReportEnvelope;
import org.esrs.pipeline.validation.InputSchema;

import java.io.IOException;
import java.nio.file.Path;

public class ApiIngestionService {
    private final ObjectMapper objectMapper;

    public ApiIngestionService() {
        this.objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .setSerializationInclusion(JsonInclude.Include.NON_NULL)
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    public void validate(ReportEnvelope report) {
        InputSchema.REPORT.validate(objectMapper.valueToTree(report), "ReportEnvelope");
    }

    public ReportEnvelope loadFromJson(Path inputPath) throws IOException {
        return objectMapper.treeToValue(InputSchema.REPORT.read(inputPath), ReportEnvelope.class);
    }
}
