package cn.iocoder.yudao.module.project.service.config;

import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldPermissionPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldPermissionSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldPermissionDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFieldDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFieldPermissionMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FIELD_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FIELD_PERMISSION_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FIELD_PERMISSION_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FIELD_PERMISSION_TARGET_INVALID;

@Service
@Validated
public class ProjectFieldPermissionServiceImpl implements ProjectFieldPermissionService {

    private static final int REASON_MAX_LENGTH = 500;

    @Resource
    private ProjectFieldPermissionMapper projectFieldPermissionMapper;
    @Resource
    private ProjectFieldDefMapper projectFieldDefMapper;
    @Resource
    private ProjectOperationLogService projectOperationLogService;

    @Override
    public Long createFieldPermission(ProjectFieldPermissionSaveReqVO createReqVO) {
        validateTarget(createReqVO.getRoleId(), createReqVO.getUserId());
        validateFieldExists(createReqVO.getObjectCode(), createReqVO.getFieldCode());
        validateScopeUnique(null, createReqVO);
        ProjectFieldPermissionDO fieldPermission = BeanUtils.toBean(createReqVO, ProjectFieldPermissionDO.class);
        projectFieldPermissionMapper.insert(fieldPermission);
        return fieldPermission.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateFieldPermission(ProjectFieldPermissionSaveReqVO updateReqVO) {
        validateFieldPermissionExists(updateReqVO.getId());
        validateTarget(updateReqVO.getRoleId(), updateReqVO.getUserId());
        validateFieldExists(updateReqVO.getObjectCode(), updateReqVO.getFieldCode());
        validateScopeUnique(updateReqVO.getId(), updateReqVO);
        ProjectFieldPermissionDO updateObj = BeanUtils.toBean(updateReqVO, ProjectFieldPermissionDO.class);
        int updatedRows = projectFieldPermissionMapper.updateById(updateObj);
        if (updatedRows != 1) {
            throw persistenceWriteFailure("updateFieldPermission", updatedRows);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteFieldPermission(Long id, Long operatorUserId, String reason) {
        validateOperatorUserId(operatorUserId);
        String normalizedReason = normalizeRequiredReason(reason);
        ProjectFieldPermissionDO fieldPermission = validateFieldPermissionExistsForUpdate(id);
        Map<String, Object> beforeSnapshot = buildSnapshot(fieldPermission);
        int deletedRows = projectFieldPermissionMapper.deleteById(id);
        if (deletedRows != 1) {
            throw persistenceWriteFailure("deleteFieldPermission", deletedRows);
        }
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode("project_field_permission")
                .bizId(id)
                .actionType("field_permission_delete")
                .actionName("删除字段权限")
                .reason(normalizedReason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(Collections.singletonMap("deleted", true))
                .build());
    }

    @Override
    public ProjectFieldPermissionDO getFieldPermission(Long id) {
        return validateFieldPermissionExists(id);
    }

    @Override
    public PageResult<ProjectFieldPermissionDO> getFieldPermissionPage(ProjectFieldPermissionPageReqVO pageReqVO) {
        return projectFieldPermissionMapper.selectPage(pageReqVO);
    }

    private ProjectFieldPermissionDO validateFieldPermissionExists(Long id) {
        ProjectFieldPermissionDO fieldPermission = projectFieldPermissionMapper.selectById(id);
        if (fieldPermission == null) {
            throw exception(FIELD_PERMISSION_NOT_EXISTS);
        }
        return fieldPermission;
    }

    private ProjectFieldPermissionDO validateFieldPermissionExistsForUpdate(Long id) {
        ProjectFieldPermissionDO fieldPermission = projectFieldPermissionMapper.selectByIdForUpdate(id);
        if (fieldPermission == null) {
            throw exception(FIELD_PERMISSION_NOT_EXISTS);
        }
        return fieldPermission;
    }

    private void validateTarget(Long roleId, Long userId) {
        boolean hasRole = roleId != null;
        boolean hasUser = userId != null;
        if (hasRole == hasUser) {
            throw exception(FIELD_PERMISSION_TARGET_INVALID);
        }
    }

    private void validateFieldExists(String objectCode, String fieldCode) {
        if (projectFieldDefMapper.selectByObjectCodeAndFieldCode(objectCode, fieldCode) == null) {
            throw exception(FIELD_DEF_NOT_EXISTS);
        }
    }

    private void validateScopeUnique(Long id, ProjectFieldPermissionSaveReqVO reqVO) {
        ProjectFieldPermissionDO existing = projectFieldPermissionMapper.selectByScope(reqVO.getObjectCode(),
                reqVO.getFieldCode(), reqVO.getScene(), reqVO.getRoleId(), reqVO.getUserId());
        if (existing == null) {
            return;
        }
        if (id == null || ObjectUtil.notEqual(existing.getId(), id)) {
            throw exception(FIELD_PERMISSION_DUPLICATE);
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

    private Map<String, Object> buildSnapshot(ProjectFieldPermissionDO fieldPermission) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", fieldPermission.getId());
        snapshot.put("objectCode", fieldPermission.getObjectCode());
        snapshot.put("fieldCode", fieldPermission.getFieldCode());
        snapshot.put("roleId", fieldPermission.getRoleId());
        snapshot.put("userId", fieldPermission.getUserId());
        snapshot.put("scene", fieldPermission.getScene());
        snapshot.put("visible", fieldPermission.getVisible());
        snapshot.put("editable", fieldPermission.getEditable());
        return snapshot;
    }

}
