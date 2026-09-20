package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingCommandDedupDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVendorDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingCommandDedupMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingVendorMapper;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingDedupStatusEnum;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingVendorStatusEnum;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingVendorPageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingVendorSaveDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingRequestHasher;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingStatePolicy;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_IDEMPOTENCY_IN_PROGRESS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_VENDOR_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_VENDOR_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_VENDOR_REFERENCED;

@Service
@Validated
public class ProjectOutsourcingVendorServiceImpl implements ProjectOutsourcingVendorService {

    private static final String OBJECT_CODE = "project_outsourcing_vendor";
    private static final String DISABLE_ACTION = "DISABLE_VENDOR";
    private static final String DELETE_ACTION = "DELETE_VENDOR";
    private static final String VENDOR_BUSINESS_TYPE = "OUTSOURCING_VENDOR";
    private static final int VENDOR_CODE_MAX_CODE_POINTS = 64;
    private static final int VENDOR_NAME_MAX_CODE_POINTS = 200;
    private static final int CONTACT_NAME_MAX_CODE_POINTS = 100;
    private static final int CONTACT_PHONE_MAX_CODE_POINTS = 64;
    private static final int TAX_NUMBER_MAX_CODE_POINTS = 64;
    private static final int REMARK_MAX_CODE_POINTS = 500;
    private static final int REQUEST_ID_MAX_CODE_POINTS = 100;
    private static final int REASON_MAX_CODE_POINTS = 500;
    private static final BigDecimal MIN_TAX_RATE = BigDecimal.ZERO;
    private static final BigDecimal MAX_TAX_RATE = new BigDecimal("100");

