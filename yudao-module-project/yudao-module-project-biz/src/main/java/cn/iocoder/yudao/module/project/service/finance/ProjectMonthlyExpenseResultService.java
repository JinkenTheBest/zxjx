package cn.iocoder.yudao.module.project.service.finance;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.ProjectMonthlyExpenseDetailRespVO.Allocation;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.ProjectMonthlyExpenseDetailRespVO.MonthlyResult;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.ProjectMonthlyExpenseRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.finance.*;
import cn.iocoder.yudao.module.project.dal.mysql.finance.ProjectMonthlyExpenseAllocationMapper;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseService.*;
import static cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpensePolicy.effectiveTotal;

/** 月费当前结果及审计快照的只读组装；项目名称取分摊事实，不扩大普通项目查询范围。 */
@Service
public class ProjectMonthlyExpenseResultService {
    private static final String NODE="月度费用结果读取";
    @Resource private ProjectMonthlyExpenseAllocationMapper allocationMapper;
    @Resource private AdminUserApi userApi;

    public MonthlyResult get(ProjectMonthlyExpenseGroupDO group) {
        requireGroup(null,group,NODE);
        if(group.getVersion()==0L)return null;
        // 调用入口已有月费授权；仅豁免当前租户、真实分组的分摊事实读取，租户隔离保持。
        List<ProjectMonthlyExpenseAllocationDO> facts=DataPermissionUtils.executeIgnore(
                ()->allocationMapper.selectByGroupId(group.getId()));
        if(facts==null)throw invalidParamException(NODE+"失败：项目分摊事实未返回");
        List<ProjectMonthlyExpenseAllocationDO> eligible=new ArrayList<>();Set<Long> projectIds=new HashSet<>();
        BigDecimal basis=BigDecimal.ZERO,projectAmount=BigDecimal.ZERO;
        for(ProjectMonthlyExpenseAllocationDO fact:facts) {
            validate(fact,group,projectIds);
            if(fact.getBasis().signum()==0)continue;
            eligible.add(fact);basis=basis.add(fact.getBasis());projectAmount=projectAmount.add(fact.getAmount());
        }
        if(basis.compareTo(group.getTotalBasis())!=0 || projectAmount.compareTo(group.getProjectAmount())!=0
                || group.getProjectAmount().add(group.getCompanyAmount()).compareTo(group.getConfirmedTotalAmount())!=0
                || (!eligible.isEmpty() && group.getCompanyAmount().signum()!=0))
            throw invalidParamException(NODE+"失败：分摊基数、项目金额或公司金额与月度合计不一致");
        eligible.sort(Comparator.comparing(ProjectMonthlyExpenseAllocationDO::getProjectCode)
                .thenComparing(ProjectMonthlyExpenseAllocationDO::getProjectId));
        MonthlyResult result=new MonthlyResult();result.setGroupId(group.getId().toString());
        result.setExpenseMonth(group.getExpenseMonth());result.setExpenseType(group.getExpenseType());
        result.setVersion(group.getVersion().toString());result.setConfirmedTotalAmount(money(group.getConfirmedTotalAmount()));
        result.setTotalBasis(money(group.getTotalBasis()));result.setProjectAmount(money(group.getProjectAmount()));
        result.setCompanyAmount(money(group.getCompanyAmount()));
        result.setAllocatedTotal(money(group.getProjectAmount().add(group.getCompanyAmount())));
        List<Allocation> allocations=new ArrayList<>();
        for(ProjectMonthlyExpenseAllocationDO fact:eligible) {
            Allocation row=new Allocation();row.setProjectId(fact.getProjectId().toString());
            row.setProjectCode(fact.getProjectCode());row.setProjectName(fact.getProjectName());
            row.setBasis(money(fact.getBasis()));row.setRatio(fact.getRatio());row.setUnroundedAmount(fact.getUnroundedAmount());
            row.setRoundedAmount(money(fact.getRoundedAmount()));row.setTailAdjustment(money(fact.getTailAdjustment()));
            row.setAmount(money(fact.getAmount()));allocations.add(row);
            if(Objects.equals(group.getTailProjectId(),fact.getProjectId())) {
                result.setTailProjectId(fact.getProjectId().toString());result.setTailProjectCode(fact.getProjectCode());
            }
        }
        if(group.getTailProjectId()!=null && result.getTailProjectId()==null)
            throw invalidParamException(NODE+"失败：尾差归属项目不在当前有效分摊中");
        result.setAllocations(allocations);return result;
    }

    public ProjectMonthlyExpenseRespVO record(ProjectMonthlyExpenseDO record,ProjectMonthlyExpenseGroupDO group,
            Map<Long,AdminUserRespDTO> users) {
        requireRecord(record,NODE);requireGroup(record,group,NODE);
        ProjectMonthlyExpenseRespVO result=new ProjectMonthlyExpenseRespVO();result.setId(record.getId().toString());
        result.setGroupId(record.getGroupId().toString());result.setExpenseMonth(record.getExpenseMonth());
        result.setExpenseType(record.getExpenseType());result.setTotalAmount(money(record.getTotalAmount()));
        result.setTaxRate(ProjectTaxMoney.rate(record.getTaxRate(),NODE).toPlainString());
        result.setNetTotalAmount(record.getNetTotalAmount()==null?null:record.getNetTotalAmount().toPlainString());
        result.setEffectiveTotalAmount(money(effectiveTotal(record,NODE)));
        result.setStatus(record.getStatus());result.setCreateTime(record.getCreateTime());result.setConfirmTime(record.getConfirmTime());
        result.setMonthlyTotalAmount(money(group.getConfirmedTotalAmount()));result.setAllocationVersion(group.getVersion().toString());
        AdminUserRespDTO creator=users.get(record.getOperatorUserId());if(creator!=null)result.setCreatorName(creator.getNickname());
        AdminUserRespDTO confirmer=users.get(record.getConfirmUserId());if(confirmer!=null)result.setConfirmUserName(confirmer.getNickname());
        return result;
    }

