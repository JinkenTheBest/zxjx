package cn.iocoder.yudao.module.project.service.report;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards report runtime seed data backed by project_list_view_def.scene=report.
 */
class ProjectReportSeedTest {

    private static final List<String> REPORT_CODES = Arrays.asList("project-progress", "project-status",
            "project-rank", "profit-rank", "work-hours", "material", "expense", "cost-structure",
            "receipt-trend", "overdue-projects", "warning-list", "rework-stats", "capacity-stats",
            "customer-trend", "monthly-cutoff");

    private static final List<String> REPORT_ROW_FIELDS = Arrays.asList("report_name", "dimension",
            "project_code", "project_name", "biz_date", "item_name", "metric_name", "metric_value",
            "metric_unit", "remark");

    private final Path repoRoot = findRepoRoot();
    private final String seedSql = readFile(repoRoot.resolve("db/seed.sql"));

    @Test
    void shouldSeedReportRowObjectAndFields() {
        assertObjectDefSeeded("project_report_row");
        REPORT_ROW_FIELDS.forEach(fieldCode -> assertFieldDefSeeded("project_report_row", fieldCode));
    }

    @Test
    void shouldSeedSceneReportDefinitionsForExportedReports() {
        REPORT_CODES.forEach(this::assertReportViewSeeded);
    }

    @Test
    void shouldSeedRunnableColumnsForEveryReportDefinition() {
        for (String reportCode : REPORT_CODES) {
            assertReportColumnSeeded(reportCode, "report_name");
            assertReportColumnSeeded(reportCode, "dimension");
            assertReportColumnSeeded(reportCode, "metric_name");
            assertReportColumnSeeded(reportCode, "metric_value");
            assertReportMetricValueSummarized(reportCode);
        }
    }

    private void assertObjectDefSeeded(String objectCode) {
        assertTrue(Pattern.compile("\\(\\s*'" + Pattern.quote(objectCode) + "'\\s*,").matcher(seedSql).find(),
                "Missing project object seed: " + objectCode);
    }

    private void assertFieldDefSeeded(String objectCode, String fieldCode) {
        assertTrue(Pattern.compile("\\(\\s*'" + Pattern.quote(objectCode) + "'\\s*,\\s*'"
                        + Pattern.quote(fieldCode) + "'\\s*,").matcher(seedSql).find(),
                "Missing project field seed: " + objectCode + "." + fieldCode);
    }

    private void assertReportViewSeeded(String reportCode) {
        assertTrue(Pattern.compile("\\(\\s*'project_report_row'\\s*,\\s*'"
                        + Pattern.quote(reportCode) + "'\\s*,\\s*'[^']+'\\s*,\\s*'report'\\s*,")
                        .matcher(seedSql).find(),
                "Missing scene=report list view seed: " + reportCode);
    }

    private void assertReportColumnSeeded(String reportCode, String fieldCode) {
        assertTrue(Pattern.compile("'" + Pattern.quote(reportCode) + "'\\s*(?:AS\\s+`?view_code`?)?\\s*,\\s*'"
                        + Pattern.quote(fieldCode) + "'\\s*(?:AS\\s+`?field_code`?)?")
                        .matcher(seedSql).find(),
                "Missing report column seed: " + reportCode + "." + fieldCode);
    }

    private void assertReportMetricValueSummarized(String reportCode) {
        assertTrue(Pattern.compile("'" + Pattern.quote(reportCode)
                        + "'\\s*(?:AS\\s+`?view_code`?)?\\s*,\\s*'metric_value'[^\\r\\n]*,\\s*1\\s*(?:AS\\s+`?summary`?)?\\s*,")
                        .matcher(seedSql).find(),
                "metric_value must be a summary column for report: " + reportCode);
    }

    private static Path findRepoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (Path path : Arrays.asList(current, current.getParent(), current.getParent().getParent())) {
            if (path != null && Files.exists(path.resolve("db/seed.sql"))) {
                return path;
            }
        }
        throw new IllegalStateException("Cannot locate repository root from " + current);
    }

    private String readFile(Path path) {
        try {
            return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read " + path, ex);
        }
    }

}