    @Resource
    private ProjectOutsourcingVendorMapper vendorMapper;
    @Resource
    private ProjectOutsourcingOrderMapper orderMapper;
    @Resource
    private ProjectOutsourcingCommandDedupMapper commandDedupMapper;
    @Resource
    private ProjectOutsourcingRequestHasher requestHasher;
    @Resource
    private ProjectOperationLogService operationLogService;
    @Resource
    private ProjectOutsourcingStatePolicy statePolicy;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createVendor(ProjectOutsourcingVendorSaveDTO request, Long operatorUserId) {
        validateOperatorUserId(operatorUserId);
        validateAndNormalizeNullableFields(request);
        String vendorCode = normalizeRequiredText(request.getVendorCode(), "vendorCode",
                VENDOR_CODE_MAX_CODE_POINTS);
        String vendorName = normalizeRequiredText(request.getName(), "name",
                VENDOR_NAME_MAX_CODE_POINTS);
        validateVendorCodeUnique(null, vendorCode);

        ProjectOutsourcingVendorDO vendor = buildVendor(request, vendorCode, vendorName);
        vendor.setStatus(ProjectOutsourcingVendorStatusEnum.ACTIVE.getStatus());
        int insertedRows;
        try {
            insertedRows = vendorMapper.insert(vendor);
        } catch (DuplicateKeyException exception) {
            throw exception(OUTSOURCING_VENDOR_CODE_DUPLICATE);
        }
        requireExactlyOneRow(insertedRows);
        if (vendor.getId() == null) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE)
                .bizId(vendor.getId())
                .actionType("outsourcing_vendor_create")
                .actionName("新增外协供应商")
                .operatorUserId(operatorUserId)
                .beforeSnapshot(Collections.emptyMap())
                .afterSnapshot(buildSnapshot(vendor, vendor.getStatus()))
                .build());
        return vendor.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateVendor(ProjectOutsourcingVendorSaveDTO request, Long operatorUserId) {
        validateOperatorUserId(operatorUserId);
        if (request == null) {
            throw new IllegalArgumentException("request cannot be null");
        }
        validateVendorId(request.getId());
        validateAndNormalizeNullableFields(request);
        String vendorCode = normalizeRequiredText(request.getVendorCode(), "vendorCode",
                VENDOR_CODE_MAX_CODE_POINTS);
        String vendorName = normalizeRequiredText(request.getName(), "name",
                VENDOR_NAME_MAX_CODE_POINTS);
        ProjectOutsourcingVendorDO existing = getVendorForUpdate(request.getId());
        validateVendorCodeUnique(existing.getId(), vendorCode);

        ProjectOutsourcingVendorDO update = buildVendor(request, vendorCode, vendorName);
        update.setId(existing.getId());
        update.setStatus(existing.getStatus());
        int updatedRows;
        try {
            updatedRows = vendorMapper.updateById(update);
        } catch (DuplicateKeyException exception) {
            throw exception(OUTSOURCING_VENDOR_CODE_DUPLICATE);
        }
        requireExactlyOneRow(updatedRows);
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE)
                .bizId(existing.getId())
                .actionType("outsourcing_vendor_update")
                .actionName("修改外协供应商")
                .operatorUserId(operatorUserId)
                .beforeSnapshot(buildSnapshot(existing, existing.getStatus()))
                .afterSnapshot(buildSnapshot(update, update.getStatus()))
                .build());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void disableVendor(Long vendorId, ProjectOutsourcingActionDTO action, Long operatorUserId) {
        validateOperatorUserId(operatorUserId);
        validateVendorId(vendorId);
        String requestId = normalizeRequiredText(action == null ? null : action.getRequestId(),
                "requestId", REQUEST_ID_MAX_CODE_POINTS);
        String reason = normalizeRequiredReason(action == null ? null : action.getReason());
        String requestHash = requestHasher.hash(buildActionRequestPayload(vendorId, operatorUserId, reason));
        ProjectOutsourcingCommandDedupDO dedup = beginCommand(
                requestId, DISABLE_ACTION, vendorId, requestHash);
        if (dedup == null) {
            return;
        }

        ProjectOutsourcingVendorDO existing = getVendorForUpdate(vendorId);
        statePolicy.validateVendorTransition(existing.getStatus(),
                ProjectOutsourcingVendorStatusEnum.DISABLED.getStatus());

        Map<String, Object> beforeSnapshot = buildSnapshot(existing, existing.getStatus());
        ProjectOutsourcingVendorDO update = new ProjectOutsourcingVendorDO();
        update.setId(existing.getId());
        update.setStatus(ProjectOutsourcingVendorStatusEnum.DISABLED.getStatus());
        requireExactlyOneRow(vendorMapper.updateById(update));

        completeCommand(dedup, existing.getId());
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE)
                .bizId(existing.getId())
                .actionType("outsourcing_vendor_disable")
                .actionName("停用外协供应商")
                .reason(reason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(buildSnapshot(existing,
                        ProjectOutsourcingVendorStatusEnum.DISABLED.getStatus()))
                .build());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteVendor(Long vendorId, ProjectOutsourcingActionDTO action, Long operatorUserId) {
        validateOperatorUserId(operatorUserId);
        validateVendorId(vendorId);
        String requestId = normalizeRequiredText(action == null ? null : action.getRequestId(),
                "requestId", REQUEST_ID_MAX_CODE_POINTS);
        String reason = normalizeRequiredReason(action == null ? null : action.getReason());
        String requestHash = requestHasher.hash(buildActionRequestPayload(vendorId, operatorUserId, reason));
        ProjectOutsourcingCommandDedupDO dedup = beginCommand(
                requestId, DELETE_ACTION, vendorId, requestHash);
        if (dedup == null) {
            return;
        }
        ProjectOutsourcingVendorDO existing = getVendorForUpdate(vendorId);
        Long referenceCount = DataPermissionUtils.executeIgnore(
                () -> orderMapper.selectHistoricalCountByVendorId(existing.getId()));
        if (referenceCount == null) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
        if (referenceCount > 0L) {
            throw exception(OUTSOURCING_VENDOR_REFERENCED);
        }

        requireExactlyOneRow(vendorMapper.deleteById(existing.getId()));
        completeCommand(dedup, existing.getId());
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE)
                .bizId(existing.getId())
                .actionType("outsourcing_vendor_delete")
                .actionName("删除外协供应商")
                .reason(reason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(buildSnapshot(existing, existing.getStatus()))
                .afterSnapshot(Collections.singletonMap("deleted", true))
                .build());
    }

    @Override
    public ProjectOutsourcingVendorDO getVendor(Long vendorId) {
        return vendorMapper.selectById(vendorId);
    }

    @Override
    public PageResult<ProjectOutsourcingVendorDO> getVendorPage(ProjectOutsourcingVendorPageDTO pageRequest) {
        return vendorMapper.selectPage(pageRequest);
    }

    private ProjectOutsourcingCommandDedupDO beginCommand(String requestId, String action,
            Long vendorId, String requestHash) {
        ProjectOutsourcingCommandDedupDO pending = ProjectOutsourcingCommandDedupDO.builder()
                .requestId(requestId)
                .action(action)
                .businessType(VENDOR_BUSINESS_TYPE)
                .businessId(vendorId)
                .requestHash(requestHash)
                .status(ProjectOutsourcingDedupStatusEnum.PENDING.getStatus())
                .build();
        try {
            requireExactlyOneRow(commandDedupMapper.insert(pending));
            if (pending.getId() == null) {
                throw exception(OUTSOURCING_PERSISTENCE_FAILED);
            }
            return pending;
        } catch (DuplicateKeyException exception) {
            ProjectOutsourcingCommandDedupDO concurrent =
                    commandDedupMapper.selectByRequestIdAndActionForUpdate(requestId, action);
            if (concurrent == null) {
                throw exception(OUTSOURCING_PERSISTENCE_FAILED);
            }
            return evaluateExistingCommand(concurrent, vendorId, requestHash);
        }
    }

    private void completeCommand(ProjectOutsourcingCommandDedupDO dedup, Long vendorId) {
        Map<String, Object> result = Collections.singletonMap("vendorId", vendorId);
        requireExactlyOneRow(commandDedupMapper.updatePendingToSucceeded(
                dedup.getId(), vendorId, vendorId, result));
        dedup.setStatus(ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus());
        dedup.setResultId(vendorId);
        dedup.setResultJson(result);
    }

    private ProjectOutsourcingCommandDedupDO evaluateExistingCommand(
            ProjectOutsourcingCommandDedupDO existing, Long vendorId, String requestHash) {
        if (!VENDOR_BUSINESS_TYPE.equals(existing.getBusinessType())
                || !Objects.equals(existing.getRequestHash(), requestHash)) {
            throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
        }
        if (ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus().equals(existing.getStatus())) {
            Object resultVendorId = existing.getResultJson() == null
                    ? null : existing.getResultJson().get("vendorId");
            if (!Objects.equals(existing.getBusinessId(), vendorId)
                    || !Objects.equals(existing.getResultId(), vendorId)
                    || !matchesVendorId(resultVendorId, vendorId)) {
                throw exception(OUTSOURCING_IDEMPOTENCY_CONFLICT);
            }
            return null;
        }
        throw exception(OUTSOURCING_IDEMPOTENCY_IN_PROGRESS);
    }

    private boolean matchesVendorId(Object value, Long vendorId) {
        if (!(value instanceof Number)) {
            return false;
        }
        try {
            return new BigDecimal(value.toString()).compareTo(BigDecimal.valueOf(vendorId)) == 0;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private Map<String, Object> buildActionRequestPayload(Long vendorId, Long operatorUserId, String reason) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("vendorId", vendorId);
        payload.put("operatorUserId", operatorUserId);
        payload.put("reason", reason);
        return payload;
    }

    private ProjectOutsourcingVendorDO buildVendor(ProjectOutsourcingVendorSaveDTO request,
            String vendorCode, String vendorName) {
        ProjectOutsourcingVendorDO vendor = new ProjectOutsourcingVendorDO();
        vendor.setVendorCode(vendorCode);
        vendor.setVendorName(vendorName);
        vendor.setContactName(request.getContactName());
        vendor.setContactPhone(request.getContactPhone());
        vendor.setTaxNumber(request.getTaxNumber());
        vendor.setDefaultTaxRate(request.getDefaultTaxRate());
        vendor.setRemark(request.getRemark());
        return vendor;
    }

    private void validateAndNormalizeNullableFields(ProjectOutsourcingVendorSaveDTO request) {
        if (request == null) {
            throw new IllegalArgumentException("request cannot be null");
        }
        request.setContactName(normalizeOptionalText(
                request.getContactName(), "contactName", CONTACT_NAME_MAX_CODE_POINTS));
        request.setContactPhone(normalizeOptionalText(
                request.getContactPhone(), "contactPhone", CONTACT_PHONE_MAX_CODE_POINTS));
        request.setTaxNumber(normalizeOptionalText(
                request.getTaxNumber(), "taxNumber", TAX_NUMBER_MAX_CODE_POINTS));
        request.setRemark(normalizeOptionalText(request.getRemark(), "remark", REMARK_MAX_CODE_POINTS));
        BigDecimal defaultTaxRate = request.getDefaultTaxRate();
        if (defaultTaxRate == null) {
            throw new IllegalArgumentException("defaultTaxRate cannot be null");
        }
        if (defaultTaxRate.compareTo(MIN_TAX_RATE) < 0 || defaultTaxRate.compareTo(MAX_TAX_RATE) > 0) {
            throw new IllegalArgumentException("defaultTaxRate must be between 0 and 100");
        }
        if (defaultTaxRate.scale() > 4) {
            throw new IllegalArgumentException("defaultTaxRate scale cannot exceed 4");
        }
    }

    private ProjectOutsourcingVendorDO getVendorForUpdate(Long vendorId) {
        ProjectOutsourcingVendorDO vendor = vendorMapper.selectByIdForUpdate(vendorId);
        if (vendor == null) {
            throw exception(OUTSOURCING_VENDOR_NOT_EXISTS);
        }
        return vendor;
    }

    private void validateVendorCodeUnique(Long vendorId, String vendorCode) {
        ProjectOutsourcingVendorDO owner = vendorMapper.selectByVendorCode(vendorCode);
        if (owner != null && !Objects.equals(owner.getId(), vendorId)) {
            throw exception(OUTSOURCING_VENDOR_CODE_DUPLICATE);
        }
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
    }

    private void validateVendorId(Long vendorId) {
        if (vendorId == null || vendorId <= 0L) {
            throw new IllegalArgumentException("vendorId must be positive");
        }
    }

    private String normalizeRequiredReason(String reason) {
        String normalized = trimUnicodeWhitespace(reason);
        if (normalized == null || normalized.isEmpty()) {
            throw new IllegalArgumentException("reason cannot be blank");
        }
        if (normalized.codePointCount(0, normalized.length()) > REASON_MAX_CODE_POINTS) {
            throw new IllegalArgumentException("reason cannot exceed 500 code points");
        }
        return normalized;
    }

    private String normalizeRequiredText(String value, String fieldName, int maxCodePoints) {
        String normalized = trimUnicodeWhitespace(value);
        if (normalized == null || normalized.isEmpty()) {
            throw new IllegalArgumentException(fieldName + " cannot be blank");
        }
        if (normalized.codePointCount(0, normalized.length()) > maxCodePoints) {
            throw new IllegalArgumentException(fieldName + " cannot exceed " + maxCodePoints + " code points");
        }
        return normalized;
    }

    private String normalizeOptionalText(String value, String fieldName, int maxCodePoints) {
        String normalized = trimUnicodeWhitespace(value);
        if (normalized == null || normalized.isEmpty()) {
            return null;
        }
        if (normalized.codePointCount(0, normalized.length()) > maxCodePoints) {
            throw new IllegalArgumentException(fieldName + " cannot exceed " + maxCodePoints + " code points");
        }
        return normalized;
    }

    private String trimUnicodeWhitespace(String value) {
        if (value == null) {
            return null;
        }
        int start = 0;
        int end = value.length();
        while (start < end) {
            int codePoint = value.codePointAt(start);
            if (!isUnicodeWhitespace(codePoint)) {
                break;
            }
            start += Character.charCount(codePoint);
        }
        while (start < end) {
            int codePoint = value.codePointBefore(end);
            if (!isUnicodeWhitespace(codePoint)) {
                break;
            }
            end -= Character.charCount(codePoint);
        }
        return value.substring(start, end);
    }

    private boolean isUnicodeWhitespace(int codePoint) {
        return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint);
    }

    private void requireExactlyOneRow(int actualRows) {
        if (actualRows != 1) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
    }

    private Map<String, Object> buildSnapshot(ProjectOutsourcingVendorDO vendor, String status) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", vendor.getId());
        snapshot.put("vendorCode", vendor.getVendorCode());
        snapshot.put("name", vendor.getVendorName());
        snapshot.put("status", status);
        snapshot.put("contactName", vendor.getContactName());
        snapshot.put("contactPhone", vendor.getContactPhone());
        snapshot.put("taxNumber", vendor.getTaxNumber());
        snapshot.put("defaultTaxRate", vendor.getDefaultTaxRate());
        snapshot.put("remark", vendor.getRemark());
        return snapshot;
    }

}
