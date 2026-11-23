package cn.iocoder.yudao.module.project.service.stockcost;

import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.*;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.*;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockFifoMapper;
import cn.iocoder.yudao.module.project.dal.mysql.stockcost.ProjectStockCostAdjustmentPostingMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import org.springframework.stereotype.Component;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentStatePolicy.*;

/** 调整所需的整单锁集合和不可变来源核验；不修改库存或成本。 */
@Component
public class ProjectStockCostAdjustmentFacts {
    @Resource private ProjectStockCostAdjustmentPostingMapper mapper;
    @Resource private ProjectStockFifoMapper fifoMapper;
    public static final class Locked {
        public final Map<Long,ProjectMaterialRequisitionDO> requisitions=new TreeMap<>();
        public final Map<Long,List<ProjectStockBatchConsumptionDO>> allocations=new TreeMap<>();
        public final Map<Long,ProjectStockBatchDO> batches=new TreeMap<>();
    }
    public Locked lock(Long tenant,ProjectStockCostAdjustmentDO a,List<ProjectStockCostImpactDO> replay) {
        SortedSet<Long> ids=new TreeSet<>();
        if(replay==null)ids.addAll(affected(mapper.discover(tenant,a.getBatchId())));
        else for(ProjectStockCostImpactDO i:replay)require(ids.add(i.getRequisitionId()),"原影响记录重复");
        Locked facts=new Locked();SortedSet<Long> projects=new TreeSet<>();SortedSet<Long> batchIds=new TreeSet<>();batchIds.add(a.getBatchId());
        for(Long id:ids){
            ProjectMaterialRequisitionDO r=mapper.lockRequisition(tenant,id);
            require(r!=null && !Boolean.TRUE.equals(r.getDeleted()) && "confirmed".equals(r.getApprovalStatus()),"受影响领料单不是有效出库单");
            facts.requisitions.put(id,r);if(r.getProjectId()!=null)projects.add(r.getProjectId());
        }
        for(Long id:projects)require(mapper.lockProject(tenant,id)!=null,"受影响项目不存在");
        // 普通读只发现整单锁集合；先锁耗用范围会与新FIFO的物料→耗用顺序反转。
        Map<Long,Map<Long,Long>> discovered=new TreeMap<>();
        for(Long id:ids){
            List<ProjectStockBatchConsumptionDO> rows=fifoMapper.readDocumentConsumptions(tenant,ProjectBizTypeConstants.MATERIAL_REQUISITION,id);
            if(rows.isEmpty())throw new AffectedScopeChangedException();
            discovered.put(id,identities(rows));for(ProjectStockBatchConsumptionDO row:rows)batchIds.add(row.getBatchId());
        }
        SortedSet<Long> warehouses=new TreeSet<>(),materials=new TreeSet<>();
        for(Long id:batchIds){
            ProjectStockBatchDO b=mapper.readBatch(tenant,id);
            // 元数据在早期快照中不存在时必须回滚整笔，不能反向加批次锁。
            if(b==null)throw new AffectedScopeChangedException();
            require(!Boolean.TRUE.equals(b.getDeleted()),"耗用批次已失效");warehouses.add(b.getWarehouseId());materials.add(b.getMaterialId());
        }
        for(Long id:warehouses)require(mapper.lockWarehouse(tenant,id)!=null,"原仓库不存在");
        for(Long id:materials)require(mapper.lockMaterial(tenant,id)!=null,"原物料不存在");
        // 物料锁齐后才做当前读；旧RR快照若遗漏行或批次，整笔回滚，禁止反向补锁。
        for(Long id:ids){
            List<ProjectStockBatchConsumptionDO> rows=fifoMapper.lockDocumentConsumptions(tenant,ProjectBizTypeConstants.MATERIAL_REQUISITION,id);
            if(!discovered.get(id).equals(identities(rows)))throw new AffectedScopeChangedException();
            facts.allocations.put(id,rows);
        }
        if(replay==null && !ids.equals(affected(mapper.currentAffected(tenant,a.getBatchId()))))throw new AffectedScopeChangedException();
        for(Long id:materials)fifoMapper.lockBalances(tenant,id);
        for(Long id:batchIds){ProjectStockBatchDO b=fifoMapper.lockBatch(tenant,id);require(b!=null && !Boolean.TRUE.equals(b.getDeleted()),"原批次不存在");facts.batches.put(id,b);}
        verifySource(tenant,a,facts.batches.get(a.getBatchId()));
        for(Long id:ids)verifyAllocations(tenant,facts.requisitions.get(id),facts.allocations.get(id),facts.batches);
        return facts;
    }
    private Map<Long,Long> identities(List<ProjectStockBatchConsumptionDO> rows){
        Map<Long,Long> ids=new TreeMap<>();
        for(ProjectStockBatchConsumptionDO row:rows)require(row.getId()!=null && row.getBatchId()!=null
                && ids.put(row.getId(),row.getBatchId())==null,"原耗用行或批次关联异常");
        return ids;
    }
    private SortedSet<Long> affected(List<ProjectStockBatchConsumptionDO> rows){
        SortedSet<Long> ids=new TreeSet<>();
        for(ProjectStockBatchConsumptionDO c:rows){require(!Boolean.TRUE.equals(c.getDeleted()),"批次耗用已失效");if(ProjectBizTypeConstants.MATERIAL_REQUISITION.equals(c.getBizType()))ids.add(c.getBizId());}
        return ids;
    }
    private void verifySource(Long tenant,ProjectStockCostAdjustmentDO a,ProjectStockBatchDO b){
        require(ProjectBizTypeConstants.PURCHASE_INBOUND.equals(b.getSourceType()) && Objects.equals(a.getSourceItemId(),b.getSourceId())
                && Objects.equals(a.getSourceDocumentId(),b.getSourceDocumentId()) && Objects.equals(a.getPurchasePlanItemId(),b.getPurchasePlanItemId())
                && Objects.equals(a.getWarehouseId(),b.getWarehouseId()) && Objects.equals(a.getMaterialId(),b.getMaterialId())
                && eq(a.getInboundQty(),b.getInboundQty()) && eq(a.getOriginalUnitPrice(),b.getOriginalUnitPrice()),"原采购批次关联或完整数量不一致");
        require(b.getRemainingQty()!=null && b.getRemainingQty().signum()>=0 && b.getRemainingQty().compareTo(b.getInboundQty())<=0
                && b.getPriceVersion()!=null && b.getPriceVersion()>=0,"批次数量或价格版本异常");
        ProjectPurchaseInboundDO source=mapper.readSource(tenant,a.getSourceDocumentId());
        ProjectPurchaseInboundItemDO item=mapper.readSourceItem(tenant,a.getSourceItemId());
        require(source!=null && item!=null && !Boolean.TRUE.equals(source.getDeleted()) && !Boolean.TRUE.equals(item.getDeleted())
                && Objects.equals(source.getInboundNo(),a.getSourceDocumentNo()) && Objects.equals(item.getInboundId(),source.getId())
                && Objects.equals(item.getPlanItemId(),a.getPurchasePlanItemId()) && Objects.equals(item.getWarehouseId(),a.getWarehouseId())
                && Objects.equals(item.getMaterialId(),a.getMaterialId()) && eq(item.getQty(),a.getInboundQty()) && eq(item.getUnitPrice(),a.getOriginalUnitPrice()),"原采购入库事实不完整");
        ProjectStockLedgerDO ledger=fifoMapper.lockLedger(tenant,b.getStockLedgerId());
        require(ledger!=null && !Boolean.TRUE.equals(ledger.getDeleted()) && !Boolean.TRUE.equals(ledger.getReverseFlag()) && ledger.getReverseSourceId()==null
                && "in".equals(ledger.getDirection()) && ProjectBizTypeConstants.PURCHASE_INBOUND.equals(ledger.getBizType())
                && Objects.equals(ledger.getBizId(),source.getId()) && Objects.equals(ledger.getBizItemId(),item.getId())
                && Objects.equals(ledger.getMaterialId(),b.getMaterialId()) && Objects.equals(ledger.getWarehouseCode(),b.getWarehouseCode())
                && eq(ledger.getChangeQty(),b.getInboundQty()) && eq(ledger.getUnitPrice(),b.getOriginalUnitPrice())
                && eq(ledger.getAmount(),b.getInboundQty().multiply(b.getOriginalUnitPrice())),"原入库流水与批次不一致");
        require(fifoMapper.lockReversals(tenant,Collections.singletonList(ledger.getId())).isEmpty(),"原入库已数量冲销，不能调价");
    }
    private void verifyAllocations(Long tenant,ProjectMaterialRequisitionDO r,List<ProjectStockBatchConsumptionDO> rows,Map<Long,ProjectStockBatchDO> batches){
        List<ProjectStockLedgerDO> ledgers=fifoMapper.lockDocumentLedgers(tenant,ProjectBizTypeConstants.MATERIAL_REQUISITION,r.getId());
        verifyAllocationFacts(r,rows,batches,ledgers);
        require(fifoMapper.lockReversals(tenant,new ArrayList<>(ledgers.stream().collect(java.util.stream.Collectors.toMap(ProjectStockLedgerDO::getId,l->l)).keySet())).isEmpty(),"原领料存在冲销事实");
    }
    /** 只校验已读取事实；预览使用无锁读，入账沿用原锁读。 */
    static void verifyAllocationFacts(ProjectMaterialRequisitionDO r,List<ProjectStockBatchConsumptionDO> rows,
            Map<Long,ProjectStockBatchDO> batches,List<ProjectStockLedgerDO> ledgers){
        require(rows!=null && !rows.isEmpty() && ledgers!=null && !ledgers.isEmpty(),"领料耗用或出库流水缺失");
        Map<Long,ProjectStockLedgerDO> byId=new HashMap<>();for(ProjectStockLedgerDO l:ledgers)require(byId.put(l.getId(),l)==null,"领料流水重复");
        for(ProjectStockBatchConsumptionDO c:rows){
            ProjectStockLedgerDO l=byId.remove(c.getStockLedgerId());ProjectStockBatchDO b=batches.get(c.getBatchId());
            require(l!=null && b!=null && !Boolean.TRUE.equals(c.getDeleted()) && !Boolean.TRUE.equals(l.getDeleted()) && c.getQty()!=null && c.getQty().signum()>0
                    && Objects.equals(c.getBizId(),r.getId()) && Objects.equals(c.getBizItemId(),l.getBizItemId()) && Objects.equals(c.getBizType(),l.getBizType())
                    && Objects.equals(l.getBizId(),r.getId()) && Objects.equals(l.getProjectId(),r.getProjectId()==null?0L:r.getProjectId())
                    && Objects.equals(l.getMaterialId(),b.getMaterialId()) && Objects.equals(l.getWarehouseCode(),b.getWarehouseCode())
                    && "out".equals(l.getDirection()) && !Boolean.TRUE.equals(l.getReverseFlag()) && l.getReverseSourceId()==null
                    && eq(c.getQty().negate(),l.getChangeQty()) && eq(c.getUnitPrice(),l.getUnitPrice())
                    && cn.iocoder.yudao.module.project.service.material.ProjectStockFifoFacts.taxMatches(c,l)
                    && eq(ProjectStockCostAdjustmentCalculator.product(c.getQty(),c.getUnitPrice()),c.getAmount()) && eq(c.getAmount(),l.getAmount()),"领料耗用与原流水关联、数量或金额不一致");
        }
        require(byId.isEmpty(),"领料存在未关联耗用的流水");
    }
    public static boolean eq(BigDecimal a,BigDecimal b){return a!=null && b!=null && a.compareTo(b)==0;}
}
