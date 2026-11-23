package cn.iocoder.yudao.module.project.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.finance.*;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.finance.*;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.service.companycost.ProjectMonthlyExpenseCompanyCostService;
import cn.iocoder.yudao.module.project.service.cost.*;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationCalculator.*;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService.LockedScope;
import cn.iocoder.yudao.module.project.service.operationlog.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpensePolicy.*;
import static cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseService.requireGroup;

/** 月费派生写账编排：业务强制同事务协作工费基数、项目成本与公司成本；不反向回调工费入口。 */
@Service
@Slf4j
public class ProjectMonthlyExpenseAllocationService {
    private static final String NODE="月度费用分摊";
    private static final BigDecimal ZERO=BigDecimal.ZERO.setScale(ProjectTaxMoney.DETAIL_SCALE);
    @Resource private ProjectMonthlyExpenseMapper expenseMapper;
    @Resource private ProjectMonthlyExpenseGroupMapper groupMapper;
    @Resource private ProjectMonthlyExpenseAllocationMapper allocationMapper;
    @Resource private ProjectCostLedgerMapper ledgerMapper;
    @Resource private ProjectMonthlyLaborBasisService basisService;
    @Resource private ProjectMonthlyExpenseAllocationCalculator calculator;
    @Resource private ProjectCostLedgerPostingService postingService;
    @Resource private ProjectCostRevisionService revisionService;
    @Resource private ProjectMonthlyExpenseCompanyCostService companyService;
    @Resource private ProjectMonthlyExpenseResultService resultService;
    @Resource private ProjectOperationLogService operationLogService;

