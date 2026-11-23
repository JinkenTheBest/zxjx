package cn.iocoder.yudao.module.project.service.contract;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.module.project.dal.dataobject.contract.ProjectContractDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.contract.ProjectContractMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.enums.ProjectContractStatusEnum;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_CHANGE_REASON_REQUIRED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_ORDER_ALREADY_BOUND;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;

@Service
@Validated
public class ProjectContractBindingServiceImpl implements ProjectContractBindingService {

    private static final String ACTION_BIND = "contract_bind";
    private static final String ACTION_UNBIND = "contract_unbind";
    private static final String ACTION_TRANSFER = "contract_transfer";
    private static final int REASON_MAX_LENGTH = 500;

    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectContractMapper projectContractMapper;
    @Resource
    private ProjectOperationLogService projectOperationLogService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void bind(Long contractId, Long projectId, Long operatorUserId) {
        validateOperatorUserId(operatorUserId);
        ProjectBaseDO project = validateProjectForUpdate(projectId);
        if (ObjectUtil.equal(project.getContractId(), contractId)) {
            return;
        }
        if (project.getContractId() != null) {
            throw exception(CONTRACT_ORDER_ALREADY_BOUND);
        }
        validateActiveContractForUpdate(contractId);
        updateContractId("bindContract", projectId, contractId);
        createAssociationLog(projectId, contractId, ACTION_BIND, "绑定合同", "绑定合同",
                null, contractId, operatorUserId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unbind(Long projectId, String reason, Long operatorUserId) {
        String normalizedReason = validateReason(reason);
        validateOperatorUserId(operatorUserId);
        ProjectBaseDO project = validateProjectForUpdate(projectId);
        if (project.getContractId() == null) {
            return;
        }
        Long oldContractId = project.getContractId();
        updateContractId("unbindContract", projectId, null);
        createAssociationLog(projectId, oldContractId, ACTION_UNBIND, "移出合同", normalizedReason,
                oldContractId, null, operatorUserId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void transfer(Long projectId, Long targetContractId, String reason, Long operatorUserId) {
        String normalizedReason = validateReason(reason);
        validateOperatorUserId(operatorUserId);
        ProjectBaseDO project = validateProjectForUpdate(projectId);
        if (ObjectUtil.equal(project.getContractId(), targetContractId)) {
            return;
        }
        validateActiveContractForUpdate(targetContractId);
        Long oldContractId = project.getContractId();
        updateContractId("transferContract", projectId, targetContractId);
        createAssociationLog(projectId, targetContractId, ACTION_TRANSFER, "转移合同", normalizedReason,
                oldContractId, targetContractId, operatorUserId);
    }

    @Override
    public Map<Long, List<Long>> getProjectIdsByContractIds(Collection<Long> contractIds) {
        if (contractIds == null || contractIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, List<Long>> result = new LinkedHashMap<>();
        for (Long contractId : contractIds) {
            if (contractId != null) {
                result.putIfAbsent(contractId, new ArrayList<>());
            }
        }
        for (ProjectBaseDO project : projectBaseMapper.selectListByContractIds(result.keySet())) {
            if (project.getContractId() != null) {
                result.computeIfAbsent(project.getContractId(), key -> new ArrayList<>()).add(project.getId());
            }
        }
        return result;
    }

    @Override
    public Map<Long, BigDecimal> getProjectAmountsByContractIds(Collection<Long> contractIds) {
        Map<Long, BigDecimal> amounts = new LinkedHashMap<>();
        if (contractIds == null || contractIds.isEmpty()) return amounts;
        for (Long contractId : contractIds) {
            if (contractId != null) amounts.put(contractId, BigDecimal.ZERO);
        }
        // 与关联项目列表使用同一租户、删除标记及数据权限范围。
        for (ProjectBaseDO project : projectBaseMapper.selectListByContractIds(amounts.keySet())) {
            BigDecimal amount = project.getEffectiveContractAmount();
            amounts.merge(project.getContractId(), amount == null ? BigDecimal.ZERO : amount, BigDecimal::add);
        }
        return amounts;
    }

    private ProjectBaseDO validateProjectForUpdate(Long projectId) {
        ProjectBaseDO project = projectBaseMapper.selectByIdForUpdate(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
    }

    private ProjectContractDO validateActiveContractForUpdate(Long contractId) {
        ProjectContractDO contract = projectContractMapper.selectByIdForUpdate(contractId);
        if (contract == null) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        validateContractProjectAccess(contractId);
        if (ObjectUtil.notEqual(ProjectContractStatusEnum.ACTIVE.getStatus(), contract.getStatus())) {
            throw exception(CONTRACT_STATUS_INVALID);
        }
        return contract;
    }

    private void validateContractProjectAccess(Long contractId) {
        List<ProjectBaseDO> visibleProjects = projectBaseMapper.selectListByContractIds(
                Collections.singleton(contractId));
        List<ProjectBaseDO> tenantProjects = DataPermissionUtils.executeIgnore(
                () -> projectBaseMapper.selectListByContractIds(Collections.singleton(contractId)));
        if (tenantProjects == null || tenantProjects.isEmpty()) {
            return;
        }
        if (visibleProjects == null || visibleProjects.size() != tenantProjects.size()) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        for (ProjectBaseDO tenantProject : tenantProjects) {
            if (tenantProject == null || tenantProject.getId() == null
                    || visibleProjects.stream().noneMatch(visibleProject -> visibleProject != null
                    && tenantProject.getId().equals(visibleProject.getId()))) {
                throw exception(CONTRACT_NOT_EXISTS);
            }
        }
    }

    private String validateReason(String reason) {
        String normalizedReason = trimUnicodeWhitespace(reason);
        if (StrUtil.isBlank(normalizedReason)) {
            throw exception(CONTRACT_CHANGE_REASON_REQUIRED);
        }
        if (normalizedReason.codePointCount(0, normalizedReason.length()) > REASON_MAX_LENGTH) {
            throw new IllegalArgumentException("reason cannot exceed 500 characters");
        }
        return normalizedReason;
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
    }

    private void updateContractId(String operation, Long projectId, Long contractId) {
        int actualRows = projectBaseMapper.updateContractId(projectId, contractId);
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

    private void createAssociationLog(Long projectId, Long bizId, String actionType, String actionName,
                                      String reason, Long oldContractId, Long newContractId,
                                      Long operatorUserId) {
        Map<String, Object> beforeSnapshot = new LinkedHashMap<>();
        beforeSnapshot.put("contractId", oldContractId);
        Map<String, Object> afterSnapshot = new LinkedHashMap<>();
        afterSnapshot.put("contractId", newContractId);
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(ProjectBizTypeConstants.CONTRACT)
                .bizId(bizId)
                .projectId(projectId)
                .actionType(actionType)
                .actionName(actionName)
                .reason(reason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(afterSnapshot)
                .build());
    }

}
