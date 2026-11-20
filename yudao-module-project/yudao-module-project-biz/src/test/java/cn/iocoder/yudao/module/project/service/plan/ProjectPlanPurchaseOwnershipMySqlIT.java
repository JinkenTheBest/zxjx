package cn.iocoder.yudao.module.project.service.plan;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanPurchaseItemVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** PH2-026 独立宿主 MySQL：真实服务、Mapper、租户拦截器与事务，不模拟持久化。 */
@Import({ProjectPlanPurchaseItemService.class, ProjectResponseNameAssembler.class, ProjectPlanPurchaseOwnershipMySqlIT.TenantConfiguration.class})
@Sql(statements = "SELECT 1", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectPlanPurchaseOwnershipMySqlIT extends BaseDbUnitTest {
    private static final long TENANT = 1026026L;
    @Resource private ProjectPlanPurchaseItemService service;
    @Resource private ProjectMaterialMapper materials;
    @Resource private javax.sql.DataSource dataSource;
    @Resource private PlatformTransactionManager transactionManager;
    @Resource private TenantLineInnerInterceptor tenantInterceptor;
    @Resource private MybatisPlusInterceptor mybatisInterceptor;
    private JdbcTemplate jdbc;
    private Long materialId;
    private long planId;
    private long projectA;
    private long projectB;

    @BeforeAll static void isolated() {
        assertEquals("true", System.getenv("PH2_PURCHASE_ISOLATED_DB"));
        assertEquals("zxjx-ph2-026-mysql-20261008", System.getenv("PH2_PURCHASE_CONTAINER"));
    }
    @BeforeEach void prepare() {
        TenantContextHolder.setTenantId(TENANT); jdbc = new JdbcTemplate(dataSource);
        assertSame(tenantInterceptor, mybatisInterceptor.getInterceptors().get(0));
        assertFalse(tenantInterceptor.getTenantLineHandler().ignoreTable("project_plan_purchase_item"));
        planId = Math.abs(UUID.randomUUID().getLeastSignificantBits() % 1000000000L) + 1000000L;
        projectA = planId * 10; projectB = projectA + 1;
        for (long id : new long[] {projectA, projectB}) jdbc.update("INSERT INTO project_base(id,project_code,project_name,project_type,tenant_id) VALUES(?,?,?,?,?)",
                id, "PH2-026-" + id, "采购测试" + id, "REPAIR", TENANT);
        ProjectMaterialDO material = ProjectMaterialDO.builder().materialCode("PH2-026-" + planId)
                .materialName("归属测试物料").specModel("档案规格-A").unit("件").status(0).build();
        materials.insert(material); materialId = material.getId();
    }
    @AfterEach void clear() { TenantContextHolder.clear(); }

    @Test void mixedRowsPersistAndReadAndSubmitWithoutHeaderProject() {
        seedLegacyDraft();
        replace(Arrays.asList(item("PROJECT", projectA), item("PROJECT", projectB), item("COMPANY", null)));
        List<ProjectPlanPurchaseItemVO> result = service.getItems(planId);
        assertEquals(3, result.size());
        assertEquals(Arrays.asList("PROJECT", "PROJECT", "COMPANY"), Arrays.asList(result.get(0).getOwnerType(), result.get(1).getOwnerType(), result.get(2).getOwnerType()));
        assertNull(result.get(2).getProjectId()); assertEquals("档案规格-A", result.get(2).getSpecModel());
        assertDoesNotThrow(() -> service.validateForSubmit(planId, "purchase", false)); assertTrue(result.stream().allMatch(row -> row.getUnitPrice() == null));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM project_plan_purchase_item WHERE plan_approval_id=? AND owner_type='COMPANY' AND project_id IS NULL AND tenant_id=? AND deleted=0", Integer.class, planId, TENANT));
        replace(Collections.singletonList(item("COMPANY", null)));
        assertEquals(1, service.getItems(planId).size()); assertDoesNotThrow(() -> service.validateForSubmit(planId, "purchase", false));
    }

    @Test void invalidReplacementLeavesExistingRowsAndInvalidPersistedOwnershipBlocksSubmit() {
        seedLegacyDraft();
        replace(Collections.singletonList(item("PROJECT", projectA)));
        Long originalId = service.getItems(planId).get(0).getId();
        assertThrows(ServiceException.class, () -> replace(Collections.singletonList(item("COMPANY", projectA))));
        assertEquals(originalId, service.getItems(planId).get(0).getId());
        jdbc.update("UPDATE project_plan_purchase_item SET owner_type=NULL WHERE id=?", originalId);
        assertThrows(ServiceException.class, () -> service.validateForSubmit(planId, "purchase", false));
        assertNull(service.getItems(planId).get(0).getOwnerType());
    }

    @Test void legacySpecificationComesFromMaterialArchive() {
        seedLegacyDraft();
        ProjectPlanPurchaseItemVO item = item("COMPANY", null); item.setSpecModel("客户端伪造");
        replace(Collections.singletonList(item));
        assertEquals("档案规格-A", item.getSpecModel());
        jdbc.update("UPDATE project_material SET spec_model='档案规格-B' WHERE id=?", materialId);
        assertEquals("档案规格-B", service.getItems(planId).get(0).getSpecModel());
    }

    @Test void rejectsOtherTenantAndDeletedProjectsWithoutWritingRows() {
        jdbc.update("UPDATE project_base SET tenant_id=? WHERE id=?", TENANT + 1, projectA);
        assertThrows(ServiceException.class, () -> replace(Collections.singletonList(manualItem(projectA)), true));
        jdbc.update("UPDATE project_base SET deleted=1 WHERE id=?", projectB);
        assertThrows(ServiceException.class, () -> replace(Collections.singletonList(manualItem(projectB)), true));
        assertEquals(0, service.getItems(planId).size());
    }

    @Resource private cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper plans;
    @Test void draftEditExplicitlyClearsPurchaseAmountAndPreservesNonPurchaseAmount() {
        jdbc.update("INSERT INTO project_plan_approval(id,plan_no,plan_type,status,amount,tenant_id) VALUES(?,?,?, ?,99,?)",
                planId, "PH2-026-" + planId, "purchase", "draft", TENANT);
        cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO edit =
                cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO.builder().id(planId).planType("purchase").build();
        assertEquals(1, plans.updateDraft(edit));
        assertNull(jdbc.queryForObject("SELECT amount FROM project_plan_approval WHERE id=?", BigDecimal.class, planId));
        jdbc.update("UPDATE project_plan_approval SET plan_type='other', amount=99 WHERE id=?", planId);
        edit.setPlanType("other"); assertEquals(1, plans.updateDraft(edit));
        assertEquals(new BigDecimal("99.00"), jdbc.queryForObject("SELECT amount FROM project_plan_approval WHERE id=?", BigDecimal.class, planId));
    }

    private void replace(List<ProjectPlanPurchaseItemVO> items) {
        replace(items, false);
    }

    private void replace(List<ProjectPlanPurchaseItemVO> items, boolean manualMaterial) {
        new TransactionTemplate(transactionManager).execute(status -> {
            service.replaceItems(planId, "purchase", items, manualMaterial);
            return null;
        });
    }

    private void seedLegacyDraft() {
        jdbc.update("INSERT INTO project_plan_purchase_item(plan_approval_id,material_id,owner_type,qty,tenant_id) VALUES(?,?,'COMPANY',1,?)",
                planId, materialId, TENANT);
    }

    private ProjectPlanPurchaseItemVO manualItem(Long projectId) {
        ProjectPlanPurchaseItemVO item = item("PROJECT", projectId);
        item.setMaterialId(null);
        item.setMaterialName("归属测试物料");
        item.setSpecModel("手填规格");
        item.setUnit("件");
        return item;
    }

    private ProjectPlanPurchaseItemVO item(String type, Long projectId) {
        ProjectPlanPurchaseItemVO item = new ProjectPlanPurchaseItemVO(); item.setOwnerType(type); item.setProjectId(projectId);
        item.setMaterialId(materialId); item.setQty(new BigDecimal("2")); item.setUnitPrice(null); return item;
    }
    @TestConfiguration(proxyBeanMethods = false)
    static class TenantConfiguration {
        @Bean TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, tenant, 0); return tenant;
        }
    }
}
