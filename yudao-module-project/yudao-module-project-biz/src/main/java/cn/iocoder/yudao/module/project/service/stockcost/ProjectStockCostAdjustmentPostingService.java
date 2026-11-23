package cn.iocoder.yudao.module.project.service.stockcost;

import cn.hutool.core.bean.BeanUtil;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.ProjectCreateOnlyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.*;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.mysql.stockcost.*;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBatchPriceRevisionMapper;
import cn.iocoder.yudao.module.project.service.cost.ProjectMaterialRequisitionCostRevisionService;
import cn.iocoder.yudao.module.project.service.operationlog.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentStatePolicy.*;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentFacts.eq;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentPostingDTO.*;

/** 仅原子过账；调用方先完成角色/流程授权，事务必须覆盖审批状态。 */
@Service @Slf4j
public class ProjectStockCostAdjustmentPostingService {
    @Resource private ProjectStockCostAdjustmentPostingMapper postingMapper;
    @Resource private ProjectStockCostAdjustmentMapper adjustmentMapper;
    @Resource private ProjectStockCostVoucherMapper voucherMapper;
    @Resource private ProjectStockCostImpactMapper impactMapper;
    @Resource private ProjectStockBatchPriceRevisionMapper priceRevisionMapper;
    @Resource private ProjectStockCostAdjustmentFacts facts;
    @Resource private ProjectMaterialRequisitionCostRevisionService costs;
    @Resource private ProjectOperationLogService operationLogs;

