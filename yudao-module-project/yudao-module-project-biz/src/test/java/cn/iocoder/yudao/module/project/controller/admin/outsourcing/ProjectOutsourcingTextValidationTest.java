package cn.iocoder.yudao.module.project.controller.admin.outsourcing;

import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingActionReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationLossReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationUpdateReqVO;
import org.junit.jupiter.api.Test;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import java.math.BigDecimal;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectOutsourcingTextValidationTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void actionReasonCountsCodePointsAfterTrimAndRemainsRequired() {
        ProjectOutsourcingActionReqVO request = new ProjectOutsourcingActionReqVO();
        request.setRequestId("action-request");

        request.setReason("  " + repeatCodePoint(0x1F680, 500) + "  ");
        assertValid(request);

        request.setReason("  " + repeatCodePoint(0x1F680, 501) + "  ");
        assertViolation(request, "reasonCodePointLengthValid");

        request.setReason("   ");
        assertViolation(request, "reason");
    }

    @Test
    void reconciliationRemarkCountsCodePointsAfterTrimAndRemainsRequiredOnCreate() {
        ProjectOutsourcingReconciliationCreateReqVO create = validCreateRequest();
        create.setRemark(" \t" + repeatCodePoint(0x1F680, 500) + "\r\n ");
        assertValid(create);

        create.setRemark(" " + repeatCodePoint(0x1F680, 501) + " ");
        assertViolation(create, "remarkCodePointLengthValid");

        create.setRemark(" \t\r\n ");
        assertViolation(create, "remark");

        ProjectOutsourcingReconciliationUpdateReqVO update = validUpdateRequest();
        update.setRemark(" " + repeatCodePoint(0x1F680, 500) + " ");
        assertValid(update);

        update.setRemark(" " + repeatCodePoint(0x1F680, 501) + " ");
        assertViolation(update, "remarkCodePointLengthValid");
    }

    @Test
    void reconciliationAdjustmentReasonCountsCodePointsAfterTrim() {
        ProjectOutsourcingReconciliationCreateReqVO create = validCreateRequest();
        create.setAdjustmentReason(" " + repeatCodePoint(0x1F680, 500) + " ");
        assertValid(create);

        create.setAdjustmentReason(" " + repeatCodePoint(0x1F680, 501) + " ");
        assertViolation(create, "adjustmentReasonCodePointLengthValid");

        ProjectOutsourcingReconciliationUpdateReqVO update = validUpdateRequest();
        update.setAdjustmentReason(" " + repeatCodePoint(0x1F680, 500) + " ");
        assertValid(update);

        update.setAdjustmentReason(" " + repeatCodePoint(0x1F680, 501) + " ");
        assertViolation(update, "adjustmentReasonCodePointLengthValid");
    }

    @Test
    void reconciliationLossReasonCountsCodePointsAfterTrimAndRemainsRequired() {
        ProjectOutsourcingReconciliationLossReqVO loss = validLossRequest();
        loss.setReason(" " + repeatCodePoint(0x1F680, 500) + " ");
        assertValid(loss);

        loss.setReason(" " + repeatCodePoint(0x1F680, 501) + " ");
        assertViolation(loss, "reasonCodePointLengthValid");

        loss.setReason("   ");
        assertViolation(loss, "reason");
    }

    private ProjectOutsourcingReconciliationCreateReqVO validCreateRequest() {
        ProjectOutsourcingReconciliationCreateReqVO request =
                new ProjectOutsourcingReconciliationCreateReqVO();
        request.setReconciliationNo("RC-001");
        request.setOrderId(1L);
        request.setRequestId("create-request");
        request.setRemark("remark");
        return request;
    }

    private ProjectOutsourcingReconciliationUpdateReqVO validUpdateRequest() {
        ProjectOutsourcingReconciliationUpdateReqVO request =
                new ProjectOutsourcingReconciliationUpdateReqVO();
        request.setId(1L);
        request.setRequestId("update-request");
        return request;
    }

    private ProjectOutsourcingReconciliationLossReqVO validLossRequest() {
        ProjectOutsourcingReconciliationLossReqVO request =
                new ProjectOutsourcingReconciliationLossReqVO();
        request.setOrderItemId(1L);
        request.setQuantity(new BigDecimal("1.0000"));
        request.setResponsibility("vendor");
        request.setReason("reason");
        return request;
    }

    private void assertValid(Object value) {
        Set<ConstraintViolation<Object>> violations = VALIDATOR.validate(value);
        assertTrue(violations.isEmpty(), "violations were " + violations);
    }

    private void assertViolation(Object value, String path) {
        Set<ConstraintViolation<Object>> violations = VALIDATOR.validate(value);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(item -> path.equals(item.getPropertyPath().toString())),
                path + " violations were " + violations);
    }

    private String repeatCodePoint(int codePoint, int count) {
        StringBuilder value = new StringBuilder();
        for (int index = 0; index < count; index++) {
            value.appendCodePoint(codePoint);
        }
        return value.toString();
    }

}