    public Map<String,Object> snapshot(ProjectMonthlyExpenseDO optionalRecord,ProjectMonthlyExpenseGroupDO group) {
        Map<String,Object> result=new LinkedHashMap<>();
        if(optionalRecord!=null) {
            requireRecord(optionalRecord,NODE);requireGroup(optionalRecord,group,NODE);
            Set<Long> operators=new HashSet<>();operators.add(optionalRecord.getOperatorUserId());
            if(optionalRecord.getConfirmUserId()!=null)operators.add(optionalRecord.getConfirmUserId());
            ProjectMonthlyExpenseRespVO record=record(optionalRecord,group,userApi.getUserMap(operators));
            Map<String,Object> values=new LinkedHashMap<>();values.put("id",record.getId());values.put("groupId",record.getGroupId());
            values.put("expenseMonth",record.getExpenseMonth());values.put("expenseType",record.getExpenseType());
            values.put("totalAmount",record.getTotalAmount());values.put("status",record.getStatus());
            values.put("taxRate",record.getTaxRate());values.put("netTotalAmount",record.getNetTotalAmount());
            values.put("effectiveTotalAmount",record.getEffectiveTotalAmount());
            values.put("operatorUserId",optionalRecord.getOperatorUserId().toString());values.put("creatorName",record.getCreatorName());
            values.put("createTime",record.getCreateTime());values.put("confirmUserName",record.getConfirmUserName());
            values.put("confirmTime",record.getConfirmTime());values.put("monthlyTotalAmount",record.getMonthlyTotalAmount());
            values.put("allocationVersion",record.getAllocationVersion());result.put("record",values);
        }
        result.put("monthly",JsonUtils.convertObject(get(group),new TypeReference<Map<String,Object>>(){}));return result;
    }

    private void validate(ProjectMonthlyExpenseAllocationDO fact,ProjectMonthlyExpenseGroupDO group,Set<Long> projectIds) {
        if(fact==null || !Objects.equals(fact.getTenantId(),TenantContextHolder.getRequiredTenantId())
                || !Objects.equals(fact.getGroupId(),group.getId()) || !Objects.equals(fact.getVersion(),group.getVersion())
                || fact.getProjectId()==null || fact.getProjectId()<=0 || !projectIds.add(fact.getProjectId())
                || fact.getProjectCode()==null || fact.getProjectCode().trim().isEmpty())
            throw invalidParamException(NODE+"失败：项目分摊事实的租户、归属、版本或项目编号不一致");
        nonnegative(fact.getBasis());nonnegative(fact.getRoundedAmount());nonnegative(fact.getAmount());
        if(fact.getTailAdjustment()==null
                || fact.getRoundedAmount().add(fact.getTailAdjustment()).compareTo(fact.getAmount())!=0)
            throw invalidParamException(NODE+"失败：项目舍入金额、尾差调整与有效金额不一致");
        BigDecimal ratio=decimal(fact.getRatio()),raw=decimal(fact.getUnroundedAmount());
        if(ratio.compareTo(BigDecimal.ONE)>0 || (fact.getBasis().signum()>0 && ratio.signum()==0))
            throw invalidParamException(NODE+"失败：项目分摊比例不在有效范围");
        if(fact.getBasis().signum()==0 && (ratio.signum()!=0 || raw.signum()!=0 || fact.getRoundedAmount().signum()!=0
                || fact.getTailAdjustment().signum()!=0 || fact.getAmount().signum()!=0))
            throw invalidParamException(NODE+"失败：已退出项目仍存在非零分摊结果");
    }
    private void nonnegative(BigDecimal value) {
        if(value==null || value.signum()<0)throw invalidParamException(NODE+"失败：项目基数及有效金额必须完整且非负");
    }
    private BigDecimal decimal(String value) {
        if(value==null || !value.matches("[0-9]+(\\.[0-9]+)?"))
            throw invalidParamException(NODE+"失败：项目比例或舍入前金额不是有效非负十进制数");
        return new BigDecimal(value);
    }
    private String money(BigDecimal value) {
        return money(value,NODE);
    }
    static String money(BigDecimal value,String node) {
        if(value==null)throw invalidParamException(node+"失败：金额字段缺失");
        try{
            BigDecimal exact=value.setScale(ProjectTaxMoney.DETAIL_SCALE,RoundingMode.UNNECESSARY).stripTrailingZeros();
            return exact.setScale(Math.max(2,exact.scale())).toPlainString();
        }
        catch(ArithmeticException failure){throw invalidParamException(node+"失败：金额字段精度超过8位小数");}
    }
}
