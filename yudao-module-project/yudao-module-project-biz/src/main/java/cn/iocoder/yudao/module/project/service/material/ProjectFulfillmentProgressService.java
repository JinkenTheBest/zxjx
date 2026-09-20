package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;

import java.math.BigDecimal;
import java.util.List;

public interface ProjectFulfillmentProgressService {

    void validateInboundReady(Long projectId, List<ProjectProductInboundItemDO> items);

    void validateOutboundReady(Long projectId);

    void validateOutboundQuantity(Long projectId, BigDecimal requestedQty);

    /**
     * Locks the project row before a fulfillment command acquires its document row lock or touches stock.
     */
    void lockProjectForUpdate(Long projectId);

    void reconcileAfterAcceptance(Long projectId, Long operatorUserId);

    void reconcileAfterRework(Long projectId, Long operatorUserId);

    void reconcileAfterInbound(Long projectId, Long operatorUserId);

    void reconcileAfterOutbound(Long projectId, Long operatorUserId);

}
