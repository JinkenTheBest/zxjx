package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseProcessGate;
import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectObjectDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectObjectDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectObjectDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentProcessGate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OBJECT_DEF_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OBJECT_DEF_NOT_EXISTS;

@Service
@Validated
public class ProjectObjectDefServiceImpl implements ProjectObjectDefService {

    private static final int REASON_MAX_LENGTH = 500;

    @Resource
    private ProjectObjectDefMapper projectObjectDefMapper;
    @Resource
    private ProjectPurchaseProcessGate purchaseProcessGate;
    @Resource
    private ProjectStockCostAdjustmentProcessGate stockCostProcessGate;
    @Resource
    private ProjectOperationLogService projectOperationLogService;

    @Override
    public Long createObjectDef(ProjectObjectDefSaveReqVO createReqVO) {
        validateObjectCodeUnique(null, createReqVO.getObjectCode());
        ProjectObjectDefDO objectDef = BeanUtils.toBean(createReqVO, ProjectObjectDefDO.class);
        applyDefaults(objectDef);
        validateProcessBinding(objectDef);
        projectObjectDefMapper.insert(objectDef);
        return objectDef.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateObjectDef(ProjectObjectDefSaveReqVO updateReqVO) {
        validateObjectDefExists(updateReqVO.getId());
        validateObjectCodeUnique(updateReqVO.getId(), updateReqVO.getObjectCode());
        ProjectObjectDefDO updateObj = BeanUtils.toBean(updateReqVO, ProjectObjectDefDO.class);
        applyDefaults(updateObj);
        validateProcessBinding(updateObj);
        int updatedRows = projectObjectDefMapper.updateById(updateObj);
        if (updatedRows != 1) {
            throw persistenceWriteFailure("updateObjectDef", updatedRows);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteObjectDef(Long id, Long operatorUserId, String reason) {
        validateOperatorUserId(operatorUserId);
        String normalizedReason = normalizeRequiredReason(reason);
        ProjectObjectDefDO objectDef = validateObjectDefExistsForUpdate(id);
        Map<String, Object> beforeSnapshot = buildSnapshot(objectDef);
        int deletedRows = projectObjectDefMapper.deleteById(id);
        if (deletedRows != 1) {
            throw persistenceWriteFailure("deleteObjectDef", deletedRows);
        }
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode("project_object_def")
                .bizId(id)
                .actionType("object_def_delete")
                .actionName("删除业务对象定义")
                .reason(normalizedReason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(Collections.singletonMap("deleted", true))
                .build());
    }

    @Override
    public ProjectObjectDefDO getObjectDef(Long id) {
        return validateObjectDefExists(id);
    }

    @Override
    public PageResult<ProjectObjectDefDO> getObjectDefPage(ProjectObjectDefPageReqVO pageReqVO) {
        return projectObjectDefMapper.selectPage(pageReqVO);
    }

    private ProjectObjectDefDO validateObjectDefExists(Long id) {
        ProjectObjectDefDO objectDef = projectObjectDefMapper.selectById(id);
        if (objectDef == null) {
            throw exception(OBJECT_DEF_NOT_EXISTS);
        }
        return objectDef;
    }

    private ProjectObjectDefDO validateObjectDefExistsForUpdate(Long id) {
        ProjectObjectDefDO objectDef = projectObjectDefMapper.selectByIdForUpdate(id);
        if (objectDef == null) {
            throw exception(OBJECT_DEF_NOT_EXISTS);
        }
        return objectDef;
    }

    private void validateObjectCodeUnique(Long id, String objectCode) {
        ProjectObjectDefDO existing = projectObjectDefMapper.selectByObjectCode(objectCode);
        if (existing == null) {
            return;
        }
        if (id == null || ObjectUtil.notEqual(existing.getId(), id)) {
            throw exception(OBJECT_DEF_CODE_DUPLICATE);
        }
    }

    private void applyDefaults(ProjectObjectDefDO objectDef) {
        if (objectDef.getEnableProcess() == null) {
            objectDef.setEnableProcess(false);
        }
        if (objectDef.getStatus() == null) {
            objectDef.setStatus(0);
        }
    }

    private void validateProcessBinding(ProjectObjectDefDO objectDef) {
        purchaseProcessGate.validateBinding(objectDef);
        if (ProjectStockCostAdjustmentProcessGate.OBJECT.equals(objectDef.getObjectCode())
                && Boolean.TRUE.equals(objectDef.getEnableProcess())) {
            stockCostProcessGate.definition(objectDef.getDefaultProcessKey());
        }
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
    }

    private String normalizeRequiredReason(String reason) {
        String normalizedReason = trimUnicodeWhitespace(reason);
        if (normalizedReason == null || normalizedReason.isEmpty()) {
            throw new IllegalArgumentException("reason cannot be blank");
        }
        if (normalizedReason.codePointCount(0, normalizedReason.length()) > REASON_MAX_LENGTH) {
            throw new IllegalArgumentException("reason cannot exceed 500 code points");
        }
        return normalizedReason;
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

    private IllegalStateException persistenceWriteFailure(String operation, int actualRows) {
        return new IllegalStateException("Persistence write failed: operation=" + operation
                + ", actualRows=" + actualRows + ", expectedRows=1");
    }

    private Map<String, Object> buildSnapshot(ProjectObjectDefDO objectDef) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", objectDef.getId());
        snapshot.put("objectCode", objectDef.getObjectCode());
        snapshot.put("objectName", objectDef.getObjectName());
        snapshot.put("tableName", objectDef.getTableName());
        snapshot.put("objectType", objectDef.getObjectType());
        snapshot.put("enableProcess", objectDef.getEnableProcess());
        snapshot.put("defaultProcessKey", objectDef.getDefaultProcessKey());
        snapshot.put("status", objectDef.getStatus());
        snapshot.put("remark", objectDef.getRemark());
        return snapshot;
    }

}
