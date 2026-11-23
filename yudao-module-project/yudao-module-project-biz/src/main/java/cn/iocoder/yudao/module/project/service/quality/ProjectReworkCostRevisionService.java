package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkCostRevisionReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostRevisionDO;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostRevisionMapper;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostRevisionService;
import cn.iocoder.yudao.module.project.service.labor.ProjectReworkLaborPrice;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService.LockedScope;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.Collections;
import java.util.Objects;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.project.service.labor.ProjectReworkLaborPrice.validateEffectiveAmount;
import static cn.iocoder.yudao.module.project.service.labor.ProjectReworkLaborPrice.validateGrossAmount;

/** 仅更正已完成返工的同一有效工费；不触发返工、复验、材料或外协流程。 */
@Service
@Slf4j
public class ProjectReworkCostRevisionService {
    private static final String NODE = "返工工费更正";
    @Resource private ProjectReworkRecordMapper reworkMapper;
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private ProjectCostLedgerMapper ledgerMapper;
    @Resource private ProjectCostRevisionMapper revisionMapper;
    @Resource private ProjectCostRevisionService revisionService;
    @Resource private ProjectOperationLogService operationLogService;
    @Resource private ProjectMonthlyExpenseLockService monthlyExpenseLockService;
    @Resource private ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void reviseCost(Long id, Long operatorUserId, ProjectReworkCostRevisionReqVO request) {
        LocalDate today = LocalDate.now();
        try {
            revise(id, operatorUserId, request, today);
        } catch (ServiceException failure) {
            log.warn("返工工费更正失败：{}", failure.getMessage());
            if (failure.getMessage() != null && failure.getMessage().startsWith(NODE)) throw failure;
            throw invalidParamException(NODE + "失败：" + failure.getMessage());
        } catch (RuntimeException failure) {
            log.error("返工工费更正失败：数据读取、保存或成本汇总异常", failure);
            throw invalidParamException(NODE + "失败：数据处理未完成，请稍后重试");
        }
    }

