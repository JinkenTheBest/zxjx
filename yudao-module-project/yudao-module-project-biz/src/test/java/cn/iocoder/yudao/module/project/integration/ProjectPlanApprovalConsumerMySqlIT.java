package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigService;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostApplyService;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostApplyServiceImpl;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionService;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionServiceImpl;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalGateServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;

import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Import({ProjectPlanApprovalGateServiceImpl.class,
        ProjectCostApplyServiceImpl.class, ProjectMaterialRequisitionServiceImpl.class})
class ProjectPlanApprovalConsumerMySqlIT extends BaseDbUnitTest {

    private static final Long PROJECT_ID = 100L;
    private static final Long OTHER_PROJECT_ID = 200L;

    @Resource
    private ProjectCostApplyService projectCostApplyService;
    @Resource
    private ProjectMaterialRequisitionService projectMaterialRequisitionService;
    @Resource
    private ProjectPlanApprovalMapper projectPlanApprovalMapper;
    @Resource
    private ProjectCostApplyMapper projectCostApplyMapper;
    @Resource
    private ProjectMaterialRequisitionMapper projectMaterialRequisitionMapper;
    @Resource
    private ProjectMaterialRequisitionItemMapper projectMaterialRequisitionItemMapper;
    @Resource
    private ProjectCostLedgerMapper projectCostLedgerMapper;
    @Resource
    private ProjectStockLedgerMapper projectStockLedgerMapper;

    @MockBean
    private BpmProcessInstanceApi processInstanceApi;
    @MockBean
    private ProjectApplicationProcessConfigService projectApplicationProcessConfigService;
    @MockBean
    private ApplicationEventPublisher applicationEventPublisher;
    @MockBean
    private ProjectCustomIndexService projectCustomIndexService;
    @MockBean
    private ProjectOperationLogService projectOperationLogService;

    @Test
    void testApprovedPlanAllowsApplicationsAndInvalidPlansLeaveNoPartialSideEffects() {
        Long approvedPlanId = createPlan("MYSQL-PLAN-APPROVED", PROJECT_ID,
                ProjectApprovalStatusEnum.APPROVED.getStatus());
        Long otherProjectPlanId = createPlan("MYSQL-PLAN-OTHER", OTHER_PROJECT_ID,
                ProjectApprovalStatusEnum.APPROVED.getStatus());
        Long draftPlanId = createPlan("MYSQL-PLAN-DRAFT", PROJECT_ID,
                ProjectApprovalStatusEnum.DRAFT.getStatus());
        Long approvedCostId = createCostApply("MYSQL-COST-APPROVED", approvedPlanId);
        Long approvedMaterialId = createMaterialRequisition("MYSQL-MATERIAL-APPROVED", approvedPlanId);

        when(projectApplicationProcessConfigService.getCostApplyProcessKey()).thenReturn("project_cost_apply");
        when(projectApplicationProcessConfigService.getMaterialRequisitionProcessKey())
                .thenReturn("project_material_requisition");
        when(processInstanceApi.createProcessInstance(anyLong(), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("cost-process", "material-process");

        projectCostApplyService.submitCostApply(300L, approvedCostId, null);
        projectMaterialRequisitionService.submitMaterialRequisition(300L, approvedMaterialId, null);

        ProjectCostApplyDO approvedCost = projectCostApplyMapper.selectById(approvedCostId);
        assertEquals(approvedPlanId, approvedCost.getPlanApprovalId());
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(), approvedCost.getApprovalStatus());
        assertEquals("cost-process", approvedCost.getProcessInstanceId());
        ProjectMaterialRequisitionDO approvedMaterial =
                projectMaterialRequisitionMapper.selectById(approvedMaterialId);
        assertEquals(approvedPlanId, approvedMaterial.getPlanApprovalId());
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(), approvedMaterial.getApprovalStatus());
        assertEquals("material-process", approvedMaterial.getProcessInstanceId());

        clearInvocations(processInstanceApi, applicationEventPublisher);
        Long crossProjectCostId = createCostApply("MYSQL-COST-CROSS", otherProjectPlanId);
        Long draftPlanMaterialId = createMaterialRequisition("MYSQL-MATERIAL-DRAFT", draftPlanId);

        assertServiceCode(() -> projectCostApplyService.submitCostApply(300L, crossProjectCostId, null),
                PLAN_APPROVAL_NOT_EXISTS.getCode());
        assertServiceCode(() -> projectMaterialRequisitionService
                        .submitMaterialRequisition(300L, draftPlanMaterialId, null),
                PLAN_APPROVAL_STATUS_INVALID.getCode());

        verifyNoInteractions(processInstanceApi, applicationEventPublisher);
        assertDraftWithoutProcess(projectCostApplyMapper.selectById(crossProjectCostId));
        assertDraftWithoutProcess(projectMaterialRequisitionMapper.selectById(draftPlanMaterialId));
        assertEquals(0, projectCostLedgerMapper.selectListByProjectId(PROJECT_ID).size());
        assertEquals(0, projectStockLedgerMapper.selectListByProjectId(PROJECT_ID).size());
    }

