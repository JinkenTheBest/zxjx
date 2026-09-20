package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormGroupDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormGroupDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormGroupDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFormDefMapper;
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
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FORM_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FORM_GROUP_DEF_NOT_EXISTS;

@Service
@Validated
public class ProjectFormGroupDefServiceImpl implements ProjectFormGroupDefService {

    private static final int REASON_MAX_LENGTH = 500;

    @Resource
    private ProjectFormGroupDefMapper projectFormGroupDefMapper;
    @Resource
    private ProjectFormDefMapper projectFormDefMapper;
    @Resource
    private ProjectOperationLogService projectOperationLogService;

    @Override
    public Long createFormGroupDef(ProjectFormGroupDefSaveReqVO createReqVO) {
        validateFormDefExists(createReqVO.getFormId());
        ProjectFormGroupDefDO formGroupDef = BeanUtils.toBean(createReqVO, ProjectFormGroupDefDO.class);
        applyDefaults(formGroupDef);
        projectFormGroupDefMapper.insert(formGroupDef);
        return formGroupDef.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateFormGroupDef(ProjectFormGroupDefSaveReqVO updateReqVO) {
        validateFormGroupDefExists(updateReqVO.getId());
        validateFormDefExists(updateReqVO.getFormId());
        ProjectFormGroupDefDO updateObj = BeanUtils.toBean(updateReqVO, ProjectFormGroupDefDO.class);
        applyDefaults(updateObj);
        int updatedRows = projectFormGroupDefMapper.updateById(updateObj);
        if (updatedRows != 1) {
            throw persistenceWriteFailure("updateFormGroupDef", updatedRows);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteFormGroupDef(Long id, Long operatorUserId, String reason) {
        validateOperatorUserId(operatorUserId);
        String normalizedReason = normalizeRequiredReason(reason);
        ProjectFormGroupDefDO formGroupDef = validateFormGroupDefExistsForUpdate(id);
        Map<String, Object> beforeSnapshot = buildSnapshot(formGroupDef);
        int deletedRows = projectFormGroupDefMapper.deleteById(id);
        if (deletedRows != 1) {
            throw persistenceWriteFailure("deleteFormGroupDef", deletedRows);
        }
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode("project_form_group_def")
                .bizId(id)
                .actionType("form_group_def_delete")
                .actionName("删除表单分组定义")
                .reason(normalizedReason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(Collections.singletonMap("deleted", true))
                .build());
    }

    @Override
    public ProjectFormGroupDefDO getFormGroupDef(Long id) {
        return validateFormGroupDefExists(id);
    }

    @Override
    public PageResult<ProjectFormGroupDefDO> getFormGroupDefPage(ProjectFormGroupDefPageReqVO pageReqVO) {
        return projectFormGroupDefMapper.selectPage(pageReqVO);
    }

    private ProjectFormGroupDefDO validateFormGroupDefExists(Long id) {
        ProjectFormGroupDefDO formGroupDef = projectFormGroupDefMapper.selectById(id);
        if (formGroupDef == null) {
            throw exception(FORM_GROUP_DEF_NOT_EXISTS);
        }
        return formGroupDef;
    }

    private ProjectFormGroupDefDO validateFormGroupDefExistsForUpdate(Long id) {
        ProjectFormGroupDefDO formGroupDef = projectFormGroupDefMapper.selectByIdForUpdate(id);
        if (formGroupDef == null) {
            throw exception(FORM_GROUP_DEF_NOT_EXISTS);
        }
        return formGroupDef;
    }

    private void validateFormDefExists(Long formId) {
        if (projectFormDefMapper.selectById(formId) == null) {
            throw exception(FORM_DEF_NOT_EXISTS);
        }
    }

    private void applyDefaults(ProjectFormGroupDefDO formGroupDef) {
        if (formGroupDef.getCollapsible() == null) {
            formGroupDef.setCollapsible(true);
        }
        if (formGroupDef.getDefaultExpand() == null) {
            formGroupDef.setDefaultExpand(true);
        }
        if (formGroupDef.getSortNo() == null) {
            formGroupDef.setSortNo(0);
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

    private Map<String, Object> buildSnapshot(ProjectFormGroupDefDO formGroupDef) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", formGroupDef.getId());
        snapshot.put("formId", formGroupDef.getFormId());
        snapshot.put("groupCode", formGroupDef.getGroupCode());
        snapshot.put("groupName", formGroupDef.getGroupName());
        snapshot.put("icon", formGroupDef.getIcon());
        snapshot.put("collapsible", formGroupDef.getCollapsible());
        snapshot.put("defaultExpand", formGroupDef.getDefaultExpand());
        snapshot.put("visibleRule", copySnapshotMap(formGroupDef.getVisibleRule()));
        snapshot.put("sortNo", formGroupDef.getSortNo());
        return snapshot;
    }

}
