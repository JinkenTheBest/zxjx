package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplateSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.customer.ProjectCustomerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.customer.ProjectCustomerAssociationService;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchHistoryService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.project.*;
import cn.iocoder.yudao.module.project.service.technical.ProjectTechnicalPrepareService;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceApplicationService;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Import({YudaoDataPermissionAutoConfiguration.class, ProjectTemplatePlanMySqlIT.Configuration.class,
    ProjectProcessTemplateServiceImpl.class, ProjectProcessTaskServiceImpl.class, ProjectBaseServiceImpl.class})
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:mysql://127.0.0.1:13320/ph2_013_template?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
    "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = {"DELETE FROM project_process_task WHERE tenant_id=991401",
    "DELETE FROM project_process_template_item WHERE tenant_id=991401",
    "DELETE FROM project_process_template WHERE tenant_id=991401",
    "DELETE FROM project_base WHERE tenant_id=991401"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectProcessSnapshotMySqlIT extends BaseDbUnitTest {
    @Resource private ProjectProcessTaskService service;
    @Resource private ProjectProcessTemplateService templates;
    @Resource private ProjectBaseService projects;
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private ProjectProcessTaskMapper tasks;
    @Resource private SqlSessionFactory sessions;
    @MockBean private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService monthlyExpenseLockService;
    @MockBean private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;
    @MockBean private PermissionCommonApi permissions;
    @MockBean private ProjectOperationLogService operationLog;
    @MockBean private ProjectTechnicalPrepareService technical;
    @MockBean private ProjectDispatchHistoryService dispatchHistory;
    @MockBean private ProjectLifecycleService lifecycle;
    @MockBean private ProjectProcessHandoverService handover;
    @MockBean private ProjectProcessProgressService progress;
    @MockBean private ProjectAcceptanceApplicationService acceptanceApplications;
    @MockBean private ProjectTemplateDispatchService dispatch;
    @MockBean private ProjectCustomerAssociationService customers;
    @MockBean private ProjectReferenceGuardService references;
    @MockBean private ProjectCustomIndexService indexes;
    private JdbcTemplate jdbc;
    private Long projectId;

    @BeforeEach void setup() {
        jdbc = new JdbcTemplate(sessions.getConfiguration().getEnvironment().getDataSource());
        assertEquals("ph2_013_template", jdbc.queryForObject("SELECT DATABASE()", String.class));
        TenantContextHolder.setTenantId(991401L);
        LoginUser user = new LoginUser().setId(14L).setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        when(permissions.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(true).setDeptIds(Collections.emptySet()));
        ProjectBaseDO project = ProjectBaseDO.builder().projectCode("PH2-014-"+UUID.randomUUID())
            .projectName("快照测试").projectType("PROCESS").productQty(new BigDecimal("100"))
            .status("technical_confirmed").ownerUserId(14L).build();
        projectMapper.insert(project); projectId = project.getId();
    }
    @AfterEach void clear() { TenantContextHolder.clear(); SecurityContextHolder.clearContext(); }

    @Test void snapshotSurvivesTemplateEditAndHiddenTaskStillLocksProjectQuantity() {
        ProjectProcessTemplateSaveReqVO req = template("100");
        Long templateId = templates.createProcessTemplate(req);
        service.generateFromTemplate(projectId, templateId, 14L);
        ProjectProcessTaskDO task = tasks.selectListByProjectIdForProgress(projectId).get(0);
        assertEquals(new BigDecimal("300.00"), task.getInitialLaborAmount());
        assertEquals(new BigDecimal("100.0000"), task.getTargetQty());
        assertEquals(LocalDate.of(2026,9,25), task.getPlanFinishDate());
        req.setId(templateId); req.getItems().get(0).setInitialLaborAmount(new BigDecimal("500"));
        req.getItems().get(0).setPlanFinishDate(LocalDate.of(2026,10,1));
        templates.updateProcessTemplate(req);
        ProjectProcessTaskDO unchanged = tasks.selectListByProjectIdForProgress(projectId).get(0);
        assertEquals(task.getInitialLaborAmount(), unchanged.getInitialLaborAmount());
        assertEquals(task.getPlanFinishDate(), unchanged.getPlanFinishDate());
        jdbc.update("UPDATE project_process_task SET owner_user_id=999 WHERE id=?", task.getId());
        assertNull(tasks.selectById(task.getId()), "普通工序读取应受负责人权限过滤");
        assertEquals(1, tasks.selectGeneratedProjectIds(Collections.singletonList(projectId)).size());
        when(customers.requireCustomer(1L)).thenReturn(ProjectCustomerDO.builder().id(1L).build());
        ProjectBaseSaveReqVO update = new ProjectBaseSaveReqVO(); update.setId(projectId);
        update.setProjectName("快照测试"); update.setCustomerId(1L); update.setProjectType("PROCESS");
        update.setProductQty(new BigDecimal("120")); update.setStatus("technical_confirmed");
        assertTrue(assertThrows(ServiceException.class, () -> projects.updateProject(update)).getMessage().contains("已生成工序"));
        assertEquals(new BigDecimal("100.0000"), projectMapper.selectById(projectId).getProductQty());
        assertThrows(ServiceException.class, () -> service.generateFromTemplate(projectId, templateId, 14L));
        assertEquals(1, countTasks());
    }
    @Test void mismatchedFinalQuantityLeavesNoTasks() {
        Long templateId = templates.createProcessTemplate(template("99"));
        assertThrows(ServiceException.class, () -> service.generateFromTemplate(projectId, templateId, 14L));
        assertEquals(0, countTasks()); verifyNoInteractions(dispatch, progress);
    }
    @Test void dispatchFailureRollsBackInsertedSnapshot() {
        Long templateId = templates.createProcessTemplate(template("100"));
        doThrow(new IllegalStateException("测试派工失败")).when(dispatch).synchronize(any(), any(), eq(14L), eq(false));
        assertThrows(IllegalStateException.class, () -> service.generateFromTemplate(projectId, templateId, 14L));
        assertEquals(0, countTasks()); verifyNoInteractions(progress);
    }
    private int countTasks() { return jdbc.queryForObject("SELECT COUNT(*) FROM project_process_task WHERE project_id=?", Integer.class, projectId); }
    private ProjectProcessTemplateSaveReqVO template(String qty) {
        ProjectProcessTemplateSaveReqVO req = new ProjectProcessTemplateSaveReqVO();
        req.setTemplateCode("PH2-014-"+UUID.randomUUID()); req.setTemplateName("快照模板"); req.setEnabled(true);
        ProjectProcessTemplateSaveReqVO.Item item = new ProjectProcessTemplateSaveReqVO.Item();
        item.setProcessCode("P1"); item.setProcessName("末道"); item.setSortNo(1); item.setWeightPercent(new BigDecimal("100"));
        item.setInitialLaborAmount(new BigDecimal("300")); item.setTargetQty(new BigDecimal(qty));
        item.setPlanStartDate(LocalDate.of(2026,9,23)); item.setPlanFinishDate(LocalDate.of(2026,9,25));
        req.setItems(Collections.singletonList(item)); return req;
    }
}
