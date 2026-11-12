package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundDetailQueryMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.PRODUCT_INBOUND;
import static cn.iocoder.yudao.module.project.enums.ProjectInboundStatusEnum.*;

/** HTTP验收入库详情的只读编排；不改变公共原单服务、审批或库存写入链。 */
@Service
@Slf4j
public class ProjectProductInboundDetailQueryService {
    @Resource private ProjectProductInboundService inboundService;
    @Resource private ProjectProductInboundDetailQueryMapper mapper;
    @Resource private ProjectWarehouseResponseAssembler warehouseResponseAssembler;

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public ProjectProductInboundRespVO get(Long id) {
        try {
            // 原单存在性及原项目/租户权限必须先于内部批次读取，同一快照覆盖完整响应。
            ProjectProductInboundDO inbound=inboundService.validateProductInbound(id);
            List<ProjectProductInboundItemDO> items=inboundService.getProductInboundItemList(id);
            Long tenant=TenantContextHolder.getTenantId();
            require(tenant!=null&&tenant>=0,"当前租户信息缺失");
            require(items!=null&&!items.isEmpty(),"原单明细集合不完整");
            Set<Long> ids=new HashSet<>();BigDecimal total=BigDecimal.ZERO;
            for(ProjectProductInboundItemDO item:items){
                require(item!=null&&item.getId()!=null&&ids.add(item.getId())&&!Boolean.TRUE.equals(item.getDeleted())
                        &&Objects.equals(tenant,item.getTenantId())&&Objects.equals(id,item.getInboundId())
                        &&item.getQty()!=null&&item.getQty().signum()>0,"原单明细已删除或关联不一致");
                total=total.add(item.getQty());
            }
            require(same(total,inbound.getTotalQty()),"原单总数量与明细不一致");
            ProjectProductInboundRespVO response=BeanUtils.toBean(inbound,ProjectProductInboundRespVO.class);
            response.setItems(BeanUtils.toBean(items,ProjectProductInboundRespVO.Item.class));
            List<ProjectStockBatchDO> batches=mapper.selectBatches(tenant,id);
            boolean draft=DRAFT.getStatus().equals(inbound.getStatus());
            require(draft||CONFIRMED.getStatus().equals(inbound.getStatus())||REVERSED.getStatus().equals(inbound.getStatus()),"原单状态无效");
            if(batches.isEmpty()){
                // 历史原行价额保持原样；无批次不推断曾经建过，也不以新计算口径拒绝旧金额。
                response.setBatchStatus(draft?"NOT_CONFIRMED":"NO_BATCH_RECORD");
            }else{
                require(!draft,"未确认原单出现批次记录");
                fillBatches(tenant,inbound,items,batches,mapper.selectLedgers(tenant,id),response);
                response.setBatchStatus("RECORDED");
            }
            return warehouseResponseAssembler.fillInbound(response);
        }catch(DataAccessException error){
            log.error("验收入库详情查询失败：原单或关联事实数据库读取异常",error);
            throw failure("数据库读取失败，请联系管理员");
        }
    }

