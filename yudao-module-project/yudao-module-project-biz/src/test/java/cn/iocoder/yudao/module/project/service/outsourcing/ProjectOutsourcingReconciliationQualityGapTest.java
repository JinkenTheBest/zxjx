package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationCreateReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationCancelSnapshotDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationChargeDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationLossDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationLossMapper;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationLossDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationUpdateDTO;
import org.apache.ibatis.annotations.Update;
import org.junit.jupiter.api.Test;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectOutsourcingReconciliationQualityGapTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();
    private static final String FIVE_HUNDRED_CODE_POINTS = repeatCodePoint(0x1F600, 500);
    private static final String FIVE_HUNDRED_ONE_CODE_POINTS = repeatCodePoint(0x1F600, 501);

    @Test
    void createRequestRequiresRemarkAndRejectsExplicitEmptyLosses() {
        ProjectOutsourcingReconciliationCreateReqVO request = validCreateRequest();

        request.setRemark(" ");
        assertHasViolation(request, "remark");

        request.setRemark("required");
        request.setLosses(null);
        assertTrue(VALIDATOR.validate(request).isEmpty());
        request.setLosses(Collections.emptyList());
        assertHasViolation(request, "losses");
    }

    @Test
    void validationUsesUnicodeCodePointsForReconciliationText() {
        ProjectOutsourcingReconciliationCreateReqVO request = validCreateRequest();
        request.setRemark(FIVE_HUNDRED_CODE_POINTS);
        request.setAdjustmentReason(FIVE_HUNDRED_CODE_POINTS);
        assertTrue(VALIDATOR.validate(request).isEmpty());
        request.setRemark(FIVE_HUNDRED_ONE_CODE_POINTS);
        assertFalse(VALIDATOR.validate(request).isEmpty());

        ProjectOutsourcingReconciliationLossDTO loss = validLoss();
        loss.setReason(FIVE_HUNDRED_CODE_POINTS);
        ProjectOutsourcingReconciliationCreateDTO create = ProjectOutsourcingReconciliationCreateDTO.builder()
                .reconciliationNo("REC-001").orderId(1L).requestId("req-create")
                .remark(FIVE_HUNDRED_CODE_POINTS).losses(Collections.singletonList(loss))
                .adjustmentAmount(BigDecimal.ONE).adjustmentReason(FIVE_HUNDRED_CODE_POINTS).build();
        assertTrue(VALIDATOR.validate(create).isEmpty());
        create.setAdjustmentReason(FIVE_HUNDRED_ONE_CODE_POINTS);
        assertFalse(VALIDATOR.validate(create).isEmpty());

        ProjectOutsourcingReconciliationUpdateDTO update = ProjectOutsourcingReconciliationUpdateDTO.builder()
                .id(1L).requestId("req-update").remark(FIVE_HUNDRED_CODE_POINTS)
                .losses(Collections.singletonList(loss)).adjustmentAmount(BigDecimal.ONE)
                .adjustmentReason(FIVE_HUNDRED_CODE_POINTS).build();
        assertTrue(VALIDATOR.validate(update).isEmpty());
        update.setRemark(FIVE_HUNDRED_ONE_CODE_POINTS);
        assertFalse(VALIDATOR.validate(update).isEmpty());

        loss.setReason(FIVE_HUNDRED_ONE_CODE_POINTS);
        assertFalse(VALIDATOR.validate(loss).isEmpty());
    }

    @Test
    @SuppressWarnings("unchecked")
    void snapshotRecordsCompleteFactsInStableIdOrder() throws Exception {
        ProjectOutsourcingReconciliationDO header = ProjectOutsourcingReconciliationDO.builder()
                .id(9L).reconciliationNo("REC-009").orderId(8L).projectId(7L).status("CONFIRMED")
                .activeSlot(1).serviceGrossAmount(new BigDecimal("12.00"))
                .serviceNetAmount(new BigDecimal("10.00")).serviceTaxAmount(new BigDecimal("2.00"))
                .companyLossCost(new BigDecimal("3.00")).vendorLossDeduction(new BigDecimal("4.00"))
                .adjustmentAmount(new BigDecimal("1.00")).payableAmount(new BigDecimal("9.00"))
                .requestId("req-9").remark("snapshot").build();
        List<ProjectOutsourcingReconciliationLossDO> losses = Arrays.asList(
                ProjectOutsourcingReconciliationLossDO.builder().id(2L).reconciliationId(9L)
                        .orderItemId(22L).quantity(BigDecimal.ONE).responsibility("VENDOR")
                        .reason("vendor").unitCost(BigDecimal.TEN).amount(BigDecimal.TEN).build(),
                ProjectOutsourcingReconciliationLossDO.builder().id(1L).reconciliationId(9L)
                        .orderItemId(11L).quantity(BigDecimal.ONE).responsibility("COMPANY")
                        .reason("company").unitCost(BigDecimal.ONE).amount(BigDecimal.ONE).build());
        List<ProjectOutsourcingReconciliationChargeDO> charges = Arrays.asList(
                ProjectOutsourcingReconciliationChargeDO.builder().id(4L).reconciliationId(9L)
                        .chargeType("LOSS_DEDUCTION").lossId(2L).grossAmount(BigDecimal.TEN).build(),
                ProjectOutsourcingReconciliationChargeDO.builder().id(3L).reconciliationId(9L)
                        .chargeType("SERVICE_FEE").orderItemId(33L).grossAmount(BigDecimal.ONE).build());
        List<ProjectOutsourcingReconciliationCancelSnapshotDO> cancellations = Arrays.asList(
                ProjectOutsourcingReconciliationCancelSnapshotDO.builder().id(6L).reconciliationId(9L)
                        .orderItemId(66L).cancelledQuantityBefore(BigDecimal.ZERO)
                        .cancelledQuantityDelta(BigDecimal.ONE).build(),
                ProjectOutsourcingReconciliationCancelSnapshotDO.builder().id(5L).reconciliationId(9L)
                        .orderItemId(55L).cancelledQuantityBefore(BigDecimal.ONE)
                        .cancelledQuantityDelta(BigDecimal.TEN).build());

        Method method = ProjectOutsourcingReconciliationSnapshotAssembler.class.getMethod("snapshot",
                ProjectOutsourcingReconciliationDO.class, List.class, List.class, List.class);
        Map<String, Object> snapshot = (Map<String, Object>) method.invoke(
                new ProjectOutsourcingReconciliationSnapshotAssembler(), header, losses, charges, cancellations);

        assertEquals(new BigDecimal("12.00"), snapshot.get("serviceGrossAmount"));
        assertEquals("req-9", snapshot.get("requestId"));
        assertEquals(Arrays.asList(1L, 2L), factIds(snapshot, "losses"));
        assertEquals(Arrays.asList(3L, 4L), factIds(snapshot, "charges"));
        assertEquals(Arrays.asList(5L, 6L), factIds(snapshot, "cancellationSnapshots"));
        assertEquals(Arrays.asList(2L, 1L), losses.stream()
                .map(ProjectOutsourcingReconciliationLossDO::getId).collect(Collectors.toList()));
        assertTrue(((Map<String, Object>) ((List<?>) snapshot.get("losses")).get(0)).containsKey("amount"));
    }

    @Test
    void lossValuationUpdateWritesUpdaterFromExplicitOperator() throws Exception {
        Method defaultMethod = ProjectOutsourcingReconciliationLossMapper.class.getMethod("updateValuation",
                Long.class, BigDecimal.class, BigDecimal.class, Long.class);
        assertNotNull(defaultMethod);
        Method sqlMethod = ProjectOutsourcingReconciliationLossMapper.class.getMethod("updateValuationForTenant",
                Long.class, BigDecimal.class, BigDecimal.class, Long.class, Long.class);
        Update update = sqlMethod.getAnnotation(Update.class);
        assertNotNull(update);
        String sql = String.join(" ", update.value());
        assertTrue(sql.contains("l.updater = #{operatorUserId}"));
    }

    private static ProjectOutsourcingReconciliationCreateReqVO validCreateRequest() {
        ProjectOutsourcingReconciliationCreateReqVO request =
                new ProjectOutsourcingReconciliationCreateReqVO();
        request.setReconciliationNo("REC-001");
        request.setOrderId(1L);
        request.setRequestId("req-1");
        request.setRemark("required");
        return request;
    }

    private static ProjectOutsourcingReconciliationLossDTO validLoss() {
        return ProjectOutsourcingReconciliationLossDTO.builder().orderItemId(1L)
                .quantity(BigDecimal.ONE).responsibility("COMPANY").reason("reason").build();
    }

    private static void assertHasViolation(Object value, String propertyName) {
        Set<? extends ConstraintViolation<?>> violations = VALIDATOR.validate(value);
        assertTrue(violations.stream().anyMatch(
                violation -> propertyName.equals(violation.getPropertyPath().toString())));
    }

    @SuppressWarnings("unchecked")
    private static List<Long> factIds(Map<String, Object> snapshot, String key) {
        return ((List<Map<String, Object>>) snapshot.get(key)).stream()
                .map(value -> (Long) value.get("id")).collect(Collectors.toList());
    }

    private static String repeatCodePoint(int codePoint, int count) {
        StringBuilder value = new StringBuilder(count * Character.charCount(codePoint));
        for (int index = 0; index < count; index++) {
            value.appendCodePoint(codePoint);
        }
        return value.toString();
    }

}
