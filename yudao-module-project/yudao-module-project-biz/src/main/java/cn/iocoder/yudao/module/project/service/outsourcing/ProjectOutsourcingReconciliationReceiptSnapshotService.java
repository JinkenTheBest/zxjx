package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptMapper;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationReceiptSnapshotDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_SETTLEMENT_INVALID;

@Service
@Slf4j
public class ProjectOutsourcingReconciliationReceiptSnapshotService {

    @Resource
    private ProjectOutsourcingReceiptMapper receiptMapper;
    @Resource
    private ProjectOutsourcingReceiptItemMapper receiptItemMapper;
    @Resource
    private ProjectOutsourcingOrderItemMapper orderItemMapper;

    List<ProjectOutsourcingReconciliationReceiptSnapshotDTO> readVisible(Long projectId, Long orderId) {
        List<ProjectOutsourcingReceiptDO> receipts = receiptMapper.selectVisibleConfirmedForReconciliation(
                projectId, orderId);
        return toSnapshots(receipts, loadItems(receipts, false));
    }

    /** 调用方持有同项目外协订单的锁；与收货确认、反冲共用订单锁顺序。 */
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public List<ProjectOutsourcingReconciliationReceiptSnapshotDTO> freeze(Long projectId, Long orderId) {
        Set<Long> orderItemIds = orderItemMapper.selectListByOrderIdForUpdate(orderId).stream()
                .map(ProjectOutsourcingOrderItemDO::getId).collect(Collectors.toSet());
        List<ProjectOutsourcingReceiptDO> receipts = receiptMapper.selectConfirmedForReconciliationForUpdate(
                projectId, orderId);
        Map<Long, List<ProjectOutsourcingReceiptItemDO>> items = loadItems(receipts, true);
        for (ProjectOutsourcingReceiptDO receipt : receipts) {
            List<ProjectOutsourcingReceiptItemDO> lines = items.getOrDefault(receipt.getId(), Collections.emptyList());
            if (lines.isEmpty() || lines.stream().anyMatch(line -> !orderItemIds.contains(line.getOrderItemId())
                    || line.getQuantity() == null || line.getQuantity().signum() <= 0)) {
                log.warn("外协对账确认失败：已确认收货明细为空或与订单不符，订单编号={}，收货编号={}",
                        orderId, receipt.getId());
                throw exception0(OUTSOURCING_SETTLEMENT_INVALID.getCode(),
                        "外协对账确认失败：已确认收货明细为空或与订单不符");
            }
        }
        return toSnapshots(receipts, items);
    }

    private Map<Long, List<ProjectOutsourcingReceiptItemDO>> loadItems(
            List<ProjectOutsourcingReceiptDO> receipts, boolean lock) {
        if (receipts.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> receiptIds = receipts.stream().map(ProjectOutsourcingReceiptDO::getId).collect(Collectors.toList());
        return receiptItemMapper.selectReconciliationTraceItems(receiptIds, lock).stream()
                .collect(Collectors.groupingBy(ProjectOutsourcingReceiptItemDO::getReceiptId));
    }

    private List<ProjectOutsourcingReconciliationReceiptSnapshotDTO> toSnapshots(
            List<ProjectOutsourcingReceiptDO> receipts, Map<Long, List<ProjectOutsourcingReceiptItemDO>> items) {
        return receipts.stream().map(receipt -> new ProjectOutsourcingReconciliationReceiptSnapshotDTO()
                .setId(receipt.getId()).setReceiptNo(receipt.getReceiptNo()).setStatus(receipt.getStatus())
                .setRemark(receipt.getRemark()).setCreateTime(receipt.getCreateTime())
                .setConfirmedAt(receipt.getConfirmedAt()).setReversedAt(receipt.getReversedAt())
                .setItems(items.getOrDefault(receipt.getId(), Collections.emptyList()).stream()
                        .map(item -> new ProjectOutsourcingReconciliationReceiptSnapshotDTO.Item()
                                .setId(item.getId()).setOrderItemId(item.getOrderItemId()).setItemType(item.getItemType())
                                .setQuantity(item.getQuantity()).setUnitSnapshot(item.getUnitSnapshot()))
                        .collect(Collectors.toList())))
                .collect(Collectors.toList());
    }
}
