package org.esrs.pipeline.api;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;

import org.esrs.pipeline.config.PipelineConfig;
import org.esrs.pipeline.model.DisclosureFact;
import org.esrs.pipeline.model.ReportEnvelope;
import org.esrs.pipeline.model.ReportingEntity;
import org.esrs.pipeline.model.ReportingPeriod;

public final class CompanyReportExample {
    record Company(String lei, String name, Year year, List<Site> sites, BigDecimal scope1Tonnes) {}
    record Site(BigDecimal energyKwh) {}

    static final ReportAdapter<Company> ADAPTER = company -> {
        if (company.sites() == null || company.sites().isEmpty()
                || company.sites().stream().anyMatch(site -> site == null || site.energyKwh() == null)) {
            throw new IllegalArgumentException("Every site must report energy consumption.");
        }
        BigDecimal total = company.sites().stream().map(Site::energyKwh).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<DisclosureFact> facts = new ArrayList<>();
        facts.add(new DisclosureFact("company.totalEnergyConsumption", total.toPlainString(), List.of(), "kWh", 2));
        if (company.scope1Tonnes() != null) {
            facts.add(new DisclosureFact("climate.scope1GrossEmissions", company.scope1Tonnes().toPlainString(),
                List.of(), null, null));
        }
        return new ReportEnvelope(
            new ReportingEntity("https://www.lei-identifier.com", company.lei(), company.name()),
            new ReportingPeriod(company.year().atDay(1), company.year().atMonth(12).atEndOfMonth(), false),
            facts);
    };

    public static void main(String[] args) throws Exception {
        Company company = new Company("529900T8BM49AURSDO55", "Muster & Co", Year.of(2025),
            List.of(new Site(new BigDecimal("45.50")), new Site(new BigDecimal("12.25"))), null);
        ReportGenerator generator = new ReportGenerator(PipelineConfig.load(Path.of(args[0])));
        System.out.println(generator.generate(company, ADAPTER).ixbrlPath());
    }
}
