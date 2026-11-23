package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.module.project.service.material.ProjectStockFifoFacts.decimalEquals;
import static cn.iocoder.yudao.module.project.service.material.ProjectStockFifoFacts.nullableDecimalEquals;

/** 成品出库原批次恢复；原耗用保持不可变，反向流水是唯一恢复事实。 */
@Service
@Slf4j
public class ProjectStockFifoReversalService {
    @Resource private ProjectStockFifoMapper fifoMapper;
    @Resource private ProjectStockBatchFactsMapper factsMapper;
    @Resource private ProjectWarehouseService warehouseService;
    @Resource private ProjectUnifiedStockService unifiedStockService;
    @Resource private ProjectStockBalanceService stockBalanceService;

    /** 调用方已持项目、原单锁。新确认不能借已有残缺事实继续补扣。 */
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void requireUnposted(ProjectStockFifoReqDTO request) {
        try {
            Long tenant=tenant(request);lockResources(request);
            require(fifoMapper.lockDocumentLedgers(tenant,request.getBizType(),request.getBizId()).isEmpty()
                    && fifoMapper.lockDocumentConsumptions(tenant,request.getBizType(),request.getBizId()).isEmpty(),
                    "待确认单已存在库存事实，禁止补扣或修复状态");
        } catch (DataAccessException error) {
            throw confirmationReadFailure(error);
        }
    }

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void requireConfirmed(ProjectStockFifoReqDTO request) {
        try {
            Facts facts=load(tenant(request),request);
            require(facts.reversals.isEmpty(),"已确认单存在冲销流水，状态与库存事实不一致");
        } catch (DataAccessException error) {
            throw confirmationReadFailure(error);
        }
    }

    /** false仅表示完整旧单没有任何FIFO事实，由原业务保留原冲销路径。 */
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public boolean restore(ProjectStockFifoReqDTO request) {
        try {
            Long tenant=tenant(request);require(request.getOperatorUserId()!=null&&request.getOperatorUserId()>0,"实际操作人缺失");
            lockResources(request);Facts facts=load(tenant,request);
            if(facts.consumptions.isEmpty())return false;
            if(!facts.reversals.isEmpty()) {
                require(facts.reversals.size()==facts.consumptions.size(),"原单只有部分冲销事实，禁止补写");return true;
            }
            for(ProjectStockBatchConsumptionDO use:facts.consumptions){
                ProjectStockLedgerDO original=facts.originals.get(use.getStockLedgerId());
                ProjectStockBatchDO batch=fifoMapper.lockBatch(tenant,use.getBatchId());
                require(batch!=null&&!Boolean.TRUE.equals(batch.getDeleted())&&batch.getRemainingQty()!=null
                        &&batch.getInboundQty()!=null&&batch.getRemainingQty().signum()>=0
                        &&batch.getRemainingQty().add(use.getQty()).compareTo(batch.getInboundQty())<=0,"原批次恢复数量超出入库量或批次已归档");
                stockBalanceService.increaseStock(ProjectStockAdjustReqDTO.builder().materialId(original.getMaterialId())
                        .projectId(original.getProjectId()).warehouseCode(original.getWarehouseCode()).unit(batch.getUnit())
                        .qty(use.getQty()).unitPrice(use.getUnitPrice()).amount(use.getAmount())
                        .taxRate(use.getTaxRate()).netUnitPrice(use.getNetUnitPrice()).netAmount(use.getNetAmount())
                        .bizType(original.getBizType()).bizId(original.getBizId()).bizItemId(original.getBizItemId()).bizNo(original.getBizNo())
                        .operatorUserId(request.getOperatorUserId()).idempotencyKey("reverse:"+original.getIdempotencyKey())
                        .reverseFlag(true).reverseSourceIdempotencyKey(original.getIdempotencyKey()).build());
                require(fifoMapper.restoreBatch(tenant,batch.getId(),use.getQty(),request.getOperatorUserId().toString())==1,
                        "批次恢复受影响行数异常，已取消操作");
            }
            Facts completed=load(tenant,request);
            require(completed.reversals.size()==completed.consumptions.size(),"反向流水不完整，已取消操作");
            log.info("成品出库批次冲销完成：单据={}，恢复原耗用条数={}",request.getBizId(),facts.consumptions.size());return true;
        } catch(ServiceException error){log.warn("成品出库批次冲销失败：{}",error.getMessage());throw error;}
        catch(RuntimeException error){log.error("成品出库批次冲销失败：库存事实写入异常，已取消操作",error);throw failure("库存事实写入异常，已取消操作，请联系管理员");}
    }

