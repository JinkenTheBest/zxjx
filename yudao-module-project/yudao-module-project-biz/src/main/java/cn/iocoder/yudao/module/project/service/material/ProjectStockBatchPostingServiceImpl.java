package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import lombok.extern.slf4j.Slf4j;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBalanceDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBalanceMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_ITEM_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_REVERSAL_ORDER_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_STOCK_NOT_ENOUGH;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_WAREHOUSE_INVALID;

@Slf4j
@Service
@Validated
public class ProjectStockBatchPostingServiceImpl implements ProjectStockBatchPostingService {

    @Resource private ProjectUnifiedStockService unifiedStockService;
    @Resource private ProjectWarehouseService warehouseService;

    private static final String ACTION_POST = "POST";
    private static final String ACTION_REVERSE = "REVERSE";
    private static final String DIRECTION_IN = "in";
    private static final String DIRECTION_OUT = "out";
    private static final int MAX_TRANSACTION_ATTEMPTS = 3;

    private static final Comparator<ProjectStockMutationDTO> MUTATION_ORDER =
            Comparator.comparing(ProjectStockMutationDTO::getMaterialId)
                    .thenComparing(ProjectStockMutationDTO::getWarehouseCode)
                    .thenComparing(ProjectStockMutationDTO::getIdempotencyKey);

    @Resource
    private ProjectMaterialMapper materialMapper;
    @Resource
    private ProjectStockBalanceMapper balanceMapper;
    @Resource
    private ProjectStockLedgerMapper ledgerMapper;
    @Resource
    private PlatformTransactionManager transactionManager;

