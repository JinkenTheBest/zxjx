package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplySaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.receipt.vo.ProjectReceiptRecordSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.receipt.ProjectReceiptRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.receipt.ProjectReceiptRecordMapper;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigService;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalGateService;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostApplyService;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostApplyServiceImpl;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalService;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalServiceImpl;
import cn.iocoder.yudao.module.project.service.project.ProjectBaseService;
import cn.iocoder.yudao.module.project.service.project.ProjectBaseServiceImpl;
import cn.iocoder.yudao.module.project.service.project.ProjectReferenceGuardService;
import cn.iocoder.yudao.module.project.service.receipt.ProjectReceiptRecordService;
import cn.iocoder.yudao.module.project.service.receipt.ProjectReceiptRecordServiceImpl;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.annotation.Resource;
import javax.sql.DataSource;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_DELETE_REFERENCES_EXIST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

@Import({ProjectBaseServiceImpl.class, ProjectReferenceGuardService.class, ProjectPlanApprovalServiceImpl.class,
        ProjectCostApplyServiceImpl.class, ProjectReceiptRecordServiceImpl.class})
class ProjectReferenceGuardMySqlIT extends BaseDbUnitTest {

    private static final long TENANT_ONE = 810001L;
    private static final long TENANT_TWO = 810002L;

    @Resource
    private ProjectBaseService projectBaseService;
    @Resource
    private ProjectPlanApprovalService projectPlanApprovalService;
    @Resource
    private ProjectCostApplyService projectCostApplyService;
    @Resource
    private ProjectReceiptRecordService projectReceiptRecordService;
    @Resource
    private DataSource dataSource;
    @Resource
    private SqlSessionFactory sqlSessionFactory;

    @SpyBean
    private ProjectPlanApprovalMapper projectPlanApprovalMapper;
    @SpyBean
    private ProjectCostApplyMapper projectCostApplyMapper;
    @SpyBean
    private ProjectReceiptRecordMapper projectReceiptRecordMapper;
    @SpyBean
    private ProjectReferenceGuardService projectReferenceGuardService;

