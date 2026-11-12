package cn.iocoder.yudao.module.project.service.outsourcing.policy;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import lombok.extern.slf4j.Slf4j;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 维修收发只核对同产品数量，不依赖库存流水或库存估值。 */
@Slf4j
public final class ProjectOutsourcingRepairQuantityPolicy {
    private ProjectOutsourcingRepairQuantityPolicy() { }

    public static Map<Long, BigDecimal> currentByInput(List<ProjectOutsourcingOrderItemDO> orderItems,
            List<ProjectOutsourcingReceiptItemDO> receiptItems) {
        Map<Long, ProjectOutsourcingOrderItemDO> index = orderItems.stream()
                .collect(Collectors.toMap(ProjectOutsourcingOrderItemDO::getId, item -> item));
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        for (ProjectOutsourcingReceiptItemDO row : receiptItems) {
            ProjectOutsourcingOrderItemDO selected = index.get(row.getOrderItemId());
            boolean good = "REPAIRED_RETURN".equals(row.getItemType());
            boolean bad = "UNUSED_INPUT_RETURN".equals(row.getItemType());
            if (selected == null || (!good && !bad)
                    || !(good ? "OUTPUT" : "INPUT").equals(selected.getItemRole())) {
                fail("只能登记修好返回或未修好返回");
            }
            ProjectOutsourcingOrderItemDO input = good ? index.get(selected.getReturnOfItemId()) : selected;
            if (input == null || !"INPUT".equals(input.getItemRole())
                    || !Objects.equals(input.getMaterialId(), row.getMaterialId())
                    || !Objects.equals(input.getUnitSnapshot(), row.getUnitSnapshot())
                    || !Objects.equals(selected.getMaterialId(), input.getMaterialId())
                    || row.getQuantity() == null || row.getQuantity().signum() <= 0) {
                fail("返回必须对应同一产品、同一单位，数量必须大于0");
            }
            result.merge(input.getId(), row.getQuantity(), BigDecimal::add);
        }
        return result;
    }

    public static Map<Long, BigDecimal> confirmedByInput(List<ProjectOutsourcingOrderItemDO> orderItems,
            Map<Long, BigDecimal> quantitiesByOrderItem) {
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        for (ProjectOutsourcingOrderItemDO item : orderItems) {
            BigDecimal qty = quantitiesByOrderItem.getOrDefault(item.getId(), BigDecimal.ZERO);
            Long inputId = "INPUT".equals(item.getItemRole()) ? item.getId() : item.getReturnOfItemId();
            if (inputId == null || qty == null || qty.signum() < 0) fail("维修返回来源或数量无效");
            result.merge(inputId, qty, BigDecimal::add);
        }
        return result;
    }

    public static void validateWithinIssued(Map<Long, BigDecimal> issued, Map<Long, BigDecimal> previous,
            Map<Long, BigDecimal> current) {
        for (Map.Entry<Long, BigDecimal> entry : current.entrySet()) {
            BigDecimal total = previous.getOrDefault(entry.getKey(), BigDecimal.ZERO).add(entry.getValue());
            if (total.compareTo(issued.getOrDefault(entry.getKey(), BigDecimal.ZERO)) > 0) {
                fail("修好与未修好返回合计不能超过已确认发出数量");
            }
        }
    }

    private static void fail(String reason) {
        log.warn("外协返回数量核对失败：{}", reason);
        throw invalidParamException("外协返回数量核对失败：" + reason);
    }
}
