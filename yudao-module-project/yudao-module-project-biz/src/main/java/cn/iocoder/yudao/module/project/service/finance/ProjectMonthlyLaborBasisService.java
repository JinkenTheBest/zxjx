package cn.iocoder.yudao.module.project.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostRevisionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectProcessLaborDO;
import cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectRepairLaborDO;
import cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectReworkLaborDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostRevisionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.labor.ProjectProcessLaborMapper;
import cn.iocoder.yudao.module.project.dal.mysql.labor.ProjectRepairLaborMapper;
import cn.iocoder.yudao.module.project.dal.mysql.labor.ProjectReworkLaborMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationCalculator.ProjectBasis;
import cn.iocoder.yudao.module.project.service.labor.ProjectReworkLaborPrice;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 只读月度分摊基数；不写实际成本，不按工序持续月份扩张同一笔人工。 */
@Service
@Slf4j
public class ProjectMonthlyLaborBasisService {
    private static final String NODE = "月度直接人工基数查询";
    @Resource private ProjectCostLedgerMapper ledgerMapper;
    @Resource private ProjectCostRevisionMapper revisionMapper;
    @Resource private ProjectProcessLaborMapper processLaborMapper;
    @Resource private ProjectRepairLaborMapper repairLaborMapper;
    @Resource private ProjectReworkLaborMapper reworkLaborMapper;
    @Resource private ProjectReworkRecordMapper reworkMapper;
    @Resource private ProjectBaseMapper projectMapper;

    /** 返回现有项目数据范围内本月正人工基数，直接供两类月费的042计算器使用。 */
    @Transactional(readOnly = true)
    public List<ProjectBasis> getMonthlyLaborBasis(YearMonth month) {
        try {
            if (month == null) throw failure("费用月份不能为空");
            Long tenantId = TenantContextHolder.getRequiredTenantId();
            List<ProjectCostLedgerDO> ledgers = ledgerMapper.selectMonthlyDirectLabor(
                    month.atDay(1), month.plusMonths(1).atDay(1));
            if (ledgers.isEmpty()) return Collections.emptyList();

            // 三类人工事实表不单独具备项目数据范围；只按已授权台账的来源编号批量读取并核验归属。
            Map<Long, ProjectProcessLaborDO> processes = load(ledgers,
                    r -> r.getSourceType().startsWith("process_"), processLaborMapper::selectBatchIds,
                    ProjectProcessLaborDO::getId);
            Map<Long, ProjectRepairLaborDO> repairs = load(ledgers,
                    r -> "repair_labor".equals(r.getSourceType()), repairLaborMapper::selectBatchIds,
                    ProjectRepairLaborDO::getId);
            Map<Long, ProjectReworkLaborDO> reworks = load(ledgers,
                    r -> "rework_labor".equals(r.getSourceType()), reworkLaborMapper::selectBatchIds,
                    ProjectReworkLaborDO::getId);
            Map<Long, ProjectCostRevisionDO> reworkRevisions = load(ledgers,
                    r -> "rework_labor".equals(r.getSourceType()), ProjectCostLedgerDO::getId,
                    revisionMapper::selectLatestByLedgerIds, ProjectCostRevisionDO::getLedgerId);
            Map<Long, ProjectReworkRecordDO> legacy = load(ledgers,
                    r -> "rework_record".equals(r.getSourceType()), reworkMapper::selectBatchIds,
                    ProjectReworkRecordDO::getId);
            Map<Long, BigDecimal> totals = new LinkedHashMap<>();
            Set<String> sources = new HashSet<>();
            for (ProjectCostLedgerDO row : ledgers) {
                requireTenant(row, tenantId);
                if (row.getId() == null || row.getProjectId() == null || row.getSourceId() == null
                        || !"labor".equals(row.getCostType()) || Boolean.TRUE.equals(row.getReverseFlag())
                        || row.getReverseSourceId() != null || row.getWorkHours() != null
                        || row.getOccurDate() == null || !month.equals(YearMonth.from(row.getOccurDate()))) {
                    throw failure("有效人工流水信息不完整或分类、月份不一致，请核对");
                }
                requireAmount(row.getAmount());
                if (!sources.add(row.getSourceType() + ":" + row.getSourceId())) {
                    throw failure("同一人工来源存在重复有效流水，请核对");
                }
                switch (row.getSourceType()) {
                    case "process_initial_labor":
                    case "process_dispatch_labor":
                        ProjectProcessLaborDO process = processes.get(row.getSourceId());
                        requireFact(process, process == null ? null : process.getProjectId(), row, tenantId);
                        if (!Objects.equals(row.getId(), process.getLedgerId())
                                || !Objects.equals(row.getSourceDocumentId(), process.getProcessTaskId())
                                || !("process_initial_labor".equals(row.getSourceType()) ? "initial" : "additional")
                                        .equals(process.getKind())) throw failure("工序工费事实与入账流水关联不一致，请核对");
                        requireValues(row, ProjectTaxMoney.effective(process.getAmount(), process.getNetAmount()), process.getOccurDate());
                        break;
                    case "repair_labor":
                        ProjectRepairLaborDO repair = repairs.get(row.getSourceId());
                        requireFact(repair, repair == null ? null : repair.getProjectId(), row, tenantId);
                        if (!Objects.equals(row.getSourceDocumentId(), repair.getId()))
                            throw failure("维修普通工费事实与来源单据不一致，请核对");
                        requireValues(row, ProjectTaxMoney.effective(repair.getAmount(), repair.getNetAmount()), repair.getFeeDate());
                        break;
                    case "rework_labor":
                        ProjectReworkLaborDO rework = reworks.get(row.getSourceId());
                        requireFact(rework, rework == null ? null : rework.getProjectId(), row, tenantId);
                        if (!Objects.equals(row.getSourceDocumentId(), rework.getReworkId()))
                            throw failure("返工工费事实与来源单据不一致，请核对");
                        requireCurrentReworkValues(row, rework, reworkRevisions.get(row.getId()), tenantId);
                        break;
                    case "rework_record":
                        ProjectReworkRecordDO record = legacy.get(row.getSourceId());
                        requireFact(record, record == null ? null : record.getProjectId(), row, tenantId);
                        if (record.getFeeDate() == null) {
                            log.info("月度直接人工基数查询：历史单笔返工未保存工费日期，本次未纳入，返工编号={}", record.getId());
                            continue;
                        }
                        requireValues(row, record.getEffectiveCostAmount(), record.getFeeDate());
                        break;
                    default:
                        throw failure("人工流水来源不在本次已确认范围内");
                }
                totals.merge(row.getProjectId(), row.getAmount(), BigDecimal::add);
            }
            if (totals.isEmpty()) return Collections.emptyList();
            Map<Long, ProjectBaseDO> projects = projectMapper.selectBatchIds(totals.keySet()).stream()
                    .collect(Collectors.toMap(ProjectBaseDO::getId, Function.identity()));
            List<ProjectBasis> result = new ArrayList<>();
            for (Map.Entry<Long, BigDecimal> total : totals.entrySet()) {
                ProjectBaseDO project = projects.get(total.getKey());
                requireTenant(project, tenantId);
                if (project.getProjectCode() == null || project.getProjectCode().trim().isEmpty())
                    throw failure("来源项目编号缺失，请核对");
                if (total.getValue().signum() > 0) result.add(new ProjectBasis(
                        project.getId(), project.getProjectCode(), total.getValue()));
            }
            result.sort(Comparator.comparing(ProjectBasis::getProjectCode));
            log.info("月度直接人工基数查询完成：月份={}，有效来源数={}，正基数项目数={}", month, sources.size(), result.size());
            return Collections.unmodifiableList(result);
        } catch (ServiceException failure) {
            log.warn("月度直接人工基数查询失败：{}", failure.getMessage());
            if (failure.getMessage() != null && failure.getMessage().startsWith(NODE)) throw failure;
            throw failure("来源校验或数据读取未完成，请核对后重试");
        } catch (RuntimeException failure) {
            log.error("月度直接人工基数查询失败：来源事实或有效费用读取异常", failure);
            throw failure("数据读取未完成，请稍后重试");
        }
    }