    @MockBean
    private ProjectCustomIndexService projectCustomIndexService;
    @MockBean
    private ProjectLifecycleService projectLifecycleService;
    @MockBean
    private ProjectOperationLogService projectOperationLogService;
    @MockBean
    private ApplicationEventPublisher applicationEventPublisher;
    @MockBean
    private BpmProcessInstanceApi processInstanceApi;
    @MockBean
    private ProjectApplicationProcessConfigService projectApplicationProcessConfigService;
    @MockBean
    private ProjectPlanApprovalGateService projectPlanApprovalGateService;

    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setTenantContext() {
        TenantContextHolder.setTenantId(TENANT_ONE);
        jdbcTemplate = new JdbcTemplate(dataSource);
    }

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }

    @Test
    void deleteProject_blocksActiveChildAndAllowsDeleteAfterChildCleanup() {
        Long projectId = insertProject("REF-GUARD-ACTIVE");
        Long taskId = insertProcessTask(projectId, TENANT_ONE);

        assertServiceException(() -> projectBaseService.deleteProject(projectId, 30L),
                PROJECT_DELETE_REFERENCES_EXIST);
        assertEquals(0, scalar("SELECT CAST(deleted AS UNSIGNED) FROM project_base WHERE id = ?", projectId));

        jdbcTemplate.update("UPDATE project_process_task SET deleted = 1 WHERE id = ?", taskId);
        projectBaseService.deleteProject(projectId, 30L);

        assertEquals(1, scalar("SELECT CAST(deleted AS UNSIGNED) FROM project_base WHERE id = ?", projectId));
        assertEquals(0, scalar("SELECT COUNT(*) FROM project_process_task "
                + "WHERE project_id = ? AND tenant_id = ? AND deleted = 0", projectId, TENANT_ONE));
    }

    @Test
    void deleteProject_ignoresSameProjectIdInAnotherTenant() {
        Long projectId = insertProject("REF-GUARD-TENANT");
        insertProcessTask(projectId, TENANT_TWO);

        projectBaseService.deleteProject(projectId, 30L);

        assertEquals(1, scalar("SELECT CAST(deleted AS UNSIGNED) FROM project_base WHERE id = ?", projectId));
    }

    @Test
    void deleteProject_blocksActiveParentAndSourceReferencesAndAllowsDeletedReferences() {
        Long projectId = insertProject("REF-GUARD-RELATION");
        insertProjectWithParent(projectId, TENANT_ONE, "REF-GUARD-PARENT");
        insertProjectWithSource(projectId, TENANT_ONE, "REF-GUARD-SOURCE");

        assertServiceException(() -> projectBaseService.deleteProject(projectId, 30L),
                PROJECT_DELETE_REFERENCES_EXIST);
        assertEquals(0, scalar("SELECT CAST(deleted AS UNSIGNED) FROM project_base WHERE id = ?", projectId));

        jdbcTemplate.update("UPDATE project_base SET deleted = 1 WHERE tenant_id = ? "
                + "AND (parent_project_id = ? OR source_project_id = ?)", TENANT_ONE, projectId, projectId);
        projectBaseService.deleteProject(projectId, 30L);

        assertEquals(1, scalar("SELECT CAST(deleted AS UNSIGNED) FROM project_base WHERE id = ?", projectId));
    }

    @Test
    void deleteProject_ignoresParentAndSourceReferencesInAnotherTenant() {
        Long projectId = insertProject("REF-GUARD-RELATION-TENANT");
        insertProjectWithParent(projectId, TENANT_TWO, "REF-GUARD-PARENT-TENANT");
        insertProjectWithSource(projectId, TENANT_TWO, "REF-GUARD-SOURCE-TENANT");

        projectBaseService.deleteProject(projectId, 30L);

        assertEquals(1, scalar("SELECT CAST(deleted AS UNSIGNED) FROM project_base WHERE id = ?", projectId));
    }

    @Test
    void deleteProject_andCreatePlanApprovalCannotLeaveDeletedProjectWithActivePlanApproval() throws Exception {
        Long projectId = insertProject("REF-GUARD-CONCURRENT");
        CountDownLatch planInsertEntered = new CountDownLatch(1);
        CountDownLatch allowPlanInsert = new CountDownLatch(1);
        CountDownLatch deleteGuardEntered = new CountDownLatch(1);
        CountDownLatch allowDeleteGuard = new CountDownLatch(1);
        ProjectPlanApprovalMapper realPlanApprovalMapper = new SqlSessionTemplate(sqlSessionFactory)
                .getMapper(ProjectPlanApprovalMapper.class);
        doAnswer(invocation -> {
            ProjectPlanApprovalDO planApproval = invocation.getArgument(0, ProjectPlanApprovalDO.class);
            if (projectId.equals(planApproval.getProjectId())) {
                planApproval.setTenantId(TENANT_ONE);
                planInsertEntered.countDown();
                if (!allowPlanInsert.await(10, TimeUnit.SECONDS)) {
                    throw new AssertionError("plan approval insert latch timeout");
                }
            }
            return realPlanApprovalMapper.insert(planApproval);
        }).when(projectPlanApprovalMapper).insert(any(ProjectPlanApprovalDO.class));
        doAnswer(invocation -> {
            deleteGuardEntered.countDown();
            if (!allowDeleteGuard.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("delete guard latch timeout");
            }
            return invocation.callRealMethod();
        }).when(projectReferenceGuardService).hasBlockingReference(projectId);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Long> create = executor.submit(() -> runInTenant(() -> {
                ProjectPlanApprovalSaveReqVO request = new ProjectPlanApprovalSaveReqVO();
                request.setPlanNo("REF-GUARD-CONCURRENT-" + projectId);
                request.setProjectId(projectId);
                request.setPlanType("material");
                return projectPlanApprovalService.createPlanApproval(30L, 40L, request);
            }));
            if (!planInsertEntered.await(10, TimeUnit.SECONDS)) {
                try {
                    create.get(1, TimeUnit.SECONDS);
                } catch (Exception failure) {
                    throw new AssertionError("plan approval creation failed before insert", failure);
                }
                throw new AssertionError("plan approval creation must reach the real insert latch");
            }

            Future<Throwable> delete = executor.submit(() -> runInTenant(() -> {
                try {
                    projectBaseService.deleteProject(projectId, 30L);
                    return null;
                } catch (Throwable failure) {
                    return failure;
                }
            }));
            boolean deleteReachedGuard = deleteGuardEntered.await(2, TimeUnit.SECONDS);
            if (deleteReachedGuard) {
                // RED path: the creator did not lock project_base, so deletion can query before insert.
                allowDeleteGuard.countDown();
                Throwable deleteFailure = delete.get(30, TimeUnit.SECONDS);
                allowPlanInsert.countDown();
                create.get(30, TimeUnit.SECONDS);
                assertTrue(deleteFailure == null || deleteFailure.getMessage() != null,
                        "delete result must be observable");
            } else {
                // GREEN path: the creator holds project_base until its child insert transaction commits.
                allowPlanInsert.countDown();
                create.get(30, TimeUnit.SECONDS);
                allowDeleteGuard.countDown();
                Throwable deleteFailure = delete.get(30, TimeUnit.SECONDS);
                assertTrue(deleteFailure == null || deleteFailure.getMessage() != null,
                        "delete result must be observable");
            }
        } finally {
            allowPlanInsert.countDown();
            allowDeleteGuard.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }

        boolean deleted = scalar("SELECT deleted FROM project_base WHERE id = ?", projectId) == 1;
        int activePlanApprovals = scalar("SELECT COUNT(*) FROM project_plan_approval "
                + "WHERE project_id = ? AND tenant_id = ? AND deleted = 0", projectId, TENANT_ONE);
        assertFalse(deleted && activePlanApprovals > 0,
                "deleted project must not coexist with an active plan approval");
    }

    @Test
    void deleteProject_andCreateCostApplyCannotLeaveDeletedProjectWithActiveCostApply() throws Exception {
        Long projectId = insertProject("REF-GUARD-COST-CONCURRENT");
        CountDownLatch costInsertEntered = new CountDownLatch(1);
        CountDownLatch allowCostInsert = new CountDownLatch(1);
        CountDownLatch deleteGuardEntered = new CountDownLatch(1);
        CountDownLatch allowDeleteGuard = new CountDownLatch(1);
        ProjectCostApplyMapper realCostApplyMapper = new SqlSessionTemplate(sqlSessionFactory)
                .getMapper(ProjectCostApplyMapper.class);
        doAnswer(invocation -> {
            ProjectCostApplyDO costApply = invocation.getArgument(0, ProjectCostApplyDO.class);
            if (projectId.equals(costApply.getProjectId())) {
                costApply.setTenantId(TENANT_ONE);
                costInsertEntered.countDown();
                if (!allowCostInsert.await(10, TimeUnit.SECONDS)) {
                    throw new AssertionError("cost apply insert latch timeout");
                }
            }
            return realCostApplyMapper.insert(costApply);
        }).when(projectCostApplyMapper).insert(any(ProjectCostApplyDO.class));
        doAnswer(invocation -> {
            deleteGuardEntered.countDown();
            if (!allowDeleteGuard.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("delete guard latch timeout");
            }
            return invocation.callRealMethod();
        }).when(projectReferenceGuardService).hasBlockingReference(projectId);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Long> create = executor.submit(() -> runInTenant(() -> {
                ProjectCostApplySaveReqVO request = new ProjectCostApplySaveReqVO();
                request.setApplyNo("REF-GUARD-COST-" + projectId);
                request.setProjectId(projectId);
                request.setApplicantUserId(30L);
                request.setApplicantDeptId(40L);
                request.setCostType("material");
                request.setAmount(new java.math.BigDecimal("10.00"));
                request.setOccurDate(java.time.LocalDate.now());
                return projectCostApplyService.createCostApply(request);
            }));
            if (!costInsertEntered.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("cost apply creation must reach the real insert latch");
            }

            Future<Throwable> delete = executor.submit(() -> runInTenant(() -> {
                try {
                    projectBaseService.deleteProject(projectId, 30L);
                    return null;
                } catch (Throwable failure) {
                    return failure;
                }
            }));
            boolean deleteReachedGuard = deleteGuardEntered.await(2, TimeUnit.SECONDS);
            if (deleteReachedGuard) {
                // RED path: the creator did not lock project_base before inserting the fact.
                allowDeleteGuard.countDown();
                delete.get(30, TimeUnit.SECONDS);
                allowCostInsert.countDown();
                create.get(30, TimeUnit.SECONDS);
            } else {
                // GREEN path: the creator holds project_base until its transaction commits.
                allowCostInsert.countDown();
                create.get(30, TimeUnit.SECONDS);
                allowDeleteGuard.countDown();
                delete.get(30, TimeUnit.SECONDS);
            }
        } finally {
            allowCostInsert.countDown();
            allowDeleteGuard.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }

        boolean deleted = scalar("SELECT deleted FROM project_base WHERE id = ?", projectId) == 1;
        int activeCostApplies = scalar("SELECT COUNT(*) FROM project_cost_apply "
                + "WHERE project_id = ? AND tenant_id = ? AND deleted = 0", projectId, TENANT_ONE);
        assertFalse(deleted && activeCostApplies > 0,
                "deleted project must not coexist with an active cost apply");
    }

    @Test
    void deleteProject_andCreateReceiptCannotLeaveDeletedProjectWithActiveReceipt() throws Exception {
        Long projectId = insertProject("REF-GUARD-RECEIPT-CONCURRENT");
        CountDownLatch receiptInsertEntered = new CountDownLatch(1);
        CountDownLatch allowReceiptInsert = new CountDownLatch(1);
        CountDownLatch deleteGuardEntered = new CountDownLatch(1);
        CountDownLatch allowDeleteGuard = new CountDownLatch(1);
        ProjectReceiptRecordMapper realReceiptRecordMapper = new SqlSessionTemplate(sqlSessionFactory)
                .getMapper(ProjectReceiptRecordMapper.class);
        doAnswer(invocation -> {
            ProjectReceiptRecordDO receiptRecord = invocation.getArgument(0, ProjectReceiptRecordDO.class);
            if (projectId.equals(receiptRecord.getProjectId())) {
                receiptRecord.setTenantId(TENANT_ONE);
                receiptInsertEntered.countDown();
                if (!allowReceiptInsert.await(10, TimeUnit.SECONDS)) {
                    throw new AssertionError("receipt insert latch timeout");
                }
            }
            return realReceiptRecordMapper.insert(receiptRecord);
        }).when(projectReceiptRecordMapper).insert(any(ProjectReceiptRecordDO.class));
        doAnswer(invocation -> {
            deleteGuardEntered.countDown();
            if (!allowDeleteGuard.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("delete guard latch timeout");
            }
            return invocation.callRealMethod();
        }).when(projectReferenceGuardService).hasBlockingReference(projectId);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Long> create = executor.submit(() -> runInTenant(() -> {
                ProjectReceiptRecordSaveReqVO request = new ProjectReceiptRecordSaveReqVO();
                request.setReceiptNo("REF-GUARD-RECEIPT-" + projectId);
                request.setProjectId(projectId);
                request.setReceiptAmount(new java.math.BigDecimal("10.00"));
                request.setReceiptDate(java.time.LocalDate.now());
                request.setPayerName("reference guard");
                return projectReceiptRecordService.createReceiptRecord(request);
            }));
            if (!receiptInsertEntered.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("receipt creation must reach the real insert latch");
            }

            Future<Throwable> delete = executor.submit(() -> runInTenant(() -> {
                try {
                    projectBaseService.deleteProject(projectId, 30L);
                    return null;
                } catch (Throwable failure) {
                    return failure;
                }
            }));
            boolean deleteReachedGuard = deleteGuardEntered.await(2, TimeUnit.SECONDS);
            if (deleteReachedGuard) {
                // RED path: the creator did not lock project_base before inserting the fact.
                allowDeleteGuard.countDown();
                delete.get(30, TimeUnit.SECONDS);
                allowReceiptInsert.countDown();
                create.get(30, TimeUnit.SECONDS);
            } else {
                // GREEN path: the creator holds project_base until its transaction commits.
                allowReceiptInsert.countDown();
                create.get(30, TimeUnit.SECONDS);
                allowDeleteGuard.countDown();
                delete.get(30, TimeUnit.SECONDS);
            }
        } finally {
            allowReceiptInsert.countDown();
            allowDeleteGuard.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }

        boolean deleted = scalar("SELECT deleted FROM project_base WHERE id = ?", projectId) == 1;
        int activeReceipts = scalar("SELECT COUNT(*) FROM project_receipt_record "
                + "WHERE project_id = ? AND tenant_id = ? AND deleted = 0", projectId, TENANT_ONE);
        assertFalse(deleted && activeReceipts > 0,
                "deleted project must not coexist with an active receipt record");
    }

    private Long insertProject(String projectCode) {
        return insertProject(projectCode, TENANT_ONE);
    }

    private Long insertProject(String projectCode, long tenantId) {
        jdbcTemplate.update("INSERT INTO project_base (project_code, project_name, product_qty, tenant_id) "
                + "VALUES (?, ?, 1, ?)", projectCode, projectCode, tenantId);
        return jdbcTemplate.queryForObject("SELECT id FROM project_base WHERE project_code = ? AND tenant_id = ?",
                Long.class, projectCode, tenantId);
    }

    private Long insertProjectWithParent(Long parentProjectId, long tenantId, String projectCode) {
        jdbcTemplate.update("INSERT INTO project_base "
                + "(project_code, project_name, product_qty, parent_project_id, tenant_id) VALUES (?, ?, 1, ?, ?)",
                projectCode, projectCode, parentProjectId, tenantId);
        return jdbcTemplate.queryForObject("SELECT id FROM project_base WHERE project_code = ? AND tenant_id = ?",
                Long.class, projectCode, tenantId);
    }

    private Long insertProjectWithSource(Long sourceProjectId, long tenantId, String projectCode) {
        jdbcTemplate.update("INSERT INTO project_base "
                + "(project_code, project_name, product_qty, source_project_id, tenant_id) VALUES (?, ?, 1, ?, ?)",
                projectCode, projectCode, sourceProjectId, tenantId);
        return jdbcTemplate.queryForObject("SELECT id FROM project_base WHERE project_code = ? AND tenant_id = ?",
                Long.class, projectCode, tenantId);
    }

    private Long insertProcessTask(Long projectId, long tenantId) {
        jdbcTemplate.update("INSERT INTO project_process_task "
                + "(project_id, process_code, process_name, tenant_id) VALUES (?, ?, ?, ?)",
                projectId, "REF-GUARD", "引用守卫测试工序", tenantId);
        return jdbcTemplate.queryForObject("SELECT MAX(id) FROM project_process_task "
                + "WHERE project_id = ? AND tenant_id = ?", Long.class, projectId, tenantId);
    }

    private int scalar(String sql, Object... args) {
        return jdbcTemplate.queryForObject(sql, Integer.class, args);
    }

    private <T> T runInTenant(java.util.concurrent.Callable<T> action) throws Exception {
        TenantContextHolder.setTenantId(TENANT_ONE);
        try {
            return action.call();
        } finally {
            TenantContextHolder.clear();
        }
    }
}
