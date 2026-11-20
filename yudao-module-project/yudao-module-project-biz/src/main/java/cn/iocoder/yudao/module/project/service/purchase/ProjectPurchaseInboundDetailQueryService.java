package cn.iocoder.yudao.module.project.service.purchase;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.ProjectPurchaseInboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanPurchaseItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundDetailQueryMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.PURCHASE_INBOUND;
import static cn.iocoder.yudao.module.project.enums.ProjectInboundStatusEnum.*;

/** HTTP采购详情的窄只读查询；公共采购服务及审批/确认/冲销调用不附加此查询。 */
@Service
@Slf4j
public class ProjectPurchaseInboundDetailQueryService {
    @Resource private ProjectPurchaseInboundService inboundService;
    @Resource private ProjectPurchaseInboundDetailQueryMapper mapper;
    @Resource private AdminUserApi adminUserApi;

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public ProjectPurchaseInboundRespVO get(Long id) {
        try {
            // 同一快照从原单首次授权读取开始，绝不先查批次再核可见范围。
            ProjectPurchaseInboundRespVO response=inboundService.get(id);
            Long tenant=TenantContextHolder.getTenantId();
            require(tenant!=null&&tenant>=0,"当前租户信息缺失");
            // 原草稿编辑会软删旧行再插入新行；当前行沿原get的有效集合。
            // 批次查询仍包含所有历史行关联，已建批次的来源行被删不会被隐藏。
            List<ProjectPurchaseInboundItemDO> items=new ArrayList<>();
            for(ProjectPurchaseInboundItemDO item:mapper.selectItems(tenant,id))
                if(!Boolean.TRUE.equals(item.getDeleted()))items.add(item);
            boolean draft=DRAFT.getStatus().equals(response.getStatus());
            require(draft||CONFIRMED.getStatus().equals(response.getStatus())||REVERSED.getStatus().equals(response.getStatus()),"原单状态无效");
            List<ProjectStockBatchDO> batches=mapper.selectBatches(tenant,id);
            // 项目单已按项目范围授权。无批次的已入库原单可只读展示保存的快照，缺失来源仍须显式告知。
            boolean allowUnverifiedSource=!draft&&batches.isEmpty()&&"PROJECT".equals(response.getOwnerType())
                    &&response.getProjectId()!=null;
            boolean sourceVerified=validateItems(tenant,response,items,mapper.selectSources(tenant,id),
                    mapper.selectMaterials(tenant,id),draft,allowUnverifiedSource);
            response.setPurchaseSourceVerified(sourceVerified);
            if(!sourceVerified)log.warn("采购入库详情仅展示原单：采购来源行缺失或归属/物料关联不一致，原单编号={}",id);
            if(batches.isEmpty()) {
                response.setBatchStatus(draft?"NOT_CONFIRMED":"NO_BATCH_RECORD");
            } else {
                require(!draft,"未确认原单出现批次记录");
                validateBatches(tenant,response,items,batches,mapper.selectLedgers(tenant,id));
                response.setBatchStatus("RECORDED");
            }
            if (!draft && response.getConfirmUserId() != null) {
                AdminUserRespDTO user = adminUserApi.getUser(response.getConfirmUserId());
                if (user != null) {
                    response.setConfirmUserName(user.getNickname());
                }
            }
            return response;
        } catch(DataAccessException error) {
            log.error("采购入库详情查询失败：原单或关联事实数据库读取异常",error);
            throw failure("数据库读取失败，请联系管理员");
        }
    }

