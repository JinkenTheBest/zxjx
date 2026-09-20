package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskCreateReqVO;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisResultMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAiTaskStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigService;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.project.ProjectBaseService;
import cn.iocoder.yudao.module.project.service.project.ProjectBaseServiceImpl;
import cn.iocoder.yudao.module.project.service.project.ProjectReferenceGuardService;
import cn.iocoder.yudao.module.project.service.report.ProjectReportExportService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionTemplate;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.annotation.Resource;
import javax.sql.DataSource;
import java.math.BigDecimal;
import java.util.List;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

@Import({ProjectAiAnalysisServiceImpl.class, ProjectAiTaskLifecycleCoordinator.class,
        ProjectOpenedAiAnalysisListener.class,
        ProjectReworkAiAnalysisListener.class, ProjectInventoryWarningAiAnalysisListener.class,
        ProjectBaseServiceImpl.class, ProjectReferenceGuardService.class})
class ProjectAiBusinessEventMySqlIT extends BaseDbUnitTest {

    private static final long TENANT_ONE = 810001L;

    @Resource
    private ApplicationEventPublisher applicationEventPublisher;
    @Resource
    private PlatformTransactionManager transactionManager;
    @SpyBean
    private ProjectAiAnalysisTaskMapper projectAiAnalysisTaskMapper;
    @SpyBean
    private ProjectAiAnalysisResultMapper projectAiAnalysisResultMapper;
    @Resource
    private ProjectAiAnalysisService projectAiAnalysisService;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectMaterialMapper projectMaterialMapper;
    @Resource
    private DataSource dataSource;
    @Resource
    private SqlSessionFactory sqlSessionFactory;
    @Resource
    private ProjectBaseService projectBaseService;
    @SpyBean
    private ProjectReferenceGuardService projectReferenceGuardService;

    @MockBean
    private ProjectAiRuleService projectAiRuleService;
    @MockBean
    private ProjectReportExportService projectReportExportService;
    @MockBean
    private ProjectCustomIndexService projectCustomIndexService;
    @MockBean
    private ProjectLifecycleService projectLifecycleService;
    @MockBean
    private ProjectOperationLogService projectOperationLogService;
    @MockBean
    private BpmProcessInstanceApi processInstanceApi;
    @MockBean
    private ProjectApplicationProcessConfigService projectApplicationProcessConfigService;

    private Long projectId;
    private Long materialId;

