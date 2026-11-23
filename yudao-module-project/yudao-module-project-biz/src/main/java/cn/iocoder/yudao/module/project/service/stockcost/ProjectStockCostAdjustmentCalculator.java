package cn.iocoder.yudao.module.project.service.stockcost;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.*;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentStatePolicy.require;

/** 无持久化副作用；完整乘积汇总一次取八位。 */
public final class ProjectStockCostAdjustmentCalculator {
    private ProjectStockCostAdjustmentCalculator() {}
    /** 预览与实际入账共用整单口径；仅目标批次换价，不改变其他耗用批次。 */
    public static ProjectStockCostImpactDO impact(ProjectStockCostAdjustmentDO adjustment,
            ProjectMaterialRequisitionDO requisition, List<ProjectStockBatchConsumptionDO> allocations,
            Map<Long,ProjectStockBatchDO> batches) {
        require(allocations!=null && !allocations.isEmpty(),"受影响领料耗用明细缺失");
        BigDecimal before=BigDecimal.ZERO,after=BigDecimal.ZERO,quantity=BigDecimal.ZERO;
        Set<Long> seen=new HashSet<>();
        for(ProjectStockBatchConsumptionDO allocation:allocations){
            ProjectStockBatchDO batch=batches.get(allocation.getBatchId());
            require(allocation.getId()!=null && seen.add(allocation.getId()) && !Boolean.TRUE.equals(allocation.getDeleted())
                    && Objects.equals(allocation.getBizId(),requisition.getId()) && "material_requisition".equals(allocation.getBizType())
                    && batch!=null && !Boolean.TRUE.equals(batch.getDeleted()) && allocation.getQty()!=null && allocation.getQty().signum()>0,
                    "受影响领料耗用或批次关联异常");
            BigDecimal price=batch.getEffectiveUnitPrice();
            before=before.add(product(allocation.getQty(),price));
            if(Objects.equals(allocation.getBatchId(),adjustment.getBatchId())){
                quantity=quantity.add(allocation.getQty());price=targetPrice(adjustment);
            }
            after=after.add(product(allocation.getQty(),price));
        }
        require(quantity.signum()>0,"受影响领料未耗用目标批次");
        BigDecimal oldAmount=booking(Collections.singletonList(before)),newAmount=booking(Collections.singletonList(after));
        return ProjectStockCostImpactDO.builder().adjustmentId(adjustment.getId()).requisitionId(requisition.getId()).requisitionNo(requisition.getRequisitionNo())
                .ownerType(requisition.getProjectId()==null?"company":"project").projectId(requisition.getProjectId())
                .sourceType(requisition.getProjectId()==null?"MATERIAL_REQUISITION":"material_requisition").sourceId(requisition.getId())
                .consumedQty(quantity).beforeCalculationAmount(before).afterCalculationAmount(after)
                .beforeAmount(oldAmount).afterAmount(newAmount).differenceAmount(newAmount.subtract(oldAmount)).build();
    }
    public static BigDecimal product(BigDecimal quantity, BigDecimal price) {
        require(fits(quantity,18,4) && quantity.signum()>=0,"数量必须完整有效且最多4位小数");
        require(fits(price,24,8) && price.signum()>=0,"单价必须完整有效且最多8位小数");
        BigDecimal result=quantity.multiply(price);
        require(fits(result,42,12),"计算金额超出保存范围");
        return result;
    }
    public static BigDecimal booking(Collection<BigDecimal> values) {
        require(values!=null,"计算明细缺失");
        BigDecimal total=BigDecimal.ZERO;
        for(BigDecimal value:values){require(value!=null && value.signum()>=0,"计算明细金额异常");total=total.add(value);}
        BigDecimal result=ProjectTaxMoney.detail(total);
        require(fits(result,24,8),"入账金额超出保存范围");return result;
    }
    public static BigDecimal targetPrice(ProjectStockCostAdjustmentDO adjustment) {
        return ProjectTaxMoney.effective(adjustment.getTargetUnitPrice(),adjustment.getNetTargetUnitPrice());
    }
    static BigDecimal grossPrice(ProjectStockBatchDO batch) {
        return batch.getEffectiveGrossUnitPrice()==null?batch.getEffectiveUnitPrice():batch.getEffectiveGrossUnitPrice();
    }
    /** 迁移前的领料首次调价以原入账额为差额基准。 */
    public static void useStoredBefore(ProjectStockCostImpactDO impact,BigDecimal stored,boolean legacy) {
        require(stored!=null && (stored.compareTo(impact.getBeforeAmount())==0
                || legacy && stored.compareTo(legacyBooking(impact.getBeforeCalculationAmount()))==0),
                "原领料有效成本与完整耗用金额不一致");
        impact.setBeforeAmount(stored);
        impact.setDifferenceAmount(impact.getAfterAmount().subtract(stored));
    }
    static boolean hasLegacyBooking(List<ProjectStockBatchConsumptionDO> allocations,Map<Long,ProjectStockBatchDO> batches) {
        for(ProjectStockBatchConsumptionDO allocation:allocations){
            ProjectStockBatchDO batch=batches.get(allocation.getBatchId());
            if(allocation.getTaxRate()!=null || (batch!=null && batch.getEffectiveAdjustmentId()!=null))return false;
        }
        return true;
    }
    static BigDecimal legacyBooking(BigDecimal amount) {
        return amount.setScale(2,RoundingMode.HALF_UP);
    }
    public static boolean fits(BigDecimal value,int precision,int scale) {
        if(value==null)return false;
        BigDecimal v=value.stripTrailingZeros();
        return Math.max(v.scale(),0)<=scale && v.precision()-v.scale()<=precision-scale;
    }
}
