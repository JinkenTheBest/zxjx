package cn.iocoder.yudao.module.project.service.contract;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.contract.ProjectContractDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.contract.ProjectContractMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.enums.ProjectContractStatusEnum;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_NO_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_STATUS_INVALID;

@Service
@Validated
public class ProjectContractServiceImpl implements ProjectContractService {

    private static final int CONTRACT_NO_MAX_LENGTH = 64;
    private static final int REMARK_MAX_LENGTH = 500;
    private static final String ACTION_VOID = "contract_void";

    @Resource
    private ProjectContractMapper projectContractMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectCustomIndexService projectCustomIndexService;
    @Resource
    private ProjectOperationLogService projectOperationLogService;
    @Resource
    private ProjectContractFinancialFieldPolicy projectContractFinancialFieldPolicy;
    @Resource
    private ProjectContractCustomerService contractCustomerService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createContract(ProjectContractSaveReqVO createReqVO) {
        projectContractFinancialFieldPolicy.validateCustomData(ProjectBizTypeConstants.CONTRACT,
                createReqVO.getCustomData());
        if (createReqVO.getCustomerId() != null) contractCustomerService.validateCustomer(createReqVO.getCustomerId());
        String remark = normalizeRemark(createReqVO.getRemark());
        String contractNo = normalizeContractNo(createReqVO.getContractNo());
        validateContractNoUnique(null, contractNo);
        ProjectContractDO contract = BeanUtils.toBean(createReqVO, ProjectContractDO.class);
        contract.setContractNo(contractNo);
        contract.setRemark(remark);
        contract.setStatus(ProjectContractStatusEnum.ACTIVE.getStatus());
        insertContract(contract);
        projectCustomIndexService.refreshIndex(ProjectBizTypeConstants.CONTRACT, contract.getId(),
                createReqVO.getCustomData());
        return contract.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateContract(Long id, ProjectContractSaveReqVO updateReqVO) {
        projectContractFinancialFieldPolicy.validateCustomData(ProjectBizTypeConstants.CONTRACT,
                updateReqVO.getCustomData());
        String remark = normalizeRemark(updateReqVO.getRemark());
        ProjectContractDO existing = validateContractForUpdate(id);
        if (updateReqVO.getCustomerId() != null) contractCustomerService.validateCustomer(updateReqVO.getCustomerId());
        String contractNo = normalizeContractNo(updateReqVO.getContractNo());
        validateContractNoUnique(id, contractNo);
        ProjectContractDO updateObj = BeanUtils.toBean(updateReqVO, ProjectContractDO.class);
        updateObj.setId(id);
        updateObj.setContractNo(contractNo);
        updateObj.setRemark(remark);
        updateObj.setStatus(existing.getStatus());
        updateContract(updateObj);
        if (existing.getCustomerId() != null && updateReqVO.getCustomerId() == null) {
            requireSingleRowWrite("clearContractCustomer", projectContractMapper.clearCustomerId(id));
        }
        projectCustomIndexService.refreshIndex(ProjectBizTypeConstants.CONTRACT, id, updateReqVO.getCustomData());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidContract(Long id, Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
        ProjectContractDO contract = validateContractForUpdate(id);
        if (ObjectUtil.notEqual(ProjectContractStatusEnum.ACTIVE.getStatus(), contract.getStatus())) {
            throw exception(CONTRACT_STATUS_INVALID);
        }
        Map<String, Object> beforeSnapshot = buildContractSnapshot(contract, contract.getStatus());
        int affectedRows = projectContractMapper.updateById(ProjectContractDO.builder()
                .id(id)
                .status(ProjectContractStatusEnum.VOIDED.getStatus())
                .build());
        requireSingleRowWrite("voidContract", affectedRows);
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(ProjectBizTypeConstants.CONTRACT)
                .bizId(id)
                .actionType(ACTION_VOID)
                .actionName("作废合同")
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(buildContractSnapshot(contract, ProjectContractStatusEnum.VOIDED.getStatus()))
                .build());
    }

    @Override
    public ProjectContractDO validateContract(Long id) {
        ProjectContractDO contract = projectContractMapper.selectById(id);
        if (contract == null) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        validateContractProjectAccess(id);
        return contract;
    }

    @Override
    public PageResult<ProjectContractDO> getContractPage(ProjectContractPageReqVO pageReqVO) {
        return projectContractMapper.selectPageByProjectAccess(pageReqVO);
    }

    private ProjectContractDO validateContractForUpdate(Long id) {
        ProjectContractDO contract = projectContractMapper.selectByIdForUpdate(id);
        if (contract == null) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        validateContractProjectAccess(id);
        return contract;
    }

    /**
     * A contract without a project is still a tenant-scoped draft. Once it is
     * associated with a project, the association must be visible to the caller.
     */
    private void validateContractProjectAccess(Long contractId) {
        if (!isContractVisible(contractId)) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
    }

    private boolean isContractVisible(Long contractId) {
        List<ProjectBaseDO> visibleProjects = projectBaseMapper.selectListByContractIds(
                Collections.singleton(contractId));
        List<ProjectBaseDO> tenantProjects = DataPermissionUtils.executeIgnore(
                () -> projectBaseMapper.selectListByContractIds(Collections.singleton(contractId)));
        if (tenantProjects == null || tenantProjects.isEmpty()) {
            return true;
        }
        return haveSameProjectIds(visibleProjects, tenantProjects);
    }

    private boolean haveSameProjectIds(List<ProjectBaseDO> visibleProjects,
                                       List<ProjectBaseDO> tenantProjects) {
        if (visibleProjects == null || visibleProjects.size() != tenantProjects.size()) {
            return false;
        }
        Set<Long> visibleProjectIds = new LinkedHashSet<>();
        for (ProjectBaseDO project : visibleProjects) {
            if (project != null && project.getId() != null) {
                visibleProjectIds.add(project.getId());
            }
        }
        for (ProjectBaseDO project : tenantProjects) {
            if (project == null || project.getId() == null || !visibleProjectIds.contains(project.getId())) {
                return false;
            }
        }
        return true;
    }

    private String normalizeContractNo(String contractNo) {
        String normalized = StrUtil.trim(contractNo);
        if (StrUtil.isBlank(normalized) || normalized.length() > CONTRACT_NO_MAX_LENGTH) {
            throw exception(CONTRACT_NO_INVALID);
        }
        return normalized;
    }

    private String normalizeRemark(String remark) {
        String normalized = trimUnicodeWhitespace(remark);
        if (normalized != null && normalized.codePointCount(0, normalized.length()) > REMARK_MAX_LENGTH) {
            throw new IllegalArgumentException("remark cannot exceed 500 characters");
        }
        return normalized;
    }

    private void validateContractNoUnique(Long id, String contractNo) {
        ProjectContractDO contract = projectContractMapper.selectByContractNo(contractNo);
        if (contract != null && (id == null || ObjectUtil.notEqual(id, contract.getId()))) {
            throw exception(CONTRACT_NO_DUPLICATE);
        }
    }

    private void insertContract(ProjectContractDO contract) {
        try {
            int insertedRows = projectContractMapper.insert(contract);
            requireSingleRowWrite("createContract", insertedRows);
        } catch (DuplicateKeyException ex) {
            throw exception(CONTRACT_NO_DUPLICATE);
        }
    }

    private void updateContract(ProjectContractDO contract) {
        try {
            int updatedRows = projectContractMapper.updateById(contract);
            requireSingleRowWrite("updateContract", updatedRows);
        } catch (DuplicateKeyException ex) {
            throw exception(CONTRACT_NO_DUPLICATE);
        }
    }

    private Map<String, Object> buildContractSnapshot(ProjectContractDO contract, String status) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", contract.getId());
        snapshot.put("contractNo", contract.getContractNo());
        snapshot.put("customerId", contract.getCustomerId());
        snapshot.put("attachmentUrls", copySnapshotValue(contract.getAttachmentUrls()));
        snapshot.put("status", status);
        snapshot.put("customData", copySnapshotValue(contract.getCustomData()));
        snapshot.put("remark", contract.getRemark());
        return snapshot;
    }

