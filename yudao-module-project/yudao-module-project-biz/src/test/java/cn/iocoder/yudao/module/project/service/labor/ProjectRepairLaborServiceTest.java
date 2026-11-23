package cn.iocoder.yudao.module.project.service.labor;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.labor.vo.ProjectRepairLaborCreateReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectRepairLaborDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.labor.ProjectRepairLaborMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceApplicationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingService;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectRepairLaborServiceTest {
    private final ProjectRepairLaborServiceImpl service = new ProjectRepairLaborServiceImpl();
    private final ProjectBaseMapper projects = mock(ProjectBaseMapper.class);
    private final ProjectRepairLaborMapper labor = mock(ProjectRepairLaborMapper.class);
    private final ProjectAcceptanceApplicationMapper applications = mock(ProjectAcceptanceApplicationMapper.class);
    private final ProjectAcceptanceRecordMapper records = mock(ProjectAcceptanceRecordMapper.class);
    private final ProjectCostLedgerPostingService posting = mock(ProjectCostLedgerPostingService.class);
    private final ProjectOperationLogService audit = mock(ProjectOperationLogService.class);
    private final cn.iocoder.yudao.module.system.api.dept.DeptApi depts = mock(cn.iocoder.yudao.module.system.api.dept.DeptApi.class);
    private final cn.iocoder.yudao.module.system.api.user.AdminUserApi users = mock(cn.iocoder.yudao.module.system.api.user.AdminUserApi.class);
    private final cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService monthlyExpenseLockService =
            mock(cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService.class);
    private final cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService =
            mock(cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService.class);

    @BeforeEach void setUp() {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(new com.baomidou.mybatisplus.core.MybatisConfiguration(), ""),
                cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(new com.baomidou.mybatisplus.core.MybatisConfiguration(), ""),
                cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO.class);
        ReflectionTestUtils.setField(service, "projectMapper", projects);
        ReflectionTestUtils.setField(service, "laborMapper", labor);
        ProjectRepairLaborLockService lock = new ProjectRepairLaborLockService();
        ReflectionTestUtils.setField(service, "lockService", lock);
        ReflectionTestUtils.setField(lock, "applicationMapper", applications);
        ReflectionTestUtils.setField(lock, "acceptanceMapper", records);
        ReflectionTestUtils.setField(service, "postingService", posting);
        ReflectionTestUtils.setField(service, "operationLogService", audit);
        ReflectionTestUtils.setField(service, "deptApi", depts);
        ReflectionTestUtils.setField(service, "adminUserApi", users);
        when(depts.getDept(80L)).thenReturn(new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(80L).setName("维修部").setStatus(0));
        when(users.getUser(70L)).thenReturn(new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO().setId(70L).setDeptId(80L).setNickname("负责人").setStatus(0));
        ReflectionTestUtils.setField(service, "monthlyExpenseLockService", monthlyExpenseLockService);
        ReflectionTestUtils.setField(service, "monthlyExpenseAllocationService", monthlyExpenseAllocationService);
        ProjectBaseDO project = ProjectBaseDO.builder().id(1L).projectType("REPAIR").build();
        when(projects.selectByIdForUpdate(1L)).thenReturn(project);
        when(projects.selectById(1L)).thenReturn(project);
        when(labor.insert(any(ProjectRepairLaborDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ProjectRepairLaborDO.class).setId(10L); return 1;
        });
        when(posting.post(any())).thenReturn(20L);
        when(audit.createOperationLog(any())).thenReturn(30L);
    }

    @Test void futureFeePostsImmediatelyWithSelectedOwnerAndSeparateOperator() {
        ProjectRepairLaborCreateReqVO req = request("100.25", LocalDate.now().plusMonths(1));
        assertEquals(10L, service.createLabor(req, 7L, 8L));
        ArgumentCaptor<ProjectCostLedgerPostReqDTO> cost = ArgumentCaptor.forClass(ProjectCostLedgerPostReqDTO.class);
        verify(posting).post(cost.capture());
        assertEquals(new BigDecimal("100.25"), cost.getValue().getAmount());
        assertEquals(req.getFeeDate(), cost.getValue().getOccurDate());
        assertEquals(70L, cost.getValue().getPersonId());
        assertEquals("repair_labor:10", cost.getValue().getIdempotencyKey());
        assertEquals("labor", cost.getValue().getCostType());
        verify(audit).createOperationLog(argThat(log -> log.getOperatorUserId().equals(7L)
                && log.getProjectId().equals(1L) && log.getBizId().equals(10L)
                && log.getAfterSnapshot().get("ownerUserId").equals(70L)
                && log.getAfterSnapshot().get("ownerDeptId").equals(80L)));
        verify(labor).insert(argThat((ProjectRepairLaborDO row) -> row.getOwnerDeptId().equals(80L)
                && row.getOwnerUserId().equals(70L) && row.getOperatorUserId().equals(7L)));
        verify(monthlyExpenseAllocationService).recalculateMonths(any(), eq(7L), eq(8L), anyString());
    }

    @Test void taxedFeeKeepsInputPostsNetAndRejectsDifferentRateOnRetry() {
        ProjectRepairLaborCreateReqVO req = request("113", LocalDate.now().plusDays(1));
        req.setTaxRate(new BigDecimal("13"));
        assertEquals(10L, service.createLabor(req, 7L, 8L));
        ArgumentCaptor<ProjectRepairLaborDO> fact = ArgumentCaptor.forClass(ProjectRepairLaborDO.class);
        verify(labor).insert(fact.capture());
        assertEquals(new BigDecimal("113"), fact.getValue().getAmount());
        assertEquals(new BigDecimal("13"), fact.getValue().getTaxRate());
        assertEquals(new BigDecimal("100.00000000"), fact.getValue().getNetAmount());
        verify(posting).post(argThat(cost -> cost.getAmount().compareTo(new BigDecimal("100")) == 0));
        when(labor.selectByRequest(1L, 7L, "r1")).thenReturn(fact.getValue());
        assertEquals(10L, service.createLabor(req, 7L, 8L));
        req.setTaxRate(BigDecimal.ZERO);
        assertThrows(ServiceException.class, () -> service.createLabor(req, 7L, 8L));
        verify(posting,times(1)).post(any());
    }

    @Test void identicalRetryReturnsExistingEvenWhenOriginalFeeDateIsPast() {
        ProjectRepairLaborCreateReqVO req = request("100.00", LocalDate.now().minusDays(1));
        when(labor.selectByRequest(1L, 7L, "r1")).thenReturn(ProjectRepairLaborDO.builder()
                .id(9L).projectId(1L).ownerDeptId(80L).ownerUserId(70L).amount(new BigDecimal("100")).feeDate(req.getFeeDate()).build());
        assertEquals(9L, service.createLabor(req, 7L, 8L));
        verifyNoInteractions(posting, audit, applications, records, users, depts);
    }

    @Test void conflictingRetryFailsWithoutNewCost() {
        when(labor.selectByRequest(1L, 7L, "r1")).thenReturn(ProjectRepairLaborDO.builder()
                .amount(new BigDecimal("200")).feeDate(LocalDate.now()).build());
        assertThrows(ServiceException.class, () -> service.createLabor(request("100", LocalDate.now()), 7L, 8L));
        verifyNoInteractions(posting, audit);
    }

    @Test void rejectsPastNegativeAndOverPrecisionAmounts() {
        for (ProjectRepairLaborCreateReqVO req : new ProjectRepairLaborCreateReqVO[] {
                request("100", LocalDate.now().minusDays(1)), request("-1", LocalDate.now()),
                request("0.001", LocalDate.now()), request("10000000000000000", LocalDate.now())}) {
            assertThrows(ServiceException.class, () -> service.createLabor(req, 7L, 8L));
        }
        verify(labor, never()).insert(any(ProjectRepairLaborDO.class));
        verifyNoInteractions(posting, audit);
    }

    @Test void deniesInvisibleAndNonRepairProjects() {
        when(projects.selectById(1L)).thenReturn(null);
        when(projects.selectByIdForUpdate(1L)).thenReturn(null);
        assertThrows(ServiceException.class, () -> service.createLabor(request("100", LocalDate.now()), 7L, 8L));
        when(projects.selectById(1L)).thenReturn(ProjectBaseDO.builder().id(1L).projectType("PROCESS").build());
        when(projects.selectByIdForUpdate(1L)).thenReturn(ProjectBaseDO.builder().id(1L).projectType("PROCESS").build());
        assertThrows(ServiceException.class, () -> service.createLabor(request("100", LocalDate.now()), 7L, 8L));
        verifyNoInteractions(posting, audit);
    }

    @Test void firstApplicationOrAcceptanceLocksAllLabor() {
        when(applications.selectList(any())).thenReturn(java.util.Collections.singletonList(new cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO()));
        assertThrows(ServiceException.class, () -> service.createLabor(request("100", LocalDate.now()), 7L, 8L));
        when(applications.selectList(any())).thenReturn(java.util.Collections.emptyList());
        when(records.selectList(any())).thenReturn(java.util.Collections.singletonList(new cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO()));
        assertThrows(ServiceException.class, () -> service.createLabor(request("100", LocalDate.now()), 7L, 8L));
        verifyNoInteractions(posting, audit);
    }

    @Test void writeOrPostingFailureIsExplicitAndDoesNotClaimSuccess() {
        when(labor.insert(any(ProjectRepairLaborDO.class))).thenReturn(0);
        assertThrows(ServiceException.class, () -> service.createLabor(request("100", LocalDate.now()), 7L, 8L));
        verifyNoInteractions(posting, audit);
    }

    @Test void rejectsMissingDisabledAndMismatchedOwnersWithoutWriting() {
        ProjectRepairLaborCreateReqVO req = request("100", LocalDate.now());
        req.setOwnerDeptId(null);
        assertThrows(ServiceException.class, () -> service.createLabor(req, 7L, 8L));
        req.setOwnerDeptId(80L); req.setOwnerUserId(null);
        assertThrows(ServiceException.class, () -> service.createLabor(req, 7L, 8L));
        req.setOwnerUserId(70L);
        when(depts.getDept(80L)).thenReturn(null);
        assertTrue(assertThrows(ServiceException.class, () -> service.createLabor(req, 7L, 8L)).getMessage().contains("部门不存在或已停用"));
        when(depts.getDept(80L)).thenReturn(new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(80L).setStatus(1));
        assertThrows(ServiceException.class, () -> service.createLabor(req, 7L, 8L));
        when(depts.getDept(80L)).thenReturn(new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(80L).setStatus(0));
        when(users.getUser(70L)).thenReturn(null);
        assertTrue(assertThrows(ServiceException.class, () -> service.createLabor(req, 7L, 8L)).getMessage().contains("负责人不存在或已停用"));
        when(users.getUser(70L)).thenReturn(new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO().setId(70L).setDeptId(80L).setStatus(1));
        assertThrows(ServiceException.class, () -> service.createLabor(req, 7L, 8L));
        when(users.getUser(70L)).thenReturn(new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO().setId(70L).setDeptId(81L).setStatus(0));
        assertTrue(assertThrows(ServiceException.class, () -> service.createLabor(req, 7L, 8L)).getMessage().contains("不属于所选部门"));
        verify(labor, never()).insert(any(ProjectRepairLaborDO.class));
        verifyNoInteractions(posting, audit, monthlyExpenseAllocationService);
    }

    @Test void retryCannotChangeOwnerOrDepartment() {
        when(labor.selectByRequest(1L, 7L, "r1")).thenReturn(ProjectRepairLaborDO.builder()
                .id(9L).ownerDeptId(80L).ownerUserId(70L).amount(new BigDecimal("100")).feeDate(LocalDate.now()).build());
        ProjectRepairLaborCreateReqVO req = request("100", LocalDate.now());
        req.setOwnerUserId(71L);
        assertThrows(ServiceException.class, () -> service.createLabor(req, 7L, 8L));
        req.setOwnerUserId(70L); req.setOwnerDeptId(81L);
        assertThrows(ServiceException.class, () -> service.createLabor(req, 7L, 8L));
        verifyNoInteractions(posting, audit, monthlyExpenseAllocationService);
    }

    @Test void pageSeparatesOwnerFromOperatorAndDoesNotInventLegacyOwner() {
        when(labor.selectPage(any())).thenReturn(new cn.iocoder.yudao.framework.common.pojo.PageResult<>(java.util.Arrays.asList(
                ProjectRepairLaborDO.builder().id(1L).operatorUserId(7L).ownerDeptId(80L).ownerUserId(70L).build(),
                ProjectRepairLaborDO.builder().id(2L).operatorUserId(7L).build()), 2L));
        java.util.Map<Long, cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO> people = new java.util.HashMap<>();
        people.put(7L, new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO().setId(7L).setNickname("录入人"));
        people.put(70L, new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO().setId(70L).setNickname("负责人"));
        when(users.getUserMap(any())).thenReturn(people);
        when(depts.getDeptMap(any())).thenReturn(java.util.Collections.singletonMap(80L,
                new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(80L).setName("维修部")));
        cn.iocoder.yudao.module.project.controller.admin.labor.vo.ProjectRepairLaborPageReqVO req = new cn.iocoder.yudao.module.project.controller.admin.labor.vo.ProjectRepairLaborPageReqVO();
        req.setProjectId(1L);
        java.util.List<cn.iocoder.yudao.module.project.controller.admin.labor.vo.ProjectRepairLaborRespVO> rows = service.getPage(req).getList();
        assertEquals("维修部", rows.get(0).getOwnerDeptName());
        assertEquals("负责人", rows.get(0).getOwnerUserName());
        assertEquals("录入人", rows.get(0).getOperatorName());
        assertNull(rows.get(1).getOwnerUserId()); assertNull(rows.get(1).getOwnerUserName());
        assertNull(rows.get(1).getOwnerDeptId());
    }

    private ProjectRepairLaborCreateReqVO request(String amount, LocalDate date) {
        ProjectRepairLaborCreateReqVO req = new ProjectRepairLaborCreateReqVO();
        req.setProjectId(1L); req.setOwnerDeptId(80L); req.setOwnerUserId(70L); req.setAmount(new BigDecimal(amount)); req.setFeeDate(date); req.setRequestId("r1");
        return req;
    }
}
