package cn.iocoder.yudao.module.project.service.finance;

import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.ProjectMonthlyExpenseDetailRespVO.*;
import cn.iocoder.yudao.module.project.dal.dataobject.finance.*;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationCalculator.*;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseService.*;
import static cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseResultService.money;

/** 已授权月费详情的只读预览，复用正式分摊的基数、计算和尾差规则，不创建分摊事实。 */
@Service
public class ProjectMonthlyExpensePreviewService {
    @Resource private ProjectMonthlyLaborBasisService basisService;
    @Resource private ProjectMonthlyExpenseAllocationCalculator calculator;
    @Resource private ProjectBaseMapper projectMapper;

    public Preview get(ProjectMonthlyExpenseDO record,ProjectMonthlyExpenseGroupDO group) {
        String node="月度费用分摊预览";
        requireRecord(record,node);requireGroup(record,group,node);
        if(!"pending".equals(record.getStatus()))return null;
        BigDecimal recordAmount=ProjectMonthlyExpensePolicy.effectiveTotal(record,node);
        // 月度汇总允许跨项目累加，不能套用单笔费用的16位整数上限。
        BigDecimal confirmedAmount=group.getConfirmedTotalAmount();
        BigDecimal total=confirmedAmount.add(recordAmount);
        // 与正式确认相同，仅在已授权月费范围内读取同租户的分摊基数及关联项目名称。
        List<ProjectBasis> bases=DataPermissionUtils.executeIgnore(()->basisService.getMonthlyLaborBasis(ProjectMonthlyExpensePolicy.month(record.getExpenseMonth(),node)));
        AllocationResult calculated=calculator.calculate(total,bases);
        List<Long> ids=calculated.getAllocations().stream().map(ProjectAllocation::getProjectId).collect(Collectors.toList());
        List<ProjectBaseDO> projects=ids.isEmpty()?Collections.emptyList():DataPermissionUtils.executeIgnore(()->projectMapper.selectBatchIds(ids));
        Map<Long,ProjectBaseDO> names=new HashMap<>();
        for(ProjectBaseDO project:projects) {
            if(!Objects.equals(project.getTenantId(),TenantContextHolder.getRequiredTenantId()) || Boolean.TRUE.equals(project.getDeleted()) || !ids.contains(project.getId()) || names.put(project.getId(),project)!=null)
                throw invalidParamException(node+"失败：参与项目的租户或关联不一致");
        }
        Preview preview=new Preview();preview.setRecordAmount(money(recordAmount,node));
        preview.setConfirmedAmount(money(confirmedAmount,node));preview.setTotalAmount(money(total,node));
        preview.setTotalBasis(calculated.getTotalBasis().toPlainString());preview.setProjectAmount(money(calculated.getProjectAmount(),node));preview.setCompanyAmount(money(calculated.getCompanyAmount(),node));
        List<Allocation> rows=new ArrayList<>();
        for(ProjectAllocation value:calculated.getAllocations()) {
            ProjectBaseDO project=names.get(value.getProjectId());
            if(project==null || !Objects.equals(project.getProjectCode(),value.getProjectCode()) || project.getProjectName()==null)
                throw invalidParamException(node+"失败：参与项目资料缺失或已变化");
            Allocation row=new Allocation();row.setProjectId(value.getProjectId().toString());row.setProjectCode(value.getProjectCode());row.setProjectName(project.getProjectName());
            row.setBasis(value.getBasis().toPlainString());row.setRatio(value.getRatio().toPlainString());row.setUnroundedAmount(value.getUnroundedAmount().toPlainString());
            row.setRoundedAmount(money(value.getRoundedAmount(),node));row.setTailAdjustment(money(value.getTailAdjustment(),node));row.setAmount(money(value.getAmount(),node));rows.add(row);
        }
        preview.setAllocations(rows);return preview;
    }
}