    private void revise(Long id, Long operatorUserId, ProjectReworkCostRevisionReqVO request, LocalDate today) {
        validate(id, operatorUserId, request);
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        ProjectReworkRecordDO reference = reworkMapper.selectById(id);
        if (reference == null || !Objects.equals(tenantId, reference.getTenantId())) {
            throw invalidParamException(NODE + "失败：返工记录不存在或无权访问");
        }
        if (projectMapper.selectById(reference.getProjectId()) == null) {
            throw invalidParamException(NODE + "失败：项目不存在或无权访问");
        }
        if (reference.getFeeDate() == null) {
            throw invalidParamException(NODE + "失败：历史记录未保存工费日期，本次不处理历史数据");
        }
        ProjectCostLedgerDO ledgerReference = ledgerMapper.selectBySource("rework_record", id);
        // RC下父记录与台账的两次普通读取可能跨过一次完整提交，锁前只核对来源身份。
        if (ledgerReference == null || ledgerReference.getId() == null
                || !Objects.equals(tenantId, ledgerReference.getTenantId())
                || !Objects.equals(reference.getProjectId(), ledgerReference.getProjectId())
                || Boolean.TRUE.equals(ledgerReference.getReverseFlag()) || !"labor".equals(ledgerReference.getCostType())
                || ledgerReference.getAmount() == null || ledgerReference.getOccurDate() == null) {
            throw invalidParamException(NODE + "失败：有效人工费用来源不完整或归属不一致，请核对");
        }
        LockedScope scope = monthlyExpenseLockService.lockForMonths(
                Arrays.asList(YearMonth.from(ledgerReference.getOccurDate()), YearMonth.from(request.getFeeDate())),
                Collections.singleton(reference.getProjectId()));
        // 月份及完整项目范围已锁定，继续原项目→返工→台账锁序，并复核预读归属。
        if (projectMapper.selectByIdForUpdate(reference.getProjectId()) == null) {
            throw invalidParamException(NODE + "失败：项目不存在或无权访问");
        }
        ProjectReworkRecordDO record = reworkMapper.selectByIdForUpdate(id);
        if (record == null || !Objects.equals(tenantId, record.getTenantId())
                || !Objects.equals(reference.getProjectId(), record.getProjectId())) {
            throw invalidParamException(NODE + "失败：返工记录已变化或无权访问");
        }
        if (!Arrays.asList(ProjectReworkStatusEnum.PENDING_RECHECK.getStatus(),
                ProjectReworkStatusEnum.RECHECK_QUALIFIED.getStatus(),
                ProjectReworkStatusEnum.RECHECK_UNQUALIFIED.getStatus()).contains(record.getStatus())) {
            throw invalidParamException(NODE + "失败：仅已完成返工的工费允许更正");
        }
        if (record.getFeeDate() == null) {
            throw invalidParamException(NODE + "失败：历史记录未保存工费日期，本次不处理历史数据");
        }
        ProjectCostLedgerDO ledger = ledgerMapper.selectBySourceForUpdate("rework_record", id);
        requireEffective(record, ledger, tenantId);
        String key = "rw:" + id + ":" + request.getRequestId();
        ProjectCostRevisionDO saved = revisionMapper.selectByRevisionKey(key);
        if (saved != null) {
            // 公共修订服务核对原请求的前后价税、日期和原因，保留当前工费。
            if (revisionService.revise(ProjectReworkLaborPrice.retry(ledger, key, request, saved, NODE)) == null) {
                throw invalidParamException(NODE + "失败：成本修订未保存");
            }
            log.info("返工工费更正重试成功：返工编号={}，提交标识={}，未重复入账", id, request.getRequestId());
            return;
        }
        if (!Objects.equals(ledgerReference.getId(), ledger.getId())
                || ledgerReference.getAmount().compareTo(ledger.getAmount()) != 0
                || !Objects.equals(ledgerReference.getOccurDate(), ledger.getOccurDate())) {
            throw invalidParamException(NODE + "失败：等待锁定期间金额或日期已变化，请刷新后重试");
        }
        if (request.getFeeDate().isBefore(today)) {
            throw invalidParamException(NODE + "失败：工费日期只能为今天及以后");
        }
        if (ledger.getAmount().compareTo(request.getExpectedAmount()) != 0
                || !Objects.equals(record.getFeeDate(), request.getExpectedFeeDate())) {
            throw invalidParamException(NODE + "失败：金额或日期已被更正，请刷新后重试");
        }
        ProjectReworkLaborPrice before = new ProjectReworkLaborPrice(
                record.getCostAmount(), record.getTaxRate(), record.getNetCostAmount());
        ProjectReworkLaborPrice after = ProjectReworkLaborPrice.revise(
                request.getCostAmount(), before.getTaxRate(), request.getTaxRate(), NODE);
        if (revisionService.revise(before.revision(ledger, key, request, after)) == null) {
            throw invalidParamException(NODE + "失败：成本修订未保存");
        }
        if (reworkMapper.updateById(ProjectReworkRecordDO.builder().id(id)
                .costAmount(after.getOriginalAmount()).taxRate(after.getTaxRate()).netCostAmount(after.getNetAmount())
                .feeDate(request.getFeeDate()).build()) != 1) {
            throw invalidParamException(NODE + "失败：返工工费记录未保存");
        }
        Long auditId = operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode("project_rework_record").bizId(id).projectId(record.getProjectId())
                .actionType("rework_cost_revision").actionName("更正返工工费")
                .operatorUserId(operatorUserId).reason(request.getReason())
                .beforeSnapshot(snapshot(before, record.getFeeDate(), ledger.getId()))
                .afterSnapshot(snapshot(after, request.getFeeDate(), ledger.getId())).build());
        if (auditId == null) throw invalidParamException(NODE + "失败：操作审计记录未保存");
        monthlyExpenseAllocationService.recalculateMonths(scope, operatorUserId, null, "更正原单笔返工工费后重算原新月份费用");
        log.info("返工工费更正成功：项目编号={}，返工编号={}，原金额={}，新金额={}，原日期={}，新日期={}，操作人={}",
                record.getProjectId(), id, before.effectiveAmount(), after.effectiveAmount(),
                record.getFeeDate(), request.getFeeDate(), operatorUserId);
    }

    private void requireEffective(ProjectReworkRecordDO record, ProjectCostLedgerDO ledger, Long tenantId) {
        if (ledger == null || !Objects.equals(tenantId, ledger.getTenantId())
                || !Objects.equals(record.getProjectId(), ledger.getProjectId())
                || Boolean.TRUE.equals(ledger.getReverseFlag()) || !"labor".equals(ledger.getCostType())
                || !Objects.equals(record.getFeeDate(), ledger.getOccurDate())
                || record.getCostAmount() == null || ledger.getAmount() == null
                || record.getEffectiveCostAmount().compareTo(ledger.getAmount()) != 0) {
            throw invalidParamException(NODE + "失败：返工记录与有效人工费用不一致，请核对");
        }
    }

    private void validate(Long id, Long operator, ProjectReworkCostRevisionReqVO req) {
        if (id == null || id <= 0 || operator == null || operator <= 0 || req == null) {
            throw invalidParamException(NODE + "失败：返工编号、操作人及参数必须完整有效");
        }
        validateGrossAmount(req.getCostAmount(), NODE);
        validateEffectiveAmount(req.getExpectedAmount(), NODE);
        if (req.getFeeDate() == null || req.getExpectedFeeDate() == null) {
            throw invalidParamException(NODE + "失败：原日期和新日期不能为空");
        }
        if (req.getRequestId() == null || req.getRequestId().trim().isEmpty() || req.getRequestId().length() > 64
                || req.getReason() == null || req.getReason().trim().isEmpty() || req.getReason().length() > 500) {
            throw invalidParamException(NODE + "失败：提交标识及原因不能为空，且不能超过64及500个字符");
        }
    }

    private Map<String, Object> snapshot(ProjectReworkLaborPrice price, LocalDate date, Long ledgerId) {
        Map<String, Object> values = new LinkedHashMap<>();
        price.fillSnapshot(values);
        values.put("feeDate", date.toString());
        values.put("costLedgerId", ledgerId);
        return values;
    }

}