    private Object copySnapshotValue(Object value) {
        return copySnapshotValue(value, new IdentityHashMap<>());
    }

    private Object copySnapshotValue(Object value, IdentityHashMap<Object, Boolean> ancestors) {
        if (value == null) {
            return null;
        }
        if (isImmutableSnapshotValue(value)) {
            return value;
        }
        if (value instanceof Date) {
            return ((Date) value).clone();
        }
        if (!(value instanceof Map) && !(value instanceof Collection) && !value.getClass().isArray()) {
            throw new IllegalArgumentException(
                    "Unsupported mutable snapshot value type: " + value.getClass().getName());
        }
        if (ancestors.put(value, Boolean.TRUE) != null) {
            throw new IllegalArgumentException("Snapshot value contains a cycle: " + value.getClass().getName());
        }
        try {
            return copySnapshotContainer(value, ancestors);
        } finally {
            ancestors.remove(value);
        }
    }

    private Object copySnapshotContainer(Object value, IdentityHashMap<Object, Boolean> ancestors) {
        if (value instanceof Map) {
            Map<Object, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                copy.put(copySnapshotValue(entry.getKey(), ancestors),
                        copySnapshotValue(entry.getValue(), ancestors));
            }
            return copy;
        }
        if (value instanceof List) {
            List<Object> copy = new ArrayList<>(((List<?>) value).size());
            for (Object item : (List<?>) value) {
                copy.add(copySnapshotValue(item, ancestors));
            }
            return copy;
        }
        if (value instanceof Set) {
            Set<Object> copy = new LinkedHashSet<>();
            for (Object item : (Set<?>) value) {
                copy.add(copySnapshotValue(item, ancestors));
            }
            return copy;
        }
        if (value instanceof Collection) {
            List<Object> copy = new ArrayList<>(((Collection<?>) value).size());
            for (Object item : (Collection<?>) value) {
                copy.add(copySnapshotValue(item, ancestors));
            }
            return copy;
        }
        int length = Array.getLength(value);
        Object copy = Array.newInstance(value.getClass().getComponentType(), length);
        for (int i = 0; i < length; i++) {
            Array.set(copy, i, copySnapshotValue(Array.get(value, i), ancestors));
        }
        return copy;
    }

    private boolean isImmutableSnapshotValue(Object value) {
        return value instanceof String || value instanceof Boolean || value instanceof Character
                || value instanceof Byte || value instanceof Short || value instanceof Integer
                || value instanceof Long || value instanceof Float || value instanceof Double
                || value instanceof BigInteger || value instanceof BigDecimal || value instanceof Enum
                || value.getClass().getName().startsWith("java.time.");
    }

    private void requireSingleRowWrite(String operation, int actualRows) {
        if (actualRows != 1) {
            throw new IllegalStateException("Persistence write failed: operation=" + operation
                    + ", actualRows=" + actualRows + ", expectedRows=1");
        }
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

}
