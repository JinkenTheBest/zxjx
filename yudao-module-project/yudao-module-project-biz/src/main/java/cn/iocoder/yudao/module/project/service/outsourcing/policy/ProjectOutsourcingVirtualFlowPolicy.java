package cn.iocoder.yudao.module.project.service.outsourcing.policy;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import lombok.extern.slf4j.Slf4j;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 历史账务只读；新外协仅允许同产品的虚拟维修收发。 */
@Slf4j
public final class ProjectOutsourcingVirtualFlowPolicy {
    private ProjectOutsourcingVirtualFlowPolicy() { }

    public static void requireWritable(ProjectOutsourcingOrderDO order) {
        if (!Boolean.TRUE.equals(order.getVirtualFlow())) {
            log.warn("外协操作失败：历史外协单据只读，订单编号={}", order.getId());
            throw invalidParamException("外协操作失败：历史外协单据只读，不能修改、确认或冲销");
        }
        requireRepair(order.getOrderType());
    }

    public static void requireRepair(String orderType) {
        if (!"REPAIR".equals(orderType)) {
            log.warn("外协操作失败：当前仅支持外协维修，订单类型={}", orderType);
            throw invalidParamException("外协操作失败：当前仅支持外协维修，不再办理外协加工");
        }
    }
}
