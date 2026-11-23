package cn.iocoder.yudao.module.project.service.cost;

import cn.iocoder.yudao.module.project.dal.dataobject.cost.*;
import cn.iocoder.yudao.module.project.dal.dataobject.companycost.ProjectCompanyCostDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.ProjectStockCostImpactDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.*;
import cn.iocoder.yudao.module.project.dal.mysql.companycost.ProjectCompanyCostMapper;
import cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentCalculator;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import javax.annotation.Resource;
import java.util.*;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentStatePolicy.require;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentFacts.eq;

/** 持真实领料和项目锁后的成本协作；不创建第二条有效成本，不改历史日期及归属。 */
@Service
public class ProjectMaterialRequisitionCostRevisionService {
    @Resource private ProjectCostLedgerMapper ledgerMapper;
    @Resource private ProjectCostRevisionMapper revisionMapper;
    @Resource private ProjectCompanyCostMapper companyMapper;
    @Resource private ProjectCostRevisionService revisionService;
    public static String revisionKey(Long adjustment,Long source){return "stock-cost:"+adjustment+":requisition:"+source;}
    @Transactional(propagation=Propagation.MANDATORY,rollbackFor=Exception.class)
    public void revise(Long tenant,ProjectMaterialRequisitionDO source,ProjectStockCostImpactDO impact,String reason,boolean replay,boolean legacy){
        if(source.getProjectId()==null)company(tenant,source,impact,replay,legacy);
        else project(tenant,source,impact,reason,replay,legacy);
    }
    private void project(Long tenant,ProjectMaterialRequisitionDO source,ProjectStockCostImpactDO i,String reason,boolean replay,boolean legacy){
        List<ProjectCostLedgerDO> rows=ledgerMapper.selectMaterialRequisitionCurrent(tenant,source.getId());
        require(rows.size()==1,"原项目领料成本缺失或重复");ProjectCostLedgerDO cost=rows.get(0);
        require(!Boolean.TRUE.equals(cost.getDeleted()) && !Boolean.TRUE.equals(cost.getReverseFlag()) && cost.getReverseSourceId()==null
                && Objects.equals(cost.getProjectId(),source.getProjectId()) && Objects.equals(cost.getSourceDocumentId(),source.getId())
                && "material".equals(cost.getCostType()) && cost.getOccurDate()!=null,"原项目成本归属或日期异常");
        if(replay){
            require(Objects.equals(i.getCostLedgerId(),cost.getId()) && Objects.equals(i.getOccurDate(),cost.getOccurDate()),"原项目成本身份或日期发生变化");
            ProjectCostRevisionDO r=revisionMapper.selectByRevisionKey(revisionKey(i.getAdjustmentId(),source.getId()));
            require(r!=null && !Boolean.TRUE.equals(r.getDeleted()) && Objects.equals(r.getLedgerId(),cost.getId()) && eq(r.getBeforeAmount(),i.getBeforeAmount())
                    && eq(r.getAfterAmount(),i.getAfterAmount()) && Objects.equals(r.getReason(),reason) && r.getBeforeOccurDate()==null && r.getAfterOccurDate()==null
                    && i.getOperatorUserId()!=null && Objects.equals(r.getCreator(),i.getOperatorUserId().toString()) && r.getCreateTime()!=null,"原项目修订审计不完整");return;
        }
        ProjectStockCostAdjustmentCalculator.useStoredBefore(i,cost.getAmount(),legacy);
        i.setCostLedgerId(cost.getId());i.setOccurDate(cost.getOccurDate());
        revisionService.reviseFirstFromLockedSource(ProjectCostRevisionReqDTO.builder().projectId(source.getProjectId()).ledgerId(cost.getId())
                .revisionKey(revisionKey(i.getAdjustmentId(),source.getId())).expectedAmount(i.getBeforeAmount()).amount(i.getAfterAmount()).reason(reason).build(),i.getOperatorUserId());
    }
    private void company(Long tenant,ProjectMaterialRequisitionDO source,ProjectStockCostImpactDO i,boolean replay,boolean legacy){
        List<ProjectCompanyCostDO> rows=companyMapper.selectMaterialRequisitionCurrent(tenant,source.getId());
        require(rows.size()==1,"原公司领料成本缺失或重复");ProjectCompanyCostDO cost=rows.get(0);
        require(!Boolean.TRUE.equals(cost.getDeleted()) && "material".equals(cost.getCostType()) && Objects.equals(cost.getSourceDocumentId(),source.getId()) && cost.getOccurDate()!=null,"原公司成本归属或日期异常");
        if(replay){require(Objects.equals(i.getCostLedgerId(),cost.getId()) && Objects.equals(i.getOccurDate(),cost.getOccurDate()),"原公司成本身份或日期发生变化");return;}
        ProjectStockCostAdjustmentCalculator.useStoredBefore(i,cost.getAmount(),legacy);
        i.setCostLedgerId(cost.getId());i.setOccurDate(cost.getOccurDate());
        // null实体避免自动填充改写原创建/操作人；显式保留数据库ON UPDATE时间。
        require(companyMapper.update(null,new LambdaUpdateWrapper<ProjectCompanyCostDO>().eq(ProjectCompanyCostDO::getTenantId,tenant)
                .eq(ProjectCompanyCostDO::getId,cost.getId()).eq(ProjectCompanyCostDO::getSourceType,"MATERIAL_REQUISITION")
                .eq(ProjectCompanyCostDO::getSourceId,source.getId()).eq(ProjectCompanyCostDO::getAmount,i.getBeforeAmount())
                .set(ProjectCompanyCostDO::getAmount,i.getAfterAmount()).set(ProjectCompanyCostDO::getUpdateTime,cost.getUpdateTime()))==1,"公司有效成本未成功更新");
    }
}
