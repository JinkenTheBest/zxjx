package cn.iocoder.yudao.module.project.service.ai.vector;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorChunkCreateReqDTO;
import cn.iocoder.yudao.module.project.service.ai.vector.dto.ProjectAiVectorDocumentCreateReqDTO;
import com.baomidou.dynamic.datasource.DynamicRoutingDataSource;
import com.baomidou.dynamic.datasource.spring.boot.autoconfigure.DynamicDataSourceAutoConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProjectAiVectorDatabaseTest {

    private static final long TENANT_ID = 91001L;
    private static final long PROJECT_ID = 92001L;
    private static final long OBJECT_ID = 93001L;

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void testReplaceDocument_chunkFailureRollsBackDeletedDocument() {
        Assumptions.assumeTrue(System.getProperty("pgvector.test.url") != null,
                "set pgvector.test.url to run the real pgvector transaction test");
        JdbcTemplate pgvectorProbe = pgvectorProbe();
        pgvectorProbe.update("DELETE FROM ai_knowledge_document WHERE tenant_id = ?", TENANT_ID);
        dynamicDataSourceContextRunner().run(context -> {
            assertNull(context.getStartupFailure());
            assertInstanceOf(DynamicRoutingDataSource.class, context.getBean(javax.sql.DataSource.class));
            ProjectAiVectorService service = context.getBean(ProjectAiVectorService.class);
            TenantContextHolder.setTenantId(TENANT_ID);

            service.replaceDocument(document("old-hash", "Old document"),
                    Collections.singletonList(chunk("old-hash", 0, "old content")));

            assertThrows(RuntimeException.class, () -> service.replaceDocument(
                    document("new-hash", "New document"), Arrays.asList(
                            chunk("new-hash", 0, "new content 1"),
                            chunk("new-hash", 0, "new content 2"))));

            assertEquals("Old document", pgvectorProbe.queryForObject(
                    "SELECT document_title FROM ai_knowledge_document WHERE tenant_id = ? AND project_id = ? " +
                            "AND object_type = ? AND object_id = ?",
                    String.class, TENANT_ID, PROJECT_ID, "technical_drawing", OBJECT_ID));
            assertEquals("old content", pgvectorProbe.queryForObject(
                    "SELECT content FROM ai_knowledge_chunk WHERE tenant_id = ? AND project_id = ? " +
                            "AND object_type = ? AND object_id = ?",
                    String.class, TENANT_ID, PROJECT_ID, "technical_drawing", OBJECT_ID));
        });
        pgvectorProbe.update("DELETE FROM ai_knowledge_document WHERE tenant_id = ?", TENANT_ID);
    }

    private ApplicationContextRunner dynamicDataSourceContextRunner() {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        DynamicDataSourceAutoConfiguration.class,
                        JdbcTemplateAutoConfiguration.class,
                        DataSourceTransactionManagerAutoConfiguration.class,
                        TransactionAutoConfiguration.class))
                .withUserConfiguration(PgvectorTestConfiguration.class)
                .withPropertyValues(
                        "spring.datasource.dynamic.primary=master",
                        "spring.datasource.dynamic.strict=true",
                        "spring.datasource.dynamic.datasource.master.url=jdbc:h2:mem:o10-master;MODE=MySQL",
                        "spring.datasource.dynamic.datasource.master.driver-class-name=org.h2.Driver",
                        "spring.datasource.dynamic.datasource.master.username=sa",
                        "spring.datasource.dynamic.datasource.master.password=",
                        "spring.datasource.dynamic.datasource.pgvector.url=" + System.getProperty("pgvector.test.url"),
                        "spring.datasource.dynamic.datasource.pgvector.driver-class-name=org.postgresql.Driver",
                        "spring.datasource.dynamic.datasource.pgvector.username="
                                + System.getProperty("pgvector.test.username", "yudao"),
                        "spring.datasource.dynamic.datasource.pgvector.password="
                                + System.getProperty("pgvector.test.password", "123456"));
    }

    private JdbcTemplate pgvectorProbe() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setDriverClassName("org.postgresql.Driver");
        dataSource.setUrl(System.getProperty("pgvector.test.url"));
        dataSource.setUsername(System.getProperty("pgvector.test.username", "yudao"));
        dataSource.setPassword(System.getProperty("pgvector.test.password", "123456"));
        return new JdbcTemplate(dataSource);
    }

    private ProjectAiVectorDocumentCreateReqDTO document(String hash, String title) {
        return new ProjectAiVectorDocumentCreateReqDTO().setProjectId(PROJECT_ID)
                .setObjectType("technical_drawing").setObjectId(OBJECT_ID)
                .setDocumentTitle(title).setSourceHash(hash).setEmbeddingModel("text-embedding-v4");
    }

    private ProjectAiVectorChunkCreateReqDTO chunk(String hash, int chunkNo, String content) {
        List<Double> embedding = new ArrayList<>(Collections.nCopies(1024, 0D));
        embedding.set(0, 0.5D);
        return new ProjectAiVectorChunkCreateReqDTO().setProjectId(PROJECT_ID)
                .setObjectType("technical_drawing").setObjectId(OBJECT_ID)
                .setSourceHash(hash).setEmbeddingModel("text-embedding-v4")
                .setChunkNo(chunkNo).setContent(content).setTokenCount(2).setEmbedding(embedding);
    }

    @Configuration(proxyBeanMethods = false)
    static class PgvectorTestConfiguration {

        @Bean
        ProjectAiVectorService projectAiVectorService(JdbcTemplate jdbcTemplate) {
            return new ProjectAiVectorServiceImpl(jdbcTemplate);
        }

    }

}
