package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingConsumptionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptUpdateDTO;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_ITEM_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_RECEIPT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_RECEIPT_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_WAREHOUSE_INVALID;

@Component
public class ProjectOutsourcingReceiptCommandValidator {

    public void validateCreateRequest(ProjectOutsourcingReceiptCreateDTO request, Long operatorUserId) {
        if (request == null || request.getOrderId() == null) {
            throw new IllegalArgumentException("receipt request and orderId are required");
        }
        request.setReceiptNo(requiredText(request.getReceiptNo(), 64, "receiptNo"));
        request.setRequestId(requiredText(request.getRequestId(), 100, "requestId"));
        request.setRemark(requiredText(request.getRemark(), 500, "remark"));
        validateDraftRequest(request.getItems(), operatorUserId);
    }

    public void validateUpdateRequest(ProjectOutsourcingReceiptUpdateDTO request, Long operatorUserId) {
        if (request == null || request.getId() == null) {
            throw exception(OUTSOURCING_RECEIPT_NOT_EXISTS);
        }
        request.setRequestId(requiredText(request.getRequestId(), 100, "requestId"));
        request.setRemark(requiredText(request.getRemark(), 500, "remark"));
        validateDraftRequest(request.getItems(), operatorUserId);
    }

    public String validateAction(Long receiptId, ProjectOutsourcingActionDTO action, Long operatorUserId) {
        if (receiptId == null || operatorUserId == null || action == null) {
            throw exception(OUTSOURCING_RECEIPT_STATUS_INVALID);
        }
        action.setRequestId(requiredText(action.getRequestId(), 100, "requestId"));
        action.setReason(requiredText(action.getReason(), 500, "reason"));
        return action.getReason();
    }

    public void validateItems(List<ProjectOutsourcingReceiptItemDTO> requests,
            Map<Long, ProjectOutsourcingOrderItemDO> orderItems) {
        for (ProjectOutsourcingReceiptItemDTO request : requests) {
            requireItemForType(request, orderItems);
            normalizeTarget(request.getItemType(), request.getTargetWarehouseCode());
            if (request.getConsumptions() != null) {
                for (ProjectOutsourcingConsumptionDTO consumption : request.getConsumptions()) {
                    if (consumption.getOrderItemId() != null) {
                        ProjectOutsourcingOrderItemDO source = orderItems.get(consumption.getOrderItemId());
                        if (source == null || !"INPUT".equals(source.getItemRole())) {
                            throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
                        }
                    }
                }
            }
        }
    }

    public void validateTargetWarehousesForConfirmation(List<ProjectOutsourcingReceiptItemDO> items,
            Long projectId) {
        for (ProjectOutsourcingReceiptItemDO item : items) {
            item.setSourceWarehouseCode(null);
            item.setSourceWarehouseName(null);
            item.setTargetWarehouseCode(normalizeTarget(item.getItemType(), item.getTargetWarehouseCode()));
            item.setTargetWarehouseName(item.getTargetWarehouseCode() == null ? null : "默认仓库");
        }
    }

    ProjectOutsourcingOrderItemDO requireItemForType(ProjectOutsourcingReceiptItemDTO request,
            Map<Long, ProjectOutsourcingOrderItemDO> orderItems) {
        ProjectOutsourcingOrderItemDO item = orderItems.get(request.getOrderItemId());
        if (item == null) {
            throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
        }
        if ("PROCESSED_OUTPUT".equals(request.getItemType()) && !"OUTPUT".equals(item.getItemRole())
                || ("INPUT_CONSUMPTION".equals(request.getItemType())
                || "UNUSED_INPUT_RETURN".equals(request.getItemType())) && !"INPUT".equals(item.getItemRole())) {
            throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
        }
        if ("REPAIRED_RETURN".equals(request.getItemType())) {
            if (!"OUTPUT".equals(item.getItemRole()) || item.getReturnOfItemId() == null) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
            ProjectOutsourcingOrderItemDO input = orderItems.get(item.getReturnOfItemId());
            if (input == null || !"INPUT".equals(input.getItemRole())) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
            return input;
        }
        return item;
    }

    String normalizeTarget(String type, String warehouseCode) {
        return "INPUT_CONSUMPTION".equals(type) ? null : requirePhysicalTarget(warehouseCode);
    }

    BigDecimal normalizeQuantity(BigDecimal value) {
        if (value == null || value.signum() <= 0) {
            throw exception(OUTSOURCING_QUANTITY_INVALID);
        }
        try {
            BigDecimal normalized = value.setScale(4, RoundingMode.UNNECESSARY);
            if (normalized.precision() > 18) {
                throw exception(OUTSOURCING_QUANTITY_INVALID);
            }
            return normalized;
        } catch (ArithmeticException ex) {
            throw exception(OUTSOURCING_QUANTITY_INVALID);
        }
    }

    private void validateDraftRequest(List<ProjectOutsourcingReceiptItemDTO> items, Long operatorUserId) {
        if (operatorUserId == null || items == null || items.isEmpty()) {
            throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
        }
        for (ProjectOutsourcingReceiptItemDTO item : items) {
            if (item == null || item.getOrderItemId() == null || item.getItemType() == null) {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
            normalizeQuantity(item.getQuantity());
            String type = item.getItemType();
            if ("INPUT_CONSUMPTION".equals(type)) {
                if (item.getTargetWarehouseCode() != null || item.getConsumptions() != null) {
                    throw exception(OUTSOURCING_WAREHOUSE_INVALID);
                }
            } else if ("PROCESSED_OUTPUT".equals(type)) {
                requirePhysicalTarget(item.getTargetWarehouseCode());
                if (item.getConsumptions() == null || item.getConsumptions().isEmpty()) {
                    throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
                }
                Set<String> sources = new HashSet<>();
                for (ProjectOutsourcingConsumptionDTO consumption : item.getConsumptions()) {
                    if (consumption == null
                            || (consumption.getIssueItemId() == null) == (consumption.getOrderItemId() == null)
                            || consumption.getIssueItemId() != null && consumption.getIssueItemId() <= 0
                            || consumption.getOrderItemId() != null && consumption.getOrderItemId() <= 0) {
                        throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
                    }
                    String sourceKey = consumption.getOrderItemId() == null
                            ? "ISSUE:" + consumption.getIssueItemId() : "ORDER:" + consumption.getOrderItemId();
                    if (!sources.add(sourceKey)) {
                        throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
                    }
                    normalizeQuantity(consumption.getQuantity());
                }
            } else if ("UNUSED_INPUT_RETURN".equals(type) || "REPAIRED_RETURN".equals(type)) {
                requirePhysicalTarget(item.getTargetWarehouseCode());
                if (item.getConsumptions() != null) {
                    throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
                }
            } else {
                throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
            }
        }
    }

    private String requirePhysicalTarget(String warehouseCode) {
        return "default";
    }

    private String requiredText(String value, int maxCodePoints, String field) {
        String normalized = optionalText(value, maxCodePoints, field);
        if (normalized == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return normalized;
    }

    private String optionalText(String value, int maxCodePoints, String field) {
        if (value == null) {
            return null;
        }
        String normalized = trimUnicodeWhitespace(value);
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.codePointCount(0, normalized.length()) > maxCodePoints) {
            throw new IllegalArgumentException(field + " is too long");
        }
        return normalized;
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