    @Override
    public ProjectStockBatchPostResultDTO postBatch(ProjectStockBatchPostReqDTO reqDTO) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            return postBatchInTransaction(reqDTO, tenantId);
        }
        for (int attempt = 1; attempt <= MAX_TRANSACTION_ATTEMPTS; attempt++) {
            try {
                return new TransactionTemplate(transactionManager)
                        .execute(status -> postBatchInTransaction(reqDTO, tenantId));
            } catch (DuplicateKeyException exception) {
                if (attempt == MAX_TRANSACTION_ATTEMPTS) {
                    throw conflict("并发请求唯一键冲突，请重试");
                }
            } catch (ConcurrencyFailureException exception) {
                if (attempt == MAX_TRANSACTION_ATTEMPTS) {
                    log.warn("库存记账失败：并发锁冲突，已达到重试上限", exception);
                    throw new ServiceException(OUTSOURCING_PERSISTENCE_FAILED.getCode(), "库存记账失败：并发冲突，请稍后重试");
                }
            }
        }
        throw parameterFailure("库存记账失败：并发重试次数已用尽");
    }

    private ProjectStockBatchPostResultDTO postBatchInTransaction(ProjectStockBatchPostReqDTO reqDTO,
            Long tenantId) {
        List<ProjectStockMutationDTO> mutations = normalizeAndValidate(reqDTO);

        ProjectStockBatchPostResultDTO idempotentResult = checkIdempotency(reqDTO, mutations, false);
        if (idempotentResult == null && ACTION_REVERSE.equals(reqDTO.getAction())) {
            validateReverseSources(mutations, false);
        }
        if (idempotentResult != null) {
            return idempotentResult;
        }
        lockMaterialsAndValidateUnits(reqDTO.getAction(), mutations);
        LinkedHashMap<ScopeKey, ProjectStockMutationDTO> scopes = collectScopes(mutations);
        ensureScopes(scopes, tenantId);
        Map<ScopeKey, ProjectStockBalanceDO> balances = lockBalances(scopes);

        idempotentResult = checkIdempotency(reqDTO, mutations, true);
        if (idempotentResult != null) {
            return idempotentResult;
        }
        if (ACTION_REVERSE.equals(reqDTO.getAction())) {
            validateReverseSources(mutations, true);
        }

        validateOutgoingStock(mutations, balances);
        Map<String, Long> ledgerIdByIdempotencyKey = applyMutations(reqDTO, mutations, balances, tenantId);
        log.info("批量库存记账完成：业务单据={}，明细数={}", reqDTO.getBizId(), mutations.size());
        return buildResult(reqDTO.getRequestId(), ledgerIdByIdempotencyKey,
                warehouseNamesFromMutations(mutations));
    }

    private List<ProjectStockMutationDTO> normalizeAndValidate(ProjectStockBatchPostReqDTO reqDTO) {
        if (reqDTO == null) {
            throw parameterFailure("库存请求不能为空");
        }
        reqDTO.setRequestId(requireParameterText(reqDTO.getRequestId(), "requestId"));
        reqDTO.setAction(requireParameterText(reqDTO.getAction(), "action").toUpperCase());
        reqDTO.setBizType(requireParameterText(reqDTO.getBizType(), "bizType"));
        if (!ACTION_POST.equals(reqDTO.getAction()) && !ACTION_REVERSE.equals(reqDTO.getAction())) {
            throw parameterFailure("库存操作类型必须为记账或冲销");
        }
        if (reqDTO.getBizId() == null) {
            throw parameterFailure("业务单据编号不能为空");
        }
        if (reqDTO.getMutations() == null || reqDTO.getMutations().isEmpty()) {
            throw parameterFailure("库存明细不能为空");
        }

        Set<String> idempotencyKeys = new HashSet<>();
        Set<Long> reverseSourceIds = new HashSet<>();
        Map<String, Long> warehouseIdsByCode = new HashMap<>();
        List<ProjectStockMutationDTO> mutations = new ArrayList<>(reqDTO.getMutations().size());
        for (ProjectStockMutationDTO mutation : reqDTO.getMutations()) {
            if (mutation == null) {
                throw parameterFailure("库存明细行不能为空");
            }
            if (mutation.getMaterialId() == null) {
                throw parameterFailure("库存明细物料不能为空");
            }
            mutation.setProjectId(defaultProjectId(mutation.getProjectId()));
            ProjectWarehouseDO warehouse = warehouseService.getWarehouseByCode(
                    normalizeWarehouseCode(mutation.getWarehouseCode()));
            mutation.setWarehouseCode(warehouse.getCode());
            warehouseIdsByCode.put(warehouse.getCode(), warehouse.getId());
            mutation.setExistingScopeRequired(false);
            mutation.setDirection(requireParameterText(mutation.getDirection(), "direction")
                    .toLowerCase(Locale.ROOT));
            mutation.setUnit(requireParameterText(mutation.getUnit(), "unit"));
            mutation.setIdempotencyKey(requireParameterText(mutation.getIdempotencyKey(), "idempotencyKey"));
            if (!DIRECTION_IN.equals(mutation.getDirection())
                    && !DIRECTION_OUT.equals(mutation.getDirection())) {
                throw parameterFailure("库存方向必须为入库或出库");
            }
            if (mutation.getQuantity() == null || mutation.getQuantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw parameterFailure("库存数量必须大于零");
            }
            if (mutation.getUnitPrice() == null || mutation.getAmount() == null) {
                throw parameterFailure("库存单价及金额不能为空");
            }
            if (!idempotencyKeys.add(mutation.getIdempotencyKey())) {
                throw conflict("请求包含重复幂等键：" + mutation.getIdempotencyKey());
            }
            if (ACTION_REVERSE.equals(reqDTO.getAction())) {
                if (mutation.getReverseSourceLedgerId() == null) {
                    throw reverseFailure("原流水编号不能为空");
                }
                if (!reverseSourceIds.add(mutation.getReverseSourceLedgerId())) {
                    throw reverseFailure("原流水编号不能重复");
                }
            } else if (mutation.getReverseSourceLedgerId() != null) {
                throw parameterFailure("普通记账不能包含冲销原流水");
            }
            mutations.add(mutation);
        }
        Map<Long, ProjectWarehouseDO> warehouses = warehouseService.requireAvailableInOrder(
                warehouseIdsByCode.values(), "库存记账");
        for (ProjectStockMutationDTO mutation : mutations) {
            ProjectWarehouseDO warehouse = warehouses.get(warehouseIdsByCode.get(mutation.getWarehouseCode()));
            mutation.setWarehouseCode(warehouse.getCode());
            mutation.setWarehouseName(warehouse.getName());
        }
        mutations.sort(MUTATION_ORDER);
        validateScopeMetadata(mutations);
        return mutations;
    }

    private void validateScopeMetadata(List<ProjectStockMutationDTO> mutations) {
        Map<ScopeKey, ProjectStockMutationDTO> metadata = new HashMap<>();
        for (ProjectStockMutationDTO mutation : mutations) {
            ScopeKey key = ScopeKey.of(mutation);
            ProjectStockMutationDTO existing = metadata.putIfAbsent(key, mutation);
            if (existing != null && (!Objects.equals(existing.getWarehouseName(), mutation.getWarehouseName())
                    || !existing.getUnit().equals(mutation.getUnit())
                    || !Objects.equals(existing.getExistingScopeRequired(),
                            mutation.getExistingScopeRequired()))) {
                throw conflict("同一仓库物料的单位或信息不一致：" + key);
            }
        }
    }

    private ProjectStockBatchPostResultDTO checkIdempotency(ProjectStockBatchPostReqDTO reqDTO,
            List<ProjectStockMutationDTO> mutations, boolean forUpdate) {
        List<ProjectStockLedgerDO> existing = new ArrayList<>(mutations.size());
        int existingCount = 0;
        for (ProjectStockMutationDTO mutation : mutations) {
            ProjectStockLedgerDO ledger = forUpdate
                    ? ledgerMapper.selectByIdempotencyKeyForUpdate(mutation.getIdempotencyKey())
                    : ledgerMapper.selectByIdempotencyKey(mutation.getIdempotencyKey());
            existing.add(ledger);
            if (ledger != null) {
                existingCount++;
            }
        }
        if (existingCount == 0) {
            return null;
        }
        if (existingCount != mutations.size()) {
            throw conflict("批量库存仅部分明细已记账");
        }

        Map<String, Long> ledgerIdByIdempotencyKey = new LinkedHashMap<>(mutations.size());
        Map<String, String> warehouseNameByIdempotencyKey = new LinkedHashMap<>(mutations.size());
        for (int i = 0; i < mutations.size(); i++) {
            ProjectStockLedgerDO ledger = existing.get(i);
            if (!matchesPersistedPayload(reqDTO, mutations.get(i), ledger) || ledger.getId() == null) {
                throw conflict("同一幂等键的仓库、物料或业务内容不一致");
            }
            ledgerIdByIdempotencyKey.put(mutations.get(i).getIdempotencyKey(), ledger.getId());
            warehouseNameByIdempotencyKey.put(mutations.get(i).getIdempotencyKey(), ledger.getWarehouseName());
        }
        return buildResult(reqDTO.getRequestId(), ledgerIdByIdempotencyKey,
                warehouseNameByIdempotencyKey);
    }

    private boolean matchesPersistedPayload(ProjectStockBatchPostReqDTO reqDTO,
            ProjectStockMutationDTO mutation, ProjectStockLedgerDO ledger) {
        return Objects.equals(reqDTO.getRequestId(), ledger.getBizNo())
                && Objects.equals(reqDTO.getBizType(), ledger.getBizType())
                && Objects.equals(reqDTO.getBizId(), ledger.getBizId())
                && Objects.equals(mutation.getMaterialId(), ledger.getMaterialId())
                && Objects.equals(mutation.getProjectId(), ledger.getProjectId())
                && Objects.equals(mutation.getWarehouseCode(), ledger.getWarehouseCode())

                && Objects.equals(mutation.getDirection(), ledger.getDirection())
                && decimalEquals(signedQuantity(mutation), ledger.getChangeQty())
                && decimalEquals(mutation.getUnitPrice(), ledger.getUnitPrice())
                && decimalEquals(mutation.getAmount(), ledger.getAmount())
                && (ACTION_REVERSE.equals(reqDTO.getAction()) == Boolean.TRUE.equals(ledger.getReverseFlag()))
                && Objects.equals(mutation.getReverseSourceLedgerId(), ledger.getReverseSourceId());
    }

    private void lockMaterialsAndValidateUnits(String action, List<ProjectStockMutationDTO> mutations) {
        Long previousMaterialId = null;
        for (ProjectStockMutationDTO mutation : mutations) {
            if (Objects.equals(previousMaterialId, mutation.getMaterialId())) {
                continue;
            }
            previousMaterialId = mutation.getMaterialId();
            ProjectMaterialDO material = materialMapper.selectByIdForUpdate(previousMaterialId);
            if (material == null) {
                throw parameterFailure("物料不存在：" + previousMaterialId);
            }
            if (ACTION_REVERSE.equals(action)) {
                continue;
            }
            String lockedUnit = material.getUnit() == null ? null : material.getUnit().trim();
            for (ProjectStockMutationDTO candidate : mutations) {
                if (previousMaterialId.equals(candidate.getMaterialId())
                        && !candidate.getUnit().equals(lockedUnit)) {
                    throw parameterFailure("物料单位与档案不一致：" + previousMaterialId);
                }
            }
        }
    }

    private LinkedHashMap<ScopeKey, ProjectStockMutationDTO> collectScopes(
            List<ProjectStockMutationDTO> mutations) {
        LinkedHashMap<ScopeKey, ProjectStockMutationDTO> scopes = new LinkedHashMap<>();
        for (ProjectStockMutationDTO mutation : mutations) {
            scopes.putIfAbsent(ScopeKey.of(mutation), mutation);
        }
        return scopes;
    }

    private void ensureScopes(LinkedHashMap<ScopeKey, ProjectStockMutationDTO> scopes, Long tenantId) {
        for (Map.Entry<ScopeKey, ProjectStockMutationDTO> entry : scopes.entrySet()) {
            ScopeKey key = entry.getKey();
            ProjectStockMutationDTO metadata = entry.getValue();
            if (Boolean.TRUE.equals(metadata.getExistingScopeRequired())) {
                continue;
            }
            ProjectStockBalanceDO balance = ProjectStockBalanceDO.builder()
                    .materialId(key.materialId)
                    .projectId(key.projectId)
                    .warehouseCode(key.warehouseCode)
                    .warehouseName(metadata.getWarehouseName())
                    .currentQty(BigDecimal.ZERO)
                    .availableQty(BigDecimal.ZERO)
                    .lockedQty(BigDecimal.ZERO)
                    .unit(metadata.getUnit())
                    .version(1)
                    .build();
            balance.setTenantId(tenantId);
            int rows = balanceMapper.ensureScopeExists(balance);
            // 已存在且无需更新的余额可返回0；随后仍须锁定到真实余额行才能继续。
            if (rows != 0 && rows != 1) requireSingleRow(rows, "余额确保写入");
        }
    }

    private Map<ScopeKey, ProjectStockBalanceDO> lockBalances(
            LinkedHashMap<ScopeKey, ProjectStockMutationDTO> scopes) {
        Map<ScopeKey, ProjectStockBalanceDO> balances = new LinkedHashMap<>();
        for (ScopeKey key : scopes.keySet()) {
            ProjectStockBalanceDO balance = balanceMapper.selectByScopeForUpdate(
                    key.materialId, key.projectId, key.warehouseCode);
            if (balance == null) {
                ProjectStockMutationDTO metadata = scopes.get(key);
                if (Boolean.TRUE.equals(metadata.getExistingScopeRequired())) {
                    throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil
                            .exception(OUTSOURCING_WAREHOUSE_INVALID);
                }
                throw parameterFailure("库存记账失败：锁定后未找到仓库余额：" + key);
            }
            balances.put(key, balance);
        }
        return balances;
    }

    private Map<String, String> warehouseNamesFromMutations(List<ProjectStockMutationDTO> mutations) {
        Map<String, String> names = new LinkedHashMap<>(mutations.size());
        for (ProjectStockMutationDTO mutation : mutations) {
            names.put(mutation.getIdempotencyKey(), mutation.getWarehouseName());
        }
        return names;
    }

    private void validateReverseSources(List<ProjectStockMutationDTO> mutations, boolean forUpdate) {
        TreeMap<Long, ProjectStockMutationDTO> bySourceId = new TreeMap<>();
        for (ProjectStockMutationDTO mutation : mutations) {
            bySourceId.put(mutation.getReverseSourceLedgerId(), mutation);
        }
        for (Map.Entry<Long, ProjectStockMutationDTO> entry : bySourceId.entrySet()) {
            ProjectStockLedgerDO source = forUpdate
                    ? ledgerMapper.selectByIdForUpdate(entry.getKey())
                    : ledgerMapper.selectById(entry.getKey());
            validateReverseSource(entry.getValue(), source);
        }
        for (Long sourceId : bySourceId.keySet()) {
            ProjectStockLedgerDO reverse = forUpdate
                    ? ledgerMapper.selectByReverseSourceIdForUpdate(sourceId)
                    : ledgerMapper.selectOne(ProjectStockLedgerDO::getReverseSourceId, sourceId);
            if (reverse != null) {
                throw reverseFailure("原流水已经冲销：" + sourceId);
            }
        }
    }

    private void validateReverseSource(ProjectStockMutationDTO mutation, ProjectStockLedgerDO source) {
        Long sourceId = mutation.getReverseSourceLedgerId();
        if (source == null) {
            throw reverseFailure("未找到原流水：" + sourceId);
        }
        if (Boolean.TRUE.equals(source.getReverseFlag())) {
            throw reverseFailure("不能再次冲销反向流水：" + sourceId);
        }
        if (!Objects.equals(mutation.getMaterialId(), source.getMaterialId())
                || !Objects.equals(mutation.getProjectId(), defaultProjectId(source.getProjectId()))
                || !Objects.equals(mutation.getWarehouseCode(), source.getWarehouseCode())) {
            throw reverseFailure("仓库、物料或项目与原流水不一致：" + sourceId);
        }
        String expectedDirection;
        if (DIRECTION_IN.equals(source.getDirection())) {
            expectedDirection = DIRECTION_OUT;
        } else if (DIRECTION_OUT.equals(source.getDirection())) {
            expectedDirection = DIRECTION_IN;
        } else {
            throw reverseFailure("原流水的出入库方向无效：" + sourceId);
        }
        if (!expectedDirection.equals(mutation.getDirection())
                || source.getChangeQty() == null
                || source.getChangeQty().negate().compareTo(signedQuantity(mutation)) != 0) {
            throw reverseFailure("冲销方向或数量与原流水不一致：" + sourceId);
        }
        // Stock quantity carries the sign; valuation facts remain identical to the frozen source ledger.
        if (!decimalEquals(mutation.getUnitPrice(), source.getUnitPrice())
                || !decimalEquals(mutation.getAmount(), source.getAmount())) {
            throw reverseFailure("冲销单价或金额与原流水不一致：" + sourceId);
        }
    }

    private void validateOutgoingStock(List<ProjectStockMutationDTO> mutations,
            Map<ScopeKey, ProjectStockBalanceDO> balances) {
        Map<ScopeKey, BigDecimal> outgoingByScope = new LinkedHashMap<>();
        for (ProjectStockMutationDTO mutation : mutations) {
            if (DIRECTION_OUT.equals(mutation.getDirection())) {
                ScopeKey key = ScopeKey.of(mutation);
                outgoingByScope.put(key, outgoingByScope.getOrDefault(key, BigDecimal.ZERO)
                        .add(mutation.getQuantity()));
            }
        }
        for (Map.Entry<ScopeKey, BigDecimal> entry : outgoingByScope.entrySet()) {
            ProjectStockBalanceDO balance = balances.get(entry.getKey());
            BigDecimal outgoing = entry.getValue();
            if (defaultDecimal(balance.getCurrentQty()).compareTo(outgoing) < 0
                    || defaultDecimal(balance.getAvailableQty()).compareTo(outgoing) < 0) {
                throw stockFailure("所选仓库库存不足：" + entry.getKey());
            }
        }
    }

    private Map<String, Long> applyMutations(ProjectStockBatchPostReqDTO reqDTO,
            List<ProjectStockMutationDTO> mutations, Map<ScopeKey, ProjectStockBalanceDO> balances,
            Long tenantId) {
        Map<String, Long> ledgerIdByIdempotencyKey = new LinkedHashMap<>(mutations.size());
        for (ProjectStockMutationDTO mutation : mutations) {
            ProjectStockBalanceDO balance = balances.get(ScopeKey.of(mutation));
            BigDecimal changeQty = signedQuantity(mutation);
            BigDecimal beforeQty = defaultDecimal(balance.getCurrentQty());
            BigDecimal afterQty = beforeQty.add(changeQty);
            BigDecimal beforeAvailable = defaultDecimal(balance.getAvailableQty());
            balance.setCurrentQty(afterQty);
            balance.setAvailableQty(defaultDecimal(balance.getAvailableQty()).add(changeQty));
            balance.setVersion((balance.getVersion() == null ? 0 : balance.getVersion()) + 1);
            requireSingleRow(balanceMapper.updateById(balance), "余额更新");

            ProjectStockLedgerDO ledger = ProjectStockLedgerDO.builder()
                    .materialId(mutation.getMaterialId())
                    .projectId(mutation.getProjectId())
                    .bizType(reqDTO.getBizType())
                    .bizNo(reqDTO.getRequestId())
                    .bizId(reqDTO.getBizId())
                    .direction(mutation.getDirection())
                    .warehouseCode(mutation.getWarehouseCode())
                    .warehouseName(mutation.getWarehouseName())
                    .changeQty(changeQty)
                    .beforeQty(beforeQty)
                    .afterQty(afterQty)
                    .beforeAvailableQty(beforeAvailable)
                    .afterAvailableQty(balance.getAvailableQty())
                    .unitPrice(mutation.getUnitPrice())
                    .amount(mutation.getAmount())
                    .idempotencyKey(mutation.getIdempotencyKey())
                    .reverseFlag(ACTION_REVERSE.equals(reqDTO.getAction()))
                    .reverseSourceId(mutation.getReverseSourceLedgerId())
                    .build();
            unifiedStockService.recordScopedChange(ledger);
            ProjectStockLedgerAudit.fillOperator(ledger);
            ledger.setTenantId(tenantId);
            ledger.setCreateTime(LocalDateTime.now());
            requireSingleRow(ledgerMapper.insert(ledger), "流水写入");
            if (ledger.getId() == null) {
                throw parameterFailure("库存记账失败：流水写入后未生成编号");
            }
            ledgerIdByIdempotencyKey.put(mutation.getIdempotencyKey(), ledger.getId());
        }
        return ledgerIdByIdempotencyKey;
    }

    private ProjectStockBatchPostResultDTO buildResult(String requestId,
            Map<String, Long> ledgerIdByIdempotencyKey,
            Map<String, String> warehouseNameByIdempotencyKey) {
        return ProjectStockBatchPostResultDTO.builder()
                .requestId(requestId)
                .ledgerIds(new ArrayList<>(ledgerIdByIdempotencyKey.values()))
                .ledgerIdByIdempotencyKey(ledgerIdByIdempotencyKey)
                .warehouseNameByIdempotencyKey(warehouseNameByIdempotencyKey)
                .build();
    }

    private BigDecimal signedQuantity(ProjectStockMutationDTO mutation) {
        return DIRECTION_OUT.equals(mutation.getDirection())
                ? mutation.getQuantity().negate() : mutation.getQuantity();
    }

    private boolean decimalEquals(BigDecimal first, BigDecimal second) {
        return first == null ? second == null : second != null && first.compareTo(second) == 0;
    }

    private BigDecimal defaultDecimal(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private Long defaultProjectId(Long projectId) {
        return projectId == null ? 0L : projectId;
    }

    private String requireParameterText(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw parameterFailure(field + "不能为空");
        }
        return value.trim();
    }

    private String normalizeWarehouseCode(String value) {
        if (!ProjectSingleWarehouse.isPhysical(value)) {
            throw warehouseFailure("请选择真实仓库，外协虚拟仓不能记入库存余额");
        }
        return ProjectSingleWarehouse.normalize(value);
    }

    private void requireSingleRow(int affectedRows, String operation) {
        if (affectedRows != 1) {
            log.warn("库存记账失败：{}受影响行数异常，实际行数={}", operation, affectedRows);
            throw new ServiceException(OUTSOURCING_PERSISTENCE_FAILED.getCode(),
                    "库存记账失败：" + operation + "受影响行数异常，已取消操作");
        }
    }

    private ServiceException stockFailure(String message) {
        log.warn("库存记账失败：{}", message);
        return new ServiceException(OUTSOURCING_STOCK_NOT_ENOUGH.getCode(), "库存记账失败：" + message);
    }

    private ServiceException parameterFailure(String message) {
        log.warn("库存记账失败：{}", message);
        return new ServiceException(OUTSOURCING_ORDER_ITEM_INVALID.getCode(), "库存记账失败：" + message);
    }

    private ServiceException warehouseFailure(String message) {
        log.warn("库存记账失败：{}", message);
        return new ServiceException(OUTSOURCING_WAREHOUSE_INVALID.getCode(), "库存记账失败：" + message);
    }

    private ServiceException conflict(String message) {
        log.warn("库存幂等校验失败：{}", message);
        return new ServiceException(OUTSOURCING_IDEMPOTENCY_CONFLICT.getCode(), "库存幂等校验失败：" + message);
    }

    private ServiceException reverseFailure(String message) {
        log.warn("库存冲销失败：{}", message);
        return new ServiceException(OUTSOURCING_REVERSAL_ORDER_INVALID.getCode(), "库存冲销失败：" + message);
    }

    private static final class ScopeKey {

        private final Long materialId;
        private final Long projectId;
        private final String warehouseCode;

        private ScopeKey(Long materialId, Long projectId, String warehouseCode) {
            this.materialId = materialId;
            this.projectId = projectId;
            this.warehouseCode = warehouseCode;
        }

        private static ScopeKey of(ProjectStockMutationDTO mutation) {
            return new ScopeKey(mutation.getMaterialId(), ProjectSingleWarehouse.PROJECT_ID, mutation.getWarehouseCode());
        }

        @Override
        public boolean equals(Object object) {
            if (this == object) {
                return true;
            }
            if (!(object instanceof ScopeKey)) {
                return false;
            }
            ScopeKey that = (ScopeKey) object;
            return Objects.equals(materialId, that.materialId)
                    && Objects.equals(projectId, that.projectId)
                    && Objects.equals(warehouseCode, that.warehouseCode);
        }

        @Override
        public int hashCode() {
            return Objects.hash(materialId, projectId, warehouseCode);
        }

        @Override
        public String toString() {
            return materialId + "/" + projectId + "/" + warehouseCode;
        }
    }

}