    @Transactional(propagation=Propagation.MANDATORY,rollbackFor=Exception.class)
    public Result postInTransaction(Command command){
        require(TransactionSynchronizationManager.isActualTransactionActive(),"必须加入审批事务");
        require(command!=null && command.getAdjustmentId()!=null,"调整单不能为空");
        try{return DataPermissionUtils.executeIgnore(()->post(command));}
        catch(AffectedScopeChangedException e){log.warn("库存成本调整入账中止：影响集合变化，整笔事务需回滚");throw e;}
        catch(ServiceException e){log.warn("库存成本调整入账失败：{}",e.getMessage());throw e;}
        catch(RuntimeException e){log.error("库存成本调整入账失败：事实读取或保存异常，整笔事务回滚",e);require(false,"事实读取或保存失败，请核对后重试");throw e;}
    }
    private Result post(Command c){
        Long tenant=TenantContextHolder.getRequiredTenantId();
        ProjectStockCostAdjustmentDO a=postingMapper.lockAdjustment(tenant,c.getAdjustmentId());
        validate(a,c);
        if("posted".equals(a.getStatus()))return replay(tenant,a);
        ProjectStockCostAdjustmentFacts.Locked locked=facts.lock(tenant,a,null);
        ProjectStockBatchDO batch=locked.batches.get(a.getBatchId());
        Map<String,Object> before=BeanUtil.beanToMap(a);
        if(!Objects.equals(a.getCheckedPriceVersion(),batch.getPriceVersion()) || !eq(a.getCheckedUnitPrice(),batch.getEffectiveUnitPrice())){
            a.setStatus("warehouse_pending");a.setDecisionReason("批次价格已更新，请按最新价格重新核对");
            require(adjustmentMapper.updateById(a)==1,"重新核对状态保存失败");
            Map<String,Object> after=BeanUtil.beanToMap(a);after.put("latestUnitPrice",batch.getEffectiveUnitPrice());after.put("latestPriceVersion",batch.getPriceVersion());
            audit(a,c.getOperatorUserId(),"stock_cost_recheck_required","退回仓库重新核对",before,after);
            return Result.RECHECK_REQUIRED;
        }
        require(postingMapper.visibleFacts(tenant,a.getId())==0,"待入账申请已存在财务事实，禁止自动补写");
        require(batch.getPriceVersion()<Integer.MAX_VALUE,"价格版本超出保存范围");
        if(a.getTaxRate()==null)a.setTaxRate(BigDecimal.ZERO);
        LocalDateTime now=LocalDateTime.now().withNano(0);
        BigDecimal prior=batch.getEffectiveUnitPrice();
        BigDecimal target=ProjectStockCostAdjustmentCalculator.targetPrice(a);
        a.setBeforeGrossUnitPrice(ProjectStockCostAdjustmentCalculator.grossPrice(batch));
        a.setBeforeTaxRate(batch.getEffectiveTaxRate());
        a.setBeforeNetUnitPrice(batch.getEffectiveNetUnitPrice());
        a.setBeforeUnitPrice(prior);a.setBeforeAmount(ProjectStockCostAdjustmentCalculator.product(batch.getInboundQty(),prior));
        a.setAfterAmount(ProjectStockCostAdjustmentCalculator.product(batch.getInboundQty(),target));
        a.setDifferenceAmount(a.getAfterAmount().subtract(a.getBeforeAmount()));a.setRemainingQty(batch.getRemainingQty());
        a.setBeforeRemainingAmount(ProjectStockCostAdjustmentCalculator.product(batch.getRemainingQty(),prior));
        a.setAfterRemainingAmount(ProjectStockCostAdjustmentCalculator.product(batch.getRemainingQty(),target));
        voucher(tenant,a,"RED",batch.getInboundQty().negate(),prior,a.getBeforeAmount().negate(),c.getOperatorUserId(),now);
        voucher(tenant,a,"BLUE",batch.getInboundQty(),target,a.getAfterAmount(),c.getOperatorUserId(),now);
        for(ProjectMaterialRequisitionDO r:locked.requisitions.values()){
            ProjectStockCostImpactDO impact=calculate(a,r,locked);
            impact.setOperatorUserId(c.getOperatorUserId());
            boolean legacy=ProjectStockCostAdjustmentCalculator.hasLegacyBooking(locked.allocations.get(r.getId()),locked.batches);
            costs.revise(tenant,r,impact,a.getReason(),false,legacy);
            impact.setOperatorUserId(c.getOperatorUserId());impact.setOperateTime(now);stamp(impact,tenant,c.getOperatorUserId(),now);
            require(impactMapper.insert(impact)==1,"影响明细保存失败");
        }
        ProjectStockBatchPriceRevisionDO revision=ProjectStockBatchPriceRevisionDO.builder().batchId(batch.getId()).version(batch.getPriceVersion()+1)
                .costAdjustmentId(a.getId()).beforeUnitPrice(prior).afterUnitPrice(target)
                .beforeGrossUnitPrice(a.getBeforeGrossUnitPrice()).beforeTaxRate(a.getBeforeTaxRate()).beforeNetUnitPrice(a.getBeforeNetUnitPrice())
                .afterGrossUnitPrice(a.getTargetUnitPrice()).afterTaxRate(a.getTaxRate()).afterNetUnitPrice(a.getNetTargetUnitPrice()).reason(a.getReason()).build();
        stamp(revision,tenant,c.getOperatorUserId(),now);require(priceRevisionMapper.insert(revision)==1,"批次价格审计保存失败");
        require(postingMapper.changePrice(tenant,batch.getPriceVersion(),revision,String.valueOf(c.getOperatorUserId()))==1,"批次有效价格更新失败");
        a.setStatus("posted");a.setFinanceUserId(c.getOperatorUserId());a.setFinanceTime(now);
        require(adjustmentMapper.updateById(a)==1,"财务入账状态保存失败");
        Map<String,Object> after=BeanUtil.beanToMap(a);
        // 原影响集合固定为字符串ID，避免JSON大整数失真；以后新增耗用不改变本次审计。
        after.put("affectedRequisitionIds",locked.requisitions.keySet().stream().map(String::valueOf).collect(java.util.stream.Collectors.toList()));
        after.put("financeTime",a.getFinanceTime().toString());
        // 通用JSON Map会把小数读为Double，核验用十进制文本保留完整12位乘积。
        for(Map.Entry<String,Object> entry:after.entrySet())if(entry.getValue() instanceof BigDecimal)entry.setValue(((BigDecimal)entry.getValue()).toPlainString());
        audit(a,c.getOperatorUserId(),"stock_cost_post","库存成本调整入账",before,after);
        log.info("库存成本调整入账完成：调整单={}，影响领料数量={}，成功数量={}，失败数量=0",a.getId(),locked.requisitions.size(),locked.requisitions.size());
        return Result.POSTED;
    }
    private ProjectStockCostImpactDO calculate(ProjectStockCostAdjustmentDO a,ProjectMaterialRequisitionDO r,ProjectStockCostAdjustmentFacts.Locked locked){
        return ProjectStockCostAdjustmentCalculator.impact(a,r,locked.allocations.get(r.getId()),locked.batches);
    }
    private Result replay(Long tenant,ProjectStockCostAdjustmentDO a){
        require(a.getFinanceUserId()!=null && a.getFinanceTime()!=null && a.getBeforeUnitPrice()!=null,"原入账审计缺失");
        BigDecimal target=ProjectStockCostAdjustmentCalculator.targetPrice(a);
        List<ProjectStockCostImpactDO> impacts=postingMapper.impacts(tenant,a.getId());
        verifyPostingAudit(tenant,a,impacts);
        ProjectStockCostAdjustmentFacts.Locked locked=facts.lock(tenant,a,impacts);
        List<ProjectStockCostVoucherDO> vouchers=postingMapper.vouchers(tenant,a.getId());
        require(vouchers.size()==2,"原红蓝凭证不完整");Set<String> types=new HashSet<>();
        for(ProjectStockCostVoucherDO v:vouchers){boolean red="RED".equals(v.getVoucherType());
            require(!Boolean.TRUE.equals(v.getDeleted()) && types.add(v.getVoucherType()) && (red || "BLUE".equals(v.getVoucherType()))
                    && Objects.equals(v.getBatchId(),a.getBatchId()) && Objects.equals(v.getSourceDocumentId(),a.getSourceDocumentId()) && Objects.equals(v.getSourceItemId(),a.getSourceItemId())
                    && Objects.equals(v.getSourceDocumentNo(),a.getSourceDocumentNo()) && Objects.equals(v.getOperatorUserId(),a.getFinanceUserId()) && Objects.equals(v.getOperateTime(),a.getFinanceTime())
                    && eq(v.getQuantity(),red?a.getInboundQty().negate():a.getInboundQty()) && eq(v.getUnitPrice(),red?a.getBeforeUnitPrice():target)
                    && (a.getTaxRate()==null || voucherTaxMatches(a,v,red))
                    && eq(v.getAmount(),v.getQuantity().multiply(v.getUnitPrice())),"原红蓝凭证与入账快照不一致");}
        List<ProjectStockBatchPriceRevisionDO> revisions=postingMapper.revisions(tenant,a.getId());
        require(revisions.size()==1,"原价格修订不完整");ProjectStockBatchPriceRevisionDO revision=revisions.get(0);
        require(!Boolean.TRUE.equals(revision.getDeleted()) && Objects.equals(revision.getBatchId(),a.getBatchId()) && Objects.equals(revision.getVersion(),a.getCheckedPriceVersion()+1)
                && eq(revision.getBeforeUnitPrice(),a.getBeforeUnitPrice()) && eq(revision.getAfterUnitPrice(),target) && Objects.equals(revision.getReason(),a.getReason())
                && (a.getTaxRate()==null || revisionTaxMatches(a,revision))
                && Objects.equals(revision.getCreator(),a.getFinanceUserId().toString()) && Objects.equals(revision.getCreateTime(),a.getFinanceTime()),"原价格修订与入账快照不一致");
        require(eq(a.getBeforeAmount(),a.getInboundQty().multiply(a.getBeforeUnitPrice())) && eq(a.getAfterAmount(),a.getInboundQty().multiply(target))
                && eq(a.getDifferenceAmount(),a.getAfterAmount().subtract(a.getBeforeAmount())) && eq(a.getBeforeRemainingAmount(),a.getRemainingQty().multiply(a.getBeforeUnitPrice()))
                && eq(a.getAfterRemainingAmount(),a.getRemainingQty().multiply(target)),"原调整金额快照不一致");
        for(ProjectStockCostImpactDO i:impacts){
            ProjectMaterialRequisitionDO r=locked.requisitions.get(i.getRequisitionId());BigDecimal qty=BigDecimal.ZERO;
            for(ProjectStockBatchConsumptionDO c:locked.allocations.get(r.getId()))if(Objects.equals(c.getBatchId(),a.getBatchId()))qty=qty.add(c.getQty());
            require(!Boolean.TRUE.equals(i.getDeleted()) && Objects.equals(i.getSourceId(),r.getId()) && Objects.equals(i.getProjectId(),r.getProjectId())
                    && Objects.equals(i.getOwnerType(),r.getProjectId()==null?"company":"project") && Objects.equals(i.getSourceType(),r.getProjectId()==null?"MATERIAL_REQUISITION":"material_requisition")
                    && eq(i.getConsumedQty(),qty) && qty.signum()>0 && Objects.equals(i.getOperatorUserId(),a.getFinanceUserId()) && Objects.equals(i.getOperateTime(),a.getFinanceTime())
                    && eq(i.getAfterCalculationAmount(),i.getBeforeCalculationAmount().add(qty.multiply(target.subtract(a.getBeforeUnitPrice()))))
                    && (eq(i.getBeforeAmount(),ProjectStockCostAdjustmentCalculator.legacyBooking(i.getBeforeCalculationAmount()))
                        || a.getTaxRate()!=null && eq(i.getBeforeAmount(),ProjectStockCostAdjustmentCalculator.booking(Collections.singletonList(i.getBeforeCalculationAmount()))))
                    && eq(i.getAfterAmount(),a.getTaxRate()==null?ProjectStockCostAdjustmentCalculator.legacyBooking(i.getAfterCalculationAmount())
                        :ProjectStockCostAdjustmentCalculator.booking(Collections.singletonList(i.getAfterCalculationAmount())))
                    && eq(i.getDifferenceAmount(),i.getAfterAmount().subtract(i.getBeforeAmount())),"原领料影响快照不一致");
            costs.revise(tenant,r,i,a.getReason(),true,false);
        }
        return Result.REPLAYED;
    }
    private void verifyPostingAudit(Long tenant,ProjectStockCostAdjustmentDO a,List<ProjectStockCostImpactDO> impacts){
        List<ProjectOperationLogDO> logs=postingMapper.postingLogs(tenant,a.getId());
        require(logs.size()==1,"原入账操作审计缺失或重复");ProjectOperationLogDO log=logs.get(0);
        require(!Boolean.TRUE.equals(log.getDeleted()) && Objects.equals(log.getOperatorUserId(),a.getFinanceUserId())
                && Objects.equals(log.getReason(),a.getReason()) && log.getOperateTime()!=null && log.getAfterSnapshot()!=null,"原入账操作审计异常");
        Map<String,Object> saved=log.getAfterSnapshot(),header=BeanUtil.beanToMap(a);header.put("financeTime",a.getFinanceTime().toString());
        for(String key:Arrays.asList("id","batchId","sourceDocumentId","sourceItemId","purchasePlanItemId","warehouseId","materialId",
                "sourceDocumentNo","reason","status","checkRound","checkedPriceVersion","processInstanceId","financeUserId","financeTime")){
            require(saved.get(key)!=null && Objects.equals(String.valueOf(header.get(key)),String.valueOf(saved.get(key))),"原入账主单与操作审计不一致");
        }
        for(String key:Arrays.asList("inboundQty","originalUnitPrice","targetUnitPrice","checkedUnitPrice","beforeUnitPrice","beforeAmount","afterAmount","differenceAmount","remainingQty","beforeRemainingAmount","afterRemainingAmount")){
            require(saved.get(key)!=null && header.get(key)!=null && eq((BigDecimal)header.get(key),new BigDecimal(saved.get(key).toString())),"原入账金额与操作审计不一致");
        }
        for(String key:Arrays.asList("taxRate","netTargetUnitPrice","checkedGrossUnitPrice","checkedTaxRate","checkedNetUnitPrice","beforeGrossUnitPrice","beforeTaxRate","beforeNetUnitPrice")){
            Object value=saved.get(key);
            require(sameDecimal((BigDecimal)header.get(key),value==null?null:new BigDecimal(value.toString())),"原入账价税与操作审计不一致");
        }
        Object raw=saved.get("affectedRequisitionIds");require(raw instanceof List,"原影响集合审计缺失");
        Set<String> expected=new TreeSet<>(),actual=new TreeSet<>();
        for(Object id:(List<?>)raw)require(id instanceof String && ((String)id).matches("[1-9][0-9]*") && expected.add((String)id),"原影响集合审计异常");
        for(ProjectStockCostImpactDO impact:impacts)require(actual.add(String.valueOf(impact.getRequisitionId())),"原影响记录重复");
        require(expected.equals(actual),"原领料影响集合缺失或存在额外记录");
    }
    private void voucher(Long tenant,ProjectStockCostAdjustmentDO a,String type,BigDecimal qty,BigDecimal price,BigDecimal amount,Long operator,LocalDateTime now){
        boolean red="RED".equals(type);
        BigDecimal net=red?a.getBeforeNetUnitPrice():a.getNetTargetUnitPrice();
        ProjectStockCostVoucherDO v=ProjectStockCostVoucherDO.builder().adjustmentId(a.getId()).voucherNo("SC-"+a.getId()+"-"+type).voucherType(type)
                .sourceDocumentId(a.getSourceDocumentId()).sourceDocumentNo(a.getSourceDocumentNo()).sourceItemId(a.getSourceItemId()).batchId(a.getBatchId())
                .quantity(qty).unitPrice(price).amount(amount).grossUnitPrice(red?a.getBeforeGrossUnitPrice():a.getTargetUnitPrice())
                .taxRate(red?a.getBeforeTaxRate():a.getTaxRate()).netUnitPrice(net).netAmount(net==null?null:qty.multiply(net))
                .operatorUserId(operator).operateTime(now).build();
        stamp(v,tenant,operator,now);require(voucherMapper.insert(v)==1,"红蓝凭证保存失败");
    }
    private boolean voucherTaxMatches(ProjectStockCostAdjustmentDO a,ProjectStockCostVoucherDO voucher,boolean red){
        BigDecimal net=red?a.getBeforeNetUnitPrice():a.getNetTargetUnitPrice();
        return eq(voucher.getGrossUnitPrice(),red?a.getBeforeGrossUnitPrice():a.getTargetUnitPrice())
                && sameDecimal(voucher.getTaxRate(),red?a.getBeforeTaxRate():a.getTaxRate())
                && sameDecimal(voucher.getNetUnitPrice(),net)
                && sameDecimal(voucher.getNetAmount(),net==null?null:voucher.getQuantity().multiply(net));
    }
    private boolean revisionTaxMatches(ProjectStockCostAdjustmentDO a,ProjectStockBatchPriceRevisionDO revision){
        return eq(a.getBeforeGrossUnitPrice(),revision.getBeforeGrossUnitPrice()) && eq(a.getTargetUnitPrice(),revision.getAfterGrossUnitPrice())
                && sameDecimal(a.getBeforeTaxRate(),revision.getBeforeTaxRate()) && eq(a.getTaxRate(),revision.getAfterTaxRate())
                && sameDecimal(a.getBeforeNetUnitPrice(),revision.getBeforeNetUnitPrice())
                && sameDecimal(a.getNetTargetUnitPrice(),revision.getAfterNetUnitPrice());
    }
    private boolean sameDecimal(BigDecimal a,BigDecimal b){return a==null?b==null:eq(a,b);}
    private void stamp(ProjectCreateOnlyDO value,Long tenant,Long operator,LocalDateTime now){value.setTenantId(tenant);value.setDeleted(false);value.setCreator(String.valueOf(operator));value.setCreateTime(now);}
    private void audit(ProjectStockCostAdjustmentDO a,Long operator,String action,String name,Map<String,Object> before,Map<String,Object> after){
        require(operationLogs.createOperationLog(ProjectOperationLogCreateReqDTO.builder().objectCode("project_stock_cost_adjustment").bizId(a.getId())
                .actionType(action).actionName(name).operatorUserId(operator).reason(a.getReason()).beforeSnapshot(before).afterSnapshot(after).build())!=null,"完整操作日志保存失败");
    }
}
