package cn.iocoder.yudao.module.project.service.cost;

import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostRevisionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsService;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostRevisionDO;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DataAccessException;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.Objects;
import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_REVISION_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_REVISION_CONFLICT;

@Service
@Slf4j
public class ProjectCostRevisionServiceImpl implements ProjectCostRevisionService {
    @Resource private ProjectCostLedgerMapper ledgerMapper;
    @Resource private ProjectCostRevisionMapper revisionMapper;
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private ProjectStatsService projectStatsService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long revise(ProjectCostRevisionReqDTO request) {
        return execute(request, false, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long reviseFirstFromLockedSource(ProjectCostRevisionReqDTO request, Long operatorUserId) {
        return execute(request, true, operatorUserId);
    }

    private Long execute(ProjectCostRevisionReqDTO request, boolean first, Long operatorUserId) {
        try {
            if (first && (operatorUserId == null || operatorUserId <= 0)) {
                throw exception(COST_REVISION_INVALID, "首次修订的实际操作人必须完整有效");
            }
            return reviseInTransaction(request, first, operatorUserId);
        } catch (ServiceException failure) {
            log.warn("成本修订失败：{}", failure.getMessage());
            throw failure;
        } catch (DataAccessException failure) {
            log.error("成本修订失败：数据库写入或并发冲突，事务已拒绝", failure);
            throw exception(COST_REVISION_INVALID, "数据库写入或并发冲突，请重新核对后重试");
        } catch (RuntimeException failure) {
            log.error("成本修订失败：数据保存或项目汇总刷新未完成", failure);
            throw exception(COST_REVISION_INVALID, "数据保存或项目汇总刷新失败，请核对后重试");
        }
    }

    private Long reviseInTransaction(ProjectCostRevisionReqDTO request, boolean first, Long operatorUserId) {
        validate(request);
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        if (projectMapper.selectByIdForUpdate(request.getProjectId()) == null) {
            throw exception(COST_REVISION_INVALID, "项目不存在或不可访问");
        }
        ProjectCostLedgerDO ledger = ledgerMapper.selectByIdForUpdate(request.getLedgerId());
        if (ledger == null || !Objects.equals(tenantId, ledger.getTenantId())
                || !Objects.equals(request.getProjectId(), ledger.getProjectId())) {
            throw exception(COST_REVISION_INVALID, "成本流水不存在或不属于当前项目及租户");
        }
        if (Boolean.TRUE.equals(ledger.getReverseFlag())
                || !ProjectCostFactPolicy.supportsRevision(ledger.getSourceType())) {
            throw exception(COST_REVISION_INVALID, "该来源不支持修改有效金额");
        }
        boolean reviseDate = request.getOccurDate() != null;
        if (reviseDate && !"rework_record".equals(ledger.getSourceType())
                && !"rework_labor".equals(ledger.getSourceType())) {
            throw exception(COST_REVISION_INVALID, "该来源不支持修改费用日期");
        }
        // 首次来源由外层真实源单锁及状态证明，直接INSERT依靠唯一键拒绝冲突；
        // 普通入口仍保留当前读，保证外层RR旧快照的历史重放合同不变。
        ProjectCostRevisionDO existing = first ? null : revisionMapper.selectByRevisionKey(request.getRevisionKey());
        if (existing != null) {
            if (!Objects.equals(tenantId, existing.getTenantId())
                    || !Objects.equals(ledger.getId(), existing.getLedgerId())
                    || existing.getBeforeAmount().compareTo(request.getExpectedAmount()) != 0
                    || existing.getAfterAmount().compareTo(request.getAmount()) != 0
                    || !sameAmount(existing.getBeforeOriginalAmount(), request.getBeforeOriginalAmount())
                    || !sameAmount(existing.getAfterOriginalAmount(), request.getAfterOriginalAmount())
                    || !sameAmount(existing.getBeforeTaxRate(), request.getBeforeTaxRate())
                    || !sameAmount(existing.getAfterTaxRate(), request.getAfterTaxRate())
                    || !sameAmount(existing.getBeforeNetAmount(), request.getBeforeNetAmount())
                    || !sameAmount(existing.getAfterNetAmount(), request.getAfterNetAmount())
                    || !Objects.equals(existing.getReason(), request.getReason())
                    || !Objects.equals(existing.getBeforeOccurDate(), request.getExpectedOccurDate())
                    || !Objects.equals(existing.getAfterOccurDate(), request.getOccurDate())) {
                throw exception(COST_REVISION_CONFLICT);
            }
            return ledger.getId();
        }
        if (ledger.getAmount() == null || ledger.getAmount().compareTo(request.getExpectedAmount()) != 0
                || reviseDate && !Objects.equals(ledger.getOccurDate(), request.getExpectedOccurDate())) {
            throw exception(COST_REVISION_CONFLICT);
        }
        ProjectCostRevisionDO revision = ProjectCostRevisionDO.builder()
                .ledgerId(ledger.getId()).revisionKey(request.getRevisionKey())
                .beforeAmount(ledger.getAmount()).afterAmount(request.getAmount()).reason(request.getReason())
                .beforeOriginalAmount(request.getBeforeOriginalAmount()).afterOriginalAmount(request.getAfterOriginalAmount())
                .beforeTaxRate(request.getBeforeTaxRate()).afterTaxRate(request.getAfterTaxRate())
                .beforeNetAmount(request.getBeforeNetAmount()).afterNetAmount(request.getAfterNetAmount())
                .beforeOccurDate(reviseDate ? ledger.getOccurDate() : null)
                .afterOccurDate(request.getOccurDate()).build();
        revision.setTenantId(tenantId);
        if (first) {
            LocalDateTime now = LocalDateTime.now();
            revision.setCreator(operatorUserId.toString());
            revision.setUpdater(operatorUserId.toString());
            revision.setCreateTime(now);
            revision.setUpdateTime(now);
        }
        if (revisionMapper.insert(revision) != 1) {
            throw exception(COST_REVISION_INVALID, "修订审计记录未成功保存");
        }
        if (ledgerMapper.updateById(ProjectCostLedgerDO.builder()
                .id(ledger.getId()).amount(request.getAmount()).occurDate(request.getOccurDate()).build()) != 1) {
            throw exception(COST_REVISION_INVALID, "当前有效金额未成功更新");
        }
        projectStatsService.recalculateProjectCost(ledger.getProjectId());
        log.info("成本修订完成：项目编号={}，流水编号={}，修订键={}，原金额={}，现金额={}",
                ledger.getProjectId(), ledger.getId(), request.getRevisionKey(), ledger.getAmount(), request.getAmount());
        return ledger.getId();
    }

    private void validate(ProjectCostRevisionReqDTO request) {
        if (request == null || request.getProjectId() == null || request.getProjectId() <= 0
                || request.getLedgerId() == null || request.getLedgerId() <= 0
                || request.getRevisionKey() == null || request.getRevisionKey().trim().isEmpty()
                || request.getRevisionKey().length() > 100
                || request.getReason() == null || request.getReason().trim().isEmpty()
                || request.getReason().length() > 500) {
            throw exception(COST_REVISION_INVALID, "项目、流水、来源操作键及修订原因必须完整有效");
        }
        if ((request.getOccurDate() == null) != (request.getExpectedOccurDate() == null)) {
            throw exception(COST_REVISION_INVALID, "修改费用日期必须同时提供原日期和新日期");
        }
        if (!ProjectCostFactPolicy.fitsLedgerAmount(request.getExpectedAmount())
                || !ProjectCostFactPolicy.fitsLedgerAmount(request.getAmount())
                || request.getAmount().signum() < 0) {
            throw exception(COST_REVISION_INVALID, "金额无法精确保存到现有成本流水，禁止自动舍入");
        }
        validateTaxSnapshot(request.getBeforeOriginalAmount(), request.getBeforeTaxRate(),
                request.getBeforeNetAmount(), request.getExpectedAmount());
        validateTaxSnapshot(request.getAfterOriginalAmount(), request.getAfterTaxRate(),
                request.getAfterNetAmount(), request.getAmount());
    }

    private void validateTaxSnapshot(BigDecimal original, BigDecimal rate, BigDecimal net, BigDecimal effective) {
        if (original == null && rate == null && net == null) {
            return;
        }
        BigDecimal normalizedRate = ProjectTaxMoney.rate(rate, "成本修订失败");
        if (!ProjectCostFactPolicy.fitsLedgerAmount(original) || original.signum() < 0
                || !sameAmount(ProjectTaxMoney.net(original, normalizedRate), net)
                || !sameAmount(ProjectTaxMoney.effective(original, net), effective)) {
            throw exception(COST_REVISION_INVALID, "修订价税快照与有效金额不一致");
        }
    }

    private boolean sameAmount(BigDecimal first, BigDecimal second) {
        return first == null ? second == null : second != null && first.compareTo(second) == 0;
    }
}
