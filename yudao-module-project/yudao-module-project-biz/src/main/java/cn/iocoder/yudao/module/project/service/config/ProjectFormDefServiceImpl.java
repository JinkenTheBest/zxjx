package cn.iocoder.yudao.module.project.service.config;

import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFormDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FORM_DEF_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FORM_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OBJECT_DEF_NOT_EXISTS;

@Service
@Validated
public class ProjectFormDefServiceImpl implements ProjectFormDefService {

    private static final int REASON_MAX_LENGTH = 500;

    @Resource
    private ProjectFormDefMapper projectFormDefMapper;
    @Resource
    private ProjectObjectDefMapper projectObjectDefMapper;
    @Resource
    private ProjectOperationLogService projectOperationLogService;

    @Override
    public Long createFormDef(ProjectFormDefSaveReqVO createReqVO) {
        validateObjectExists(createReqVO.getObjectCode());
        validateFormCodeUnique(null, createReqVO.getFormCode());
        ProjectFormDefDO formDef = BeanUtils.toBean(createReqVO, ProjectFormDefDO.class);
        applyDefaults(formDef);
        projectFormDefMapper.insert(formDef);
        return formDef.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateFormDef(ProjectFormDefSaveReqVO updateReqVO) {
        validateFormDefExists(updateReqVO.getId());
        validateObjectExists(updateReqVO.getObjectCode());
        validateFormCodeUnique(updateReqVO.getId(), updateReqVO.getFormCode());
        ProjectFormDefDO updateObj = BeanUtils.toBean(updateReqVO, ProjectFormDefDO.class);
        applyDefaults(updateObj);
        int updatedRows = projectFormDefMapper.updateById(updateObj);
        if (updatedRows != 1) {
            throw persistenceWriteFailure("updateFormDef", updatedRows);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteFormDef(Long id, Long operatorUserId, String reason) {
        validateOperatorUserId(operatorUserId);
        String normalizedReason = normalizeRequiredReason(reason);
        ProjectFormDefDO formDef = validateFormDefExistsForUpdate(id);
        Map<String, Object> beforeSnapshot = buildSnapshot(formDef);
        int deletedRows = projectFormDefMapper.deleteById(id);
        if (deletedRows != 1) {
            throw persistenceWriteFailure("deleteFormDef", deletedRows);
        }
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode("project_form_def")
                .bizId(id)
                .actionType("form_def_delete")
                .actionName("删除表单定义")
                .reason(normalizedReason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(Collections.singletonMap("deleted", true))
                .build());
    }

    @Override
    public ProjectFormDefDO getFormDef(Long id) {
        return validateFormDefExists(id);
    }

    @Override
    public PageResult<ProjectFormDefDO> getFormDefPage(ProjectFormDefPageReqVO pageReqVO) {
        return projectFormDefMapper.selectPage(pageReqVO);
    }

    private ProjectFormDefDO validateFormDefExists(Long id) {
        ProjectFormDefDO formDef = projectFormDefMapper.selectById(id);
        if (formDef == null) {
            throw exception(FORM_DEF_NOT_EXISTS);
        }
        return formDef;
    }

    private ProjectFormDefDO validateFormDefExistsForUpdate(Long id) {
        ProjectFormDefDO formDef = projectFormDefMapper.selectByIdForUpdate(id);
        if (formDef == null) {
            throw exception(FORM_DEF_NOT_EXISTS);
        }
        return formDef;
    }

    private void validateObjectExists(String objectCode) {
        if (projectObjectDefMapper.selectByObjectCode(objectCode) == null) {
            throw exception(OBJECT_DEF_NOT_EXISTS);
        }
    }

    private void validateFormCodeUnique(Long id, String formCode) {
        ProjectFormDefDO existing = projectFormDefMapper.selectByFormCode(formCode);
        if (existing == null) {
            return;
        }
        if (id == null || ObjectUtil.notEqual(existing.getId(), id)) {
            throw exception(FORM_DEF_CODE_DUPLICATE);
        }
    }

    private void applyDefaults(ProjectFormDefDO formDef) {
        if (formDef.getVersion() == null) {
            formDef.setVersion(1);
        }
        if (formDef.getActiveFlag() == null) {
            formDef.setActiveFlag(true);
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

    private Map<String, Object> copySnapshotMap(Map<String, Object> value) {
        return JsonUtils.convertObject(value, new TypeReference<Map<String, Object>>() { });
    }

    private Map<String, Object> buildSnapshot(ProjectFormDefDO formDef) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", formDef.getId());
        snapshot.put("objectCode", formDef.getObjectCode());
        snapshot.put("formCode", formDef.getFormCode());
        snapshot.put("formName", formDef.getFormName());
        snapshot.put("scene", formDef.getScene());
        snapshot.put("version", formDef.getVersion());
        snapshot.put("activeFlag", formDef.getActiveFlag());
        snapshot.put("layoutConfig", copySnapshotMap(formDef.getLayoutConfig()));
        return snapshot;
    }

}
