package org.esrs.pipeline;

import java.nio.file.Path;

import org.esrs.pipeline.mapping.MappingRegistry;
import org.esrs.pipeline.visualization.TaxonomyVisualizationExporter;

public final class TaxonomyVisualizationApplication {
    private TaxonomyVisualizationApplication() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 4) {
            throw new IllegalArgumentException(
                "Usage: TaxonomyVisualizationApplication <mapping> <layout-map> <taxonomy-root> <output-html>"
            );
        }

        Path mapping = Path.of(args[0]).toAbsolutePath().normalize();
        Path layoutMap = Path.of(args[1]).toAbsolutePath().normalize();
        Path taxonomyRoot = Path.of(args[2]).toAbsolutePath().normalize();
        Path outputHtml = Path.of(args[3]).toAbsolutePath().normalize();

        TaxonomyVisualizationExporter.VisualizationResult result = new TaxonomyVisualizationExporter().export(
            MappingRegistry.fromPath(mapping),
            taxonomyRoot,
            layoutMap,
            outputHtml
        );
        System.out.println("Generated " + result.outputPath()
            + " (roles=" + result.presentationRoleCount()
            + ", nodes=" + result.presentationNodeCount()
            + ", mappings=" + result.fieldCount() + ")");
    }
}
