package cn.iocoder.yudao.module.project.service.cost;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_REVERSE_SOURCE_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_REVERSAL_ORDER_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_SETTLEMENT_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_FACT_INVALID;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

@Service
@Validated
@Slf4j
public class ProjectCostLedgerPostingServiceImpl implements ProjectCostLedgerPostingService {

    private static final String SOURCE_ORIGINAL = "outsourcing_reconciliation";
    private static final String SOURCE_REVERSE = "outsourcing_reconciliation_reverse";
    private static final String SOURCE_WORK_REPORT = "work_report";
    private static final String COST_SERVICE = "outsourcing_service";
    private static final String COST_LOSS = "outsourcing_loss";
    private static final String COST_ADJUSTMENT = "outsourcing_adjustment";
    private static final String COST_LABOR = "labor";
    private static final Set<String> COST_TYPES = new HashSet<>(Arrays.asList(
            COST_SERVICE, COST_LOSS, COST_ADJUSTMENT, COST_LABOR));
    private static final int MAX_TRANSACTION_ATTEMPTS = 3;

    @Resource
    private ProjectCostLedgerMapper ledgerMapper;
    @Resource
    private PlatformTransactionManager transactionManager;
    @Resource
    private ProjectBaseMapper projectMapper;
    @Resource
    private ProjectStatsService projectStatsService;

    @Override
    public Long post(ProjectCostLedgerPostReqDTO reqDTO) {
        try {
            return postWithTransaction(reqDTO);
        } catch (RuntimeException failure) {
            if (reqDTO == null || !ProjectCostFactPolicy.supports(reqDTO.getSourceType())) {
                throw failure;
            }
            log.error("成本入账失败：来源={}，事实编号={}，数据保存或汇总刷新未完成",
                    reqDTO.getSourceType(), reqDTO.getSourceId(), failure);
            if (failure instanceof ServiceException
                    && Objects.equals(((ServiceException) failure).getCode(), COST_FACT_INVALID.getCode())) {
                throw failure;
            }
            String reason = failure instanceof ServiceException
                    ? "来源事实与已有入账内容冲突，请核对原单据"
                    : "数据保存或项目汇总刷新失败，请核对后重试";
            throw exception(COST_FACT_INVALID, reason);
        }
    }

