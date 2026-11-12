package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.*;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingIssueItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingRepairQuantityPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingStatePolicy;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 调用者先锁定已授权订单；此服务只统计该订单明细的虚拟收发。 */
@Service
public class ProjectOutsourcingRepairQuantityService {
    @Resource private ProjectOutsourcingIssueItemMapper issueItemMapper;
    @Resource private ProjectOutsourcingReceiptItemMapper receiptItemMapper;
    @Resource private ProjectOutsourcingOrderMapper orderMapper;
    @Resource private ProjectOutsourcingStatePolicy statePolicy;

    public void validateReturn(List<ProjectOutsourcingOrderItemDO> items, List<ProjectOutsourcingReceiptItemDO> current) {
        ProjectOutsourcingRepairQuantityPolicy.validateWithinIssued(issued(items), returned(items),
                ProjectOutsourcingRepairQuantityPolicy.currentByInput(items, current));
    }

    public Map<Long, BigDecimal> issued(List<ProjectOutsourcingOrderItemDO> items) {
        return issueItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(items.stream()
                .filter(item -> "INPUT".equals(item.getItemRole())).map(ProjectOutsourcingOrderItemDO::getId)
                .collect(Collectors.toList()));
    }

    public Map<Long, BigDecimal> returned(List<ProjectOutsourcingOrderItemDO> items) {
        return ProjectOutsourcingRepairQuantityPolicy.confirmedByInput(items,
                receiptItemMapper.sumConfirmedNetQuantityByOrderItemIdsForUpdate(items.stream()
                        .map(ProjectOutsourcingOrderItemDO::getId).collect(Collectors.toList())));
    }

    public void refreshOrderStatus(ProjectOutsourcingOrderDO order, List<ProjectOutsourcingOrderItemDO> items) {
        Map<Long,BigDecimal> returned = returned(items);
        boolean anyReturned = returned.values().stream().anyMatch(qty -> qty.signum() > 0);
        boolean complete = true;
        for (ProjectOutsourcingOrderItemDO item : items) {
            if (!"INPUT".equals(item.getItemRole())) continue;
            BigDecimal required = item.getPlannedQuantity().subtract(item.getCancelledQuantity() == null
                    ? BigDecimal.ZERO : item.getCancelledQuantity());
            complete &= returned.getOrDefault(item.getId(), BigDecimal.ZERO).compareTo(required) == 0;
        }
        String target = anyReturned ? (complete ? "PENDING_RECONCILIATION" : "PARTIALLY_RECEIVED")
                : (issued(items).values().stream().anyMatch(qty -> qty.signum() > 0) ? "IN_PROGRESS" : "RELEASED");
        if (!target.equals(order.getStatus())) {
            statePolicy.validateOrderTransition(order.getStatus(), target);
            if (orderMapper.updateStatus(order.getId(), order.getStatus(), target) != 1) {
                throw invalidParamException("外协返回处理失败：订单状态更新失败，请刷新后重试");
            }
            order.setStatus(target);
        }
    }
}