    private boolean validateItems(Long tenant,ProjectPurchaseInboundRespVO response,List<ProjectPurchaseInboundItemDO> items,
            List<ProjectPlanPurchaseItemDO> sources,List<ProjectMaterialDO> materials,boolean draft,boolean allowUnverifiedSource) {
        require(response.getItems()!=null&&!items.isEmpty()&&items.size()==response.getItems().size(),"原单明细集合不完整");
        Map<Long,ProjectPlanPurchaseItemDO> bySource=new HashMap<>();
        for(ProjectPlanPurchaseItemDO source:sources)require(bySource.put(source.getId(),source)==null,"采购来源行重复");
        Map<Long,ProjectMaterialDO> byMaterial=new HashMap<>();
        for(ProjectMaterialDO material:materials)require(byMaterial.put(material.getId(),material)==null,"物料档案重复");
        Map<Long,ProjectPurchaseInboundRespVO.Item> byItem=new HashMap<>();
        for(ProjectPurchaseInboundRespVO.Item item:response.getItems())require(byItem.put(item.getId(),item)==null,"原单明细编号重复");
        Set<Long> sourceIds=new HashSet<>();
        BigDecimal total=BigDecimal.ZERO;
        boolean sourceVerified=true;
        for(ProjectPurchaseInboundItemDO item:items) {
            require(Objects.equals(tenant,item.getTenantId())&&Objects.equals(response.getId(),item.getInboundId())
                    &&!Boolean.TRUE.equals(item.getDeleted())&&byItem.containsKey(item.getId()),"原单明细已删除或关联不一致");
            ProjectPlanPurchaseItemDO source=bySource.get(item.getPlanItemId());
            require(item.getPlanItemId()!=null&&sourceIds.add(item.getPlanItemId()),"采购来源行缺失或重复");
            boolean manual=source!=null&&Boolean.TRUE.equals(source.getManualMaterial());
            boolean unboundDraft=manual&&draft&&item.getMaterialId()==null;
            boolean sourceMatches=source!=null&&!Boolean.TRUE.equals(source.getDeleted())&&Objects.equals(tenant,source.getTenantId())
                    &&Objects.equals(response.getPlanApprovalId(),source.getPlanApprovalId())
                    &&Objects.equals(response.getOwnerType(),source.getOwnerType())&&Objects.equals(response.getProjectId(),source.getProjectId())
                    &&(manual||Objects.equals(item.getMaterialId(),source.getMaterialId()));
            require(sourceMatches||allowUnverifiedSource,"采购来源行缺失或归属/物料关联不一致");
            sourceVerified&=sourceMatches;
            ProjectMaterialDO material=byMaterial.get(item.getMaterialId());
            require(unboundDraft||(material!=null&&!Boolean.TRUE.equals(material.getDeleted())
                    &&Objects.equals(tenant,material.getTenantId())),"来源物料档案缺失或已删除");
            if(sourceMatches&&manual) {
                require(Objects.equals(item.getMaterialName(),source.getMaterialName())
                        &&Objects.equals(item.getSpecModel(),source.getSpecModel())
                        &&Objects.equals(item.getUnit(),source.getUnit()),"原单物料快照与采购来源不一致");
            }
            require(item.getQty()!=null&&item.getQty().signum()>0&&price(item.getUnitPrice())
                    &&same(item.getQty().multiply(item.getUnitPrice()),item.getAmount()),"原入库行数量、单价或金额不一致");
            total=total.add(item.getQty());
            byItem.get(item.getId()).setSpecModel(manual ? item.getSpecModel() : material.getSpecModel());
        }
        require(same(total,response.getTotalQty()),"原单总数量与明细不一致");
        return sourceVerified;
    }