    /** 库存只读追溯；不能用当前余额或单据状态代替反向流水配对。 */
    @Transactional(readOnly = true)
    public Map<Long,ProjectStockLedgerDO> readReversals(List<ProjectStockBatchConsumptionDO> consumptions) {
        Long tenant=TenantContextHolder.getRequiredTenantId();
        Map<Long,ProjectStockLedgerDO> result=new HashMap<>();
        if(consumptions.isEmpty())return result;
        Map<Long,ProjectStockBatchConsumptionDO> byLedger=new HashMap<>();
        for(ProjectStockBatchConsumptionDO use:consumptions)byLedger.put(use.getStockLedgerId(),use);
        for(ProjectStockLedgerDO reverse:factsMapper.selectReversals(tenant,new ArrayList<>(byLedger.keySet()))){
            ProjectStockBatchConsumptionDO use=byLedger.get(reverse.getReverseSourceId());
            ProjectStockLedgerDO original=factsMapper.selectLedger(tenant,reverse.getReverseSourceId());
            validatePair(tenant,use,original,reverse);
            require(result.put(original.getId(),reverse)==null,"原耗用存在重复冲销事实");
        }
        for(ProjectStockBatchConsumptionDO use:consumptions)if(ProjectBizTypeConstants.PRODUCT_OUTBOUND.equals(use.getBizType())){
            ProjectStockBatchFactsMapper.SourceFact source=factsMapper.selectProductOutbound(tenant,use.getBizId());
            require(source!=null,"成品出库来源缺失");
            require("reversed".equals(source.getStatus())==result.containsKey(use.getStockLedgerId()),"原单状态与耗用冲销事实不一致");
        }
        return result;
    }