    private Long postWithTransaction(ProjectCostLedgerPostReqDTO reqDTO) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        validateAndNormalize(reqDTO);
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            try {
                return postInTransaction(reqDTO, tenantId);
            } catch (DuplicateKeyException exception) {
                throw duplicateFailure(exception);
            }
        }
        for (int attempt = 1; attempt <= MAX_TRANSACTION_ATTEMPTS; attempt++) {
            try {
                return new TransactionTemplate(transactionManager)
                        .execute(status -> postInTransaction(reqDTO, tenantId));
            } catch (DuplicateKeyException exception) {
                if (attempt == MAX_TRANSACTION_ATTEMPTS) {
                    throw duplicateFailure(exception);
                }
            } catch (ConcurrencyFailureException exception) {
                if (attempt == MAX_TRANSACTION_ATTEMPTS) {
                    throw exception;
                }
            }
        }
        throw new IllegalStateException("cost ledger transaction retry exhausted unexpectedly");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    // 调用方已锁定并校验报工归属；内部成本同步不能再要求报工人是项目负责人。租户过滤不变。
    @DataPermission(enable = false)
    public Long syncWorkReportLaborHours(Long workReportId, Long projectId,
                                         BigDecimal workHours, java.time.LocalDate occurDate) {
        if (workReportId == null || projectId == null || occurDate == null) {
            throw invalid("work report labor ledger identifiers and occurDate must not be null");
        }
        ProjectCostLedgerPostReqDTO request = ProjectCostLedgerPostReqDTO.builder()
                .idempotencyKey(SOURCE_WORK_REPORT + ":" + workReportId)
                .projectId(projectId)
                .sourceType(SOURCE_WORK_REPORT)
                .sourceId(workReportId)
                .costType(COST_LABOR)
                .amount(BigDecimal.ZERO.setScale(2))
                .workHours(workHours)
                .occurDate(occurDate)
                .remark("工作汇报人工工时")
                .build();
        validateAndNormalize(request);
        ProjectCostLedgerDO existing = ledgerMapper.selectByIdempotencyKey(request.getIdempotencyKey());
        if (existing == null) {
            return postInTransaction(request, TenantContextHolder.getRequiredTenantId());
        }
        requireWorkReportIdentity(request, existing);
        if (decimalEquals(existing.getWorkHours(), request.getWorkHours())
                && Objects.equals(existing.getOccurDate(), request.getOccurDate())) {
            return existing.getId();
        }
        ProjectCostLedgerDO update = ProjectCostLedgerDO.builder()
                .id(existing.getId())
                .amount(request.getAmount())
                .workHours(request.getWorkHours())
                .occurDate(request.getOccurDate())
                .build();
        requireSingleRow(ledgerMapper.updateById(update), "work report labor cost update");
        return existing.getId();
    }

    private Long postInTransaction(ProjectCostLedgerPostReqDTO reqDTO, Long tenantId) {
        boolean actualCost = ProjectCostFactPolicy.supports(reqDTO.getSourceType());
        // 与修订及统计保持同一锁序：项目在先，来源事实在后。
        if (projectMapper.selectByIdForUpdate(reqDTO.getProjectId()) == null) {
            log.warn("成本入账失败：项目不存在或不可访问，项目编号={}", reqDTO.getProjectId());
            throw exception(COST_FACT_INVALID, "项目不存在或不可访问");
        }
        ProjectCostLedgerDO existing = ledgerMapper.selectByIdempotencyKey(reqDTO.getIdempotencyKey());
        if (existing != null) {
            return requireSamePayload(reqDTO, existing);
        }
        if (reqDTO.getReverseSourceId() != null) {
            Long existingReverseId = validateReverse(reqDTO);
            if (existingReverseId != null) {
                return existingReverseId;
            }
        }
        ProjectCostLedgerDO ledger = ProjectCostLedgerDO.builder()
                .projectId(reqDTO.getProjectId())
                .sourceType(reqDTO.getSourceType())
                .sourceId(reqDTO.getSourceId())
                .sourceDocumentId(reqDTO.getSourceDocumentId())
                .personId(reqDTO.getPersonId())
                .costType(reqDTO.getCostType())
                .amount(reqDTO.getAmount())
                .workHours(reqDTO.getWorkHours())
                .occurDate(reqDTO.getOccurDate())
                .remark(reqDTO.getRemark())
                .idempotencyKey(reqDTO.getIdempotencyKey())
                .reverseFlag(reqDTO.getReverseSourceId() != null)
                .reverseSourceId(reqDTO.getReverseSourceId())
                .build();
        ledger.setTenantId(tenantId);
        ledger.setCreateTime(LocalDateTime.now());
        requireSingleRow(ledgerMapper.insert(ledger), "cost ledger insert");
        if (ledger.getId() == null) {
            throw new IllegalStateException("cost ledger insert did not return an id");
        }
        if (actualCost) {
            projectStatsService.recalculateProjectCost(reqDTO.getProjectId());
            log.info("成本入账完成：项目编号={}，来源={}，事实编号={}，有效金额={}",
                    reqDTO.getProjectId(), reqDTO.getSourceType(), reqDTO.getSourceId(), reqDTO.getAmount());
        }
        return ledger.getId();
    }

    private void validateAndNormalize(ProjectCostLedgerPostReqDTO reqDTO) {
        if (reqDTO == null) {
            throw invalid("cost ledger request must not be null");
        }
        if (ProjectCostFactPolicy.supports(reqDTO.getSourceType())) {
            ProjectCostFactPolicy.validate(reqDTO);
            return;
        }
        reqDTO.setIdempotencyKey(requireText(reqDTO.getIdempotencyKey(), "idempotencyKey"));
        reqDTO.setSourceType(requireText(reqDTO.getSourceType(), "sourceType"));
        reqDTO.setCostType(requireText(reqDTO.getCostType(), "costType"));
        if (reqDTO.getProjectId() == null || reqDTO.getSourceId() == null
                || reqDTO.getAmount() == null || reqDTO.getOccurDate() == null) {
            throw invalid("cost ledger projectId, sourceId, amount and occurDate must not be null");
        }
        if (!ProjectCostFactPolicy.fitsLedgerAmount(reqDTO.getAmount())) {
            throw invalid("成本入账失败：金额最多保留16位整数和8位小数");
        }
        if (!COST_TYPES.contains(reqDTO.getCostType())) {
            throw invalid("cost ledger costType is not supported: " + reqDTO.getCostType());
        }
        boolean reverse = reqDTO.getReverseSourceId() != null;
        boolean workReport = SOURCE_WORK_REPORT.equals(reqDTO.getSourceType());
        if (reverse && !SOURCE_REVERSE.equals(reqDTO.getSourceType())
                || !reverse && !workReport && !SOURCE_ORIGINAL.equals(reqDTO.getSourceType())) {
            throw invalid("cost ledger sourceType and reverseSourceId do not match");
        }
        if (workReport != COST_LABOR.equals(reqDTO.getCostType())) {
            throw invalid("work report source must use labor cost type and labor must use work report source");
        }
        if (workReport) {
            if (reverse || reqDTO.getWorkHours() == null
                    || reqDTO.getWorkHours().compareTo(BigDecimal.ZERO) <= 0
                    || reqDTO.getAmount().compareTo(BigDecimal.ZERO) != 0) {
                throw invalid("work report labor requires positive workHours and zero amount");
            }
        } else if (reqDTO.getWorkHours() != null) {
            throw invalid("workHours is only supported for work report labor");
        }
        if (!reverse && !workReport) {
            validateOriginalAmount(reqDTO);
        }
    }

    private void validateOriginalAmount(ProjectCostLedgerPostReqDTO reqDTO) {
        int sign = reqDTO.getAmount().compareTo(BigDecimal.ZERO);
        if (COST_ADJUSTMENT.equals(reqDTO.getCostType())) {
            if (sign == 0) {
                throw invalid("cost adjustment amount must be nonzero");
            }
        } else if (sign <= 0) {
            throw invalid("cost service and loss amount must be positive");
        }
    }

    private Long validateReverse(ProjectCostLedgerPostReqDTO reqDTO) {
        ProjectCostLedgerDO source = ledgerMapper.selectByIdForUpdate(reqDTO.getReverseSourceId());
        if (source == null) {
            throw new ServiceException(OUTSOURCING_REVERSE_SOURCE_NOT_EXISTS.getCode(),
                    "cost reverse source ledger not found: " + reqDTO.getReverseSourceId());
        }
        if (Boolean.TRUE.equals(source.getReverseFlag())
                || !SOURCE_ORIGINAL.equals(source.getSourceType())
                || !Objects.equals(reqDTO.getSourceId(), source.getSourceId())
                || !Objects.equals(reqDTO.getProjectId(), source.getProjectId())
                || !Objects.equals(reqDTO.getCostType(), source.getCostType())
                || source.getAmount() == null
                || source.getAmount().negate().compareTo(reqDTO.getAmount()) != 0) {
            throw reverseFailure("cost reverse source payload is invalid: " + reqDTO.getReverseSourceId());
        }
        ProjectCostLedgerDO reverse = ledgerMapper.selectByReverseSourceIdForUpdate(source.getId());
        if (reverse != null) {
            if (Objects.equals(reqDTO.getIdempotencyKey(), reverse.getIdempotencyKey())) {
                return requireSamePayload(reqDTO, reverse);
            }
            throw reverseFailure("cost ledger is already reversed: " + source.getId());
        }
        return null;
    }

    private Long requireSamePayload(ProjectCostLedgerPostReqDTO reqDTO, ProjectCostLedgerDO ledger) {
        boolean expectedReverse = reqDTO.getReverseSourceId() != null;
        if (ledger.getId() == null
                || !Objects.equals(reqDTO.getProjectId(), ledger.getProjectId())
                || !Objects.equals(reqDTO.getSourceType(), ledger.getSourceType())
                || !Objects.equals(reqDTO.getSourceId(), ledger.getSourceId())
                || !Objects.equals(reqDTO.getSourceDocumentId(), ledger.getSourceDocumentId())
                || !Objects.equals(reqDTO.getPersonId(), ledger.getPersonId())
                || !Objects.equals(reqDTO.getCostType(), ledger.getCostType())
                || !decimalEquals(reqDTO.getAmount(), ledger.getAmount())
                || !decimalEquals(reqDTO.getWorkHours(), ledger.getWorkHours())
                || !Objects.equals(reqDTO.getOccurDate(), ledger.getOccurDate())
                || !Objects.equals(reqDTO.getRemark(), ledger.getRemark())
                || !Objects.equals(expectedReverse, ledger.getReverseFlag())
                || !Objects.equals(reqDTO.getReverseSourceId(), ledger.getReverseSourceId())) {
            throw conflict("cost ledger idempotency payload conflict");
        }
        return ledger.getId();
    }

    private void requireWorkReportIdentity(ProjectCostLedgerPostReqDTO request,
                                           ProjectCostLedgerDO existing) {
        if (existing.getId() == null
                || !Objects.equals(request.getProjectId(), existing.getProjectId())
                || !Objects.equals(request.getSourceType(), existing.getSourceType())
                || !Objects.equals(request.getSourceId(), existing.getSourceId())
                || !Objects.equals(request.getCostType(), existing.getCostType())
                || existing.getAmount() == null
                || existing.getAmount().compareTo(BigDecimal.ZERO) != 0
                || Boolean.TRUE.equals(existing.getReverseFlag())) {
            throw conflict("work report labor ledger payload conflict");
        }
    }

    private boolean decimalEquals(BigDecimal first, BigDecimal second) {
        return first == null ? second == null : second != null && first.compareTo(second) == 0;
    }

    private String requireText(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw invalid("cost ledger " + field + " must not be blank");
        }
        return value.trim();
    }

    private void requireSingleRow(int affectedRows, String operation) {
        if (affectedRows != 1) {
            throw new IllegalStateException(operation + " affected " + affectedRows
                    + " rows; expected exactly 1");
        }
    }

    private ServiceException invalid(String message) {
        return new ServiceException(OUTSOURCING_SETTLEMENT_INVALID.getCode(), message);
    }

    private ServiceException conflict(String message) {
        return new ServiceException(OUTSOURCING_IDEMPOTENCY_CONFLICT.getCode(), message);
    }

    private ServiceException reverseFailure(String message) {
        return new ServiceException(OUTSOURCING_REVERSAL_ORDER_INVALID.getCode(), message);
    }

    private ServiceException duplicateFailure(DuplicateKeyException exception) {
        String message = exceptionMessage(exception).toLowerCase(Locale.ROOT);
        if (message.contains("uk_cost_ledger_idempotency")) {
            return conflict("cost ledger concurrent idempotency conflict");
        }
        if (message.contains("uk_cost_ledger_reverse_source")) {
            return reverseFailure("cost ledger concurrent reverse-source conflict");
        }
        if (message.contains("uk_cost_ledger_source")) {
            return invalid("cost ledger source already has a persisted fact");
        }
        return new ServiceException(OUTSOURCING_PERSISTENCE_FAILED.getCode(),
                "cost ledger unique-key persistence conflict");
    }

    private String exceptionMessage(Throwable throwable) {
        StringBuilder message = new StringBuilder();
        Throwable current = throwable;
        while (current != null) {
            if (current.getMessage() != null) {
                message.append(' ').append(current.getMessage());
            }
            current = current.getCause();
        }
        return message.toString();
    }

}
