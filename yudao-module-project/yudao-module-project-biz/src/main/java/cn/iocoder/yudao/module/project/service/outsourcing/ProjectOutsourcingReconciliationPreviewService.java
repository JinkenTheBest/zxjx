package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.*;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.*;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingReconciliationPolicy;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingVirtualFlowPolicy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.*;

/** 已保存草稿的只读费用预览；不依赖记账、幂等命令或订单状态更新服务。 */
@Service
public class ProjectOutsourcingReconciliationPreviewService {
    @Resource private ProjectOutsourcingReconciliationMapper reconciliationMapper;
    @Resource private ProjectOutsourcingOrderMapper orderMapper;
    @Resource private ProjectOutsourcingOrderItemMapper orderItemMapper;
    @Resource private ProjectOutsourcingIssueItemMapper issueItemMapper;
    @Resource private ProjectOutsourcingReceiptItemMapper receiptItemMapper;
    @Resource private ProjectOutsourcingReconciliationChargeMapper chargeMapper;
    @Resource private ProjectOutsourcingReconciliationLossMapper lossMapper;
    @Resource private ProjectOutsourcingReconciliationCancelSnapshotMapper cancelSnapshotMapper;
    @Resource private ProjectOutsourcingReconciliationPolicy reconciliationPolicy;
    @Resource private ProjectOutsourcingRepairSettlementPlanner repairSettlementPlanner;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ProjectOutsourcingRepairSettlementPlanner.Plan preview(Long id) {
        ProjectOutsourcingReconciliationDO document = reconciliationMapper.selectVisibleById(id);
        if (document == null) throw exception(OUTSOURCING_RECONCILIATION_NOT_EXISTS);
        reconciliationPolicy.requireDraft(document);
        ProjectOutsourcingOrderDO order = orderMapper.selectById(document.getOrderId());
        if (order == null) throw exception(OUTSOURCING_ORDER_NOT_EXISTS);
        reconciliationPolicy.requireSameContext(document, document, order);
        ProjectOutsourcingVirtualFlowPolicy.requireWritable(order);
        reconciliationPolicy.requireDraftableOrder(order);
        if (!lossMapper.selectListByReconciliationId(id).isEmpty()) {
            throw invalidParamException("外协费用预览失败：虚拟维修不允许登记损耗");
        }
        if (!cancelSnapshotMapper.selectListByReconciliationId(id).isEmpty()) {
            throw exception(OUTSOURCING_RECONCILIATION_STATUS_INVALID);
        }
        String adjustmentReason = reconciliationPolicy.requireDraftAdjustment(document.getAdjustmentAmount(),
                chargeMapper.selectListByReconciliationId(id));
        List<ProjectOutsourcingOrderItemDO> items = orderItemMapper.selectListByOrderId(order.getId());
        if (items.isEmpty()) throw exception(OUTSOURCING_ORDER_ITEM_INVALID);
        List<Long> inputIds = items.stream().filter(item -> "INPUT".equals(item.getItemRole()))
                .map(ProjectOutsourcingOrderItemDO::getId).collect(Collectors.toList());
        List<Long> allIds = items.stream().map(ProjectOutsourcingOrderItemDO::getId).collect(Collectors.toList());
        // 普通只读查询沿用租户/项目拦截，不复用正式确认的 FOR UPDATE 或绕过权限查询。
        Map<Long, BigDecimal> issued = new LinkedHashMap<>();
        for (ProjectOutsourcingIssueItemDO row : issueItemMapper.selectConfirmedItemsByOrderItemIds(inputIds)) {
            issued.merge(row.getOrderItemId(), row.getQuantity(), BigDecimal::add);
        }
        Map<Long, BigDecimal> returned = new LinkedHashMap<>();
        for (ProjectOutsourcingReceiptItemDO row : receiptItemMapper.selectConfirmedItemsByOrderItemIds(allIds)) {
            returned.merge(row.getOrderItemId(), row.getQuantity(), BigDecimal::add);
        }
        return repairSettlementPlanner.prepare(document, items, issued, returned, adjustmentReason);
    }
}