    private Facts load(Long tenant,ProjectStockFifoReqDTO request) {
        List<ProjectStockLedgerDO> ledgers=fifoMapper.lockDocumentLedgers(tenant,request.getBizType(),request.getBizId());
        List<ProjectStockBatchConsumptionDO> uses=fifoMapper.lockDocumentConsumptions(tenant,request.getBizType(),request.getBizId());
        Facts facts=new Facts();facts.consumptions=uses;
        require(ledgers.stream().noneMatch(row->Boolean.TRUE.equals(row.getDeleted()))
                &&uses.stream().noneMatch(row->Boolean.TRUE.equals(row.getDeleted())),"原耗用或库存流水已归档，禁止恢复");
        if(uses.isEmpty()){
            require(ledgers.stream().noneMatch(row->row.getIdempotencyKey()!=null&&row.getIdempotencyKey().contains("fifo:")),"原FIFO耗用缺失，禁止走旧冲销路径");
            require(ledgers.size()==request.getLines().size(),"旧单原流水不完整");
            for(ProjectStockFifoReqDTO.Line line:request.getLines()){
                List<ProjectStockLedgerDO> matches=ledgers.stream().filter(row->Objects.equals(line.getBizItemId(),row.getBizItemId())).collect(Collectors.toList());
                require(matches.size()==1,"旧单原流水不完整或重复");ProjectStockLedgerDO row=matches.get(0);
                ProjectWarehouseDO warehouse=warehouseService.getWarehouse(line.getWarehouseId());
                require(warehouse!=null&&Objects.equals(tenant,row.getTenantId())&&Objects.equals(line.getMaterialId(),row.getMaterialId())
                        &&Objects.equals(warehouse.getCode(),row.getWarehouseCode())&&Objects.equals(request.getProjectId(),row.getProjectId())
                        &&"out".equals(row.getDirection())&&!Boolean.TRUE.equals(row.getReverseFlag())&&row.getReverseSourceId()==null
                        &&decimalEquals(line.getQty().negate(),row.getChangeQty())&&row.getUnitPrice()!=null&&row.getAmount()!=null
                        &&(request.getBizType()+":"+request.getBizId()+":"+line.getBizItemId()).equals(row.getIdempotencyKey()),"旧单原流水与单据不一致");
            }
            return facts;
        }
        Set<Long> expected=request.getLines().stream().map(ProjectStockFifoReqDTO.Line::getBizItemId).collect(Collectors.toSet());
        require(expected.size()==request.getLines().size()&&expected.equals(uses.stream().map(ProjectStockBatchConsumptionDO::getBizItemId).collect(Collectors.toSet())),"全单耗用明细不完整或重复");
        Set<Long> originalIds=uses.stream().map(ProjectStockBatchConsumptionDO::getStockLedgerId).collect(Collectors.toSet());
        require(originalIds.size()==uses.size(),"FIFO原流水关联重复");
        for(ProjectStockLedgerDO row:ledgers)if(originalIds.contains(row.getId()))facts.originals.put(row.getId(),row);
        require(facts.originals.size()==uses.size(),"FIFO原流水缺失");
        for(ProjectStockFifoReqDTO.Line line:request.getLines()){
            ProjectWarehouseDO warehouse=warehouseService.getWarehouse(line.getWarehouseId());require(warehouse!=null,"原仓库事实缺失");
            ProjectStockFifoFacts.verify(tenant,request,line,warehouse,
                    uses.stream().filter(row->line.getBizItemId().equals(row.getBizItemId())).collect(Collectors.toList()),
                    facts.originals.values().stream().filter(row->line.getBizItemId().equals(row.getBizItemId())).collect(Collectors.toList()),
                    id->{ProjectStockBatchDO batch=fifoMapper.lockBatch(tenant,id);require(batch!=null&&!Boolean.TRUE.equals(batch.getDeleted()),"原批次已归档或缺失");return batch;});
        }
        Map<Long,ProjectStockLedgerDO> candidates=new LinkedHashMap<>();
        for(ProjectStockLedgerDO row:ledgers)if(!originalIds.contains(row.getId()))candidates.put(row.getId(),row);
        for(ProjectStockLedgerDO row:fifoMapper.lockReversals(tenant,new ArrayList<>(originalIds)))candidates.put(row.getId(),row);
        Map<Long,ProjectStockBatchConsumptionDO> byLedger=uses.stream().collect(Collectors.toMap(ProjectStockBatchConsumptionDO::getStockLedgerId,row->row));
        for(ProjectStockLedgerDO reverse:candidates.values()){
            ProjectStockLedgerDO original=facts.originals.get(reverse.getReverseSourceId());
            validatePair(tenant,byLedger.get(reverse.getReverseSourceId()),original,reverse);
            require(facts.reversals.put(original.getId(),reverse)==null,"原耗用存在重复冲销事实");
        }
        return facts;
    }