    @Test
    void testMaterialSubmitRollsBackProjectRowWhenOperationLogFails() {
        Long approvedPlanId = createPlan("MYSQL-PLAN-LOG-ROLLBACK", PROJECT_ID,
                ProjectApprovalStatusEnum.APPROVED.getStatus());
        Long materialRequisitionId = createMaterialRequisition("MYSQL-MATERIAL-LOG-ROLLBACK", approvedPlanId);
        when(projectApplicationProcessConfigService.getMaterialRequisitionProcessKey())
                .thenReturn("project_material_requisition");
        when(processInstanceApi.createProcessInstance(anyLong(), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("material-process-log-rollback");
        IllegalStateException operationLogFailure = new IllegalStateException("operation log write failed");
        when(projectOperationLogService.createOperationLog(any())).thenThrow(operationLogFailure);

        IllegalStateException actual = assertThrows(IllegalStateException.class,
                () -> projectMaterialRequisitionService.submitMaterialRequisition(
                        300L, materialRequisitionId, null));

        assertSame(operationLogFailure, actual);
        // BPM is mocked here; this test proves rollback of project tables only.
        verify(processInstanceApi).createProcessInstance(anyLong(), any(BpmProcessInstanceCreateReqDTO.class));
        ProjectMaterialRequisitionDO reloaded = projectMaterialRequisitionMapper.selectById(materialRequisitionId);
        assertDraftWithoutProcess(reloaded);
    }

    private Long createPlan(String planNo, Long projectId, String status) {
        ProjectPlanApprovalDO plan = ProjectPlanApprovalDO.builder()
                .planNo(planNo)
                .projectId(projectId)
                .planType("material")
                .status(status)
                .content("MySQL plan gate verification")
                .build();
        projectPlanApprovalMapper.insert(plan);
        return plan.getId();
    }

    private Long createCostApply(String applyNo, Long planApprovalId) {
        ProjectCostApplyDO apply = ProjectCostApplyDO.builder()
                .applyNo(applyNo)
                .projectId(PROJECT_ID)
                .planApprovalId(planApprovalId)
                .applicantUserId(300L)
                .applicantDeptId(400L)
                .costType("transport")
                .amount(new BigDecimal("1200.00"))
                .occurDate(LocalDate.of(2026, 7, 15))
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .versionNo(1)
                .latestFlag(true)
                .build();
        projectCostApplyMapper.insert(apply);
        return apply.getId();
    }

    private Long createMaterialRequisition(String requisitionNo, Long planApprovalId) {
        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .requisitionNo(requisitionNo)
                .projectId(PROJECT_ID)
                .planApprovalId(planApprovalId)
                .applicantUserId(300L)
                .applicantDeptId(400L)
                .reason("MySQL plan gate verification")
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .versionNo(1)
                .latestFlag(true)
                .build();
        projectMaterialRequisitionMapper.insert(requisition);
        projectMaterialRequisitionItemMapper.insert(ProjectMaterialRequisitionItemDO.builder()
                .requisitionId(requisition.getId())
                .materialId(500L)
                .qty(BigDecimal.ONE)
                .unitPrice(new BigDecimal("10.00"))
                .amount(new BigDecimal("10.00"))
                .build());
        return requisition.getId();
    }

    private void assertDraftWithoutProcess(ProjectCostApplyDO apply) {
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(), apply.getApprovalStatus());
        assertNull(apply.getProcessInstanceId());
    }

    private void assertDraftWithoutProcess(ProjectMaterialRequisitionDO requisition) {
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(), requisition.getApprovalStatus());
        assertNull(requisition.getProcessInstanceId());
    }

    private void assertServiceCode(Runnable action, int expectedCode) {
        ServiceException exception = assertThrows(ServiceException.class, action::run);
        assertEquals(expectedCode, exception.getCode());
    }

}
