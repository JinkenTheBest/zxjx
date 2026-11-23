package cn.iocoder.yudao.module.project.service.stockcost;

import cn.iocoder.yudao.module.project.controller.admin.stockcost.vo.ProjectStockCostAdjustmentRespVO.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.*;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.companycost.ProjectCompanyCostDO;
import cn.iocoder.yudao.module.project.dal.mysql.stockcost.*;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockFifoMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.companycost.ProjectCompanyCostMapper;
import org.springframework.stereotype.Component;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentQueryService.require;

/** 仅由授权详情调用；在外层只读RR事务内计算，无写入、无补账、无锁查询。 */
@Component
public class ProjectStockCostImpactPreviewService {
    @Resource private ProjectStockCostImpactPreviewMapper mapper;
    @Resource private ProjectStockCostAdjustmentQueryMapper queryMapper;
    @Resource private ProjectStockFifoMapper fifoMapper;
    @Resource private ProjectCostLedgerMapper costMapper;
    @Resource private ProjectCompanyCostMapper companyMapper;
    @Resource private ProjectStockCostImpactBatchQuery batchQuery;

    ImpactPreview preview(Long tenant,ProjectStockCostAdjustmentDO adjustment,ProjectStockBatchDO target) {
        ImpactPreview result=new ImpactPreview();result.setImpacts(new ArrayList<>());
        BigDecimal before=ProjectStockCostAdjustmentCalculator.product(target.getRemainingQty(),target.getEffectiveUnitPrice());
        BigDecimal after=ProjectStockCostAdjustmentCalculator.product(target.getRemainingQty(),ProjectStockCostAdjustmentCalculator.targetPrice(adjustment));
        result.setBeforeInventoryAmount(before.toPlainString());result.setAfterInventoryAmount(after.toPlainString());
        result.setInventoryDifferenceAmount(after.subtract(before).toPlainString());
        Set<Long> ids=new TreeSet<>();
        for(ProjectStockBatchConsumptionDO row:mapper.affected(tenant,adjustment.getBatchId())){
            require(!Boolean.TRUE.equals(row.getDeleted()) && Objects.equals(row.getBatchId(),adjustment.getBatchId()),"批次耗用关联已失效");
            if("material_requisition".equals(row.getBizType())){require(row.getBizId()!=null,"批次耗用缺少领料单关联");ids.add(row.getBizId());}
        }
        Map<Long,ProjectStockBatchDO> batches=new HashMap<>();batches.put(target.getId(),target);
        for(Long id:ids){
            ProjectMaterialRequisitionDO requisition=mapper.requisition(tenant,id);
            require(requisition!=null && !Boolean.TRUE.equals(requisition.getDeleted()) && "confirmed".equals(requisition.getApprovalStatus()),"预计受影响领料不是有效出库单");
            List<ProjectStockBatchConsumptionDO> allocations=fifoMapper.readDocumentConsumptions(tenant,"material_requisition",id);
            for(ProjectStockBatchConsumptionDO row:allocations){
                if(!batches.containsKey(row.getBatchId())){
                    ProjectStockBatchDO batch=queryMapper.batch(tenant,row.getBatchId());require(batch!=null,"预计受影响领料的耗用批次缺失");
                    batches.put(row.getBatchId(),batch);
                }
            }
            List<ProjectStockLedgerDO> ledgers=fifoMapper.readDocumentLedgers(tenant,"material_requisition",id);
            ProjectStockCostAdjustmentFacts.verifyAllocationFacts(requisition,allocations,batches,ledgers);
            List<Long> ledgerIds=new ArrayList<>();for(ProjectStockLedgerDO ledger:ledgers)ledgerIds.add(ledger.getId());
            require(mapper.reversals(tenant,ledgerIds)==0,"预计受影响领料存在冲销事实");
            ProjectStockCostImpactDO calculated=ProjectStockCostAdjustmentCalculator.impact(adjustment,requisition,allocations,batches);
            attachCost(tenant,requisition,calculated,ProjectStockCostAdjustmentCalculator.hasLegacyBooking(allocations,batches));
            Impact impact=ProjectStockCostAdjustmentQueryService.copy(calculated,new Impact());
            batchQuery.preview(tenant,adjustment,impact,allocations,batches);
            if(requisition.getProjectId()!=null){
                String name=queryMapper.projectName(tenant,requisition.getProjectId());require(name!=null,"预计受影响项目不存在");impact.setProjectName(name);
            }
            result.getImpacts().add(impact);
        }
        return result;
    }

    private void attachCost(Long tenant,ProjectMaterialRequisitionDO source,ProjectStockCostImpactDO impact,boolean legacy){
        if(source.getProjectId()==null){
            List<ProjectCompanyCostDO> rows=companyMapper.readMaterialRequisition(tenant,source.getId());
            require(rows.size()==1,"预计受影响的原公司成本缺失或重复");ProjectCompanyCostDO cost=rows.get(0);
            require(!Boolean.TRUE.equals(cost.getDeleted()) && "material".equals(cost.getCostType())
                    && Objects.equals(cost.getSourceDocumentId(),source.getId()) && cost.getOccurDate()!=null,"预计受影响的公司有效成本与耗用事实不一致");
            ProjectStockCostAdjustmentCalculator.useStoredBefore(impact,cost.getAmount(),legacy);
            impact.setCostLedgerId(cost.getId());impact.setOccurDate(cost.getOccurDate());
        }else{
            List<ProjectCostLedgerDO> rows=costMapper.readMaterialRequisition(tenant,source.getId());
            require(rows.size()==1,"预计受影响的原项目成本缺失或重复");ProjectCostLedgerDO cost=rows.get(0);
            require(!Boolean.TRUE.equals(cost.getDeleted()) && !Boolean.TRUE.equals(cost.getReverseFlag()) && cost.getReverseSourceId()==null
                    && "material".equals(cost.getCostType()) && Objects.equals(cost.getProjectId(),source.getProjectId())
                    && Objects.equals(cost.getSourceDocumentId(),source.getId()) && cost.getOccurDate()!=null,"预计受影响的项目有效成本与耗用事实不一致");
            ProjectStockCostAdjustmentCalculator.useStoredBefore(impact,cost.getAmount(),legacy);
            impact.setCostLedgerId(cost.getId());impact.setOccurDate(cost.getOccurDate());
        }
    }
}