    private void validatePair(Long tenant,ProjectStockBatchConsumptionDO use,ProjectStockLedgerDO original,ProjectStockLedgerDO reverse){
        require(use!=null&&original!=null&&reverse!=null&&!Boolean.TRUE.equals(use.getDeleted())
                &&!Boolean.TRUE.equals(original.getDeleted())&&!Boolean.TRUE.equals(reverse.getDeleted()),"冲销配对事实缺失或已归档");
        require(ProjectBizTypeConstants.PRODUCT_OUTBOUND.equals(use.getBizType())
                &&Objects.equals(tenant,use.getTenantId())&&Objects.equals(tenant,original.getTenantId())&&Objects.equals(tenant,reverse.getTenantId())
                &&Objects.equals(use.getStockLedgerId(),original.getId())&&Objects.equals(original.getId(),reverse.getReverseSourceId())
                &&Objects.equals(use.getBizType(),original.getBizType())&&Objects.equals(original.getBizType(),reverse.getBizType())
                &&Objects.equals(use.getBizId(),original.getBizId())&&Objects.equals(original.getBizId(),reverse.getBizId())
                &&Objects.equals(use.getBizItemId(),original.getBizItemId())&&Objects.equals(original.getBizItemId(),reverse.getBizItemId())
                &&Objects.equals(original.getProjectId(),reverse.getProjectId())&&Objects.equals(original.getMaterialId(),reverse.getMaterialId())
                &&Objects.equals(original.getWarehouseCode(),reverse.getWarehouseCode()),"冲销来源、租户、仓库或物料事实不一致");
        require(use.getQty()!=null&&use.getQty().signum()>0&&"out".equals(original.getDirection())&&!Boolean.TRUE.equals(original.getReverseFlag())
                &&original.getReverseSourceId()==null&&"in".equals(reverse.getDirection())&&Boolean.TRUE.equals(reverse.getReverseFlag())
                &&decimalEquals(use.getQty().negate(),original.getChangeQty())&&decimalEquals(use.getQty(),reverse.getChangeQty())
                &&nullableDecimalEquals(use.getUnitPrice(),original.getUnitPrice())&&nullableDecimalEquals(use.getUnitPrice(),reverse.getUnitPrice())
                &&nullableDecimalEquals(use.getAmount(),original.getAmount())&&nullableDecimalEquals(use.getAmount(),reverse.getAmount())
                &&ProjectStockFifoFacts.taxMatches(use,original)&&ProjectStockFifoFacts.taxMatches(use,reverse)
                &&reverse.getCreator()!=null&&reverse.getCreator().matches("[1-9][0-9]{0,18}")&&reverse.getCreateTime()!=null,"冲销数量、价格、金额、方向或操作审计事实不一致");
    }
    private void lockResources(ProjectStockFifoReqDTO request){
        warehouseService.requireAvailableInOrder(request.getLines().stream().map(ProjectStockFifoReqDTO.Line::getWarehouseId).collect(Collectors.toList()),"成品出库批次冲销");
        List<Long> materials=request.getLines().stream().map(ProjectStockFifoReqDTO.Line::getMaterialId).distinct().sorted().collect(Collectors.toList());
        for(Long material:materials)unifiedStockService.lockMaterial(material);
        for(Long material:materials)fifoMapper.lockBalances(TenantContextHolder.getRequiredTenantId(),material);
    }
    private Long tenant(ProjectStockFifoReqDTO request){
        Long tenant=TenantContextHolder.getRequiredTenantId();
        require(request!=null&&ProjectBizTypeConstants.PRODUCT_OUTBOUND.equals(request.getBizType())&&request.getBizId()!=null
                &&request.getProjectId()!=null&&request.getLines()!=null&&!request.getLines().isEmpty(),"成品出库来源无效");return tenant;
    }
    private static class Facts {
        List<ProjectStockBatchConsumptionDO> consumptions;
        Map<Long,ProjectStockLedgerDO> originals=new HashMap<>(),reversals=new HashMap<>();
    }
    private void require(boolean condition,String reason){if(!condition)throw failure(reason);}
    private ServiceException confirmationReadFailure(DataAccessException error) {
        log.error("成品出库确认失败：库存事实读取异常，已取消操作", error);
        return new ServiceException(BAD_REQUEST.getCode(), "成品出库确认失败：库存事实读取失败，已取消操作，请联系管理员");
    }
    private ServiceException failure(String reason){return new ServiceException(BAD_REQUEST.getCode(),"成品出库批次冲销失败："+reason);}
}
