package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueUpdateDTO;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_INVALID;

@Component
public class ProjectOutsourcingIssueCommandValidator {

    public void validateCreate(ProjectOutsourcingIssueCreateDTO request, Long operatorUserId) {
        if (request == null || request.getOrderId() == null) {
            throw new IllegalArgumentException("issue request and orderId are required");
        }
        request.setIssueNo(requiredText(request.getIssueNo(), 64, "issueNo"));
        request.setRequestId(requiredText(request.getRequestId(), 100, "requestId"));
        request.setRemark(optionalText(request.getRemark(), 500, "remark"));
        validateOperator(operatorUserId);
        validateDraftItems(request.getItems());
    }

    public void validateUpdate(ProjectOutsourcingIssueUpdateDTO request, Long operatorUserId) {
        if (request == null || request.getId() == null) {
            throw new IllegalArgumentException("issue request and id are required");
        }
        request.setRequestId(requiredText(request.getRequestId(), 100, "requestId"));
        request.setRemark(optionalText(request.getRemark(), 500, "remark"));
        validateOperator(operatorUserId);
        validateDraftItems(request.getItems());
    }

    public String validateAction(Long issueId, ProjectOutsourcingActionDTO action,
                                 Long operatorUserId, boolean reasonRequired) {
        if (issueId == null || action == null) {
            throw new IllegalArgumentException("issueId and action are required");
        }
        validateOperator(operatorUserId);
        action.setRequestId(requiredText(action.getRequestId(), 100, "requestId"));
        String reason = optionalText(action.getReason(), 500, "reason");
        if (reasonRequired && reason == null) {
            throw new IllegalArgumentException("reason is required");
        }
        action.setReason(reason);
        return reason;
    }

    private void validateDraftItems(List<ProjectOutsourcingIssueItemDTO> items) {
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("issue items are required");
        }
        for (ProjectOutsourcingIssueItemDTO item : items) {
            if (item == null || item.getOrderItemId() == null) {
                throw new IllegalArgumentException("issue item and orderItemId are required");
            }
            if (isInvalidQuantity(item.getQuantity())) {
                throw exception(OUTSOURCING_QUANTITY_INVALID);
            }
            item.setSourceWarehouseCode(normalizePhysicalWarehouse(item.getSourceWarehouseCode()));
        }
    }

    private boolean isInvalidQuantity(BigDecimal quantity) {
        return quantity == null || quantity.signum() <= 0 || quantity.scale() > 4
                || quantity.precision() - quantity.scale() > 14;
    }

    private void validateOperator(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId is required");
        }
    }

    private String requiredText(String value, int maxLength, String field) {
        String normalized = optionalText(value, maxLength, field);
        if (normalized == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return normalized;
    }

    private String optionalText(String value, int maxLength, String field) {
        if (value == null) {
            return null;
        }
        String normalized = trimUnicodeWhitespace(value);
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.codePointCount(0, normalized.length()) > maxLength) {
            throw new IllegalArgumentException(field + " is too long");
        }
        return normalized;
    }

    private String normalizePhysicalWarehouse(String value) {
        return "default";
    }

    private String trimUnicodeWhitespace(String value) {
        int start = 0;
        int end = value.length();
        while (start < end) {
            int codePoint = value.codePointAt(start);
            if (!Character.isWhitespace(codePoint) && !Character.isSpaceChar(codePoint)) {
                break;
            }
            start += Character.charCount(codePoint);
        }
        while (start < end) {
            int codePoint = value.codePointBefore(end);
            if (!Character.isWhitespace(codePoint) && !Character.isSpaceChar(codePoint)) {
                break;
            }
            end -= Character.charCount(codePoint);
        }
        return value.substring(start, end);
    }

}