    @AfterEach
    void cleanFixtures() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        if (projectId != null) {
            jdbcTemplate.update("DELETE FROM project_ai_feedback WHERE biz_type = ? AND biz_id = ?",
                    ProjectBizTypeConstants.PROJECT, projectId);
            jdbcTemplate.update("DELETE FROM project_ai_analysis_result WHERE biz_type = ? AND biz_id = ?",
                    ProjectBizTypeConstants.PROJECT, projectId);
            jdbcTemplate.update("DELETE FROM project_ai_analysis_task WHERE biz_type = ? AND biz_id = ?",
                    ProjectBizTypeConstants.PROJECT, projectId);
            jdbcTemplate.update("DELETE FROM project_base WHERE id = ?", projectId);
        }
        if (materialId != null) {
            jdbcTemplate.update("DELETE FROM project_ai_analysis_task WHERE biz_type = 'inventory' AND biz_id = ?",
                    materialId);
            jdbcTemplate.update("DELETE FROM project_material WHERE id = ?", materialId);
        }
        TenantContextHolder.clear();
    }

    @Test
    void testCreateTask_andDeleteProjectCannotLeaveDeletedProjectWithActiveAiTask() throws Exception {
        TenantContextHolder.setTenantId(TENANT_ONE);
        createTargets();
        runConcurrentAiCreatorAndDelete(false);
        assertNoDeletedProjectWithActiveAiFacts();
    }

    @Test
    void testAnalyzeProject_andDeleteProjectCannotLeaveDeletedProjectWithActiveAiFacts() throws Exception {
        TenantContextHolder.setTenantId(TENANT_ONE);
        createTargets();
        runConcurrentAiCreatorAndDelete(true);
        assertNoDeletedProjectWithActiveAiFacts();
    }

    private void runConcurrentAiCreatorAndDelete(boolean analyzeProject) throws Exception {
        CountDownLatch taskInsertEntered = new CountDownLatch(1);
        CountDownLatch allowTaskInsert = new CountDownLatch(1);
        CountDownLatch deleteGuardEntered = new CountDownLatch(1);
        CountDownLatch allowDeleteGuard = new CountDownLatch(1);
        ProjectAiAnalysisTaskMapper realTaskMapper = new SqlSessionTemplate(sqlSessionFactory)
                .getMapper(ProjectAiAnalysisTaskMapper.class);
        doAnswer(invocation -> {
            ProjectAiAnalysisTaskDO task = invocation.getArgument(0, ProjectAiAnalysisTaskDO.class);
            if (projectId.equals(task.getBizId())
                    && ProjectBizTypeConstants.PROJECT.equals(task.getBizType())) {
                task.setTenantId(TENANT_ONE);
                taskInsertEntered.countDown();
                if (!allowTaskInsert.await(10, TimeUnit.SECONDS)) {
                    throw new AssertionError("AI task insert latch timeout");
                }
            }
            return realTaskMapper.insert(task);
        }).when(projectAiAnalysisTaskMapper).insert(any(ProjectAiAnalysisTaskDO.class));
        if (analyzeProject) {
            ProjectAiAnalysisResultMapper realResultMapper = new SqlSessionTemplate(sqlSessionFactory)
                    .getMapper(ProjectAiAnalysisResultMapper.class);
            doAnswer(invocation -> {
                ProjectAiAnalysisResultDO result = invocation.getArgument(0, ProjectAiAnalysisResultDO.class);
                result.setCreateTime(LocalDateTime.now());
                return realResultMapper.insert(result);
            }).when(projectAiAnalysisResultMapper).insert(any(ProjectAiAnalysisResultDO.class));
        }
        doAnswer(invocation -> {
            deleteGuardEntered.countDown();
            if (!allowDeleteGuard.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("delete guard latch timeout");
            }
            return invocation.callRealMethod();
        }).when(projectReferenceGuardService).hasBlockingReference(projectId);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> create = executor.submit(() -> runInTenant(() -> {
                if (analyzeProject) {
                    projectAiAnalysisService.analyzeProject(projectId, "r2");
                } else {
                    projectAiAnalysisService.createTask(new ProjectAiTaskCreateReqVO()
                            .setBizType(ProjectBizTypeConstants.PROJECT)
                            .setBizId(projectId)
                            .setTriggerType("r2_create"));
                }
                return null;
            }));
            if (!taskInsertEntered.await(10, TimeUnit.SECONDS)) {
                create.get(1, TimeUnit.SECONDS);
                throw new AssertionError("AI project creator must reach the real task insert latch");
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
                // RED path: the AI creator did not lock project_base before inserting the fact.
                allowDeleteGuard.countDown();
                Throwable deleteFailure = delete.get(30, TimeUnit.SECONDS);
                allowTaskInsert.countDown();
                create.get(30, TimeUnit.SECONDS);
                assertTrue(deleteFailure == null || deleteFailure.getMessage() != null,
                        "delete result must be observable");
            } else {
                // GREEN path: the AI creator holds project_base until its transaction commits.
                allowTaskInsert.countDown();
                create.get(30, TimeUnit.SECONDS);
                allowDeleteGuard.countDown();
                Throwable deleteFailure = delete.get(30, TimeUnit.SECONDS);
                assertTrue(deleteFailure == null || deleteFailure.getMessage() != null,
                        "delete result must be observable");
            }
        } finally {
            allowTaskInsert.countDown();
            allowDeleteGuard.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private void assertNoDeletedProjectWithActiveAiFacts() {
        boolean deleted = scalar("SELECT deleted FROM project_base WHERE id = ?", projectId) == 1;
        int activeTasks = scalar("SELECT COUNT(*) FROM project_ai_analysis_task "
                + "WHERE biz_type = 'project' AND biz_id = ? AND tenant_id = ? AND deleted = 0",
                projectId, TENANT_ONE);
        int activeResults = scalar("SELECT COUNT(*) FROM project_ai_analysis_result "
                + "WHERE biz_type = 'project' AND biz_id = ? AND tenant_id = ? AND deleted = 0",
                projectId, TENANT_ONE);
        int activeFeedback = scalar("SELECT COUNT(*) FROM project_ai_feedback "
                + "WHERE biz_type = 'project' AND biz_id = ? AND tenant_id = ? AND deleted = 0",
                projectId, TENANT_ONE);
        assertFalse(deleted && (activeTasks > 0 || activeResults > 0 || activeFeedback > 0),
                "deleted project must not coexist with active AI task/result/feedback");
    }

    private <T> T runInTenant(java.util.concurrent.Callable<T> action) throws Exception {
        TenantContextHolder.setTenantId(TENANT_ONE);
        try {
            return action.call();
        } finally {
            TenantContextHolder.clear();
        }
    }

    private int scalar(String sql, Object... args) {
        return new JdbcTemplate(dataSource).queryForObject(sql, Integer.class, args);
    }

    @Test
    void testBusinessEvents_queuePendingTasksOnlyAfterCommit() {
        createTargets();
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(status -> {
            applicationEventPublisher.publishEvent(new ProjectOpenedEvent(projectId));
            status.setRollbackOnly();
        });
        assertTrue(projectAiAnalysisTaskMapper.selectListByBiz(ProjectBizTypeConstants.PROJECT, projectId).isEmpty());

        transactionTemplate.executeWithoutResult(status -> {
            applicationEventPublisher.publishEvent(new ProjectOpenedEvent(projectId));
            applicationEventPublisher.publishEvent(new ProjectReworkSubmittedEvent(projectId, 200L));
            applicationEventPublisher.publishEvent(new ProjectInventoryWarningEvent(materialId));
        });

        List<ProjectAiAnalysisTaskDO> projectTasks =
                projectAiAnalysisTaskMapper.selectListByBiz(ProjectBizTypeConstants.PROJECT, projectId);
        assertEquals(2, projectTasks.size());
        assertPendingTask(projectTasks, "project_summary_opened");
        assertPendingTask(projectTasks, "project_summary_rw_5k");
        List<ProjectAiAnalysisTaskDO> inventoryTasks =
                projectAiAnalysisTaskMapper.selectListByBiz("inventory", materialId);
        assertEquals(1, inventoryTasks.size());
        assertPendingTask(inventoryTasks, "inventory_warning");

        ProjectAiAnalysisTaskDO openedTask = findTask(projectTasks, "project_summary_opened");
        transactionTemplate.executeWithoutResult(status ->
                projectAiAnalysisService.markTaskFailed(openedTask.getId(), "O9 forced analysis failure"));
        ProjectAiAnalysisTaskDO failedTask = projectAiAnalysisTaskMapper.selectById(openedTask.getId());
        assertEquals(ProjectAiTaskStatusEnum.FAILED.getStatus(), failedTask.getStatus());
        assertEquals("O9 forced analysis failure", failedTask.getErrorMessage());
    }

    private void createTargets() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            String suffix = UUID.randomUUID().toString().replace("-", "");
            ProjectBaseDO project = ProjectBaseDO.builder()
                    .projectCode("O9-IT-P-" + suffix)
                    .projectName("O9 AI event project")
                    .productQty(BigDecimal.ONE)
                    .status(ProjectMainStatusEnum.OPENED.getStatus())
                    .build();
            assertEquals(1, projectBaseMapper.insert(project));
            assertNotNull(project.getId());
            projectId = project.getId();

            ProjectMaterialDO material = ProjectMaterialDO.builder()
                    .materialCode("O9-IT-M-" + suffix)
                    .materialName("O9 AI event material")
                    .unit("piece")
                    .safeStock(BigDecimal.ZERO.setScale(4))
                    .maxStock(new BigDecimal("100.0000"))
                    .currentStock(new BigDecimal("10.0000"))
                    .availableStock(new BigDecimal("10.0000"))
                    .referencePrice(BigDecimal.ONE)
                    .status(0)
                    .build();
            assertEquals(1, projectMaterialMapper.insert(material));
            assertNotNull(material.getId());
            materialId = material.getId();
        });
    }

    private void assertPendingTask(List<ProjectAiAnalysisTaskDO> tasks, String triggerType) {
        ProjectAiAnalysisTaskDO task = findTask(tasks, triggerType);
        assertEquals(ProjectAiTaskStatusEnum.PENDING.getStatus(), task.getStatus());
    }

    private ProjectAiAnalysisTaskDO findTask(List<ProjectAiAnalysisTaskDO> tasks, String triggerType) {
        return tasks.stream()
                .filter(item -> triggerType.equals(item.getTriggerType()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing AI task trigger " + triggerType));
    }

}
