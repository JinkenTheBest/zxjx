package cn.iocoder.yudao.module.project.service.config;

import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFieldDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper;
import cn.iocoder.yudao.module.project.service.contract.ProjectContractFinancialFieldPolicy;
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
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FIELD_DEF_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FIELD_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OBJECT_DEF_NOT_EXISTS;

@Service
@Validated
public class ProjectFieldDefServiceImpl implements ProjectFieldDefService {

    private static final int REASON_MAX_LENGTH = 500;

    @Resource
    private ProjectFieldDefMapper projectFieldDefMapper;
    @Resource
    private ProjectObjectDefMapper projectObjectDefMapper;
    @Resource
    private ProjectOperationLogService projectOperationLogService;
    @Resource
    private ProjectContractFinancialFieldPolicy projectContractFinancialFieldPolicy;

    @Override
    public Long createFieldDef(ProjectFieldDefSaveReqVO createReqVO) {
        projectContractFinancialFieldPolicy.validateFieldDefinition(createReqVO.getObjectCode(),
                createReqVO.getFieldCode(), createReqVO.getPhysicalColumn());
        validateObjectExists(createReqVO.getObjectCode());
        validateFieldCodeUnique(null, createReqVO.getObjectCode(), createReqVO.getFieldCode());
        ProjectFieldDefDO fieldDef = BeanUtils.toBean(createReqVO, ProjectFieldDefDO.class);
        applyDefaults(fieldDef);
        projectFieldDefMapper.insert(fieldDef);
        return fieldDef.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateFieldDef(ProjectFieldDefSaveReqVO updateReqVO) {
        projectContractFinancialFieldPolicy.validateFieldDefinition(updateReqVO.getObjectCode(),
                updateReqVO.getFieldCode(), updateReqVO.getPhysicalColumn());
        validateFieldDefExists(updateReqVO.getId());
        validateObjectExists(updateReqVO.getObjectCode());
        validateFieldCodeUnique(updateReqVO.getId(), updateReqVO.getObjectCode(), updateReqVO.getFieldCode());
        ProjectFieldDefDO updateObj = BeanUtils.toBean(updateReqVO, ProjectFieldDefDO.class);
        applyDefaults(updateObj);
        int updatedRows = projectFieldDefMapper.updateById(updateObj);
        if (updatedRows != 1) {
            throw persistenceWriteFailure("updateFieldDef", updatedRows);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteFieldDef(Long id, Long operatorUserId, String reason) {
        validateOperatorUserId(operatorUserId);
        String normalizedReason = normalizeRequiredReason(reason);
        ProjectFieldDefDO fieldDef = validateFieldDefExistsForUpdate(id);
        Map<String, Object> beforeSnapshot = buildSnapshot(fieldDef);
        int deletedRows = projectFieldDefMapper.deleteById(id);
        if (deletedRows != 1) {
            throw persistenceWriteFailure("deleteFieldDef", deletedRows);
        }
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode("project_field_def")
                .bizId(id)
                .actionType("field_def_delete")
                .actionName("删除字段定义")
                .reason(normalizedReason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(Collections.singletonMap("deleted", true))
                .build());
    }

    @Override
    public ProjectFieldDefDO getFieldDef(Long id) {
        return validateFieldDefExists(id);
    }

    @Override
    public PageResult<ProjectFieldDefDO> getFieldDefPage(ProjectFieldDefPageReqVO pageReqVO) {
        return projectFieldDefMapper.selectPage(pageReqVO);
    }

    private ProjectFieldDefDO validateFieldDefExists(Long id) {
        ProjectFieldDefDO fieldDef = projectFieldDefMapper.selectById(id);
        if (fieldDef == null) {
            throw exception(FIELD_DEF_NOT_EXISTS);
        }
        return fieldDef;
    }

    private ProjectFieldDefDO validateFieldDefExistsForUpdate(Long id) {
        ProjectFieldDefDO fieldDef = projectFieldDefMapper.selectByIdForUpdate(id);
        if (fieldDef == null) {
            throw exception(FIELD_DEF_NOT_EXISTS);
        }
        return fieldDef;
    }

    private void validateObjectExists(String objectCode) {
        if (projectObjectDefMapper.selectByObjectCode(objectCode) == null) {
            throw exception(OBJECT_DEF_NOT_EXISTS);
        }
    }

    private void validateFieldCodeUnique(Long id, String objectCode, String fieldCode) {
        ProjectFieldDefDO existing = projectFieldDefMapper.selectByObjectCodeAndFieldCode(objectCode, fieldCode);
        if (existing == null) {
            return;
        }
        if (id == null || ObjectUtil.notEqual(existing.getId(), id)) {
            throw exception(FIELD_DEF_CODE_DUPLICATE);
        }
    }

    private void applyDefaults(ProjectFieldDefDO fieldDef) {
        if (fieldDef.getCoreFlag() == null) {
            fieldDef.setCoreFlag(false);
        }
        if (fieldDef.getDataSourceType() == null) {
            fieldDef.setDataSourceType(0);
        }
        if (fieldDef.getRequired() == null) {
            fieldDef.setRequired(false);
        }
        if (fieldDef.getUniqueFlag() == null) {
            fieldDef.setUniqueFlag(false);
        }
        if (fieldDef.getReadonlyFlag() == null) {
            fieldDef.setReadonlyFlag(false);
        }
        if (fieldDef.getSearchable() == null) {
            fieldDef.setSearchable(false);
        }
        if (fieldDef.getSortable() == null) {
            fieldDef.setSortable(false);
        }
        if (fieldDef.getGroupable() == null) {
            fieldDef.setGroupable(false);
        }
        if (fieldDef.getExportable() == null) {
            fieldDef.setExportable(true);
        }
        if (fieldDef.getSortNo() == null) {
            fieldDef.setSortNo(0);
        }
        if (fieldDef.getStatus() == null) {
            fieldDef.setStatus(0);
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

    private Map<String, Object> buildSnapshot(ProjectFieldDefDO fieldDef) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", fieldDef.getId());
        snapshot.put("objectCode", fieldDef.getObjectCode());
        snapshot.put("fieldCode", fieldDef.getFieldCode());
        snapshot.put("fieldName", fieldDef.getFieldName());
        snapshot.put("fieldType", fieldDef.getFieldType());
        snapshot.put("coreFlag", fieldDef.getCoreFlag());
        snapshot.put("physicalColumn", fieldDef.getPhysicalColumn());
        snapshot.put("dataSourceType", fieldDef.getDataSourceType());
        snapshot.put("dataSourceConfig", copySnapshotMap(fieldDef.getDataSourceConfig()));
        snapshot.put("defaultValue", fieldDef.getDefaultValue());
        snapshot.put("required", fieldDef.getRequired());
        snapshot.put("uniqueFlag", fieldDef.getUniqueFlag());
        snapshot.put("readonlyFlag", fieldDef.getReadonlyFlag());
        snapshot.put("searchable", fieldDef.getSearchable());
        snapshot.put("sortable", fieldDef.getSortable());
        snapshot.put("groupable", fieldDef.getGroupable());
        snapshot.put("exportable", fieldDef.getExportable());
        snapshot.put("formulaExpr", fieldDef.getFormulaExpr());
        snapshot.put("validateRule", copySnapshotMap(fieldDef.getValidateRule()));
        snapshot.put("extraConfig", copySnapshotMap(fieldDef.getExtraConfig()));
        snapshot.put("sortNo", fieldDef.getSortNo());
        snapshot.put("status", fieldDef.getStatus());
        return snapshot;
    }

}
