package cn.iocoder.yudao.module.project.service.finance;

import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.finance.ProjectMonthlyExpenseGroupDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.finance.ProjectMonthlyExpenseAllocationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.finance.ProjectMonthlyExpenseGroupMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import javax.annotation.Resource;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 月份守卫先于全部项目锁，再接原工费事实锁；RC避免等待后沿用旧RR快照。 */
@Service
public class ProjectMonthlyExpenseLockService {
    @Resource private ProjectMonthlyExpenseGroupMapper groupMapper;
    @Resource private ProjectMonthlyExpenseAllocationMapper allocationMapper;
    @Resource private ProjectCostLedgerMapper ledgerMapper;
    @Resource private ProjectBaseMapper projectMapper;

    public void lockMonths(Collection<YearMonth> months) {
        requireTransaction();
        if(months==null || months.isEmpty() || months.stream().anyMatch(Objects::isNull))
            throw invalidParamException("月度费用锁定失败：受影响月份必须完整");
        Long tenantId=TenantContextHolder.getRequiredTenantId();
        for(YearMonth month:new TreeSet<>(months)) {
            groupMapper.ensureMonth(tenantId,month.toString());
            if(!month.toString().equals(groupMapper.lockMonth(tenantId,month.toString())))
                throw invalidParamException("月度费用锁定失败：月份守卫未取得，请重试");
        }
    }

    /** 原业务入口先完成访问授权；这里只豁免派生月费所需的全租户候选和项目锁读取。 */
    public LockedScope lockForMonths(Collection<YearMonth> months,Collection<Long> operationProjectIds) {
        lockMonths(months);
        SortedSet<YearMonth> orderedMonths=new TreeSet<>(months);
        if(operationProjectIds==null || operationProjectIds.stream().anyMatch(id->id==null || id<=0))
            throw invalidParamException("月度费用锁定失败：操作项目范围不完整");
        Map<Long,ProjectBaseDO> projects=DataPermissionUtils.executeIgnore(()->{
            SortedSet<Long> ids=new TreeSet<>(operationProjectIds);
            for(YearMonth month:orderedMonths)
                ledgerMapper.selectMonthlyDirectLabor(month.atDay(1),month.plusMonths(1).atDay(1))
                        .forEach(ledger->ids.add(ledger.getProjectId()));
            List<Long> groupIds=groupMapper.selectByMonths(orderedMonths.stream()
                    .map(YearMonth::toString).collect(Collectors.toList())).stream()
                    .map(ProjectMonthlyExpenseGroupDO::getId).collect(Collectors.toList());
            allocationMapper.selectByGroupIds(groupIds).forEach(fact->ids.add(fact.getProjectId()));
            Map<Long,ProjectBaseDO> locked=new LinkedHashMap<>();
            for(Long id:ids) {
                ProjectBaseDO project=projectMapper.selectByIdForUpdate(id);
                if(project==null || !Objects.equals(project.getTenantId(),TenantContextHolder.getRequiredTenantId()))
                    throw invalidParamException("月度费用锁定失败：受影响项目不存在或不属于当前租户");
                locked.put(id,project);
            }
            return locked;
        });
        LockedScope scope=new LockedScope(TenantContextHolder.getRequiredTenantId(),orderedMonths,projects);
        TransactionSynchronizationManager.registerSynchronization(scope);
        return scope;
    }

    private static void requireTransaction() {
        if(!TransactionSynchronizationManager.isActualTransactionActive()
                || !Objects.equals(TransactionDefinition.ISOLATION_READ_COMMITTED,
                TransactionSynchronizationManager.getCurrentTransactionIsolationLevel()))
            throw invalidParamException("月度费用锁定失败：事务隔离必须为READ_COMMITTED，请核对调用入口");
    }

    /** 仅当前事务可用，禁止取得项目锁后临时扩充月份或项目集合。 */
    public static final class LockedScope implements TransactionSynchronization {
        private final Long tenantId;
        private final SortedSet<YearMonth> months;
        private final Map<Long,ProjectBaseDO> projects;
        private boolean completed;

        private LockedScope(Long tenantId,SortedSet<YearMonth> months,Map<Long,ProjectBaseDO> projects) {
            this.tenantId=tenantId;this.months=Collections.unmodifiableSortedSet(new TreeSet<>(months));
            this.projects=Collections.unmodifiableMap(new LinkedHashMap<>(projects));
        }
        public SortedSet<YearMonth> getMonths(){requireCurrent();return months;}
        public void requireMonth(YearMonth month) {
            requireCurrent();
            if(!months.contains(month))throw invalidParamException("月度费用重算失败：受影响月份未预先锁定，请重新提交");
        }
        public ProjectBaseDO getProject(Long id) {
            requireCurrent();
            ProjectBaseDO project=projects.get(id);
            if(project==null)throw invalidParamException("月度费用重算失败：受影响项目未预先锁定，请重新提交");
            return project;
        }
        private void requireCurrent() {
            requireTransaction();
            if(completed || !Objects.equals(tenantId,TenantContextHolder.getRequiredTenantId())
                    || !TransactionSynchronizationManager.getSynchronizations().contains(this))
                throw invalidParamException("月度费用重算失败：锁定范围不属于当前租户或事务");
        }
        @Override public void afterCompletion(int status){completed=true;}
    }
}