package cn.iocoder.yudao.module.project.service.plan;

import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalRespVO;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectPlanApprovalContractTest {

    @Test
    void approvalContract_exposesTypedBusinessFieldsOnPersistenceAndHttpModels() {
        assertField(ProjectPlanApprovalDO.class, "sourceId", Long.class);
        assertField(ProjectPlanApprovalDO.class, "supplier", String.class);
        assertField(ProjectPlanApprovalDO.class, "amount", BigDecimal.class);
        assertField(ProjectPlanApprovalDO.class, "budget", BigDecimal.class);
        assertField(ProjectPlanApprovalDO.class, "reason", String.class);
        assertField(ProjectPlanApprovalDO.class, "attachmentUrls", List.class);

        assertField(ProjectPlanApprovalSaveReqVO.class, "sourceId", Long.class);
        assertField(ProjectPlanApprovalSaveReqVO.class, "supplier", String.class);
        assertField(ProjectPlanApprovalSaveReqVO.class, "amount", BigDecimal.class);
        assertField(ProjectPlanApprovalSaveReqVO.class, "budget", BigDecimal.class);
        assertField(ProjectPlanApprovalSaveReqVO.class, "reason", String.class);
        assertField(ProjectPlanApprovalSaveReqVO.class, "attachmentUrls", List.class);

        assertField(ProjectPlanApprovalRespVO.class, "sourceId", Long.class);
        assertField(ProjectPlanApprovalRespVO.class, "supplier", String.class);
        assertField(ProjectPlanApprovalRespVO.class, "amount", BigDecimal.class);
        assertField(ProjectPlanApprovalRespVO.class, "budget", BigDecimal.class);
        assertField(ProjectPlanApprovalRespVO.class, "reason", String.class);
        assertField(ProjectPlanApprovalRespVO.class, "attachmentUrls", List.class);
    }

    @Test
    void approvalSchema_keepsNewFieldsNullableAndTenantScoped() throws Exception {
        String schema = new String(Files.readAllBytes(Paths.get("db/schema.sql")), StandardCharsets.UTF_8);
        int tableStart = schema.indexOf("CREATE TABLE IF NOT EXISTS project_plan_approval");
        int tableEnd = schema.indexOf("COMMENT='项目计划审批';", tableStart);
        String table = schema.substring(tableStart, tableEnd);

        assertTrue(table.contains("source_id BIGINT NULL"));
        assertTrue(table.contains("supplier VARCHAR(200) NULL"));
        assertTrue(table.contains("amount DECIMAL(18,2) NULL"));
        assertTrue(table.contains("budget DECIMAL(18,2) NULL"));
        assertTrue(table.contains("reason VARCHAR(2000) NULL"));
        assertTrue(table.contains("attachment_urls JSON NULL"));
        assertTrue(table.contains("idx_plan_approval_source (source_id, tenant_id)"));
        assertEquals(1, count(table, "tenant_id BIGINT"));
    }

    private void assertField(Class<?> type, String name, Class<?> expectedType) {
        assertEquals(expectedType, type.getDeclaredFields()[findFieldIndex(type, name)].getType(),
                () -> type.getSimpleName() + "." + name);
    }

    private int findFieldIndex(Class<?> type, String name) {
        for (int i = 0; i < type.getDeclaredFields().length; i++) {
            if (type.getDeclaredFields()[i].getName().equals(name)) {
                return i;
            }
        }
        throw new AssertionError("missing field " + type.getSimpleName() + "." + name);
    }

    private int count(String value, String token) {
        int count = 0;
        int index = 0;
        while ((index = value.indexOf(token, index)) >= 0) {
            count++;
            index += token.length();
        }
        return count;
    }

}
