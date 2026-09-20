package cn.iocoder.yudao.module.project.job.ai;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the project AI rule initialization data.
 */
class ProjectAiRuleSeedTest {

    private final Path repoRoot = findRepoRoot();
    private final String seedSql = readFile(repoRoot.resolve("db/seed.sql"));

    @Test
    void shouldSeedDefaultThresholdRulesForExecutedAnalyzers() {
        assertDefaultRuleSeeded("ai_project_risk_default_threshold", "project", "project_risk",
                "totalCostRateMediumThreshold", "0.8500",
                "totalCostRateHighThreshold", "0.9500",
                "paymentLagThreshold", "0.3000");
        assertDefaultRuleSeeded("ai_cost_apply_risk_default_threshold", "cost_apply", "cost_apply_risk",
                "applyAmountRateMediumThreshold", "0.0800",
                "applyAmountRateHighThreshold", "0.1500",
                "projectedCostRateHighThreshold", "0.9500");
        assertDefaultRuleSeeded("ai_material_requisition_risk_default_threshold", "material_requisition",
                "material_requisition_risk",
                "referencePriceRateMediumThreshold", "1.2000");
        assertDefaultRuleSeeded("ai_inventory_warning_default_threshold", "inventory", "inventory_warning",
                "frequentOutboundCountThreshold", "2");
    }

    @Test
    void shouldNotOverwriteOperatorManagedRuleRuntimeConfigOnSeedRerun() {
        Matcher matcher = Pattern.compile(
                "INSERT INTO `project_ai_rule_def`.*?ON DUPLICATE KEY UPDATE\\s+(.*?);",
                Pattern.DOTALL).matcher(seedSql);

        assertTrue(matcher.find(), "Default AI rule seed should be idempotent by rule_code + tenant_id");
        String updateClause = matcher.group(1);
        assertFalse(updateClause.contains("`rule_config`"),
                "AI rule seed reruns must not overwrite operator-managed threshold config");
        assertFalse(updateClause.contains("`enabled`"),
                "AI rule seed reruns must not overwrite operator-managed enabled state");
        assertFalse(updateClause.contains("`sort_no`"),
                "AI rule seed reruns must not overwrite operator-managed sort order");
    }

    private void assertDefaultRuleSeeded(String ruleCode, String bizObject, String analysisType,
                                         String... configKeyValues) {
        assertTrue(seedSql.contains("'" + ruleCode + "'"), "Missing default AI rule code: " + ruleCode);
        assertTrue(seedSql.contains("'" + bizObject + "'"), "Missing biz object for rule: " + ruleCode);
        assertTrue(seedSql.contains("'" + analysisType + "'"), "Missing analysis type for rule: " + ruleCode);
        assertTrue(seedSql.contains("'threshold'"), "Missing threshold rule type for rule: " + ruleCode);
        for (int i = 0; i < configKeyValues.length; i += 2) {
            assertTrue(seedSql.contains("'" + configKeyValues[i] + "'"),
                    "Missing config key for rule: " + ruleCode + " -> " + configKeyValues[i]);
            assertTrue(seedSql.contains("'" + configKeyValues[i + 1] + "'"),
                    "Missing config value for rule: " + ruleCode + " -> " + configKeyValues[i + 1]);
        }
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
