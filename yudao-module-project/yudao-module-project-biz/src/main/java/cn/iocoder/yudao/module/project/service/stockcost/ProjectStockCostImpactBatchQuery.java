package cn.iocoder.yudao.module.project.service.stockcost;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.stockcost.vo.ProjectStockCostAdjustmentRespVO.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.ProjectStockCostAdjustmentDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.stockcost.ProjectStockCostAdjustmentQueryMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentQueryService.require;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentFacts.eq;

/** 在授权详情的只读事务中组装完整领料批次，绝不把当前价用于历史入账明细。 */
@Component @Slf4j
public class ProjectStockCostImpactBatchQuery {
    @Resource private ProjectStockCostAdjustmentQueryMapper queryMapper;
    @Resource private ProjectStockFifoMapper fifoMapper;
    @Resource private ProjectStockBatchFactsMapper sourceMapper;
    @Resource private ProjectStockBatchPriceRevisionMapper revisionMapper;

    void preview(Long tenant,ProjectStockCostAdjustmentDO adjustment,Impact impact,
                 List<ProjectStockBatchConsumptionDO> allocations,Map<Long,ProjectStockBatchDO> batches){
        fill(tenant,adjustment,impact,allocations,batches,false);
    }

    void posted(Long tenant,ProjectStockCostAdjustmentDO adjustment,Impact impact){
        try {
            List<ProjectStockBatchConsumptionDO> allocations=fifoMapper.readDocumentConsumptions(tenant,"material_requisition",Long.valueOf(impact.getRequisitionId()));
            Map<Long,ProjectStockBatchDO> batches=new HashMap<>();
            for(ProjectStockBatchConsumptionDO row:allocations)if(!batches.containsKey(row.getBatchId()))batches.put(row.getBatchId(),queryMapper.batch(tenant,row.getBatchId()));
            fill(tenant,adjustment,impact,allocations,batches,true);
        } catch(ServiceException e){
            // 历史事实不足显性显示；原已入账整单金额仍来自不可变影响记录。
            impact.setBatches(Collections.emptyList());impact.setBatchDetailsError(e.getMessage());
            log.warn("成本调整领料批次明细读取失败：调整单={}，领料单={}，原因={}",adjustment.getId(),impact.getRequisitionId(),e.getMessage());
        }
    }

