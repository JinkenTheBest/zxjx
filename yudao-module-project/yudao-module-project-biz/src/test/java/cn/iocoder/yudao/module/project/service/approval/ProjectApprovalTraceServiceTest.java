package cn.iocoder.yudao.module.project.service.approval;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.controller.admin.base.user.UserSimpleBaseVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmApprovalDetailReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmApprovalDetailRespVO;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceService;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTraceRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostApplyService;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingOrderService;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_APPLY_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PLAN_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ProjectApprovalTraceServiceTest extends BaseMockitoUnitTest {

    private static final Long USER_ID = 101L;
    private static final Long RECORD_ID = 201L;

    @InjectMocks
    private ProjectApprovalTraceService traceService;
    @Mock
    private ProjectCostApplyService costApplyService;
    @Mock
    private ProjectMaterialRequisitionService materialRequisitionService;
    @Mock
    private ProjectPlanApprovalService planApprovalService;
    @Mock
    private ProjectOutsourcingOrderService outsourcingOrderService;
    @Mock
    private BpmProcessInstanceService processInstanceService;

    @Test
    void testGetMyPlanTraceRequiresApplicantOwnership() {
        when(planApprovalService.validateMyPlanApproval(USER_ID, RECORD_ID))
                .thenThrow(exception(PLAN_APPROVAL_NOT_EXISTS));

        assertServiceException(() -> traceService.getMyPlanApprovalTrace(USER_ID, RECORD_ID),
                PLAN_APPROVAL_NOT_EXISTS);

        verify(planApprovalService).validateMyPlanApproval(USER_ID, RECORD_ID);
        verify(planApprovalService, never()).validatePlanApproval(RECORD_ID);
        verifyNoInteractions(processInstanceService);
    }

    @Test
    void testGetMyPlanTraceReturnsOwnedDocumentTrace() {
        when(planApprovalService.validateMyPlanApproval(USER_ID, RECORD_ID))
                .thenReturn(ProjectPlanApprovalDO.builder().id(RECORD_ID).planNo("JH-MY").build());

        assertNotStarted(traceService.getMyPlanApprovalTrace(USER_ID, RECORD_ID), "plan-approval", "JH-MY");
        verifyNoInteractions(processInstanceService);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void testGetCostApplyTrace_withoutInstanceDoesNotQueryBpm(String processInstanceId) {
        when(costApplyService.validateCostApply(RECORD_ID)).thenReturn(ProjectCostApplyDO.builder()
                .id(RECORD_ID).applyNo("FY-001").processInstanceId(processInstanceId).build());

        ProjectApprovalTraceRespVO result = traceService.getCostApplyTrace(USER_ID, RECORD_ID);

        assertNotStarted(result, "cost-apply", "FY-001");
        verify(costApplyService).validateCostApply(RECORD_ID);
        verifyNoMoreInteractions(costApplyService);
        verifyNoInteractions(processInstanceService);
    }

    @Test
    void testGetCostApplyTrace_usesSelectedHistoricalVersionAndPreservesNodes() {
        when(costApplyService.validateCostApply(RECORD_ID)).thenReturn(ProjectCostApplyDO.builder()
                .id(RECORD_ID).rootApplyId(200L).versionNo(1).latestFlag(false)
                .applyNo("FY-001-V1").processInstanceId("cost-history-instance").build());
        BpmApprovalDetailRespVO detail = approvalDetail();
        when(processInstanceService.getApprovalDetail(eq(USER_ID), any())).thenReturn(detail);

        ProjectApprovalTraceRespVO result = traceService.getCostApplyTrace(USER_ID, RECORD_ID);

        assertStarted(result, "cost-apply", "FY-001-V1", detail);
        assertInstanceOnlyRequest("cost-history-instance");
        verify(costApplyService).validateCostApply(RECORD_ID);
        verifyNoMoreInteractions(costApplyService);
    }

    @Test
    void testGetMaterialRequisitionTrace_usesSelectedHistoricalVersion() {
        when(materialRequisitionService.validateMaterialRequisition(RECORD_ID))
                .thenReturn(ProjectMaterialRequisitionDO.builder().id(RECORD_ID).rootApplyId(200L)
                        .versionNo(1).latestFlag(false).requisitionNo("LL-001-V1")
                        .processInstanceId("material-history-instance").build());
        BpmApprovalDetailRespVO detail = approvalDetail();
        when(processInstanceService.getApprovalDetail(eq(USER_ID), any())).thenReturn(detail);

        ProjectApprovalTraceRespVO result = traceService.getMaterialRequisitionTrace(USER_ID, RECORD_ID);

        assertStarted(result, "material-requisition", "LL-001-V1", detail);
        assertInstanceOnlyRequest("material-history-instance");
        verify(materialRequisitionService).validateMaterialRequisition(RECORD_ID);
        verifyNoMoreInteractions(materialRequisitionService);
    }

    @Test
    void testGetMaterialRequisitionTrace_withoutInstance() {
        when(materialRequisitionService.validateMaterialRequisition(RECORD_ID))
                .thenReturn(ProjectMaterialRequisitionDO.builder().requisitionNo("LL-001").build());

        assertNotStarted(traceService.getMaterialRequisitionTrace(USER_ID, RECORD_ID),
                "material-requisition", "LL-001");
        verifyNoInteractions(processInstanceService);
    }

    @Test
    void testGetPlanApprovalTrace_usesVisiblePlanInstance() {
        when(planApprovalService.validatePlanApproval(RECORD_ID)).thenReturn(ProjectPlanApprovalDO.builder()
                .id(RECORD_ID).planNo("JH-001").processInstanceId("plan-instance").build());
        BpmApprovalDetailRespVO detail = approvalDetail();
        when(processInstanceService.getApprovalDetail(eq(USER_ID), any())).thenReturn(detail);

        assertStarted(traceService.getPlanApprovalTrace(USER_ID, RECORD_ID), "plan-approval", "JH-001", detail);
        assertInstanceOnlyRequest("plan-instance");
        verify(planApprovalService).validatePlanApproval(RECORD_ID);
        verifyNoMoreInteractions(planApprovalService);
    }

    @Test
    void testGetPlanApprovalTrace_withoutInstance() {
        when(planApprovalService.validatePlanApproval(RECORD_ID))
                .thenReturn(ProjectPlanApprovalDO.builder().planNo("JH-001").build());

        assertNotStarted(traceService.getPlanApprovalTrace(USER_ID, RECORD_ID), "plan-approval", "JH-001");
        verifyNoInteractions(processInstanceService);
    }

    @Test
    void testGetMyCostApplyTrace_usesOnlyApplicantScopedQuery() {
        when(costApplyService.getMyCostApply(USER_ID, RECORD_ID)).thenReturn(ProjectCostApplyDO.builder()
                .id(RECORD_ID).applyNo("FY-MY").processInstanceId("my-cost-instance").build());
        BpmApprovalDetailRespVO detail = approvalDetail();
        when(processInstanceService.getApprovalDetail(eq(USER_ID), any())).thenReturn(detail);

        assertStarted(traceService.getMyCostApplyTrace(USER_ID, RECORD_ID), "cost-apply", "FY-MY", detail);
        assertInstanceOnlyRequest("my-cost-instance");
        verify(costApplyService).getMyCostApply(USER_ID, RECORD_ID);
        verifyNoMoreInteractions(costApplyService);
    }

    @Test
    void testGetMyMaterialRequisitionTrace_usesOnlyApplicantScopedQuery() {
        when(materialRequisitionService.getMyMaterialRequisition(USER_ID, RECORD_ID))
                .thenReturn(ProjectMaterialRequisitionDO.builder().id(RECORD_ID).requisitionNo("LL-MY")
                        .processInstanceId("my-material-instance").build());
        BpmApprovalDetailRespVO detail = approvalDetail();
        when(processInstanceService.getApprovalDetail(eq(USER_ID), any())).thenReturn(detail);

        assertStarted(traceService.getMyMaterialRequisitionTrace(USER_ID, RECORD_ID),
                "material-requisition", "LL-MY", detail);
        assertInstanceOnlyRequest("my-material-instance");
        verify(materialRequisitionService).getMyMaterialRequisition(USER_ID, RECORD_ID);
        verifyNoMoreInteractions(materialRequisitionService);
    }

    @Test
    void testGetMyCostApplyTrace_withoutInstance() {
        when(costApplyService.getMyCostApply(USER_ID, RECORD_ID))
                .thenReturn(ProjectCostApplyDO.builder().applyNo("FY-MY").build());

        assertNotStarted(traceService.getMyCostApplyTrace(USER_ID, RECORD_ID), "cost-apply", "FY-MY");
        verifyNoInteractions(processInstanceService);
    }

    @Test
    void testGetMyMaterialRequisitionTrace_withoutInstance() {
        when(materialRequisitionService.getMyMaterialRequisition(USER_ID, RECORD_ID))
                .thenReturn(ProjectMaterialRequisitionDO.builder().requisitionNo("LL-MY").build());

        assertNotStarted(traceService.getMyMaterialRequisitionTrace(USER_ID, RECORD_ID),
                "material-requisition", "LL-MY");
        verifyNoInteractions(processInstanceService);
    }

    @Test
    void testGetMyCostApplyTrace_rejectsOtherApplicantsBeforeBpm() {
        ServiceException denied = exception(COST_APPLY_NOT_EXISTS);
        when(costApplyService.getMyCostApply(USER_ID, RECORD_ID)).thenThrow(denied);

        assertSame(denied, assertThrows(ServiceException.class,
                () -> traceService.getMyCostApplyTrace(USER_ID, RECORD_ID)));
        verifyNoInteractions(processInstanceService);
    }

    @Test
    void testGetMyMaterialRequisitionTrace_rejectsOtherApplicantsBeforeBpm() {
        ServiceException denied = exception(MATERIAL_REQUISITION_NOT_EXISTS);
        when(materialRequisitionService.getMyMaterialRequisition(USER_ID, RECORD_ID)).thenThrow(denied);

        assertSame(denied, assertThrows(ServiceException.class,
                () -> traceService.getMyMaterialRequisitionTrace(USER_ID, RECORD_ID)));
        verifyNoInteractions(processInstanceService);
    }

    @Test
    void testGetPcTraces_propagatesBusinessVisibilityFailuresBeforeBpm() {
        when(costApplyService.validateCostApply(RECORD_ID)).thenThrow(exception(COST_APPLY_NOT_EXISTS));
        when(materialRequisitionService.validateMaterialRequisition(RECORD_ID))
                .thenThrow(exception(MATERIAL_REQUISITION_NOT_EXISTS));
        when(planApprovalService.validatePlanApproval(RECORD_ID)).thenThrow(exception(PLAN_APPROVAL_NOT_EXISTS));

        assertServiceException(() -> traceService.getCostApplyTrace(USER_ID, RECORD_ID), COST_APPLY_NOT_EXISTS);
        assertServiceException(() -> traceService.getMaterialRequisitionTrace(USER_ID, RECORD_ID),
                MATERIAL_REQUISITION_NOT_EXISTS);
        assertServiceException(() -> traceService.getPlanApprovalTrace(USER_ID, RECORD_ID), PLAN_APPROVAL_NOT_EXISTS);
        verifyNoInteractions(processInstanceService);
    }

    @Test
    void testGetOutsourcingOrderTrace_usesLinkedPlanSourceAndInstance() {
        when(outsourcingOrderService.getOrder(RECORD_ID)).thenReturn(ProjectOutsourcingOrderDO.builder()
                .id(RECORD_ID).orderNo("WX-001").projectId(301L).planApprovalId(401L).build());
        when(planApprovalService.validatePlanApproval(401L)).thenReturn(ProjectPlanApprovalDO.builder()
                .id(401L).projectId(301L).planNo("JH-LINKED").processInstanceId("linked-plan-instance").build());
        BpmApprovalDetailRespVO detail = approvalDetail();
        when(processInstanceService.getApprovalDetail(eq(USER_ID), any())).thenReturn(detail);

        assertStarted(traceService.getOutsourcingOrderTrace(USER_ID, RECORD_ID),
                "plan-approval", "JH-LINKED", detail);
        assertInstanceOnlyRequest("linked-plan-instance");
        verify(outsourcingOrderService).getOrder(RECORD_ID);
        verify(planApprovalService).validatePlanApproval(401L);
        verifyNoMoreInteractions(outsourcingOrderService, planApprovalService);
    }

    @Test
    void testGetOutsourcingOrderTrace_linkedPlanWithoutInstance() {
        when(outsourcingOrderService.getOrder(RECORD_ID)).thenReturn(ProjectOutsourcingOrderDO.builder()
                .id(RECORD_ID).projectId(301L).planApprovalId(401L).build());
        when(planApprovalService.validatePlanApproval(401L)).thenReturn(ProjectPlanApprovalDO.builder()
                .id(401L).projectId(301L).planNo("JH-LINKED").build());

        assertNotStarted(traceService.getOutsourcingOrderTrace(USER_ID, RECORD_ID), "plan-approval", "JH-LINKED");
        verifyNoInteractions(processInstanceService);
    }

    @Test
    void testGetOutsourcingOrderTrace_rejectsInvisibleOrderBeforePlanQuery() {
        assertServiceException(() -> traceService.getOutsourcingOrderTrace(USER_ID, RECORD_ID),
                OUTSOURCING_ORDER_NOT_EXISTS);
        verifyNoInteractions(planApprovalService, processInstanceService);
    }

    @Test
    void testGetOutsourcingOrderTrace_rejectsInvisiblePlan() {
        when(outsourcingOrderService.getOrder(RECORD_ID)).thenReturn(ProjectOutsourcingOrderDO.builder()
                .id(RECORD_ID).projectId(301L).planApprovalId(401L).build());
        when(planApprovalService.validatePlanApproval(401L)).thenThrow(exception(PLAN_APPROVAL_NOT_EXISTS));

        assertServiceException(() -> traceService.getOutsourcingOrderTrace(USER_ID, RECORD_ID),
                PLAN_APPROVAL_NOT_EXISTS);
        verifyNoInteractions(processInstanceService);
    }

    @Test
    void testGetOutsourcingOrderTrace_rejectsCrossProjectPlan() {
        when(outsourcingOrderService.getOrder(RECORD_ID)).thenReturn(ProjectOutsourcingOrderDO.builder()
                .id(RECORD_ID).projectId(301L).planApprovalId(401L).build());
        when(planApprovalService.validatePlanApproval(401L)).thenReturn(ProjectPlanApprovalDO.builder()
                .id(401L).projectId(302L).processInstanceId("other-project-instance").build());

        assertServiceException(() -> traceService.getOutsourcingOrderTrace(USER_ID, RECORD_ID),
                OUTSOURCING_PLAN_INVALID);
        verifyNoInteractions(processInstanceService);
    }

    @Test
    void testGetCostApplyTrace_propagatesBpmFailureWithoutEmptyFallback() {
        when(costApplyService.validateCostApply(RECORD_ID)).thenReturn(ProjectCostApplyDO.builder()
                .id(RECORD_ID).processInstanceId("missing-instance").build());
        IllegalStateException failure = new IllegalStateException("BPM unavailable");
        when(processInstanceService.getApprovalDetail(eq(USER_ID), any())).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> traceService.getCostApplyTrace(USER_ID, RECORD_ID)));
    }

    private static BpmApprovalDetailRespVO approvalDetail() {
        UserSimpleBaseVO assignee = new UserSimpleBaseVO();
        assignee.setNickname("审核员");
        BpmApprovalDetailRespVO.ActivityNodeTask task = new BpmApprovalDetailRespVO.ActivityNodeTask();
        task.setStatus(2);
        task.setReason("核对通过");
        task.setAssigneeUser(assignee);
        BpmApprovalDetailRespVO.ActivityNode approved = new BpmApprovalDetailRespVO.ActivityNode();
        approved.setName("部门审核");
        approved.setStatus(2);
        approved.setEndTime(LocalDateTime.of(2026, 8, 31, 10, 0));
        approved.setTasks(Collections.singletonList(task));
        BpmApprovalDetailRespVO.ActivityNode predicted = new BpmApprovalDetailRespVO.ActivityNode();
        predicted.setName("财务确认");
        predicted.setStatus(-1);
        predicted.setCandidateUsers(Collections.singletonList(assignee));
        BpmApprovalDetailRespVO result = new BpmApprovalDetailRespVO();
        result.setStatus(1);
        result.setActivityNodes(Arrays.asList(approved, predicted));
        result.setFormFieldsPermission(Collections.singletonMap("amount", "READ"));
        return result;
    }

    private static void assertNotStarted(ProjectApprovalTraceRespVO result, String sourceType, String sourceNo) {
        assertFalse(result.isStarted());
        assertEquals(sourceType, result.getSourceType());
        assertEquals(sourceNo, result.getSourceNo());
        assertNull(result.getStatus());
        assertEquals(Collections.emptyList(), result.getActivityNodes());
    }

    private static void assertStarted(ProjectApprovalTraceRespVO result, String sourceType, String sourceNo,
            BpmApprovalDetailRespVO detail) {
        assertTrue(result.isStarted());
        assertEquals(sourceType, result.getSourceType());
        assertEquals(sourceNo, result.getSourceNo());
        assertEquals(detail.getStatus(), result.getStatus());
        assertEquals(detail.getActivityNodes(), result.getActivityNodes());
    }

    private void assertInstanceOnlyRequest(String expectedInstanceId) {
        ArgumentCaptor<BpmApprovalDetailReqVO> captor = ArgumentCaptor.forClass(BpmApprovalDetailReqVO.class);
        verify(processInstanceService).getApprovalDetail(eq(USER_ID), captor.capture());
        BpmApprovalDetailReqVO request = captor.getValue();
        assertEquals(expectedInstanceId, request.getProcessInstanceId());
        assertNull(request.getProcessDefinitionId());
        assertNull(request.getProcessVariables());
        assertNull(request.getProcessVariablesStr());
        assertNull(request.getActivityId());
        assertNull(request.getTaskId());
        verifyNoMoreInteractions(processInstanceService);
    }

}