    private void fillBatches(Long tenant,ProjectProductInboundDO inbound,List<ProjectProductInboundItemDO> items,
            List<ProjectStockBatchDO> batches,List<ProjectStockLedgerDO> ledgers,ProjectProductInboundRespVO response){
        require(items.size()==batches.size(),"原单批次集合缺失或存在额外记录");
        Map<Long,ProjectStockBatchDO> byLine=new HashMap<>();
        for(ProjectStockBatchDO batch:batches)require(byLine.put(batch.getSourceId(),batch)==null,"原入库行关联重复批次");
        Map<Long,ProjectStockLedgerDO> byLedger=new HashMap<>();int originals=0;
        for(ProjectStockLedgerDO ledger:ledgers){
            require(byLedger.put(ledger.getId(),ledger)==null,"原入库流水重复");
            if(!Boolean.TRUE.equals(ledger.getReverseFlag()))originals++;
        }
        require(originals==items.size(),"原入库流水集合缺失或存在额外记录");
        Map<Long,ProjectProductInboundRespVO.Item> rows=new HashMap<>();
        for(ProjectProductInboundRespVO.Item row:response.getItems())rows.put(row.getId(),row);
        Set<Long> ledgerIds=new HashSet<>();
        for(ProjectProductInboundItemDO item:items){
            ProjectStockBatchDO batch=byLine.get(item.getId());
            require(batch!=null&&batch.getId()!=null&&!Boolean.TRUE.equals(batch.getDeleted())&&Objects.equals(tenant,batch.getTenantId())
                    &&PRODUCT_INBOUND.equals(batch.getSourceType())&&Objects.equals(inbound.getId(),batch.getSourceDocumentId())
                    &&batch.getPurchasePlanItemId()==null&&Objects.equals(item.getWarehouseId(),batch.getWarehouseId())
                    &&Objects.equals(item.getWarehouseCode(),batch.getWarehouseCode())&&Objects.equals(item.getMaterialId(),batch.getMaterialId())
                    &&Objects.equals(item.getSpecModel(),batch.getSpecModel())&&Objects.equals(item.getUnit(),batch.getUnit())
                    &&same(item.getQty(),batch.getInboundQty())&&same(item.getUnitPrice(),batch.getOriginalUnitPrice())
                    &&inbound.getInboundDate()!=null&&inbound.getInboundDate().atStartOfDay().equals(batch.getInboundTime()),"批次原始事实与本单来源行不一致");
            require(price(batch.getOriginalUnitPrice())&&price(batch.getEffectiveUnitPrice())
                    &&batch.getPriceVersion()!=null&&batch.getPriceVersion()>=0,"批次原价、有效价或版本缺失/无效");
            ProjectStockLedgerDO ledger=byLedger.get(batch.getStockLedgerId());
            require(ledger!=null&&ledgerIds.add(ledger.getId())&&!Boolean.TRUE.equals(ledger.getDeleted())
                    &&Objects.equals(tenant,ledger.getTenantId())&&PRODUCT_INBOUND.equals(ledger.getBizType())
                    &&Objects.equals(inbound.getId(),ledger.getBizId())&&Objects.equals(item.getId(),ledger.getBizItemId())
                    &&Objects.equals(inbound.getInboundNo(),ledger.getBizNo())&&Objects.equals(inbound.getProjectId(),ledger.getProjectId())
                    &&Objects.equals(item.getMaterialId(),ledger.getMaterialId())&&Objects.equals(item.getWarehouseCode(),ledger.getWarehouseCode())
                    &&"in".equals(ledger.getDirection())&&!Boolean.TRUE.equals(ledger.getReverseFlag())&&ledger.getReverseSourceId()==null
                    &&same(item.getQty(),ledger.getChangeQty())&&same(item.getUnitPrice(),ledger.getUnitPrice())
                    &&same(item.getAmount(),ledger.getAmount())&&same(item.getQty().multiply(item.getUnitPrice()),item.getAmount()),"批次与原入库流水关联或数量价额不一致");
            ProjectProductInboundRespVO.Item row=rows.get(item.getId());
            row.setBatchId(batch.getId().toString());row.setBatchSpecModel(batch.getSpecModel());
            row.setOriginalUnitPrice(batch.getOriginalUnitPrice().toPlainString());row.setEffectiveUnitPrice(batch.getEffectiveUnitPrice().toPlainString());row.setPriceVersion(batch.getPriceVersion());
        }
    }
    private boolean same(BigDecimal first,BigDecimal second){return first!=null&&second!=null&&first.compareTo(second)==0;}
    private boolean price(BigDecimal value){return value!=null&&value.signum()>=0&&value.stripTrailingZeros().scale()<=8;}
    private void require(boolean valid,String reason){if(!valid)throw failure(reason);}
    private ServiceException failure(String reason){log.warn("验收入库详情查询失败：{}",reason);return new ServiceException(400,"验收入库详情查询失败："+reason);}
}
