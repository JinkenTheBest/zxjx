package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.ProjectPurchaseInboundDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundService;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundSourceService;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundCompanySourceService;
import cn.iocoder.yudao.module.project.enums.ProjectInboundStatusEnum;
import lombok.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import javax.annotation.Resource;
import java.util.*;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.*;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;

/** 保留原业务锁序、访问权限和冲销副作用；内部批次事实仅在原单授权后读取。 */
@Service
public class ProjectInboundReversalSourceService {
    @Resource private ProjectPurchaseInboundMapper purchaseMapper;
    @Resource private ProjectPurchaseInboundItemMapper purchaseItemMapper;
    @Resource private ProjectPurchaseInboundSourceService purchaseSourceService;
    @Resource private ProjectPurchaseInboundCompanySourceService companySourceService;
    @Resource private ProjectProductInboundMapper productMapper;
    @Resource private ProjectPlanApprovalMapper planMapper;
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private ProjectStockInboundBatchService inboundBatchService;
    @Resource private ProjectStockFifoMapper fifoMapper;
    @Resource private ProjectInboundReversalFactsMapper factsMapper;
    @Resource private ProjectStockBatchTraceService traceService;
    @Resource private ProjectPurchaseInboundService purchaseService;
    @Resource private ProjectProductInboundService productService;

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public Source lockSource(String type, Long id) {
        require(id != null && id > 0, "原入库单编号无效");
        if (PURCHASE_INBOUND.equals(type)) {
            // 原采购冲销顺序：单据 → 采购计划 → 项目。
            ProjectPurchaseInboundDO doc = purchaseMapper.selectByIdForUpdate(id);
            require(doc != null && Objects.equals(doc.getTenantId(), TenantContextHolder.getTenantId()), "原采购入库单不存在或无权访问");
            if (doc.getProjectId() == null) {
                companySourceService.lockOriginalPlan(doc.getPlanApprovalId());
                purchaseSourceService.validateDocumentOwnership(doc, purchaseItemMapper.selectByInboundId(id));
            } else {
                require(planMapper.selectByIdForUpdate(doc.getPlanApprovalId()) != null, "原采购计划不存在或无权访问");
                require(projectMapper.selectByIdForUpdate(doc.getProjectId()) != null, "原项目不存在或无权访问");
            }
            return new Source(type, id, doc.getProjectId(), doc.getInboundNo(), doc.getStatus());
        }
        require(PRODUCT_INBOUND.equals(type), "不支持该原入库类型");
        ProjectProductInboundDO before = productMapper.selectById(id);
        require(before != null && Objects.equals(before.getTenantId(), TenantContextHolder.getTenantId()), "原验收入库单不存在或无权访问");
        // 原验收冲销顺序：非锁定读单据 → 项目 → 单据；不能由批次helper先抢单据再抢项目。
        require(projectMapper.selectByIdForUpdate(before.getProjectId()) != null, "原项目不存在或无权访问");
        ProjectProductInboundDO doc = productMapper.selectByIdForUpdate(id);
        require(doc != null && Objects.equals(before.getProjectId(), doc.getProjectId()), "原验收入库项目关联已变化");
        return new Source(type, id, doc.getProjectId(), doc.getInboundNo(), doc.getStatus());
    }

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public List<ProjectStockBatchDO> requireUnused(Source source, Long warehouseId) {
        require(ProjectInboundStatusEnum.CONFIRMED.getStatus().equals(source.getStatus()), "原入库单未确认或已经冲销");
        List<Long> ids = inboundBatchService.requireExistingForInbound(source.getType(), source.getId(), warehouseId);
        Long tenant = TenantContextHolder.getTenantId();
        List<ProjectStockBatchDO> batches = new ArrayList<>();
        for (Long id : ids) {
            ProjectStockBatchDO batch = fifoMapper.lockBatch(tenant, id);
            require(batch != null && !Boolean.TRUE.equals(batch.getDeleted()) && batch.getRemainingQty() != null
                    && batch.getRemainingQty().compareTo(batch.getInboundQty()) == 0
                    && factsMapper.lockConsumptions(tenant, id).isEmpty(), "原入库单已有领用或批次数量异常，不能数量冲销");
            traceService.traceBatch(warehouseId, id);
            batches.add(batch);
        }
        return batches;
    }

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void execute(Source source, List<ProjectStockBatchDO> batches, Long operator, String reason) {
        if (PURCHASE_INBOUND.equals(source.getType())) purchaseService.reverse(source.getId(), operator, reason);
        else productService.reverseProductInbound(source.getId(), operator, reason);
        for (ProjectStockBatchDO batch : batches) require(fifoMapper.decreaseBatch(TenantContextHolder.getTenantId(),
                batch.getId(), batch.getInboundQty(), operator.toString()) == 1, "原批次冲销写入数量异常，已取消操作");
    }

    private void require(boolean valid, String reason) {
        if (!valid) throw new ServiceException(BAD_REQUEST.getCode(), "入库数量冲销失败：" + reason);
    }

    @Data @AllArgsConstructor
    public static class Source {
        private String type;
        private Long id;
        private Long projectId;
        private String number;
        private String status;
    }
}
