package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderPageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderSaveDTO;

import java.util.List;

public interface ProjectOutsourcingOrderService {

    Long createOrder(ProjectOutsourcingOrderSaveDTO request, Long operatorUserId);

    void updateOrder(ProjectOutsourcingOrderSaveDTO request, Long operatorUserId);

    void deleteOrder(Long orderId, ProjectOutsourcingActionDTO action, Long operatorUserId);

    void releaseOrder(Long orderId, ProjectOutsourcingActionDTO action, Long operatorUserId);

    void cancelOrder(Long orderId, ProjectOutsourcingActionDTO action, Long operatorUserId);

    ProjectOutsourcingOrderDO getOrder(Long id);

    List<ProjectOutsourcingOrderItemDO> getOrderItems(Long orderId);

    PageResult<ProjectOutsourcingOrderDO> getOrderPage(ProjectOutsourcingOrderPageDTO request);

}
