package cn.iocoder.yudao.module.project.service.stockcost;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchDO;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.*;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.ProjectStockCostAdjustmentDO;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.*;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.stockcost.ProjectStockCostAdjustmentProcessMapper;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.util.*;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentProcessGate.require;

@Service
public class ProjectStockCostAdjustmentSourceService {
    @Resource private ProjectPurchaseInboundMapper inboundMapper;
    @Resource private ProjectPurchaseInboundItemMapper itemMapper;
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private ProjectStockCostAdjustmentProcessMapper mapper;

    public ProjectStockCostAdjustmentDO readSource(ProjectStockCostAdjustmentCommandDTO.SaveDraft command) {
        require(command!=null && command.getSourceDocumentId()!=null && command.getSourceItemId()!=null && command.getWarehouseId()!=null,"原入库、明细及仓库不能为空");
        ProjectPurchaseInboundDO header=inboundMapper.selectByIdForUpdate(command.getSourceDocumentId());
        require(header!=null && "confirmed".equals(header.getStatus()),"原采购入库不存在、无权访问或尚未确认");
        if(header.getProjectId()!=null) require(projectMapper.selectById(header.getProjectId())!=null,"原采购入库项目不存在或无权访问");
        ProjectPurchaseInboundItemDO item=itemMapper.selectById(command.getSourceItemId());
        require(item!=null && Objects.equals(item.getInboundId(),header.getId()) && Objects.equals(item.getWarehouseId(),command.getWarehouseId()),"原采购入库明细或仓库关联不符");
        List<ProjectStockBatchDO> batches=mapper.sourceBatches(TenantContextHolder.getRequiredTenantId(),header.getId(),item.getId());
        require(batches.size()==1,"原入库明细缺少唯一真实批次");
        ProjectStockBatchDO b=batches.get(0);
        require(Objects.equals(b.getWarehouseId(),item.getWarehouseId()) && Objects.equals(b.getMaterialId(),item.getMaterialId())
                && Objects.equals(b.getPurchasePlanItemId(),item.getPlanItemId()) && b.getInboundQty()!=null && item.getQty()!=null
                && b.getInboundQty().signum()>0 && b.getInboundQty().compareTo(item.getQty())==0,"原入库明细与真实批次数量、采购明细或物料不符");
        return ProjectStockCostAdjustmentDO.builder().sourceDocumentId(header.getId()).sourceDocumentNo(header.getInboundNo())
                .sourceItemId(item.getId()).purchasePlanItemId(item.getPlanItemId()).batchId(b.getId()).warehouseId(b.getWarehouseId())
                .warehouseCode(b.getWarehouseCode()).warehouseName(b.getWarehouseName()).materialId(b.getMaterialId())
                .materialCode(b.getMaterialCode()).materialName(b.getMaterialName()).specModel(b.getSpecModel()).unit(b.getUnit())
                .inboundQty(b.getInboundQty()).originalUnitPrice(b.getOriginalUnitPrice()).build();
    }
}
