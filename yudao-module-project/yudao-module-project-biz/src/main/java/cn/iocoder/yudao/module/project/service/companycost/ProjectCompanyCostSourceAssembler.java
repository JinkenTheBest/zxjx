package cn.iocoder.yudao.module.project.service.companycost;

import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.companycost.vo.ProjectCompanyCostRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.finance.ProjectMonthlyExpenseGroupDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.mysql.finance.ProjectMonthlyExpenseGroupMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.util.*;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpensePolicy.month;
import static cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpensePolicy.type;

/** 仅为已授权公司成本补充必要来源引用，不返回原单详情、分摊或历史。 */
@Service
public class ProjectCompanyCostSourceAssembler {
    @Resource private ProjectMaterialRequisitionMapper requisitionMapper;
    @Resource private ProjectMonthlyExpenseGroupMapper groupMapper;

    void fill(List<ProjectCompanyCostRespVO> rows) {
        if(rows.isEmpty())return;
        Long tenant=TenantContextHolder.getRequiredTenantId();
        Set<Long> requisitionIds=new HashSet<>(),groupIds=new HashSet<>();
        for(ProjectCompanyCostRespVO row:rows) {
            if("MANUAL".equals(row.getSourceType()))continue;
            if(!Arrays.asList("MATERIAL_REQUISITION","MONTHLY_EXPENSE").contains(row.getSourceType()))
                throw invalidParamException("公司成本来源查询失败：来源类型无效");
            if(row.getSourceId()==null || row.getSourceId()<=0
                    || !Objects.equals(row.getSourceId(),row.getSourceDocumentId()))
                throw invalidParamException("公司成本来源查询失败：来源编号不一致，请核对");
            if("MATERIAL_REQUISITION".equals(row.getSourceType()))requisitionIds.add(row.getSourceDocumentId());
            else groupIds.add(row.getSourceDocumentId());
        }
        // 公司成本query已授权这些来源引用。局部豁免仅读取本租户已绑定ID的必要列；
        // 原领料Dept/项目范围及源详情入口不变，租户插件始终保留。
        Map<Long,ProjectMaterialRequisitionDO> requisitions=requisitionIds.isEmpty()?Collections.emptyMap():
                DataPermissionUtils.executeIgnore(()->requisitionMapper.selectList(
                        new QueryWrapper<ProjectMaterialRequisitionDO>().select("id","tenant_id","requisition_no")
                                .eq("tenant_id",tenant).in("id",requisitionIds).isNull("project_id")))
                        .stream().collect(Collectors.toMap(ProjectMaterialRequisitionDO::getId,row->row));
        Map<Long,ProjectMonthlyExpenseGroupDO> groups=groupIds.isEmpty()?Collections.emptyMap():
                DataPermissionUtils.executeIgnore(()->groupMapper.selectList(
                        new QueryWrapper<ProjectMonthlyExpenseGroupDO>().select("id","tenant_id","expense_month","expense_type")
                                .eq("tenant_id",tenant).in("id",groupIds)))
                        .stream().collect(Collectors.toMap(ProjectMonthlyExpenseGroupDO::getId,row->row));
        for(ProjectCompanyCostRespVO row:rows) {
            if("MATERIAL_REQUISITION".equals(row.getSourceType())) {
                ProjectMaterialRequisitionDO source=requisitions.get(row.getSourceDocumentId());
                if(source==null || !Objects.equals(tenant,source.getTenantId())
                        || source.getRequisitionNo()==null || source.getRequisitionNo().trim().isEmpty())
                    throw invalidParamException("公司成本来源查询失败：原公司领料单不存在或来源信息异常");
                row.setSourceDocumentNo(source.getRequisitionNo());
            } else if("MONTHLY_EXPENSE".equals(row.getSourceType())) {
                ProjectMonthlyExpenseGroupDO source=groups.get(row.getSourceDocumentId());
                if(source==null || !Objects.equals(tenant,source.getTenantId()))
                    throw invalidParamException("公司成本来源查询失败：原月度费用分组不存在或来源信息异常");
                month(source.getExpenseMonth(),"公司成本来源查询");type(source.getExpenseType(),"公司成本来源查询");
                row.setSourceExpenseMonth(source.getExpenseMonth());row.setSourceExpenseType(source.getExpenseType());
            }
        }
    }
}
