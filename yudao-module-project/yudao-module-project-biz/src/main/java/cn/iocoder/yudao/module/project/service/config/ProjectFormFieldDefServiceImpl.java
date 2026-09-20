package cn.iocoder.yudao.module.project.service.config;

import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormFieldDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormFieldDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormFieldDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormGroupDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFieldDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFormDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFormFieldDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFormGroupDefMapper;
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
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FIELD_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FORM_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FORM_FIELD_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FORM_GROUP_DEF_NOT_EXISTS;

@Service
@Validated
public class ProjectFormFieldDefServiceImpl implements ProjectFormFieldDefService {

    private static final int REASON_MAX_LENGTH = 500;

    @Resource
    private ProjectFormFieldDefMapper projectFormFieldDefMapper;
    @Resource
    private ProjectFormDefMapper projectFormDefMapper;
    @Resource
    private ProjectFieldDefMapper projectFieldDefMapper;
    @Resource
    private ProjectFormGroupDefMapper projectFormGroupDefMapper;
    @Resource
    private ProjectOperationLogService projectOperationLogService;

    @Override
    public Long createFormFieldDef(ProjectFormFieldDefSaveReqVO createReqVO) {
        validateFormFieldReferences(createReqVO);
        ProjectFormFieldDefDO formFieldDef = BeanUtils.toBean(createReqVO, ProjectFormFieldDefDO.class);
        applyDefaults(formFieldDef);
        projectFormFieldDefMapper.insert(formFieldDef);
        return formFieldDef.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateFormFieldDef(ProjectFormFieldDefSaveReqVO updateReqVO) {
        validateFormFieldDefExists(updateReqVO.getId());
        validateFormFieldReferences(updateReqVO);
        ProjectFormFieldDefDO updateObj = BeanUtils.toBean(updateReqVO, ProjectFormFieldDefDO.class);
        applyDefaults(updateObj);
        int updatedRows = projectFormFieldDefMapper.updateById(updateObj);
        if (updatedRows != 1) {
            throw persistenceWriteFailure("updateFormFieldDef", updatedRows);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteFormFieldDef(Long id, Long operatorUserId, String reason) {
        validateOperatorUserId(operatorUserId);
        String normalizedReason = normalizeRequiredReason(reason);
        ProjectFormFieldDefDO formFieldDef = validateFormFieldDefExistsForUpdate(id);
        Map<String, Object> beforeSnapshot = buildSnapshot(formFieldDef);
        int deletedRows = projectFormFieldDefMapper.deleteById(id);
        if (deletedRows != 1) {
            throw persistenceWriteFailure("deleteFormFieldDef", deletedRows);
        }
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode("project_form_field_def")
                .bizId(id)
                .actionType("form_field_def_delete")
                .actionName("删除表单字段定义")
                .reason(normalizedReason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(Collections.singletonMap("deleted", true))
                .build());
    }

    @Override
    public ProjectFormFieldDefDO getFormFieldDef(Long id) {
        return validateFormFieldDefExists(id);
    }

    @Override
    public PageResult<ProjectFormFieldDefDO> getFormFieldDefPage(ProjectFormFieldDefPageReqVO pageReqVO) {
        return projectFormFieldDefMapper.selectPage(pageReqVO);
    }

    private ProjectFormFieldDefDO validateFormFieldDefExists(Long id) {
        ProjectFormFieldDefDO formFieldDef = projectFormFieldDefMapper.selectById(id);
        if (formFieldDef == null) {
            throw exception(FORM_FIELD_DEF_NOT_EXISTS);
        }
        return formFieldDef;
    }

    private ProjectFormFieldDefDO validateFormFieldDefExistsForUpdate(Long id) {
        ProjectFormFieldDefDO formFieldDef = projectFormFieldDefMapper.selectByIdForUpdate(id);
        if (formFieldDef == null) {
            throw exception(FORM_FIELD_DEF_NOT_EXISTS);
        }
        return formFieldDef;
    }

    private void validateFormFieldReferences(ProjectFormFieldDefSaveReqVO reqVO) {
        ProjectFormDefDO formDef = projectFormDefMapper.selectById(reqVO.getFormId());
        if (formDef == null) {
            throw exception(FORM_DEF_NOT_EXISTS);
        }
        if (projectFieldDefMapper.selectByObjectCodeAndFieldCode(formDef.getObjectCode(), reqVO.getFieldCode())
                == null) {
            throw exception(FIELD_DEF_NOT_EXISTS);
        }
        validateGroupBelongsToForm(reqVO.getGroupId(), reqVO.getFormId());
    }

    private void validateGroupBelongsToForm(Long groupId, Long formId) {
        if (groupId == null) {
            return;
        }
        ProjectFormGroupDefDO groupDef = projectFormGroupDefMapper.selectById(groupId);
        if (groupDef == null || ObjectUtil.notEqual(groupDef.getFormId(), formId)) {
            throw exception(FORM_GROUP_DEF_NOT_EXISTS);
        }
    }

    private void applyDefaults(ProjectFormFieldDefDO formFieldDef) {
        if (formFieldDef.getSpan() == null) {
            formFieldDef.setSpan(12);
        }
        if (formFieldDef.getRequired() == null) {
            formFieldDef.setRequired(false);
        }
        if (formFieldDef.getReadonly() == null) {
            formFieldDef.setReadonly(false);
        }
        if (formFieldDef.getHidden() == null) {
            formFieldDef.setHidden(false);
        }
        if (formFieldDef.getSortNo() == null) {
            formFieldDef.setSortNo(0);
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

    private Map<String, Object> buildSnapshot(ProjectFormFieldDefDO formFieldDef) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", formFieldDef.getId());
        snapshot.put("formId", formFieldDef.getFormId());
        snapshot.put("groupId", formFieldDef.getGroupId());
        snapshot.put("fieldCode", formFieldDef.getFieldCode());
        snapshot.put("componentType", formFieldDef.getComponentType());
        snapshot.put("label", formFieldDef.getLabel());
        snapshot.put("placeholder", formFieldDef.getPlaceholder());
        snapshot.put("span", formFieldDef.getSpan());
        snapshot.put("required", formFieldDef.getRequired());
        snapshot.put("readonly", formFieldDef.getReadonly());
        snapshot.put("hidden", formFieldDef.getHidden());
        snapshot.put("visibleRule", copySnapshotMap(formFieldDef.getVisibleRule()));
        snapshot.put("linkageRule", copySnapshotMap(formFieldDef.getLinkageRule()));
        snapshot.put("componentProps", copySnapshotMap(formFieldDef.getComponentProps()));
        snapshot.put("sortNo", formFieldDef.getSortNo());
        return snapshot;
    }

}