    private void validateBatches(Long tenant,ProjectPurchaseInboundRespVO response,List<ProjectPurchaseInboundItemDO> items,
            List<ProjectStockBatchDO> batches,List<ProjectStockLedgerDO> ledgers) {
        require(items.size()==batches.size(),"原单批次集合缺失或存在额外记录");
        Map<Long,ProjectStockBatchDO> byLine=new HashMap<>();
        for(ProjectStockBatchDO batch:batches)require(byLine.put(batch.getSourceId(),batch)==null,"原入库行关联重复批次");
        Map<Long,ProjectStockLedgerDO> byLedger=new HashMap<>();
        int originals=0;
        for(ProjectStockLedgerDO ledger:ledgers){
            require(byLedger.put(ledger.getId(),ledger)==null,"原入库流水重复");
            if(!Boolean.TRUE.equals(ledger.getReverseFlag()))originals++;
        }
        require(originals==items.size(),"原入库流水集合缺失或存在额外记录");
        Map<Long,ProjectPurchaseInboundRespVO.Item> responses=new HashMap<>();
        for(ProjectPurchaseInboundRespVO.Item item:response.getItems())responses.put(item.getId(),item);
        Set<Long> ledgerIds=new HashSet<>();
        for(ProjectPurchaseInboundItemDO item:items) {
            ProjectStockBatchDO batch=byLine.get(item.getId());
            require(batch!=null&&!Boolean.TRUE.equals(batch.getDeleted())&&Objects.equals(tenant,batch.getTenantId())
                    &&PURCHASE_INBOUND.equals(batch.getSourceType())&&Objects.equals(response.getId(),batch.getSourceDocumentId())
                    &&Objects.equals(item.getPlanItemId(),batch.getPurchasePlanItemId())
                    &&Objects.equals(item.getWarehouseId(),batch.getWarehouseId())&&Objects.equals(item.getWarehouseCode(),batch.getWarehouseCode())
                    &&Objects.equals(item.getMaterialId(),batch.getMaterialId())&&same(item.getQty(),batch.getInboundQty())
                    &&same(item.getUnitPrice(),batch.getOriginalUnitPrice())&&response.getInboundDate()!=null
                    &&response.getInboundDate().atStartOfDay().equals(batch.getInboundTime()),"批次原始事实与本单来源行不一致");
            require(price(batch.getOriginalUnitPrice())&&price(batch.getEffectiveUnitPrice())
                    &&batch.getPriceVersion()!=null&&batch.getPriceVersion()>=0,"批次原价、有效价或版本缺失/无效");
            ProjectStockLedgerDO ledger=byLedger.get(batch.getStockLedgerId());
            require(ledger!=null&&ledgerIds.add(ledger.getId())&&!Boolean.TRUE.equals(ledger.getDeleted())
                    &&Objects.equals(tenant,ledger.getTenantId())&&PURCHASE_INBOUND.equals(ledger.getBizType())
                    &&Objects.equals(response.getId(),ledger.getBizId())&&Objects.equals(item.getId(),ledger.getBizItemId())
                    &&Objects.equals(response.getInboundNo(),ledger.getBizNo())&&Objects.equals(response.getProjectId(),ledger.getProjectId())
                    &&Objects.equals(item.getMaterialId(),ledger.getMaterialId())&&Objects.equals(item.getWarehouseCode(),ledger.getWarehouseCode())
                    &&"in".equals(ledger.getDirection())&&!Boolean.TRUE.equals(ledger.getReverseFlag())&&ledger.getReverseSourceId()==null
                    &&same(item.getQty(),ledger.getChangeQty())&&same(item.getUnitPrice(),ledger.getUnitPrice())
                    &&same(item.getAmount(),ledger.getAmount()),"批次与原入库流水关联或数量价额不一致");
            ProjectPurchaseInboundRespVO.Item row=responses.get(item.getId());
            row.setBatchId(batch.getId().toString());row.setBatchSpecModel(batch.getSpecModel());
            row.setOriginalUnitPrice(batch.getOriginalUnitPrice().toPlainString());
            row.setEffectiveUnitPrice(batch.getEffectiveUnitPrice().toPlainString());row.setPriceVersion(batch.getPriceVersion());
        }
    }
    private boolean same(BigDecimal first,BigDecimal second){return first!=null&&second!=null&&first.compareTo(second)==0;}
    private boolean price(BigDecimal value){return value!=null&&value.signum()>=0&&value.stripTrailingZeros().scale()<=8;}
    private void require(boolean valid,String reason){if(!valid)throw failure(reason);}
    private ServiceException failure(String reason){log.warn("采购入库详情查询失败：{}",reason);return new ServiceException(400,"采购入库详情查询失败："+reason);}
}
