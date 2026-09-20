package cn.iocoder.yudao.module.project.service.cost;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyChangeReqVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplySaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.ai.ProjectApplicationSubmittedEvent;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigService;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalGateService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_APPLY_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_APPLY_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_APPLY_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectCostApplyServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectCostApplyServiceImpl projectCostApplyService;

    @Mock
    private ProjectCostApplyMapper projectCostApplyMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private BpmProcessInstanceApi processInstanceApi;
    @Mock
    private ProjectApplicationProcessConfigService projectApplicationProcessConfigService;
    @Mock
    private ApplicationEventPublisher applicationEventPublisher;
    @Mock
    private ProjectCustomIndexService projectCustomIndexService;
    @Mock
    private ProjectPlanApprovalGateService projectPlanApprovalGateService;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @BeforeEach
    void setUpProjectExists() {
        org.mockito.Mockito.lenient().when(projectBaseMapper.selectByIdForApplicationForUpdate(anyLong()))
                .thenReturn(ProjectBaseDO.builder().id(1L).build());
    }

    @Test
    void testCreateCostApply_success() {
        ProjectCostApplySaveReqVO createReqVO = randomPojo(ProjectCostApplySaveReqVO.class, o -> {
            o.setId(null);
            o.setApplyNo("FY-001");
        });
        doAnswer(invocation -> {
            ProjectCostApplyDO costApply = invocation.getArgument(0);
            costApply.setId(100L);
            return 1;
        }).when(projectCostApplyMapper).insert(any(ProjectCostApplyDO.class));

        Long costApplyId = projectCostApplyService.createCostApply(createReqVO);

        assertEquals(100L, costApplyId);
        ArgumentCaptor<ProjectCostApplyDO> captor = ArgumentCaptor.forClass(ProjectCostApplyDO.class);
        verify(projectCostApplyMapper).insert(captor.capture());
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(), captor.getValue().getApprovalStatus());
        assertEquals(1, captor.getValue().getVersionNo());
        assertEquals(Boolean.TRUE, captor.getValue().getLatestFlag());
        verify(projectCustomIndexService).refreshIndex(eq("project_cost_apply"), eq(100L),
                eq(createReqVO.getCustomData()));
    }

    @Test
    void testCreateCostApply_missingProjectStopsBeforeInsertAndIndex() {
        ProjectCostApplySaveReqVO createReqVO = randomPojo(ProjectCostApplySaveReqVO.class, o -> {
            o.setId(null);
            o.setProjectId(901L);
            o.setApplyNo("FY-MISSING-PROJECT");
        });
        org.mockito.Mockito.when(projectBaseMapper.selectByIdForApplicationForUpdate(eq(901L))).thenReturn(null);

        assertServiceException(() -> projectCostApplyService.createCostApply(createReqVO),
                cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS);

        verify(projectCostApplyMapper, never()).insert(any(ProjectCostApplyDO.class));
        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreateCostApply_nonSingleAffectedRowsFailsBeforeIndex(int actualRows) {
        ProjectCostApplySaveReqVO createReqVO = randomPojo(ProjectCostApplySaveReqVO.class, o -> {
            o.setId(null);
            o.setApplyNo("FY-CREATE-ROWS");
        });
        when(projectCostApplyMapper.insert(any(ProjectCostApplyDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectCostApplyService.createCostApply(createReqVO),
                "createCostApply.insert", actualRows);

        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
    }

    @Test
    void testCreateCostApply_applyNoDuplicate() {
        ProjectCostApplySaveReqVO createReqVO = randomPojo(ProjectCostApplySaveReqVO.class, o -> {
            o.setId(null);
            o.setApplyNo("FY-DUP");
        });
        when(projectCostApplyMapper.selectByApplyNo(eq("FY-DUP"))).thenReturn(new ProjectCostApplyDO());

        assertServiceException(() -> projectCostApplyService.createCostApply(createReqVO), COST_APPLY_NO_DUPLICATE);
    }

    @Test
    void testCreateMyCostApply_overwritesApplicantFromLoginContext() {
        Long loginUserId = 30L;
        Long loginDeptId = 40L;
        ProjectCostApplySaveReqVO createReqVO = randomPojo(ProjectCostApplySaveReqVO.class, o -> {
            o.setId(null);
            o.setApplyNo("FY-MOBILE");
            o.setApplicantUserId(999L);
            o.setApplicantDeptId(888L);
        });
        doAnswer(invocation -> {
            ProjectCostApplyDO costApply = invocation.getArgument(0);
            costApply.setId(100L);
            return 1;
        }).when(projectCostApplyMapper).insert(any(ProjectCostApplyDO.class));

        Long costApplyId = projectCostApplyService.createMyCostApply(loginUserId, loginDeptId, createReqVO);

        assertEquals(100L, costApplyId);
        ArgumentCaptor<ProjectCostApplyDO> captor = ArgumentCaptor.forClass(ProjectCostApplyDO.class);
        verify(projectCostApplyMapper).insert(captor.capture());
        assertEquals(loginUserId, captor.getValue().getApplicantUserId());
        assertEquals(loginDeptId, captor.getValue().getApplicantDeptId());
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(), captor.getValue().getApprovalStatus());
    }

    @Test
    void testCreateCostApply_blankApplyNo_generatesServerNumber() {
        ProjectCostApplySaveReqVO createReqVO = new ProjectCostApplySaveReqVO();
        createReqVO.setProjectId(20L);
        createReqVO.setApplicantUserId(30L);
        createReqVO.setApplicantDeptId(40L);
        createReqVO.setCostType("transport");
        createReqVO.setAmount(new BigDecimal("1200.00"));
        createReqVO.setOccurDate(LocalDate.of(2026, 8, 25));
        when(projectCostApplyMapper.selectByApplyNo(anyString())).thenReturn(null);
        doAnswer(invocation -> {
            ProjectCostApplyDO costApply = invocation.getArgument(0);
            costApply.setId(101L);
            return 1;
        }).when(projectCostApplyMapper).insert(any(ProjectCostApplyDO.class));

        projectCostApplyService.createCostApply(createReqVO);

        ArgumentCaptor<ProjectCostApplyDO> captor = ArgumentCaptor.forClass(ProjectCostApplyDO.class);
        verify(projectCostApplyMapper).insert(captor.capture());
        assertTrue(captor.getValue().getApplyNo().matches("FY-[0-9a-f]{20}"));
    }

    @ParameterizedTest
    @CsvSource({"0.00", "-1.00", "1.001", "12345678901234567.00", "1E+17"})
    void testCreateCostApply_invalidAmountFailsBeforePersistence(String amount) {
        ProjectCostApplySaveReqVO createReqVO = new ProjectCostApplySaveReqVO();
        createReqVO.setProjectId(20L);
        createReqVO.setApplicantUserId(30L);
        createReqVO.setApplicantDeptId(40L);
        createReqVO.setCostType("transport");
        createReqVO.setAmount(new BigDecimal(amount));
        createReqVO.setOccurDate(LocalDate.of(2026, 8, 25));

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectCostApplyService.createCostApply(createReqVO));

        assertEquals("费用金额必须为正数且最多两位小数", failure.getMessage());
        verifyNoInteractions(projectCostApplyMapper);
    }

    @Test
    void testCreateMyCostApply_declaresOwnTransactionBoundary() throws NoSuchMethodException {
        Transactional transactional = ProjectCostApplyServiceImpl.class.getMethod("createMyCostApply",
                Long.class, Long.class, ProjectCostApplySaveReqVO.class).getAnnotation(Transactional.class);

        assertNotNull(transactional);
        assertArrayEquals(new Class<?>[] {Exception.class}, transactional.rollbackFor());
    }

    @Test
    void testUpdateCostApply_successWhenDraft() {
        ProjectCostApplyDO dbCostApply = randomPojo(ProjectCostApplyDO.class, o -> {
            o.setId(10L);
            o.setApplyNo("FY-OLD");
            o.setApprovalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus());
            o.setProcessInstanceId(null);
        });
        ProjectCostApplySaveReqVO updateReqVO = randomPojo(ProjectCostApplySaveReqVO.class, o -> {
            o.setId(dbCostApply.getId());
            o.setApplyNo("FY-NEW");
        });
        when(projectCostApplyMapper.selectByIdForUpdate(eq(dbCostApply.getId()))).thenReturn(dbCostApply);
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(1);

        projectCostApplyService.updateCostApply(updateReqVO);

        verify(projectCostApplyMapper).selectByIdForUpdate(eq(dbCostApply.getId()));
        verify(projectCostApplyMapper, never()).selectById(eq(dbCostApply.getId()));
        ArgumentCaptor<ProjectCostApplyDO> captor = ArgumentCaptor.forClass(ProjectCostApplyDO.class);
        verify(projectCostApplyMapper).updateById(captor.capture());
        assertNull(captor.getValue().getApprovalStatus());
        assertNull(captor.getValue().getProcessInstanceId());
        assertNull(captor.getValue().getRootApplyId());
        assertNull(captor.getValue().getParentApplyId());
        assertNull(captor.getValue().getVersionNo());
        assertNull(captor.getValue().getLatestFlag());
        verify(projectCustomIndexService).refreshIndex(eq("project_cost_apply"), eq(10L),
                eq(updateReqVO.getCustomData()));
    }

    @Test
    void testUpdateCostApply_missingNewProjectStopsBeforeUpdateAndIndex() {
        ProjectCostApplyDO dbCostApply = ProjectCostApplyDO.builder()
                .id(10L).projectId(200L).applyNo("FY-OLD")
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus()).build();
        ProjectCostApplySaveReqVO updateReqVO = randomPojo(ProjectCostApplySaveReqVO.class, o -> {
            o.setId(10L);
            o.setProjectId(901L);
            o.setApplyNo("FY-NEW-PROJECT");
        });
        org.mockito.Mockito.when(projectCostApplyMapper.selectByIdForUpdate(eq(10L))).thenReturn(dbCostApply);
        org.mockito.Mockito.when(projectBaseMapper.selectByIdForApplicationForUpdate(eq(901L))).thenReturn(null);

        assertServiceException(() -> projectCostApplyService.updateCostApply(updateReqVO),
                cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS);

        verify(projectCostApplyMapper, never()).updateById(any(ProjectCostApplyDO.class));
        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateCostApply_nonSingleAffectedRowsFailsBeforeIndex(int actualRows) {
        Long id = 10L;
        ProjectCostApplyDO dbCostApply = ProjectCostApplyDO.builder()
                .id(id)
                .applyNo("FY-OLD")
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        ProjectCostApplySaveReqVO updateReqVO = randomPojo(ProjectCostApplySaveReqVO.class, o -> {
            o.setId(id);
            o.setApplyNo("FY-NEW");
        });
        when(projectCostApplyMapper.selectByIdForUpdate(eq(id))).thenReturn(dbCostApply);
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectCostApplyService.updateCostApply(updateReqVO),
                "updateCostApply.update", actualRows);

        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
    }

    @Test
    void testUpdateCostApply_notExists() {
        ProjectCostApplySaveReqVO updateReqVO = randomPojo(ProjectCostApplySaveReqVO.class, o -> o.setId(randomLongId()));

        assertServiceException(() -> projectCostApplyService.updateCostApply(updateReqVO), COST_APPLY_NOT_EXISTS);
    }

    @Test
    void testUpdateCostApply_statusInvalid() {
        ProjectCostApplyDO dbCostApply = randomPojo(ProjectCostApplyDO.class, o -> {
            o.setId(10L);
            o.setApprovalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus());
        });
        ProjectCostApplySaveReqVO updateReqVO = randomPojo(ProjectCostApplySaveReqVO.class, o -> o.setId(dbCostApply.getId()));
        updateReqVO.setPlanApprovalId(99L);
        when(projectCostApplyMapper.selectByIdForUpdate(eq(dbCostApply.getId()))).thenReturn(dbCostApply);

        assertServiceException(() -> projectCostApplyService.updateCostApply(updateReqVO), COST_APPLY_STATUS_INVALID);
        verify(projectCostApplyMapper, never()).updateById(any(ProjectCostApplyDO.class));
    }

    @Test
    void testUpdateCostApply_applyNoDuplicate() {
        ProjectCostApplyDO dbCostApply = randomPojo(ProjectCostApplyDO.class, o -> {
            o.setId(10L);
            o.setApplyNo("FY-OLD");
            o.setApprovalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus());
            o.setProcessInstanceId(null);
        });
        ProjectCostApplyDO duplicateCostApply = randomPojo(ProjectCostApplyDO.class, o -> {
            o.setId(20L);
            o.setApplyNo("FY-DUP");
        });
        ProjectCostApplySaveReqVO updateReqVO = randomPojo(ProjectCostApplySaveReqVO.class, o -> {
            o.setId(dbCostApply.getId());
            o.setApplyNo("FY-DUP");
        });
        when(projectCostApplyMapper.selectByIdForUpdate(eq(dbCostApply.getId()))).thenReturn(dbCostApply);
        when(projectCostApplyMapper.selectByApplyNo(eq("FY-DUP"))).thenReturn(duplicateCostApply);

        assertServiceException(() -> projectCostApplyService.updateCostApply(updateReqVO), COST_APPLY_NO_DUPLICATE);
    }

    @Test
    void testDeleteCostApply_successWhenDraft() {
        Long operatorUserId = 30L;
        Long id = randomLongId();
        Map<String, Object> customData = Collections.singletonMap("invoiceType", "transport");
        when(projectCostApplyMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectCostApplyDO.builder()
                .id(id)
                .rootApplyId(90L)
                .parentApplyId(91L)
                .versionNo(2)
                .latestFlag(true)
                .applyNo("FY-DELETE")
                .projectId(20L)
                .planApprovalId(21L)
                .applicantUserId(30L)
                .applicantDeptId(31L)
                .costType("transport")
                .amount(new BigDecimal("1234.56"))
                .occurDate(LocalDate.of(2026, 7, 2))
                .description("Airport transfer")
                .processInstanceId(null)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .aiRiskLevel("medium")
                .customData(customData)
                .build());
        when(projectCostApplyMapper.deleteById(eq(id))).thenReturn(1);

        projectCostApplyService.deleteCostApply(operatorUserId, id);

        verify(projectCostApplyMapper).selectByIdForUpdate(eq(id));
        verify(projectCostApplyMapper, never()).selectById(eq(id));
        verify(projectCostApplyMapper).deleteById(eq(id));
        verify(projectCustomIndexService).deleteIndex(eq("project_cost_apply"), eq(id));
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertOperationLogBase(log, "cost_apply_delete", id, 20L, operatorUserId);
        assertEquals(id, log.getBeforeSnapshot().get("id"));
        assertEquals(90L, log.getBeforeSnapshot().get("rootApplyId"));
        assertEquals(91L, log.getBeforeSnapshot().get("parentApplyId"));
        assertEquals(2, log.getBeforeSnapshot().get("versionNo"));
        assertEquals(Boolean.TRUE, log.getBeforeSnapshot().get("latestFlag"));
        assertEquals("FY-DELETE", log.getBeforeSnapshot().get("applyNo"));
        assertEquals(20L, log.getBeforeSnapshot().get("projectId"));
        assertEquals(21L, log.getBeforeSnapshot().get("planApprovalId"));
        assertEquals(30L, log.getBeforeSnapshot().get("applicantUserId"));
        assertEquals(31L, log.getBeforeSnapshot().get("applicantDeptId"));
        assertEquals("transport", log.getBeforeSnapshot().get("costType"));
        assertEquals(new BigDecimal("1234.56"), log.getBeforeSnapshot().get("amount"));
        assertEquals(LocalDate.of(2026, 7, 2), log.getBeforeSnapshot().get("occurDate"));
        assertEquals("Airport transfer", log.getBeforeSnapshot().get("description"));
        assertTrue(log.getBeforeSnapshot().containsKey("processInstanceId"));
        assertNull(log.getBeforeSnapshot().get("processInstanceId"));
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(),
                log.getBeforeSnapshot().get("approvalStatus"));
        assertEquals("medium", log.getBeforeSnapshot().get("aiRiskLevel"));
        assertEquals(customData, log.getBeforeSnapshot().get("customData"));
        assertEquals(id, log.getAfterSnapshot().get("id"));
        assertEquals(Boolean.TRUE, log.getAfterSnapshot().get("deleted"));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteCostApply_nonSingleAffectedRowsFailsWithoutSuccessLog(int actualRows) {
        Long id = 100L;
        when(projectCostApplyMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectCostApplyDO.builder()
                .id(id)
                .projectId(20L)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build());
        when(projectCostApplyMapper.deleteById(eq(id))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectCostApplyService.deleteCostApply(30L, id),
                "deleteCostApply.delete", actualRows);

        verify(projectCustomIndexService, never()).deleteIndex(anyString(), any(Long.class));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testDeleteCostApply_statusInvalid() {
        Long id = randomLongId();
        when(projectCostApplyMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectCostApplyDO.builder()
                .id(id).approvalStatus(ProjectApprovalStatusEnum.APPROVED.getStatus()).build());

        assertServiceException(() -> projectCostApplyService.deleteCostApply(30L, id), COST_APPLY_STATUS_INVALID);
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testDeleteCostApply_snapshotDeepCopiesNestedCustomData() {
        Long id = 100L;
        List<String> tags = new ArrayList<>(Collections.singletonList("original"));
        Map<String, Object> nested = new HashMap<>();
        nested.put("tags", tags);
        Map<String, Object> customData = new HashMap<>();
        customData.put("nested", nested);
        when(projectCostApplyMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectCostApplyDO.builder()
                .id(id)
                .projectId(20L)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .customData(customData)
                .build());
        when(projectCostApplyMapper.deleteById(eq(id))).thenReturn(1);

        projectCostApplyService.deleteCostApply(30L, id);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        Map<String, Object> beforeCustomData = (Map<String, Object>)
                logCaptor.getValue().getBeforeSnapshot().get("customData");
        Map<String, Object> afterCustomData = (Map<String, Object>)
                logCaptor.getValue().getAfterSnapshot().get("customData");
        assertNotSame(customData, beforeCustomData);
        assertNotSame(beforeCustomData, afterCustomData);

        tags.set(0, "mutated");
        nested.put("newField", "mutated");
        Map<String, Object> beforeNested = (Map<String, Object>) beforeCustomData.get("nested");
        Map<String, Object> afterNested = (Map<String, Object>) afterCustomData.get("nested");
        assertEquals(Collections.singletonList("original"), beforeNested.get("tags"));
        assertEquals(Collections.singletonList("original"), afterNested.get("tags"));
        assertEquals(false, beforeNested.containsKey("newField"));
        assertEquals(false, afterNested.containsKey("newField"));

        ((List<String>) beforeNested.get("tags")).set(0, "before-mutated");
        assertEquals(Collections.singletonList("original"), afterNested.get("tags"));
    }

    @Test
    void testDeleteCostApply_snapshotPreservesPreciseAndTimeValuesAndContainerTypes() {
        Long id = 100L;
        BigDecimal preciseAmount = new BigDecimal("12345678901234567890.123456789012345678901234567890");
        LocalDateTime timestamp = LocalDateTime.of(2026, 7, 17, 14, 30, 45, 123456789);
        Set<String> tags = new LinkedHashSet<>(Collections.singleton("before"));
        String[] codes = new String[] {"A-1"};
        Map<String, Object> customData = new HashMap<>();
        customData.put("preciseAmount", preciseAmount);
        customData.put("timestamp", timestamp);
        customData.put("tags", tags);
        customData.put("codes", codes);
        when(projectCostApplyMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectCostApplyDO.builder()
                .id(id)
                .projectId(20L)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .customData(customData)
                .build());
        when(projectCostApplyMapper.deleteById(eq(id))).thenReturn(1);

        projectCostApplyService.deleteCostApply(30L, id);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        Map<?, ?> snapshotCustomData =
                (Map<?, ?>) logCaptor.getValue().getBeforeSnapshot().get("customData");
        assertSame(preciseAmount, snapshotCustomData.get("preciseAmount"));
        assertEquals(preciseAmount.scale(), ((BigDecimal) snapshotCustomData.get("preciseAmount")).scale());
        assertSame(timestamp, snapshotCustomData.get("timestamp"));
        assertTrue(snapshotCustomData.get("tags") instanceof Set);
        assertEquals(Collections.singleton("before"), snapshotCustomData.get("tags"));
        assertTrue(snapshotCustomData.get("codes").getClass().isArray());
        assertEquals("A-1", ((String[]) snapshotCustomData.get("codes"))[0]);
    }

    @Test
    void testDeleteCostApply_cyclicCustomDataFailsBeforePersistence() {
        Long id = 100L;
        Map<String, Object> customData = new HashMap<>();
        customData.put("self", customData);
        when(projectCostApplyMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectCostApplyDO.builder()
                .id(id)
                .projectId(20L)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .customData(customData)
                .build());

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> projectCostApplyService.deleteCostApply(30L, id));

        assertTrue(error.getMessage().contains("Cyclic customData container"));
        verify(projectCostApplyMapper, never()).deleteById(any(Long.class));
        verify(projectCustomIndexService, never()).deleteIndex(any(), any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testDeleteCostApply_unknownMutableCustomDataFailsBeforePersistence() {
        Long id = 100L;
        Map<String, Object> customData = new HashMap<>();
        customData.put("mutable", new StringBuilder("value"));
        when(projectCostApplyMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectCostApplyDO.builder()
                .id(id)
                .projectId(20L)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .customData(customData)
                .build());

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> projectCostApplyService.deleteCostApply(30L, id));

        assertTrue(error.getMessage().contains("Unsupported mutable customData type: java.lang.StringBuilder"));
        verify(projectCostApplyMapper, never()).deleteById(any(Long.class));
        verify(projectCustomIndexService, never()).deleteIndex(any(), any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testGetCostApplyPage() {
        ProjectCostApplyPageReqVO pageReqVO = new ProjectCostApplyPageReqVO();
        ProjectCostApplyDO costApply = randomPojo(ProjectCostApplyDO.class);
        PageResult<ProjectCostApplyDO> pageResult = new PageResult<>(Collections.singletonList(costApply), 1L);
        when(projectCostApplyMapper.selectPage(eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectCostApplyDO> result = projectCostApplyService.getCostApplyPage(pageReqVO);

        assertPojoEquals(pageResult, result);
    }

    @Test
    void testGetMyCostApplyPage_forcesLoginUser() {
        Long loginUserId = 30L;
        ProjectCostApplyPageReqVO pageReqVO = new ProjectCostApplyPageReqVO();
        pageReqVO.setApplicantUserId(999L);
        ProjectCostApplyDO costApply = randomPojo(ProjectCostApplyDO.class, o -> o.setApplicantUserId(loginUserId));
        PageResult<ProjectCostApplyDO> pageResult = new PageResult<>(Collections.singletonList(costApply), 1L);
        when(projectCostApplyMapper.selectPage(eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectCostApplyDO> result = projectCostApplyService.getMyCostApplyPage(loginUserId, pageReqVO);

        assertPojoEquals(pageResult, result);
        assertEquals(loginUserId, pageReqVO.getApplicantUserId());
    }

    @Test
    void testGetMyCostApply_notExistsWhenNotOwned() {
        assertServiceException(() -> projectCostApplyService.getMyCostApply(30L, 100L), COST_APPLY_NOT_EXISTS);
    }

    @Test
    void testSubmitMyCostApply_usesOwnedDraft() {
        Long loginUserId = 30L;
        Long id = 100L;
        Map<String, Object> customData = Collections.singletonMap("invoiceType", "transport");
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder()
                .id(id)
                .applyNo("FY-MOBILE")
                .projectId(20L)
                .planApprovalId(21L)
                .applicantUserId(loginUserId)
                .applicantDeptId(40L)
                .costType("transport")
                .amount(new BigDecimal("1200.00"))
                .occurDate(LocalDate.of(2026, 7, 1))
                .description("Mobile transport expense")
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .aiRiskLevel("low")
                .versionNo(1)
                .latestFlag(true)
                .customData(customData)
                .build();
        when(projectCostApplyMapper.selectByIdAndApplicantUserIdForUpdate(eq(id), eq(loginUserId)))
                .thenReturn(costApply);
        when(projectApplicationProcessConfigService.getCostApplyProcessKey()).thenReturn("mobile_cost_flow");
        when(processInstanceApi.createProcessInstance(eq(loginUserId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("process-mobile");
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(1);

        projectCostApplyService.submitMyCostApply(loginUserId, id, null);

        verify(projectCostApplyMapper).selectByIdAndApplicantUserIdForUpdate(eq(id), eq(loginUserId));
        verify(projectCostApplyMapper, never()).selectByIdAndApplicantUserId(eq(id), eq(loginUserId));
        ArgumentCaptor<ProjectCostApplyDO> updateCaptor = ArgumentCaptor.forClass(ProjectCostApplyDO.class);
        verify(projectCostApplyMapper).updateById(updateCaptor.capture());
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(), updateCaptor.getValue().getApprovalStatus());
        assertEquals("process-mobile", updateCaptor.getValue().getProcessInstanceId());

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService, times(1)).createOperationLog(logCaptor.capture());
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertOperationLogBase(log, "cost_apply_submit", id, 20L, loginUserId);
        assertEquals(id, log.getBeforeSnapshot().get("id"));
        assertEquals("FY-MOBILE", log.getBeforeSnapshot().get("applyNo"));
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(),
                log.getBeforeSnapshot().get("approvalStatus"));
        assertTrue(log.getBeforeSnapshot().containsKey("processInstanceId"));
        assertNull(log.getBeforeSnapshot().get("processInstanceId"));
        assertEquals(id, log.getAfterSnapshot().get("id"));
        assertEquals("FY-MOBILE", log.getAfterSnapshot().get("applyNo"));
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(),
                log.getAfterSnapshot().get("approvalStatus"));
        assertEquals("process-mobile", log.getAfterSnapshot().get("processInstanceId"));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testSubmitMyCostApply_nonSingleAffectedRowsFailsWithoutEventOrLog(int actualRows) {
        Long loginUserId = 30L;
        Long id = 100L;
        ProjectCostApplyDO costApply = ProjectCostApplyDO.builder()
                .id(id)
                .projectId(20L)
                .applicantUserId(loginUserId)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        when(projectCostApplyMapper.selectByIdAndApplicantUserIdForUpdate(eq(id), eq(loginUserId)))
                .thenReturn(costApply);
        when(projectApplicationProcessConfigService.getCostApplyProcessKey()).thenReturn("mobile_cost_flow");
        when(processInstanceApi.createProcessInstance(eq(loginUserId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("process-mobile");
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectCostApplyService.submitMyCostApply(loginUserId, id, null),
                "submitMyCostApply.markProcessing", actualRows);

        verify(applicationEventPublisher, never()).publishEvent(any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testSubmitMyCostApply_notOwnedFailsBeforeSideEffects() {
        Long loginUserId = 30L;
        Long id = 100L;

        assertServiceException(() -> projectCostApplyService.submitMyCostApply(loginUserId, id, null),
                COST_APPLY_NOT_EXISTS);

        verify(projectCostApplyMapper).selectByIdAndApplicantUserIdForUpdate(eq(id), eq(loginUserId));
        verify(processInstanceApi, never()).createProcessInstance(any(), any(BpmProcessInstanceCreateReqDTO.class));
        verify(projectCostApplyMapper, never()).updateById(any(ProjectCostApplyDO.class));
        verify(applicationEventPublisher, never()).publishEvent(any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testGetCostApplyVersionChain_usesRootIdFromAnyVersion() {
        ProjectCostApplyDO child = ProjectCostApplyDO.builder()
                .id(200L)
                .rootApplyId(100L)
                .parentApplyId(100L)
                .versionNo(2)
                .latestFlag(true)
                .build();
        ProjectCostApplyDO root = ProjectCostApplyDO.builder()
                .id(100L)
                .versionNo(1)
                .latestFlag(false)
                .build();
        when(projectCostApplyMapper.selectById(eq(200L))).thenReturn(child);
        when(projectCostApplyMapper.selectVersionChain(eq(100L))).thenReturn(Arrays.asList(child, root));

        List<ProjectCostApplyDO> result = projectCostApplyService.getCostApplyVersionChain(200L);

        assertEquals(2, result.size());
        assertEquals(200L, result.get(0).getId());
        assertEquals(100L, result.get(1).getId());
        verify(projectCostApplyMapper).selectVersionChain(eq(100L));
    }

    @Test
    void testGetCostApplyVersionChain_notExists() {
        Long id = randomLongId();

        assertServiceException(() -> projectCostApplyService.getCostApplyVersionChain(id), COST_APPLY_NOT_EXISTS);
    }

    @Test
    void testSubmitCostApply_successCreatesProcessAndMarksProcessing() {
        Long userId = 300L;
        Long id = 10L;
        Map<String, List<Long>> assignees = Collections.singletonMap("leader", Collections.singletonList(400L));
        ProjectCostApplyDO dbCostApply = ProjectCostApplyDO.builder()
                .id(id)
                .applyNo("FY-001")
                .projectId(20L)
                .applicantUserId(userId)
                .applicantDeptId(30L)
                .costType("transport")
                .amount(new BigDecimal("1200.00"))
                .occurDate(LocalDate.of(2026, 7, 1))
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .aiRiskLevel("low")
                .versionNo(1)
                .latestFlag(true)
                .build();
        when(projectCostApplyMapper.selectByIdForUpdate(eq(id))).thenReturn(dbCostApply);
        when(projectApplicationProcessConfigService.getCostApplyProcessKey()).thenReturn("custom_cost_flow");
        when(processInstanceApi.createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("process-1");
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(1);

        projectCostApplyService.submitCostApply(userId, id, assignees);

        verify(projectCostApplyMapper).selectByIdForUpdate(eq(id));
        verify(projectCostApplyMapper, never()).selectById(eq(id));
        ArgumentCaptor<BpmProcessInstanceCreateReqDTO> processCaptor =
                ArgumentCaptor.forClass(BpmProcessInstanceCreateReqDTO.class);
        verify(processInstanceApi).createProcessInstance(eq(userId), processCaptor.capture());
        assertEquals("custom_cost_flow", processCaptor.getValue().getProcessDefinitionKey());
        assertEquals(String.valueOf(id), processCaptor.getValue().getBusinessKey());
        assertEquals(assignees, processCaptor.getValue().getStartUserSelectAssignees());
        assertEquals(id, processCaptor.getValue().getVariables().get("costApplyId"));
        assertEquals(20L, processCaptor.getValue().getVariables().get("projectId"));
        assertEquals(new BigDecimal("1200.00"), processCaptor.getValue().getVariables().get("amount"));
        ArgumentCaptor<ProjectCostApplyDO> updateCaptor = ArgumentCaptor.forClass(ProjectCostApplyDO.class);
        verify(projectCostApplyMapper).updateById(updateCaptor.capture());
        assertEquals(id, updateCaptor.getValue().getId());
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(), updateCaptor.getValue().getApprovalStatus());
        assertEquals("process-1", updateCaptor.getValue().getProcessInstanceId());
        ArgumentCaptor<ProjectApplicationSubmittedEvent> eventCaptor =
                ArgumentCaptor.forClass(ProjectApplicationSubmittedEvent.class);
        verify(applicationEventPublisher).publishEvent(eventCaptor.capture());
        assertEquals(ProjectBizTypeConstants.COST_APPLY, eventCaptor.getValue().getBizType());
        assertEquals(id, eventCaptor.getValue().getBizId());

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(processInstanceApi, projectCostApplyMapper, applicationEventPublisher,
                projectOperationLogService);
        order.verify(processInstanceApi).createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class));
        order.verify(projectCostApplyMapper).updateById(any(ProjectCostApplyDO.class));
        order.verify(applicationEventPublisher).publishEvent(any(ProjectApplicationSubmittedEvent.class));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertOperationLogBase(log, "cost_apply_submit", id, 20L, userId);
        assertEquals(id, log.getBeforeSnapshot().get("id"));
        assertEquals("FY-001", log.getBeforeSnapshot().get("applyNo"));
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(),
                log.getBeforeSnapshot().get("approvalStatus"));
        assertEquals(null, log.getBeforeSnapshot().get("processInstanceId"));
        assertEquals(1, log.getBeforeSnapshot().get("versionNo"));
        assertEquals(Boolean.TRUE, log.getBeforeSnapshot().get("latestFlag"));
        assertEquals(id, log.getAfterSnapshot().get("id"));
        assertEquals("FY-001", log.getAfterSnapshot().get("applyNo"));
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(),
                log.getAfterSnapshot().get("approvalStatus"));
        assertEquals("process-1", log.getAfterSnapshot().get("processInstanceId"));
        assertEquals(1, log.getAfterSnapshot().get("versionNo"));
        assertEquals(Boolean.TRUE, log.getAfterSnapshot().get("latestFlag"));
    }

    @Test
    void testSubmitCostApply_processCreationFailureDoesNotWriteSuccessLog() {
        Long id = 10L;
        ProjectCostApplyDO dbCostApply = ProjectCostApplyDO.builder()
                .id(id)
                .applyNo("FY-001")
                .projectId(20L)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        when(projectCostApplyMapper.selectByIdForUpdate(eq(id))).thenReturn(dbCostApply);
        when(projectApplicationProcessConfigService.getCostApplyProcessKey()).thenReturn("custom_cost_flow");
        when(processInstanceApi.createProcessInstance(eq(300L), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenThrow(new IllegalStateException("bpm unavailable"));

        assertThrows(IllegalStateException.class,
                () -> projectCostApplyService.submitCostApply(300L, id, null));

        verify(projectCostApplyMapper, never()).updateById(any(ProjectCostApplyDO.class));
        verify(applicationEventPublisher, never()).publishEvent(any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testSubmitCostApply_statePersistenceFailureDoesNotWriteSuccessLog() {
        Long id = 10L;
        ProjectCostApplyDO dbCostApply = ProjectCostApplyDO.builder()
                .id(id)
                .applyNo("FY-001")
                .projectId(20L)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        when(projectCostApplyMapper.selectByIdForUpdate(eq(id))).thenReturn(dbCostApply);
        when(projectApplicationProcessConfigService.getCostApplyProcessKey()).thenReturn("custom_cost_flow");
        when(processInstanceApi.createProcessInstance(eq(300L), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("process-1");
        doThrow(new IllegalStateException("cost apply update failed"))
                .when(projectCostApplyMapper).updateById(any(ProjectCostApplyDO.class));

        assertThrows(IllegalStateException.class,
                () -> projectCostApplyService.submitCostApply(300L, id, null));

        verify(applicationEventPublisher, never()).publishEvent(any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testSubmitCostApply_nonSingleAffectedRowsFailsWithoutEventOrLog(int actualRows) {
        Long id = 10L;
        ProjectCostApplyDO dbCostApply = ProjectCostApplyDO.builder()
                .id(id)
                .applyNo("FY-001")
                .projectId(20L)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        when(projectCostApplyMapper.selectByIdForUpdate(eq(id))).thenReturn(dbCostApply);
        when(projectApplicationProcessConfigService.getCostApplyProcessKey()).thenReturn("custom_cost_flow");
        when(processInstanceApi.createProcessInstance(eq(300L), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("process-1");
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectCostApplyService.submitCostApply(300L, id, null),
                "submitCostApply.markProcessing", actualRows);

        verify(applicationEventPublisher, never()).publishEvent(any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testSubmitCostApply_invalidPlanFailsBeforeSideEffects() {
        Long id = 10L;
        ProjectCostApplyDO dbCostApply = ProjectCostApplyDO.builder()
                .id(id)
                .projectId(20L)
                .planApprovalId(30L)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        when(projectCostApplyMapper.selectByIdForUpdate(eq(id))).thenReturn(dbCostApply);
        doThrow(exception(PLAN_APPROVAL_STATUS_INVALID)).when(projectPlanApprovalGateService)
                .validateApprovedPlan(eq(20L), eq(30L));

        assertServiceException(() -> projectCostApplyService.submitCostApply(300L, id, null),
                PLAN_APPROVAL_STATUS_INVALID);

        verify(processInstanceApi, never()).createProcessInstance(any(), any(BpmProcessInstanceCreateReqDTO.class));
        verify(projectCostApplyMapper, never()).updateById(any(ProjectCostApplyDO.class));
        verify(applicationEventPublisher, never()).publishEvent(any());
    }

    @Test
    void testSubmitCostApply_statusInvalid() {
        Long id = 10L;
        when(projectCostApplyMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectCostApplyDO.builder()
                .id(id)
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .build());

        assertServiceException(() -> projectCostApplyService.submitCostApply(300L, id, null),
                COST_APPLY_STATUS_INVALID);
    }

    @Test
    void testSubmitCostApply_submittedVersionCannotStartSecondProcess() {
        Long id = 10L;
        when(projectCostApplyMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectCostApplyDO.builder()
                .id(id)
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .processInstanceId("process-old")
                .build());

        assertServiceException(() -> projectCostApplyService.submitCostApply(300L, id, null),
                COST_APPLY_STATUS_INVALID);
        verify(processInstanceApi, never()).createProcessInstance(any(), any(BpmProcessInstanceCreateReqDTO.class));
        verify(projectCostApplyMapper, never()).updateById(any(ProjectCostApplyDO.class));
    }

    @Test
    void testChangeCostApply_processingCreatesNewVersionAndCancelsOldProcess() {
        Long userId = 300L;
        Long oldId = 100L;
        Map<String, List<Long>> assignees = Collections.singletonMap("leader", Collections.singletonList(400L));
        ProjectCostApplyDO oldApply = ProjectCostApplyDO.builder()
                .id(oldId)
                .applyNo("FY-001")
                .projectId(20L)
                .applicantUserId(userId)
                .applicantDeptId(30L)
                .costType("transport")
                .amount(new BigDecimal("1200.00"))
                .occurDate(LocalDate.of(2026, 7, 1))
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .processInstanceId("old-process")
                .versionNo(1)
                .latestFlag(true)
                .build();
        ProjectCostApplyChangeReqVO changeReqVO = changeReqVO("FY-002");
        changeReqVO.setId(oldId);
        changeReqVO.setPlanApprovalId(30L);
        changeReqVO.setStartUserSelectAssignees(assignees);
        when(projectCostApplyMapper.selectByIdForUpdate(eq(oldId))).thenReturn(oldApply);
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(1);
        doAnswer(invocation -> {
            ProjectCostApplyDO inserted = invocation.getArgument(0);
            inserted.setId(200L);
            return 1;
        }).when(projectCostApplyMapper).insert(any(ProjectCostApplyDO.class));
        when(projectApplicationProcessConfigService.getCostApplyProcessKey()).thenReturn("custom_cost_flow");
        when(processInstanceApi.createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("new-process");

        Long newId = projectCostApplyService.changeCostApply(userId, changeReqVO);

        assertEquals(200L, newId);
        verify(projectCostApplyMapper).selectByIdForUpdate(eq(oldId));
        verify(projectCostApplyMapper, never()).selectById(eq(oldId));
        ArgumentCaptor<ProjectCostApplyDO> insertCaptor = ArgumentCaptor.forClass(ProjectCostApplyDO.class);
        verify(projectCostApplyMapper).insert(insertCaptor.capture());
        assertEquals("FY-002", insertCaptor.getValue().getApplyNo());
        assertEquals(oldId, insertCaptor.getValue().getRootApplyId());
        assertEquals(oldId, insertCaptor.getValue().getParentApplyId());
        assertEquals(2, insertCaptor.getValue().getVersionNo());
        assertEquals(Boolean.TRUE, insertCaptor.getValue().getLatestFlag());
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(), insertCaptor.getValue().getApprovalStatus());
        assertEquals(30L, insertCaptor.getValue().getPlanApprovalId());
        verify(projectCustomIndexService).refreshIndex(eq("project_cost_apply"), eq(200L),
                eq(changeReqVO.getCustomData()));

        ArgumentCaptor<ProjectCostApplyDO> updateCaptor = ArgumentCaptor.forClass(ProjectCostApplyDO.class);
        verify(projectCostApplyMapper, times(2)).updateById(updateCaptor.capture());
        ProjectCostApplyDO oldUpdate = updateCaptor.getAllValues().get(0);
        assertEquals(oldId, oldUpdate.getId());
        assertEquals(ProjectApprovalStatusEnum.SUPERSEDED.getStatus(), oldUpdate.getApprovalStatus());
        assertEquals(Boolean.FALSE, oldUpdate.getLatestFlag());
        assertEquals("old-process", oldUpdate.getProcessInstanceId());
        ProjectCostApplyDO newUpdate = updateCaptor.getAllValues().get(1);
        assertEquals(200L, newUpdate.getId());
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(), newUpdate.getApprovalStatus());
        assertEquals("new-process", newUpdate.getProcessInstanceId());

        verify(processInstanceApi).cancelProcessInstanceByAdmin(eq(userId), eq("old-process"), anyString());
        ArgumentCaptor<BpmProcessInstanceCreateReqDTO> processCaptor =
                ArgumentCaptor.forClass(BpmProcessInstanceCreateReqDTO.class);
        verify(processInstanceApi).createProcessInstance(eq(userId), processCaptor.capture());
        assertEquals("custom_cost_flow", processCaptor.getValue().getProcessDefinitionKey());
        assertEquals("200", processCaptor.getValue().getBusinessKey());
        assertEquals(200L, processCaptor.getValue().getVariables().get("costApplyId"));
        assertEquals(assignees, processCaptor.getValue().getStartUserSelectAssignees());
        ArgumentCaptor<ProjectApplicationSubmittedEvent> eventCaptor =
                ArgumentCaptor.forClass(ProjectApplicationSubmittedEvent.class);
        verify(applicationEventPublisher).publishEvent(eventCaptor.capture());
        assertEquals(ProjectBizTypeConstants.COST_APPLY, eventCaptor.getValue().getBizType());
        assertEquals(200L, eventCaptor.getValue().getBizId());
        verify(projectPlanApprovalGateService).validateApprovedPlan(eq(20L), eq(30L));

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectCostApplyMapper, processInstanceApi, projectCustomIndexService,
                applicationEventPublisher, projectOperationLogService);
        order.verify(projectCostApplyMapper).updateById(any(ProjectCostApplyDO.class));
        order.verify(processInstanceApi).cancelProcessInstanceByAdmin(eq(userId), eq("old-process"), anyString());
        order.verify(projectCostApplyMapper).insert(any(ProjectCostApplyDO.class));
        order.verify(processInstanceApi).createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class));
        order.verify(projectCostApplyMapper).updateById(any(ProjectCostApplyDO.class));
        order.verify(projectCustomIndexService).refreshIndex(eq("project_cost_apply"), eq(200L),
                eq(changeReqVO.getCustomData()));
        order.verify(applicationEventPublisher).publishEvent(any(ProjectApplicationSubmittedEvent.class));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertOperationLogBase(log, "cost_apply_change", oldId, 20L, userId);
        assertEquals(oldId, log.getBeforeSnapshot().get("sourceId"));
        assertEquals("FY-001", log.getBeforeSnapshot().get("sourceApplyNo"));
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(),
                log.getBeforeSnapshot().get("sourceApprovalStatus"));
        assertEquals("old-process", log.getBeforeSnapshot().get("sourceProcessInstanceId"));
        assertEquals(1, log.getBeforeSnapshot().get("sourceVersionNo"));
        assertEquals(Boolean.TRUE, log.getBeforeSnapshot().get("sourceLatestFlag"));
        assertEquals(oldId, log.getAfterSnapshot().get("sourceId"));
        assertEquals(ProjectApprovalStatusEnum.SUPERSEDED.getStatus(),
                log.getAfterSnapshot().get("sourceApprovalStatus"));
        assertEquals("old-process", log.getAfterSnapshot().get("sourceProcessInstanceId"));
        assertEquals(Boolean.FALSE, log.getAfterSnapshot().get("sourceLatestFlag"));
        assertEquals(200L, log.getAfterSnapshot().get("successorId"));
        assertEquals("FY-002", log.getAfterSnapshot().get("successorApplyNo"));
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(),
                log.getAfterSnapshot().get("successorApprovalStatus"));
        assertEquals("new-process", log.getAfterSnapshot().get("successorProcessInstanceId"));
        assertEquals(2, log.getAfterSnapshot().get("successorVersionNo"));
        assertEquals(Boolean.TRUE, log.getAfterSnapshot().get("successorLatestFlag"));
    }

    @Test
    void testChangeCostApply_requestCannotOverrideSourceOwnership() {
        Long userId = 300L;
        Long sourceId = 100L;
        ProjectCostApplyDO source = processingCostApply(sourceId, userId);
        ProjectCostApplyChangeReqVO changeReqVO = changeReqVO("FY-002");
        changeReqVO.setId(sourceId);
        changeReqVO.setProjectId(999L);
        changeReqVO.setApplicantUserId(998L);
        changeReqVO.setApplicantDeptId(997L);
        changeReqVO.setPlanApprovalId(30L);
        when(projectCostApplyMapper.selectByIdForUpdate(eq(sourceId))).thenReturn(source);
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(1);
        doAnswer(invocation -> {
            ProjectCostApplyDO inserted = invocation.getArgument(0);
            inserted.setId(200L);
            return 1;
        }).when(projectCostApplyMapper).insert(any(ProjectCostApplyDO.class));
        when(projectApplicationProcessConfigService.getCostApplyProcessKey()).thenReturn("custom_cost_flow");
        when(processInstanceApi.createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("new-process");

        projectCostApplyService.changeCostApply(userId, changeReqVO);

        ArgumentCaptor<ProjectCostApplyDO> insertCaptor = ArgumentCaptor.forClass(ProjectCostApplyDO.class);
        verify(projectCostApplyMapper).insert(insertCaptor.capture());
        ProjectCostApplyDO successor = insertCaptor.getValue();
        assertEquals(source.getProjectId(), successor.getProjectId());
        assertEquals(source.getApplicantUserId(), successor.getApplicantUserId());
        assertEquals(source.getApplicantDeptId(), successor.getApplicantDeptId());

        ArgumentCaptor<BpmProcessInstanceCreateReqDTO> processCaptor =
                ArgumentCaptor.forClass(BpmProcessInstanceCreateReqDTO.class);
        verify(processInstanceApi).createProcessInstance(eq(userId), processCaptor.capture());
        assertEquals(source.getProjectId(), processCaptor.getValue().getVariables().get("projectId"));
        assertEquals(source.getApplicantUserId(), processCaptor.getValue().getVariables().get("applicantUserId"));
        assertEquals(source.getApplicantDeptId(), processCaptor.getValue().getVariables().get("applicantDeptId"));
        verify(projectPlanApprovalGateService).validateApprovedPlan(eq(source.getProjectId()), eq(30L));
    }

    @Test
    void testChangeCostApply_successorProcessFailureDoesNotWriteSuccessLog() {
        Long userId = 300L;
        Long oldId = 100L;
        ProjectCostApplyDO oldApply = processingCostApply(oldId, userId);
        ProjectCostApplyChangeReqVO changeReqVO = changeReqVO("FY-002");
        changeReqVO.setId(oldId);
        when(projectCostApplyMapper.selectByIdForUpdate(eq(oldId))).thenReturn(oldApply);
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(1);
        doAnswer(invocation -> {
            ProjectCostApplyDO inserted = invocation.getArgument(0);
            inserted.setId(200L);
            return 1;
        }).when(projectCostApplyMapper).insert(any(ProjectCostApplyDO.class));
        when(projectApplicationProcessConfigService.getCostApplyProcessKey()).thenReturn("custom_cost_flow");
        when(processInstanceApi.createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenThrow(new IllegalStateException("bpm unavailable"));

        assertThrows(IllegalStateException.class,
                () -> projectCostApplyService.changeCostApply(userId, changeReqVO));

        verify(projectCustomIndexService, never()).refreshIndex(anyString(), any(Long.class), any());
        verify(applicationEventPublisher, never()).publishEvent(any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testChangeCostApply_successorStatePersistenceFailureDoesNotWriteSuccessLog() {
        Long userId = 300L;
        Long oldId = 100L;
        ProjectCostApplyDO oldApply = processingCostApply(oldId, userId);
        ProjectCostApplyChangeReqVO changeReqVO = changeReqVO("FY-002");
        changeReqVO.setId(oldId);
        when(projectCostApplyMapper.selectByIdForUpdate(eq(oldId))).thenReturn(oldApply);
        doAnswer(invocation -> {
            ProjectCostApplyDO update = invocation.getArgument(0);
            if (oldId.equals(update.getId())) {
                return 1;
            }
            throw new IllegalStateException("successor update failed");
        }).when(projectCostApplyMapper).updateById(any(ProjectCostApplyDO.class));
        doAnswer(invocation -> {
            ProjectCostApplyDO inserted = invocation.getArgument(0);
            inserted.setId(200L);
            return 1;
        }).when(projectCostApplyMapper).insert(any(ProjectCostApplyDO.class));
        when(projectApplicationProcessConfigService.getCostApplyProcessKey()).thenReturn("custom_cost_flow");
        when(processInstanceApi.createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("new-process");

        assertThrows(IllegalStateException.class,
                () -> projectCostApplyService.changeCostApply(userId, changeReqVO));

        verify(projectCustomIndexService, never()).refreshIndex(anyString(), any(Long.class), any());
        verify(applicationEventPublisher, never()).publishEvent(any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testChangeCostApply_supersedeNonSingleAffectedRowsFailsBeforeSideEffects(int actualRows) {
        Long userId = 300L;
        Long oldId = 100L;
        ProjectCostApplyChangeReqVO changeReqVO = changeReqVO("FY-002");
        changeReqVO.setId(oldId);
        when(projectCostApplyMapper.selectByIdForUpdate(eq(oldId)))
                .thenReturn(processingCostApply(oldId, userId));
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectCostApplyService.changeCostApply(userId, changeReqVO),
                "changeCostApply.supersedeSource", actualRows);

        verify(processInstanceApi, never()).cancelProcessInstanceByAdmin(any(), anyString(), anyString());
        verify(projectCostApplyMapper, never()).insert(any(ProjectCostApplyDO.class));
        verify(projectCustomIndexService, never()).refreshIndex(anyString(), any(Long.class), any());
        verify(processInstanceApi, never()).createProcessInstance(any(), any(BpmProcessInstanceCreateReqDTO.class));
        verify(applicationEventPublisher, never()).publishEvent(any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testChangeCostApply_successorInsertNonSingleAffectedRowsFailsBeforeSubmit(int actualRows) {
        Long userId = 300L;
        Long oldId = 100L;
        ProjectCostApplyChangeReqVO changeReqVO = changeReqVO("FY-002");
        changeReqVO.setId(oldId);
        when(projectCostApplyMapper.selectByIdForUpdate(eq(oldId)))
                .thenReturn(processingCostApply(oldId, userId));
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(1);
        when(projectCostApplyMapper.insert(any(ProjectCostApplyDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectCostApplyService.changeCostApply(userId, changeReqVO),
                "changeCostApply.insertSuccessor", actualRows);
        verify(projectCustomIndexService, never()).refreshIndex(anyString(), any(Long.class), any());
        verify(processInstanceApi, never()).createProcessInstance(any(), any(BpmProcessInstanceCreateReqDTO.class));
        verify(applicationEventPublisher, never()).publishEvent(any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testChangeCostApply_successorStateNonSingleAffectedRowsFailsWithoutEventOrLog(int actualRows) {
        Long userId = 300L;
        Long oldId = 100L;
        ProjectCostApplyChangeReqVO changeReqVO = changeReqVO("FY-002");
        changeReqVO.setId(oldId);
        when(projectCostApplyMapper.selectByIdForUpdate(eq(oldId)))
                .thenReturn(processingCostApply(oldId, userId));
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(1, actualRows);
        doAnswer(invocation -> {
            ProjectCostApplyDO inserted = invocation.getArgument(0);
            inserted.setId(200L);
            return 1;
        }).when(projectCostApplyMapper).insert(any(ProjectCostApplyDO.class));
        when(projectApplicationProcessConfigService.getCostApplyProcessKey()).thenReturn("custom_cost_flow");
        when(processInstanceApi.createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("new-process");

        assertPersistenceFailure(() -> projectCostApplyService.changeCostApply(userId, changeReqVO),
                "changeCostApply.markSuccessorProcessing", actualRows);

        verify(projectCustomIndexService, never()).refreshIndex(anyString(), any(Long.class), any());
        verify(applicationEventPublisher, never()).publishEvent(any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testChangeCostApply_indexFailureOccursAfterSuccessorProcessingAndBeforeEventOrLog() {
        Long userId = 300L;
        Long oldId = 100L;
        ProjectCostApplyChangeReqVO changeReqVO = changeReqVO("FY-002");
        changeReqVO.setId(oldId);
        when(projectCostApplyMapper.selectByIdForUpdate(eq(oldId)))
                .thenReturn(processingCostApply(oldId, userId));
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(1);
        doAnswer(invocation -> {
            ProjectCostApplyDO inserted = invocation.getArgument(0);
            inserted.setId(200L);
            return 1;
        }).when(projectCostApplyMapper).insert(any(ProjectCostApplyDO.class));
        when(projectApplicationProcessConfigService.getCostApplyProcessKey()).thenReturn("custom_cost_flow");
        when(processInstanceApi.createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("new-process");
        doThrow(new IllegalStateException("index unavailable")).when(projectCustomIndexService)
                .refreshIndex(eq("project_cost_apply"), eq(200L), eq(changeReqVO.getCustomData()));

        assertThrows(IllegalStateException.class,
                () -> projectCostApplyService.changeCostApply(userId, changeReqVO));

        InOrder order = inOrder(projectCostApplyMapper, processInstanceApi, projectCustomIndexService);
        order.verify(projectCostApplyMapper).updateById(any(ProjectCostApplyDO.class));
        order.verify(processInstanceApi).cancelProcessInstanceByAdmin(eq(userId), eq("old-process"), anyString());
        order.verify(projectCostApplyMapper).insert(any(ProjectCostApplyDO.class));
        order.verify(processInstanceApi).createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class));
        order.verify(projectCostApplyMapper).updateById(any(ProjectCostApplyDO.class));
        order.verify(projectCustomIndexService).refreshIndex(eq("project_cost_apply"), eq(200L),
                eq(changeReqVO.getCustomData()));
        verify(applicationEventPublisher, never()).publishEvent(any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testChangeCostApply_v2ToV3PreservesRootAndSnapshotsDirectParent() {
        Long userId = 300L;
        Long rootId = 100L;
        Long sourceId = 200L;
        ProjectCostApplyDO source = processingCostApply(sourceId, userId);
        source.setRootApplyId(rootId);
        source.setParentApplyId(rootId);
        source.setVersionNo(2);
        ProjectCostApplyChangeReqVO changeReqVO = changeReqVO("FY-003");
        changeReqVO.setId(sourceId);
        when(projectCostApplyMapper.selectByIdForUpdate(eq(sourceId))).thenReturn(source);
        when(projectCostApplyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(1);
        doAnswer(invocation -> {
            ProjectCostApplyDO inserted = invocation.getArgument(0);
            inserted.setId(300L);
            return 1;
        }).when(projectCostApplyMapper).insert(any(ProjectCostApplyDO.class));
        when(projectApplicationProcessConfigService.getCostApplyProcessKey()).thenReturn("custom_cost_flow");
        when(processInstanceApi.createProcessInstance(eq(userId), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("process-v3");

        Long successorId = projectCostApplyService.changeCostApply(userId, changeReqVO);

        assertEquals(300L, successorId);
        ArgumentCaptor<ProjectCostApplyDO> insertCaptor = ArgumentCaptor.forClass(ProjectCostApplyDO.class);
        verify(projectCostApplyMapper).insert(insertCaptor.capture());
        ProjectCostApplyDO successor = insertCaptor.getValue();
        assertEquals(rootId, successor.getRootApplyId());
        assertEquals(sourceId, successor.getParentApplyId());
        assertEquals(3, successor.getVersionNo());

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals(rootId, log.getBeforeSnapshot().get("sourceRootApplyId"));
        assertEquals(rootId, log.getBeforeSnapshot().get("sourceParentApplyId"));
        assertEquals(2, log.getBeforeSnapshot().get("sourceVersionNo"));
        assertEquals(rootId, log.getAfterSnapshot().get("sourceRootApplyId"));
        assertEquals(rootId, log.getAfterSnapshot().get("sourceParentApplyId"));
        assertEquals(2, log.getAfterSnapshot().get("sourceVersionNo"));
        assertEquals(rootId, log.getAfterSnapshot().get("successorRootApplyId"));
        assertEquals(sourceId, log.getAfterSnapshot().get("successorParentApplyId"));
        assertEquals(3, log.getAfterSnapshot().get("successorVersionNo"));
    }

    @Test
    void testChangeCostApply_approvedStatusInvalidUntilBusinessDecision() {
        Long oldId = 100L;
        ProjectCostApplyChangeReqVO changeReqVO = changeReqVO("FY-002");
        changeReqVO.setId(oldId);
        when(projectCostApplyMapper.selectByIdForUpdate(eq(oldId))).thenReturn(ProjectCostApplyDO.builder()
                .id(oldId)
                .approvalStatus(ProjectApprovalStatusEnum.APPROVED.getStatus())
                .processInstanceId("old-process")
                .build());

        assertServiceException(() -> projectCostApplyService.changeCostApply(300L, changeReqVO),
                COST_APPLY_STATUS_INVALID);
        verify(processInstanceApi, never()).cancelProcessInstanceByAdmin(any(), anyString(), anyString());
        verify(projectCostApplyMapper, never()).insert(any(ProjectCostApplyDO.class));
    }

    private ProjectCostApplyChangeReqVO changeReqVO(String applyNo) {
        ProjectCostApplyChangeReqVO reqVO = new ProjectCostApplyChangeReqVO();
        reqVO.setApplyNo(applyNo);
        reqVO.setProjectId(20L);
        reqVO.setApplicantUserId(300L);
        reqVO.setApplicantDeptId(30L);
        reqVO.setCostType("transport");
        reqVO.setAmount(new BigDecimal("1200.00"));
        reqVO.setOccurDate(LocalDate.of(2026, 7, 1));
        reqVO.setDescription("Changed transport expense");
        reqVO.setAiRiskLevel("low");
        return reqVO;
    }

    private ProjectCostApplyDO processingCostApply(Long id, Long applicantUserId) {
        return ProjectCostApplyDO.builder()
                .id(id)
                .applyNo("FY-001")
                .projectId(20L)
                .applicantUserId(applicantUserId)
                .applicantDeptId(30L)
                .costType("transport")
                .amount(new BigDecimal("1200.00"))
                .occurDate(LocalDate.of(2026, 7, 1))
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .processInstanceId("old-process")
                .versionNo(1)
                .latestFlag(true)
                .build();
    }

    private void assertOperationLogBase(ProjectOperationLogCreateReqDTO log, String actionType, Long bizId,
            Long projectId, Long operatorUserId) {
        assertEquals("project_cost_apply", log.getObjectCode());
        assertEquals(actionType, log.getActionType());
        assertEquals(bizId, log.getBizId());
        assertEquals(projectId, log.getProjectId());
        assertEquals(operatorUserId, log.getOperatorUserId());
        assertNotNull(log.getBeforeSnapshot());
        assertNotNull(log.getAfterSnapshot());
    }

    private void assertPersistenceFailure(Executable executable, String operation, int actualRows) {
        IllegalStateException error = assertThrows(IllegalStateException.class, executable);
        assertEquals("Persistence write failed: operation=" + operation + ", actualRows=" + actualRows
                + ", expectedRows=1", error.getMessage());
    }

}
