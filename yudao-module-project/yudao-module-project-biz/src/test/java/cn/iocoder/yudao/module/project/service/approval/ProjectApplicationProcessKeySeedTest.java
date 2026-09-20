package cn.iocoder.yudao.module.project.service.approval;

import cn.iocoder.yudao.module.project.service.cost.ProjectCostApplyServiceImpl;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionServiceImpl;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalServiceImpl;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards project application BPM seed keys against drifting away from service constants.
 */
class ProjectApplicationProcessKeySeedTest {

    private final Path repoRoot = findRepoRoot();
    private final String seedSql = readFile(repoRoot.resolve("db/seed.sql"));

    @Test
    void shouldSeedApplicationObjectProcessKeysFromServiceConstants() {
        assertApplicationObjectProcessKeySeeded(ProjectCostApplyServiceImpl.PROCESS_KEY,
                ProjectCostApplyServiceImpl.PROCESS_KEY);
        assertApplicationObjectProcessKeySeeded(ProjectMaterialRequisitionServiceImpl.PROCESS_KEY,
                ProjectMaterialRequisitionServiceImpl.PROCESS_KEY);
        assertApplicationObjectProcessKeySeeded(ProjectPlanApprovalServiceImpl.PROCESS_KEY,
                ProjectPlanApprovalServiceImpl.PROCESS_KEY);
    }

    private void assertApplicationObjectProcessKeySeeded(String objectCode, String defaultProcessKey) {
        assertTrue(Pattern.compile("\\(\\s*'" + Pattern.quote(objectCode)
                        + "'\\s*,\\s*'[^']+'\\s*,\\s*'" + Pattern.quote(objectCode)
                        + "'\\s*,\\s*1\\s*,\\s*1\\s*,\\s*'" + Pattern.quote(defaultProcessKey) + "'\\s*,")
                        .matcher(seedSql).find(),
                "Missing enabled BPM process key seed: " + objectCode + " -> " + defaultProcessKey);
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
