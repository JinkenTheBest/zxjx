package cn.iocoder.yudao.module.project.service.outsourcing.policy;

import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ISSUE_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_RECEIPT_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_RECONCILIATION_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_VENDOR_STATUS_INVALID;

@Component
public class ProjectOutsourcingStatePolicy {

    private static final Set<String> VENDOR_TRANSITIONS = transitions(
            edge("ACTIVE", "DISABLED"));

    private static final Set<String> ORDER_TRANSITIONS = transitions(
            edge("DRAFT", "RELEASED"),
            edge("DRAFT", "CANCELLED"),
            edge("RELEASED", "IN_PROGRESS"),
            edge("IN_PROGRESS", "RELEASED"),
            edge("RELEASED", "CANCELLED"),
            edge("IN_PROGRESS", "PARTIALLY_RECEIVED"),
            edge("PARTIALLY_RECEIVED", "IN_PROGRESS"),
            edge("IN_PROGRESS", "PENDING_RECONCILIATION"),
            edge("PARTIALLY_RECEIVED", "PENDING_RECONCILIATION"),
            edge("PENDING_RECONCILIATION", "RELEASED"),
            edge("PENDING_RECONCILIATION", "IN_PROGRESS"),
            edge("PENDING_RECONCILIATION", "PARTIALLY_RECEIVED"),
            edge("PENDING_RECONCILIATION", "RECONCILED"),
            edge("RECONCILED", "PENDING_RECONCILIATION"),
            edge("RECONCILED", "PARTIALLY_RECEIVED"),
            edge("RECONCILED", "IN_PROGRESS"),
            edge("RECONCILED", "RELEASED"));

    private static final Set<String> DOCUMENT_TRANSITIONS = transitions(
            edge("DRAFT", "CONFIRMED"),
            edge("CONFIRMED", "REVERSED"));

    public void validateVendorTransition(String currentStatus, String targetStatus) {
        if (!VENDOR_TRANSITIONS.contains(edge(currentStatus, targetStatus))) {
            throw exception(OUTSOURCING_VENDOR_STATUS_INVALID);
        }
    }

    public void validateOrderTransition(String currentStatus, String targetStatus) {
        if (!ORDER_TRANSITIONS.contains(edge(currentStatus, targetStatus))) {
            throw exception(OUTSOURCING_ORDER_STATUS_INVALID);
        }
    }

    public void validateIssueTransition(String currentStatus, String targetStatus) {
        if (!DOCUMENT_TRANSITIONS.contains(edge(currentStatus, targetStatus))) {
            throw exception(OUTSOURCING_ISSUE_STATUS_INVALID);
        }
    }

    public void validateReceiptTransition(String currentStatus, String targetStatus) {
        if (!DOCUMENT_TRANSITIONS.contains(edge(currentStatus, targetStatus))) {
            throw exception(OUTSOURCING_RECEIPT_STATUS_INVALID);
        }
    }

    public void validateReconciliationTransition(String currentStatus, String targetStatus) {
        if (!DOCUMENT_TRANSITIONS.contains(edge(currentStatus, targetStatus))) {
            throw exception(OUTSOURCING_RECONCILIATION_STATUS_INVALID);
        }
    }

    private static Set<String> transitions(String... edges) {
        return Collections.unmodifiableSet(new HashSet<>(Arrays.asList(edges)));
    }

    private static String edge(String currentStatus, String targetStatus) {
        return String.valueOf(currentStatus) + "->" + String.valueOf(targetStatus);
    }

}