    private void fill(Long tenant,ProjectStockCostAdjustmentDO adjustment,Impact impact,
                      List<ProjectStockBatchConsumptionDO> allocations,Map<Long,ProjectStockBatchDO> batches,boolean historical){
        require(!allocations.isEmpty(),"领料批次明细缺失");
        Map<Long,BigDecimal> quantities=new LinkedHashMap<>();Set<Long> seen=new HashSet<>();
        for(ProjectStockBatchConsumptionDO row:allocations){
            require(row.getId()!=null && seen.add(row.getId()) && !Boolean.TRUE.equals(row.getDeleted())
                    && "material_requisition".equals(row.getBizType()) && Objects.equals(String.valueOf(row.getBizId()),impact.getRequisitionId())
                    && row.getBatchId()!=null && row.getQty()!=null && row.getQty().signum()>0,"领料批次耗用明细无效或重复");
            quantities.merge(row.getBatchId(),row.getQty(),BigDecimal::add);
        }
        List<ImpactBatch> result=new ArrayList<>();BigDecimal before=BigDecimal.ZERO,after=BigDecimal.ZERO,targetQty=BigDecimal.ZERO;
        for(Map.Entry<Long,BigDecimal> entry:quantities.entrySet()){
            ProjectStockBatchDO batch=batches.get(entry.getKey());require(batch!=null && !Boolean.TRUE.equals(batch.getDeleted()),"领料批次事实缺失");
            boolean adjusted=Objects.equals(batch.getId(),adjustment.getBatchId());
            BigDecimal oldPrice=historical?historicalPrice(tenant,adjustment,batch):batch.getEffectiveUnitPrice();
            BigDecimal newPrice=adjusted?adjustment.getTargetUnitPrice():oldPrice;
            BigDecimal oldAmount=ProjectStockCostAdjustmentCalculator.product(entry.getValue(),oldPrice);
            BigDecimal newAmount=ProjectStockCostAdjustmentCalculator.product(entry.getValue(),newPrice);
            ImpactBatch value=new ImpactBatch();value.setBatchId(String.valueOf(batch.getId()));value.setAdjusted(adjusted);
            value.setMaterialName(batch.getMaterialName());value.setWarehouseName(batch.getWarehouseName());value.setUnit(batch.getUnit());
            value.setSourceDocumentNo(sourceNo(tenant,batch));value.setConsumedQty(entry.getValue().toPlainString());
            value.setBeforeUnitPrice(oldPrice.toPlainString());value.setAfterUnitPrice(newPrice.toPlainString());
            value.setBeforeCalculationAmount(oldAmount.toPlainString());value.setAfterCalculationAmount(newAmount.toPlainString());
            BigDecimal oldDisplay=ProjectStockCostAdjustmentCalculator.booking(Collections.singletonList(oldAmount)),newDisplay=ProjectStockCostAdjustmentCalculator.booking(Collections.singletonList(newAmount));
            value.setBeforeAmount(oldDisplay.toPlainString());value.setAfterAmount(newDisplay.toPlainString());value.setDifferenceAmount(newDisplay.subtract(oldDisplay).toPlainString());
            result.add(value);before=before.add(oldAmount);after=after.add(newAmount);if(adjusted)targetQty=targetQty.add(entry.getValue());
        }
        require(targetQty.signum()>0 && eq(targetQty,new BigDecimal(impact.getConsumedQty()))
                && eq(before,new BigDecimal(impact.getBeforeCalculationAmount())) && eq(after,new BigDecimal(impact.getAfterCalculationAmount())),"领料批次明细与整单成本记录不一致");
        impact.setBatches(result);impact.setBatchDetailsError(null);
    }

    private BigDecimal historicalPrice(Long tenant,ProjectStockCostAdjustmentDO adjustment,ProjectStockBatchDO batch){
        require(adjustment.getFinanceTime()!=null && batch.getOriginalUnitPrice()!=null && batch.getPriceVersion()!=null,"历史批次价格依据缺失");
        BigDecimal current=batch.getOriginalUnitPrice(),atTime=current;int version=0;
        for(ProjectStockBatchPriceRevisionDO revision:revisionMapper.selectByBatchId(tenant,batch.getId())){
            require(!Boolean.TRUE.equals(revision.getDeleted()) && Objects.equals(revision.getBatchId(),batch.getId())
                    && Objects.equals(revision.getVersion(),++version) && eq(current,revision.getBeforeUnitPrice())
                    && revision.getAfterUnitPrice()!=null && revision.getCreateTime()!=null,"历史批次价格版本不完整");
            current=revision.getAfterUnitPrice();
            if(!Objects.equals(batch.getId(),adjustment.getBatchId())){
                require(!revision.getCreateTime().equals(adjustment.getFinanceTime()),"同秒历史调价顺序无法确定，批次金额需核对原入账记录");
                if(revision.getCreateTime().isBefore(adjustment.getFinanceTime()))atTime=current;
            }
        }
        require(version==batch.getPriceVersion() && eq(current,batch.getEffectiveUnitPrice()),"历史批次价格版本与当前事实不一致");
        return Objects.equals(batch.getId(),adjustment.getBatchId())?adjustment.getBeforeUnitPrice():atTime;
    }

    private String sourceNo(Long tenant,ProjectStockBatchDO batch){
        if(ProjectStockBatchDO.SOURCE_STOCK_INITIALIZATION.equals(batch.getSourceType()))return "首次库存初始化";
        ProjectStockBatchFactsMapper.SourceFact source=null;
        if("project_purchase_inbound".equals(batch.getSourceType()))source=sourceMapper.selectPurchaseInbound(tenant,batch.getSourceDocumentId());
        else if("project_product_inbound".equals(batch.getSourceType()))source=sourceMapper.selectProductInbound(tenant,batch.getSourceDocumentId());
        return source==null?null:source.getDocumentNo();
    }
}
