package cn.iocoder.yudao.module.project.service.cost;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyChangeReqVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplySaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionPolicy;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigService;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalGateService;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectCostApplyTaxTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectCostApplyServiceImpl service;

    @Mock private ProjectCostApplyMapper applyMapper;
    @Mock private ProjectBaseMapper projectMapper;
    @Mock private BpmProcessInstanceApi processInstanceApi;
    @Mock private ProjectApplicationActionPolicy actionPolicy;
    @Mock private ProjectApplicationProcessConfigService processConfigService;
    @Mock private ProjectCustomIndexService indexService;
    @Mock private ProjectOperationLogService operationLogService;
    @Mock private ProjectPlanApprovalGateService planGateService;
    @Mock private ProjectStatsService projectStatsService;
    @Mock private ApplicationEventPublisher publisher;

    @Test
    void createDerivesEightPlaceNetAmountFromGrossValue() {
        ProjectCostApplySaveReqVO request = new ProjectCostApplySaveReqVO();
        fill(request, "100.00");
        request.setTaxRate(new BigDecimal("13"));
        when(projectMapper.selectByIdForApplicationForUpdate(20L)).thenReturn(ProjectBaseDO.builder().id(20L).build());
        stubInsert();

        assertEquals(21L, service.createCostApply(300L, 30L, request));

        assertTax(inserted(), "100.00", "13", "88.49557522");
    }

    @Test
    void oldUpdateRequestKeepsStoredRateAndRecalculatesNetAmount() {
        ProjectCostApplySaveReqVO request = new ProjectCostApplySaveReqVO();
        fill(request, "200.00");
        request.setId(10L);
        ProjectCostApplyDO draft = source(ProjectApprovalStatusEnum.DRAFT);
        draft.setProcessInstanceId(null);
        when(applyMapper.selectByIdForUpdate(10L)).thenReturn(draft);
        when(projectMapper.selectByIdForApplicationForUpdate(20L)).thenReturn(ProjectBaseDO.builder().id(20L).build());
        when(applyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(1);

        service.updateCostApply(300L, request);

        ArgumentCaptor<ProjectCostApplyDO> captor = ArgumentCaptor.forClass(ProjectCostApplyDO.class);
        verify(applyMapper).updateById(captor.capture());
        assertTax(captor.getValue(), "200.00", "13", "176.99115044");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "6"})
    void resubmissionRejectsDifferentRateBeforeSupersedingSource(String taxRate) {
        ProjectCostApplyChangeReqVO request = changeRequest();
        request.setTaxRate(new BigDecimal(taxRate));
        stubConfirmedSource();

        assertThrows(ServiceException.class, () -> service.changeCostApply(300L, request));

        verify(applyMapper, never()).updateById(any(ProjectCostApplyDO.class));
        verify(applyMapper, never()).insert(any(ProjectCostApplyDO.class));
        verifyNoInteractions(processInstanceApi);
    }

    @Test
    void resubmissionPreservesTaxAndUsesGrossAmountForBpm() {
        stubConfirmedSource();
        when(applyMapper.updateById(any(ProjectCostApplyDO.class))).thenReturn(1);
        when(processConfigService.getCostApplyProcessKey()).thenReturn("project_cost_apply");
        when(processInstanceApi.createProcessInstance(eq(300L), any(BpmProcessInstanceCreateReqDTO.class)))
                .thenReturn("new-process");
        stubInsert();

        assertEquals(21L, service.changeCostApply(300L, changeRequest()));

        ProjectCostApplyDO successor = inserted();
        assertEquals(10L, successor.getParentApplyId());
        assertTax(successor, "200.00", "13", "176.99115044");
        ArgumentCaptor<BpmProcessInstanceCreateReqDTO> process = ArgumentCaptor.forClass(
                BpmProcessInstanceCreateReqDTO.class);
        verify(processInstanceApi).createProcessInstance(eq(300L), process.capture());
        assertEquals(new BigDecimal("200.00"), process.getValue().getVariables().get("amount"));
        verify(projectStatsService).recalculateProjectCost(20L);
    }

    private void stubConfirmedSource() {
        ProjectCostApplyDO confirmed = source(ProjectApprovalStatusEnum.CONFIRMED);
        when(applyMapper.selectById(10L)).thenReturn(confirmed);
        when(projectMapper.selectByIdForApplicationForUpdate(20L)).thenReturn(ProjectBaseDO.builder().id(20L).build());
        when(applyMapper.selectByIdForUpdate(10L)).thenReturn(confirmed);
    }

    private void stubInsert() {
        doAnswer(invocation -> {
            ProjectCostApplyDO row = invocation.getArgument(0);
            row.setId(21L);
            return 1;
        }).when(applyMapper).insert(any(ProjectCostApplyDO.class));
    }

    private ProjectCostApplyDO inserted() {
        ArgumentCaptor<ProjectCostApplyDO> captor = ArgumentCaptor.forClass(ProjectCostApplyDO.class);
        verify(applyMapper).insert(captor.capture());
        return captor.getValue();
    }

    private ProjectCostApplyChangeReqVO changeRequest() {
        ProjectCostApplyChangeReqVO request = new ProjectCostApplyChangeReqVO();
        fill(request, "200.00");
        request.setId(10L);
        return request;
    }

    private ProjectCostApplyDO source(ProjectApprovalStatusEnum status) {
        return ProjectCostApplyDO.builder().id(10L).projectId(20L).applicantUserId(300L).applicantDeptId(30L)
                .applyNo("FY-OLD").amount(new BigDecimal("100.00")).taxRate(new BigDecimal("13"))
                .netAmount(new BigDecimal("88.49557522")).approvalStatus(status.getStatus())
                .latestFlag(true).versionNo(1).processInstanceId("old-process").build();
    }

    private void fill(ProjectCostApplySaveReqVO request, String gross) {
        request.setApplyNo("FY-NEW");
        request.setProjectId(20L);
        request.setCostType("transport");
        request.setAmount(new BigDecimal(gross));
        request.setOccurDate(LocalDate.of(2026, 11, 20));
    }

    private void assertTax(ProjectCostApplyDO row, String gross, String rate, String net) {
        assertEquals(new BigDecimal(gross), row.getAmount());
        assertEquals(new BigDecimal(rate), row.getTaxRate());
        assertEquals(new BigDecimal(net), row.getNetAmount());
    }
}
