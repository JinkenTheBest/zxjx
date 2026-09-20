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
 * Guards the project AI job initialization data.
 */
class ProjectAiJobSeedTest {

    private static final Pattern PROJECT_AI_JOB_INSERT = Pattern.compile(
            "SELECT\\s+7850\\s+AS\\s+`id`,\\s*"
                    + "'Project AI pending task Job'\\s+AS\\s+`name`,\\s*"
                    + "2\\s+AS\\s+`status`,\\s*"
                    + "'projectAiAnalysisJob'\\s+AS\\s+`handler_name`,\\s*"
                    + "'20'\\s+AS\\s+`handler_param`,\\s*"
                    + "'0 \\*/10 \\* \\* \\* \\?'\\s+AS\\s+`cron_expression`",
            Pattern.DOTALL);

    private final Path repoRoot = findRepoRoot();
    private final String seedSql = readFile(repoRoot.resolve("db/seed.sql"));

    @Test
    void shouldRegisterProjectAiAnalysisJobStoppedByDefault() {
        assertTrue(PROJECT_AI_JOB_INSERT.matcher(seedSql).find(),
                "Project AI job should be seeded as STOP status by default");
        assertTrue(seedSql.contains("WHERE j.`handler_name` = 'projectAiAnalysisJob'"),
                "Project AI job seed should be idempotent by handler name");
    }

    @Test
    void shouldRegisterDailySnapshotJobWithExplicitDispatchParameter() {
        assertTrue(seedSql.contains("'Project AI daily snapshot Job'"));
        assertTrue(seedSql.contains("'snapshot'"));
        assertTrue(seedSql.contains("'0 0 2 * * ?'"));
    }

    @Test
    void shouldNotOverwriteExistingProjectAiAnalysisJobStatus() {
        Matcher matcher = Pattern.compile(
                "UPDATE `infra_job` j\\s+SET\\s+(.*?)\\s+WHERE j\\.`handler_name` = 'projectAiAnalysisJob'\\s+AND j\\.`handler_param` = '20'",
                Pattern.DOTALL).matcher(seedSql);

        assertTrue(matcher.find(), "Project AI job seed should update metadata on rerun");
        assertFalse(matcher.group(1).contains("`status`"),
                "Project AI job seed must not overwrite an operator-managed job status");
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
