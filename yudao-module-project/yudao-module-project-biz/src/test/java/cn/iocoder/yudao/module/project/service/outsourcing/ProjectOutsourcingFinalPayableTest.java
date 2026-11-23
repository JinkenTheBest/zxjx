package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationPreviewRespVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationChargeDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingService;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostReqDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationUpdateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingReconciliationPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingSettlementCalculator;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectOutsourcingFinalPayableTest {

    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final BigDecimal GROSS = new BigDecimal("300.00");
    private static final BigDecimal NET = new BigDecimal("265.49");
    private static final BigDecimal TAX = new BigDecimal("34.51");
    private static final BigDecimal FINAL = new BigDecimal("280.00");

    @Test
    void newAmountAcceptsExplicitZeroAndDoesNotRequireAdjustmentReason() {
        ProjectOutsourcingReconciliationPolicy policy = new ProjectOutsourcingReconciliationPolicy();
        ProjectOutsourcingReconciliationCreateDTO request = newDraft(BigDecimal.ZERO);

        policy.normalizeCreate(request, 1L);
        policy.requireFinalPayableAmount(request.getFinalPayableAmount());

        assertEquals(ZERO, request.getFinalPayableAmount());
        assertEquals(ZERO, request.getAdjustmentAmount());
        assertNull(request.getAdjustmentReason());
    }

    @Test
    void savedFinalTaxRateSurvivesOlderClientsAndRejectsExplicitChanges() {
        ProjectOutsourcingReconciliationPolicy policy = new ProjectOutsourcingReconciliationPolicy();
        ProjectOutsourcingReconciliationDO draft = document(FINAL, ZERO, ZERO);
        BigDecimal savedRate = new BigDecimal("13.12345678");
        draft.setFinalTaxRate(savedRate);

        assertEquals(savedRate, policy.resolveFinalTaxRate(draft, null));
        assertEquals(savedRate, policy.resolveFinalTaxRate(draft, new BigDecimal("13.123456780")));
        assertThrows(ServiceException.class, () -> policy.resolveFinalTaxRate(draft, BigDecimal.ZERO));
        assertThrows(ServiceException.class, () -> policy.resolveFinalTaxRate(draft, BigDecimal.ONE));
    }

    @Test
    void draftAmountModeCannotBeSwitchedAndLegacyAdjustmentStillRequiresReason() {
        ProjectOutsourcingReconciliationPolicy policy = new ProjectOutsourcingReconciliationPolicy();
        ProjectOutsourcingReconciliationDO oldDraft = document(null, ZERO, ZERO);
        ProjectOutsourcingReconciliationDO newDraft = document(FINAL, FINAL, ZERO);
        assertThrows(ServiceException.class, () -> policy.requireFinalPayableAmount(null));
        assertThrows(ServiceException.class, () -> policy.normalizeCreate(newDraft(new BigDecimal("-0.01")), 1L));
        assertThrows(ServiceException.class, () -> policy.normalizeCreate(newDraft(new BigDecimal("1.001")), 1L));
        assertThrows(ServiceException.class, () -> policy.requireSameAmountMode(oldDraft, ZERO));
        assertThrows(ServiceException.class, () -> policy.requireSameAmountMode(newDraft, null));
        ProjectOutsourcingReconciliationUpdateDTO legacy = ProjectOutsourcingReconciliationUpdateDTO.builder()
                .id(1L).requestId("edit").adjustmentAmount(new BigDecimal("-20")).build();
        assertThrows(ServiceException.class, () -> policy.normalizeUpdate(legacy, 1L));
        legacy.setAdjustmentReason("原单差额");
        policy.normalizeUpdate(legacy, 1L);
        policy.requireSameAmountMode(oldDraft, legacy.getFinalPayableAmount());
        assertEquals(new BigDecimal("-20.00"), legacy.getAdjustmentAmount());
    }

    @Test
    void taxedTotalPostsOnceAndReversesTheOriginalEffectiveAmount() {
        ProjectCostLedgerPostingService posting = mock(ProjectCostLedgerPostingService.class);
        ProjectCostLedgerMapper costMapper = mock(ProjectCostLedgerMapper.class);
        ProjectOutsourcingReconciliationLedgerCoordinator coordinator = coordinator(posting, costMapper);
        BigDecimal effective = new BigDecimal("247.78761062");
        ProjectOutsourcingReconciliationDO document = document(FINAL, effective, ZERO);
        document.setFinalTaxRate(new BigDecimal("13"));
        document.setFinalNetPayableAmount(effective);
        when(posting.post(any())).thenReturn(91L, 92L);
        original(costMapper, 91L, "outsourcing_service", effective);

        coordinator.postRepairCosts(document, summary(ZERO, effective), null);
        coordinator.postReverseCosts(document, coordinator.lockOriginalCosts(document, Collections.emptyList(),
                Collections.singletonList(charge("SERVICE_FEE", NET))), "冲销");

        ArgumentCaptor<ProjectCostLedgerPostReqDTO> captor = ArgumentCaptor.forClass(ProjectCostLedgerPostReqDTO.class);
        verify(posting, times(2)).post(captor.capture());
        assertEquals(FINAL, document.getFinalPayableAmount());
        assertEquals(effective, captor.getAllValues().get(0).getAmount());
        assertEquals(effective.negate(), captor.getAllValues().get(1).getAmount());
        assertEquals(Long.valueOf(91L), captor.getAllValues().get(1).getReverseSourceId());
    }

    @Test
    void largestPayableAndBothLedgerSignsAreExactJsonStrings() {
        String maximum = "9999999999999999.99";
        BigDecimal amount = new BigDecimal(maximum);
        ProjectOutsourcingReconciliationPreviewRespVO preview = new ProjectOutsourcingReconciliationPreviewRespVO();
        preview.setPayableAmount(amount);
        ProjectOutsourcingReconciliationRespVO detail = new ProjectOutsourcingReconciliationRespVO();
        detail.setPayableAmount(amount);
        detail.setFinalPayableAmount(amount);
        detail.setFinalTaxRate(new BigDecimal("0.00000001"));
        detail.setFinalNetPayableAmount(new BigDecimal("9999999998999999.99000000"));
        ProjectOutsourcingReconciliationRespVO.CostLedger original = new ProjectOutsourcingReconciliationRespVO.CostLedger();
        original.setAmount(amount);
        ProjectOutsourcingReconciliationRespVO.CostLedger reversal = new ProjectOutsourcingReconciliationRespVO.CostLedger();
        reversal.setAmount(amount.negate());
        detail.setCostLedgers(Arrays.asList(original, reversal));

        JsonNode previewJson = JsonUtils.parseTree(JsonUtils.toJsonString(preview));
        JsonNode detailJson = JsonUtils.parseTree(JsonUtils.toJsonString(detail));

        assertAll(
                () -> assertEquals(maximum, previewJson.path("payableAmount").textValue()),
                () -> assertEquals(maximum, detailJson.path("payableAmount").textValue()),
                () -> assertEquals("0.00000001", detailJson.path("finalTaxRate").textValue()),
                () -> assertEquals("9999999998999999.99000000", detailJson.path("effectivePayableAmount").textValue()),
                () -> assertEquals(maximum, detailJson.at("/costLedgers/0/amount").textValue()),
                () -> assertEquals("-" + maximum, detailJson.at("/costLedgers/1/amount").textValue()));
    }

    @Test
    void legacyOrderReversesOriginalNetAndAdjustmentWithoutReweightingTax() {
        ProjectCostLedgerPostingService posting = mock(ProjectCostLedgerPostingService.class);
        ProjectCostLedgerMapper costMapper = mock(ProjectCostLedgerMapper.class);
        ProjectOutsourcingReconciliationLedgerCoordinator coordinator = coordinator(posting, costMapper);
        BigDecimal adjustment = new BigDecimal("-20.00");
        ProjectOutsourcingReconciliationDO document = document(null, FINAL, adjustment);
        when(posting.post(any())).thenReturn(93L, 94L);
        original(costMapper, 91L, "outsourcing_service", NET);
        original(costMapper, 92L, "outsourcing_adjustment", adjustment);

        coordinator.postReverseCosts(document, coordinator.lockOriginalCosts(document, Collections.emptyList(),
                Arrays.asList(charge("SERVICE_FEE", NET), charge("OTHER_ADJUSTMENT", adjustment))), "原额冲销");

        ArgumentCaptor<ProjectCostLedgerPostReqDTO> captor = ArgumentCaptor.forClass(ProjectCostLedgerPostReqDTO.class);
        verify(posting, times(2)).post(captor.capture());
        assertEquals(NET.negate(), captor.getAllValues().get(0).getAmount());
        assertEquals(adjustment.negate(), captor.getAllValues().get(1).getAmount());
        assertEquals(Long.valueOf(91L), captor.getAllValues().get(0).getReverseSourceId());
        assertEquals(Long.valueOf(92L), captor.getAllValues().get(1).getReverseSourceId());
    }

    private ProjectOutsourcingReconciliationCreateDTO newDraft(BigDecimal amount) {
        return ProjectOutsourcingReconciliationCreateDTO.builder().orderId(10L).reconciliationNo("RC-1")
                .requestId("save").remark("维修对账").finalPayableAmount(amount).build();
    }

    private ProjectOutsourcingReconciliationDO document(BigDecimal amount, BigDecimal payable, BigDecimal adjustment) {
        return ProjectOutsourcingReconciliationDO.builder().id(1L).projectId(2L).serviceNetAmount(NET)
                .companyLossCost(ZERO).adjustmentAmount(adjustment).payableAmount(payable)
                .finalPayableAmount(amount).build();
    }

    private ProjectOutsourcingSettlementCalculator.Summary summary(BigDecimal adjustment, BigDecimal payable) {
        return new ProjectOutsourcingSettlementCalculator.Summary(GROSS, NET, TAX, ZERO, ZERO, adjustment, payable);
    }

    private ProjectOutsourcingReconciliationChargeDO charge(String type, BigDecimal amount) {
        return ProjectOutsourcingReconciliationChargeDO.builder()
                .reconciliationId(1L).chargeType(type).netAmount(amount).build();
    }

    private ProjectOutsourcingReconciliationLedgerCoordinator coordinator(
            ProjectCostLedgerPostingService posting, ProjectCostLedgerMapper costMapper) {
        ProjectOutsourcingReconciliationLedgerCoordinator coordinator = new ProjectOutsourcingReconciliationLedgerCoordinator(
                null, null, posting, costMapper, null);
        ProjectBaseMapper projectMapper = mock(ProjectBaseMapper.class);
        when(projectMapper.selectByIdForUpdate(2L)).thenReturn(ProjectBaseDO.builder().id(2L).build());
        ReflectionTestUtils.setField(coordinator, "projectBaseMapper", projectMapper);
        return coordinator;
    }

    private void original(ProjectCostLedgerMapper mapper, Long id, String type, BigDecimal amount) {
        ProjectCostLedgerDO row = ProjectCostLedgerDO.builder().id(id).sourceId(1L).projectId(2L)
                .sourceType("outsourcing_reconciliation").costType(type).amount(amount).reverseFlag(false).build();
        when(mapper.selectByIdempotencyKey("OSRC-COST:1:" + type + ":P")).thenReturn(row);
        when(mapper.selectByIdForUpdate(id)).thenReturn(row);
    }
}