    private void requireCurrentReworkValues(ProjectCostLedgerDO row, ProjectReworkLaborDO fact,
                                            ProjectCostRevisionDO revision, Long tenantId) {
        if (revision == null) {
            requireValues(row, ProjectTaxMoney.effective(fact.getAmount(), fact.getNetAmount()), fact.getFeeDate());
            return;
        }
        requireTenant(revision, tenantId);
        requireValues(row, revision.getAfterAmount(), revision.getAfterOccurDate());
        requireValues(row, ProjectReworkLaborPrice.afterRevision(revision).effectiveAmount(), revision.getAfterOccurDate());
    }

    private <T> Map<Long, T> load(List<ProjectCostLedgerDO> rows,
                                 java.util.function.Predicate<ProjectCostLedgerDO> filter,
                                 Function<Collection<Long>, List<T>> query, Function<T, Long> id) {
        return load(rows, filter, ProjectCostLedgerDO::getSourceId, query, id);
    }

    private <T> Map<Long, T> load(List<ProjectCostLedgerDO> rows,
                                 java.util.function.Predicate<ProjectCostLedgerDO> filter,
                                 Function<ProjectCostLedgerDO, Long> sourceId,
                                 Function<Collection<Long>, List<T>> query, Function<T, Long> id) {
        Set<Long> ids = rows.stream().filter(filter).map(sourceId).collect(Collectors.toSet());
        return ids.isEmpty() ? Collections.emptyMap() : query.apply(ids).stream().collect(Collectors.toMap(id, Function.identity()));
    }
    private void requireFact(TenantBaseDO fact, Long projectId, ProjectCostLedgerDO row, Long tenantId) {
        requireTenant(fact, tenantId);
        if (!Objects.equals(projectId, row.getProjectId())) throw failure("人工来源事实与项目归属不一致，请核对");
    }
    private void requireTenant(TenantBaseDO row, Long tenantId) {
        if (row == null || !Objects.equals(tenantId, row.getTenantId()) || Boolean.TRUE.equals(row.getDeleted()))
            throw failure("来源事实、有效费用或项目不存在或无权访问，请核对");
    }
    private void requireValues(ProjectCostLedgerDO row, BigDecimal amount, LocalDate date) {
        requireAmount(amount);
        if (row.getAmount().compareTo(amount) != 0 || !Objects.equals(row.getOccurDate(), date))
            throw failure("人工来源事实与有效金额、发生日期不一致，请核对");
    }
    private void requireAmount(BigDecimal amount) {
        if (amount == null || amount.signum() < 0 || amount.stripTrailingZeros().scale() > ProjectTaxMoney.DETAIL_SCALE
                || amount.compareTo(new BigDecimal("9999999999999999.99999999")) > 0)
            throw failure("有效工费金额必须非负且能精确保存，请核对");
    }
    private ServiceException failure(String reason) { return invalidParamException(NODE + "失败：" + reason); }
}
