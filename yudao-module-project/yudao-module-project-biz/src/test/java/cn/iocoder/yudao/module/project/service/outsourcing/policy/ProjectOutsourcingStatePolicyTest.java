package cn.iocoder.yudao.module.project.service.outsourcing.policy;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingDocumentStatusEnum;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingOrderStatusEnum;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingVendorStatusEnum;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ISSUE_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_RECEIPT_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_RECONCILIATION_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_VENDOR_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class ProjectOutsourcingStatePolicyTest {

    private static final Set<String> ALLOWED_ORDER_TRANSITIONS = new LinkedHashSet<>(Arrays.asList(
            transition("DRAFT", "RELEASED"),
            transition("DRAFT", "CANCELLED"),
            transition("RELEASED", "IN_PROGRESS"),
            transition("IN_PROGRESS", "RELEASED"),
            transition("RELEASED", "CANCELLED"),
            transition("IN_PROGRESS", "PARTIALLY_RECEIVED"),
            transition("PARTIALLY_RECEIVED", "IN_PROGRESS"),
            transition("IN_PROGRESS", "PENDING_RECONCILIATION"),
            transition("PARTIALLY_RECEIVED", "PENDING_RECONCILIATION"),
            transition("PENDING_RECONCILIATION", "RELEASED"),
            transition("PENDING_RECONCILIATION", "IN_PROGRESS"),
            transition("PENDING_RECONCILIATION", "PARTIALLY_RECEIVED"),
            transition("PENDING_RECONCILIATION", "RECONCILED"),
            transition("RECONCILED", "PENDING_RECONCILIATION"),
            transition("RECONCILED", "PARTIALLY_RECEIVED"),
            transition("RECONCILED", "IN_PROGRESS"),
            transition("RECONCILED", "RELEASED")
    ));

    private static final Set<String> ALLOWED_DOCUMENT_TRANSITIONS = new LinkedHashSet<>(Arrays.asList(
            transition("DRAFT", "CONFIRMED"),
            transition("CONFIRMED", "REVERSED")
    ));

    private final ProjectOutsourcingStatePolicy policy = new ProjectOutsourcingStatePolicy();

    @Test
    void testValidateVendorTransition_allowsActiveToDisabledOnly() {
        assertDoesNotThrow(() -> policy.validateVendorTransition("ACTIVE", "DISABLED"));

        List<String> statuses = Arrays.asList(ProjectOutsourcingVendorStatusEnum.ARRAYS);
        for (String currentStatus : statuses) {
            for (String targetStatus : statuses) {
                if (!transition("ACTIVE", "DISABLED").equals(transition(currentStatus, targetStatus))) {
                    assertServiceException(() -> policy.validateVendorTransition(currentStatus, targetStatus),
                            OUTSOURCING_VENDOR_STATUS_INVALID);
                }
            }
        }
        assertServiceException(() -> policy.validateVendorTransition(null, "DISABLED"),
                OUTSOURCING_VENDOR_STATUS_INVALID);
        assertServiceException(() -> policy.validateVendorTransition("ACTIVE", null),
                OUTSOURCING_VENDOR_STATUS_INVALID);
        assertServiceException(() -> policy.validateVendorTransition("UNKNOWN", "DISABLED"),
                OUTSOURCING_VENDOR_STATUS_INVALID);
        assertServiceException(() -> policy.validateVendorTransition("ACTIVE", "UNKNOWN"),
                OUTSOURCING_VENDOR_STATUS_INVALID);
    }

    @ParameterizedTest(name = "order {0} -> {1}")
    @MethodSource("allowedOrderTransitions")
    void testValidateOrderTransition_allowsEveryExplicitEdge(String currentStatus, String targetStatus) {
        assertDoesNotThrow(() -> policy.validateOrderTransition(currentStatus, targetStatus));
    }

    @Test
    void testValidateOrderTransition_firstIssueAndLastIssueReversalRecomputeStatus() {
        assertDoesNotThrow(() -> policy.validateOrderTransition("RELEASED", "IN_PROGRESS"));
        assertDoesNotThrow(() -> policy.validateOrderTransition("IN_PROGRESS", "RELEASED"));
    }

    @Test
    void testValidateOrderTransition_lastReceiptReversalRecomputesRemainingProgress() {
        assertDoesNotThrow(() -> policy.validateOrderTransition("PARTIALLY_RECEIVED", "IN_PROGRESS"));
        assertDoesNotThrow(() -> policy.validateOrderTransition("PENDING_RECONCILIATION", "RELEASED"));
        assertDoesNotThrow(() -> policy.validateOrderTransition("PENDING_RECONCILIATION", "IN_PROGRESS"));
        assertDoesNotThrow(() -> policy.validateOrderTransition(
                "PENDING_RECONCILIATION", "PARTIALLY_RECEIVED"));
    }

    @Test
    void testValidateOrderTransition_reconciliationReversalUsesRemainingChildFacts() {
        assertDoesNotThrow(() -> policy.validateOrderTransition("RECONCILED", "PENDING_RECONCILIATION"));
        assertDoesNotThrow(() -> policy.validateOrderTransition("RECONCILED", "PARTIALLY_RECEIVED"));
        assertDoesNotThrow(() -> policy.validateOrderTransition("RECONCILED", "IN_PROGRESS"));
        assertDoesNotThrow(() -> policy.validateOrderTransition("RECONCILED", "RELEASED"));
    }

    @Test
    void testValidateOrderTransition_rejectsEveryUnlistedAndUnknownEdge() {
        List<String> statuses = Arrays.asList(ProjectOutsourcingOrderStatusEnum.ARRAYS);
        for (String currentStatus : statuses) {
            for (String targetStatus : statuses) {
                if (!ALLOWED_ORDER_TRANSITIONS.contains(transition(currentStatus, targetStatus))) {
                    assertServiceException(() -> policy.validateOrderTransition(currentStatus, targetStatus),
                            OUTSOURCING_ORDER_STATUS_INVALID);
                }
            }
        }
        assertServiceException(() -> policy.validateOrderTransition(null, "RELEASED"),
                OUTSOURCING_ORDER_STATUS_INVALID);
        assertServiceException(() -> policy.validateOrderTransition("DRAFT", null),
                OUTSOURCING_ORDER_STATUS_INVALID);
        assertServiceException(() -> policy.validateOrderTransition("UNKNOWN", "RELEASED"),
                OUTSOURCING_ORDER_STATUS_INVALID);
        assertServiceException(() -> policy.validateOrderTransition("DRAFT", "UNKNOWN"),
                OUTSOURCING_ORDER_STATUS_INVALID);
    }

    @ParameterizedTest(name = "document {0} -> {1}")
    @MethodSource("allowedDocumentTransitions")
    void testValidateDocumentTransitions_allowEveryExplicitEdge(String currentStatus, String targetStatus) {
        assertDoesNotThrow(() -> policy.validateIssueTransition(currentStatus, targetStatus));
        assertDoesNotThrow(() -> policy.validateReceiptTransition(currentStatus, targetStatus));
        assertDoesNotThrow(() -> policy.validateReconciliationTransition(currentStatus, targetStatus));
    }

    @Test
    void testValidateDocumentTransitions_rejectEveryUnlistedAndUnknownEdgeWithDomainError() {
        List<String> statuses = Arrays.asList(ProjectOutsourcingDocumentStatusEnum.ARRAYS);
        for (String currentStatus : statuses) {
            for (String targetStatus : statuses) {
                if (!ALLOWED_DOCUMENT_TRANSITIONS.contains(transition(currentStatus, targetStatus))) {
                    assertDocumentTransitionRejected(currentStatus, targetStatus);
                }
            }
        }
        assertDocumentTransitionRejected(null, "CONFIRMED");
        assertDocumentTransitionRejected("DRAFT", null);
        assertDocumentTransitionRejected("UNKNOWN", "CONFIRMED");
        assertDocumentTransitionRejected("DRAFT", "UNKNOWN");
    }

    private void assertDocumentTransitionRejected(String currentStatus, String targetStatus) {
        assertTransitionRejected(() -> policy.validateIssueTransition(currentStatus, targetStatus),
                OUTSOURCING_ISSUE_STATUS_INVALID);
        assertTransitionRejected(() -> policy.validateReceiptTransition(currentStatus, targetStatus),
                OUTSOURCING_RECEIPT_STATUS_INVALID);
        assertTransitionRejected(() -> policy.validateReconciliationTransition(currentStatus, targetStatus),
                OUTSOURCING_RECONCILIATION_STATUS_INVALID);
    }

    private void assertTransitionRejected(TransitionValidator validator, ErrorCode errorCode) {
        assertServiceException(validator::validate, errorCode);
    }

    private static Stream<Arguments> allowedOrderTransitions() {
        return ALLOWED_ORDER_TRANSITIONS.stream()
                .map(ProjectOutsourcingStatePolicyTest::arguments);
    }

    private static Stream<Arguments> allowedDocumentTransitions() {
        return ALLOWED_DOCUMENT_TRANSITIONS.stream()
                .map(ProjectOutsourcingStatePolicyTest::arguments);
    }

    private static Arguments arguments(String transition) {
        String[] statuses = transition.split("->", -1);
        return Arguments.of(statuses[0], statuses[1]);
    }

    private static String transition(String currentStatus, String targetStatus) {
        return currentStatus + "->" + targetStatus;
    }

    @FunctionalInterface
    private interface TransitionValidator {

        void validate();

    }

}