    /** 调用方必须在工费事实变更前取得完整锁范围，并在所有事实回填完成后调用。 */
    @Transactional(rollbackFor=Exception.class,propagation=Propagation.MANDATORY)
    public void recalculateMonths(LockedScope scope,Long operator,Long deptId,String reason) {
        try {
            identity(operator,NODE);
            if(reason==null || reason.trim().isEmpty() || reason.length()>500)
                throw invalidParamException(NODE+"失败：重算原因不能为空且不能超过500个字符");
            if(scope==null)throw invalidParamException(NODE+"失败：缺少预先取得的月份及项目锁");
            List<ProjectMonthlyExpenseGroupDO> groups=groupMapper.selectByMonths(scope.getMonths().stream()
                    .map(YearMonth::toString).collect(Collectors.toList()));
            for(ProjectMonthlyExpenseGroupDO group:groups) {
                requireGroup(null,group,NODE);
                if(group.getVersion()==0L)continue;
                Map<String,Object> before=resultService.snapshot(null,group);
                long oldVersion=group.getVersion();
                apply(group,scope,operator,true);
                if(group.getVersion()==oldVersion)continue;
                Long audit=operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                        .objectCode(OBJECT).bizId(group.getId()).actionType(RECALCULATE).actionName("工费变化重算月度费用")
                        .operatorUserId(operator).operatorDeptId(deptId).reason(reason)
                        .beforeSnapshot(before).afterSnapshot(resultService.snapshot(null,group)).build());
                if(audit==null || audit<=0)throw invalidParamException(NODE+"失败：自动重算操作记录未保存");
            }
        } catch(ServiceException failure) {
            log.warn("月度费用重算失败：{}",failure.getMessage());
            if(failure.getMessage()!=null && failure.getMessage().startsWith("月度费用"))throw failure;
            throw invalidParamException("月度费用重算失败：关联成本处理未完成，请核对后重试");
        } catch(RuntimeException failure) {
            log.error("月度费用重算失败：派生成本或审计异常，事务整体回滚",failure);
            throw invalidParamException("月度费用重算失败：数据处理未完成，请稍后重试");
        }
    }

    @Transactional(rollbackFor=Exception.class,propagation=Propagation.MANDATORY)
    public void apply(ProjectMonthlyExpenseGroupDO group,LockedScope scope,Long operator,boolean skipIfUnchanged) {
        requireGroup(null,group,NODE);identity(operator,NODE);
        if(scope==null)throw invalidParamException(NODE+"失败：缺少预先取得的月份及项目锁");
        YearMonth month=month(group.getExpenseMonth(),NODE);scope.requireMonth(month);
        BigDecimal total=confirmedTotal(group);
        // 只豁免月费内部基数读取；043自身和普通项目入口的数据权限保持不变。
        AllocationResult result=calculator.calculate(total,DataPermissionUtils.executeIgnore(
                ()->basisService.getMonthlyLaborBasis(month)));
        List<ProjectMonthlyExpenseAllocationDO> old=DataPermissionUtils.executeIgnore(
                ()->allocationMapper.selectByGroupId(group.getId()));
        Map<Long,ProjectMonthlyExpenseAllocationDO> previous=new TreeMap<>();
        for(ProjectMonthlyExpenseAllocationDO fact:old) {
            scope.getProject(fact.getProjectId());validatePrevious(fact,group,month);
            if(previous.put(fact.getProjectId(),fact)!=null)throw invalidParamException(NODE+"失败：同项目存在重复分摊事实");
        }
        Map<Long,ProjectAllocation> current=new TreeMap<>();
        for(ProjectAllocation row:result.getAllocations()) {
            scope.getProject(row.getProjectId());effectiveAmount(row.getAmount(),NODE+"项目入账");
            current.put(row.getProjectId(),row);
        }
        Long tailId=result.getAllocations().stream().filter(row->Objects.equals(row.getProjectCode(),result.getTailProjectCode()))
                .map(ProjectAllocation::getProjectId).findFirst().orElse(null);
        if(skipIfUnchanged && unchanged(group,total,result,tailId,previous,current,scope))return;
        long version=Math.addExact(group.getVersion(),1L);
        SortedSet<Long> ids=new TreeSet<>(previous.keySet());ids.addAll(current.keySet());
        for(Long id:ids)saveFact(group,month,version,previous.get(id),current.get(id),scope.getProject(id));
        // 仅按实际入账目的地校验整数容量，月度合计支持跨项目累加。
        companyService.sync(group.getId(),group.getExpenseMonth(),group.getExpenseType(),result.getCompanyAmount(),operator);
        group.setConfirmedTotalAmount(total);group.setTotalBasis(result.getTotalBasis());
        group.setProjectAmount(result.getProjectAmount());group.setCompanyAmount(result.getCompanyAmount());
        group.setVersion(version);group.setTailProjectId(tailId);
        if(groupMapper.updateAllocationResult(group)!=1)throw invalidParamException(NODE+"失败：当前月度分摊结果未保存");
        log.info("月度费用分摊完成：月份={}，类型={}，版本={}，已确认总额={}，项目金额={}，公司金额={}",
                month,group.getExpenseType(),version,total,result.getProjectAmount(),result.getCompanyAmount());
    }

    private BigDecimal confirmedTotal(ProjectMonthlyExpenseGroupDO group) {
        BigDecimal total=ZERO;
        for(ProjectMonthlyExpenseDO record:expenseMapper.selectByGroupId(group.getId())) {
            if(!Objects.equals(record.getTenantId(),group.getTenantId())
                    || !Objects.equals(record.getExpenseMonth(),group.getExpenseMonth())
                    || !Objects.equals(record.getExpenseType(),group.getExpenseType())
                    || (!"confirmed".equals(record.getStatus()) && !"pending".equals(record.getStatus())))
                throw invalidParamException(NODE+"失败：月份类型内存在不一致的费用记录");
            if("confirmed".equals(record.getStatus()))total=total.add(effectiveTotal(record,NODE));
        }
        return total;
    }

    private void validatePrevious(ProjectMonthlyExpenseAllocationDO fact,ProjectMonthlyExpenseGroupDO group,YearMonth month) {
        if(fact.getId()==null || fact.getLedgerId()==null || !Objects.equals(fact.getTenantId(),group.getTenantId())
                || !Objects.equals(fact.getGroupId(),group.getId()) || !Objects.equals(fact.getVersion(),group.getVersion())
                || fact.getAmount()==null)
            throw invalidParamException(NODE+"失败：原分摊事实或版本不完整，请核对");
        ProjectCostLedgerDO ledger=DataPermissionUtils.executeIgnore(()->ledgerMapper.selectByIdForUpdate(fact.getLedgerId()));
        String source=sourceType(group);
        if(ledger==null || !Objects.equals(ledger.getTenantId(),group.getTenantId())
                || !Objects.equals(ledger.getProjectId(),fact.getProjectId())
                || !Objects.equals(ledger.getSourceId(),fact.getId()) || !Objects.equals(ledger.getSourceType(),source)
                || !Objects.equals(ledger.getSourceDocumentId(),group.getId())
                || !Objects.equals(ledger.getCostType(),group.getExpenseType())
                || !Objects.equals(ledger.getIdempotencyKey(),source+":"+fact.getId())
                || !Objects.equals(ledger.getOccurDate(),month.atDay(1))
                || !Boolean.FALSE.equals(ledger.getReverseFlag()) || ledger.getAmount()==null
                || ledger.getAmount().compareTo(fact.getAmount())!=0)
            throw invalidParamException(NODE+"失败：原分摊事实与当前成本流水不一致，请核对");
    }

    private void saveFact(ProjectMonthlyExpenseGroupDO group,YearMonth month,long version,
                          ProjectMonthlyExpenseAllocationDO fact,ProjectAllocation row,ProjectBaseDO project) {
        BigDecimal oldAmount=fact==null?null:fact.getAmount();
        boolean insert=fact==null;
        if(insert) {
            fact=new ProjectMonthlyExpenseAllocationDO();fact.setGroupId(group.getId());fact.setProjectId(project.getId());
            fact.setTenantId(TenantContextHolder.getRequiredTenantId());
        }
        fact.setProjectCode(project.getProjectCode());fact.setProjectName(project.getProjectName());fact.setVersion(version);
        fact.setBasis(row==null?ZERO:row.getBasis());fact.setRatio(row==null?"0":row.getRatio().toPlainString());
        fact.setUnroundedAmount(row==null?"0":row.getUnroundedAmount().toPlainString());
        fact.setRoundedAmount(row==null?ZERO:row.getRoundedAmount());fact.setTailAdjustment(row==null?ZERO:row.getTailAdjustment());
        fact.setAmount(row==null?ZERO:row.getAmount());
        if(insert && (allocationMapper.insert(fact)!=1 || fact.getId()==null))
            throw invalidParamException(NODE+"失败：项目分摊来源事实未保存");
        String source=sourceType(group);
        final ProjectMonthlyExpenseAllocationDO target=fact;
        if(insert) {
            Long ledgerId=DataPermissionUtils.executeIgnore(()->postingService.post(ProjectCostLedgerPostReqDTO.builder()
                    .projectId(project.getId()).sourceType(source).sourceId(target.getId()).sourceDocumentId(group.getId())
                    .costType(group.getExpenseType()).amount(target.getAmount()).occurDate(month.atDay(1))
                    .idempotencyKey(source+":"+target.getId()).remark("月度费用确认分摊").build()));
            if(ledgerId==null || ledgerId<=0)throw invalidParamException(NODE+"失败：项目成本流水未保存");
            fact.setLedgerId(ledgerId);
        } else if(oldAmount.compareTo(fact.getAmount())!=0) {
            DataPermissionUtils.executeIgnore(()->revisionService.revise(ProjectCostRevisionReqDTO.builder()
                    .projectId(project.getId()).ledgerId(target.getLedgerId())
                    .revisionKey("monthly_expense:"+group.getId()+":"+version+":"+target.getId())
                    .expectedAmount(oldAmount).amount(target.getAmount()).reason("月度费用按最新金额及工费基数重算").build()));
        }
        if(allocationMapper.updateById(fact)!=1)throw invalidParamException(NODE+"失败：项目分摊有效结果未保存");
    }

    private boolean unchanged(ProjectMonthlyExpenseGroupDO group,BigDecimal total,AllocationResult result,Long tailId,
                              Map<Long,ProjectMonthlyExpenseAllocationDO> old,Map<Long,ProjectAllocation> current,LockedScope scope) {
        if(!same(group.getConfirmedTotalAmount(),total) || !same(group.getTotalBasis(),result.getTotalBasis())
                || !same(group.getProjectAmount(),result.getProjectAmount()) || !same(group.getCompanyAmount(),result.getCompanyAmount())
                || !Objects.equals(group.getTailProjectId(),tailId) || !old.keySet().containsAll(current.keySet()))return false;
        for(ProjectMonthlyExpenseAllocationDO fact:old.values()) {
            ProjectAllocation row=current.get(fact.getProjectId());ProjectBaseDO project=scope.getProject(fact.getProjectId());
            if(!Objects.equals(fact.getProjectCode(),project.getProjectCode()) || !Objects.equals(fact.getProjectName(),project.getProjectName())
                    || !same(fact.getBasis(),row==null?ZERO:row.getBasis())
                    || !Objects.equals(fact.getRatio(),row==null?"0":row.getRatio().toPlainString())
                    || !Objects.equals(fact.getUnroundedAmount(),row==null?"0":row.getUnroundedAmount().toPlainString())
                    || !same(fact.getRoundedAmount(),row==null?ZERO:row.getRoundedAmount())
                    || !same(fact.getTailAdjustment(),row==null?ZERO:row.getTailAdjustment())
                    || !same(fact.getAmount(),row==null?ZERO:row.getAmount()))return false;
        }
        return true;
    }
    private boolean same(BigDecimal left,BigDecimal right){return left!=null && left.compareTo(right)==0;}
    private String sourceType(ProjectMonthlyExpenseGroupDO group) {
        return "manufacturing".equals(group.getExpenseType())?"monthly_manufacturing_allocation":"monthly_social_insurance_allocation";
    }
}
