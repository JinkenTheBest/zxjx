package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectCustomIndexDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectCustomIndexMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFieldDefMapper;
import cn.iocoder.yudao.module.project.service.contract.ProjectContractFinancialFieldPolicy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Validated
public class ProjectCustomIndexServiceImpl implements ProjectCustomIndexService {

    @Resource
    private ProjectCustomIndexMapper projectCustomIndexMapper;
    @Resource
    private ProjectFieldDefMapper projectFieldDefMapper;
    @Resource
    private ProjectContractFinancialFieldPolicy projectContractFinancialFieldPolicy;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refreshIndex(String objectCode, Long dataId, Map<String, Object> customData) {
        validateKey(objectCode, dataId);
        projectContractFinancialFieldPolicy.validateCustomData(objectCode, customData);
        List<ProjectCustomIndexDO> indexList = buildIndexList(objectCode, dataId, customData);
        projectCustomIndexMapper.deleteByObjectCodeAndDataId(objectCode, dataId);
        if (!indexList.isEmpty()) {
            projectCustomIndexMapper.insertBatch(indexList);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteIndex(String objectCode, Long dataId) {
        validateKey(objectCode, dataId);
        projectCustomIndexMapper.deleteByObjectCodeAndDataId(objectCode, dataId);
    }

    private List<ProjectCustomIndexDO> buildIndexList(String objectCode, Long dataId,
            Map<String, Object> customData) {
        List<ProjectCustomIndexDO> indexList = new ArrayList<>();
        if (customData == null || customData.isEmpty()) {
            return indexList;
        }
        Map<String, ProjectFieldDefDO> fieldDefMap = buildFieldDefMap(projectFieldDefMapper
                .selectListByObjectCode(objectCode));
        for (Map.Entry<String, Object> entry : customData.entrySet()) {
            ProjectFieldDefDO fieldDef = fieldDefMap.get(entry.getKey());
            if (fieldDef == null || !isIndexable(fieldDef)) {
                continue;
            }
            ProjectCustomIndexDO index = buildIndex(objectCode, dataId, fieldDef, entry.getValue());
            if (index != null) {
                indexList.add(index);
            }
        }
        return indexList;
    }

    private Map<String, ProjectFieldDefDO> buildFieldDefMap(List<ProjectFieldDefDO> fieldDefs) {
        Map<String, ProjectFieldDefDO> fieldDefMap = new LinkedHashMap<>();
        if (fieldDefs == null || fieldDefs.isEmpty()) {
            return fieldDefMap;
        }
        for (ProjectFieldDefDO fieldDef : fieldDefs) {
            if (fieldDef.getFieldCode() != null && isEnabled(fieldDef)) {
                fieldDefMap.put(fieldDef.getFieldCode(), fieldDef);
            }
        }
        return fieldDefMap;
    }

    private ProjectCustomIndexDO buildIndex(String objectCode, Long dataId, ProjectFieldDefDO fieldDef,
            Object value) {
        if (value == null) {
            return null;
        }
        String textValue = value instanceof String ? ((String) value).trim() : null;
        if (textValue != null && textValue.isEmpty()) {
            return null;
        }
        ProjectCustomIndexDO index = ProjectCustomIndexDO.builder()
                .objectCode(objectCode)
                .dataId(dataId)
                .fieldCode(fieldDef.getFieldCode())
                .build();
        String fieldType = fieldDef.getFieldType() == null ? "" : fieldDef.getFieldType().toLowerCase();
        if (isNumberField(fieldType)) {
            index.setFieldValueNumber(toBigDecimal(objectCode, fieldDef.getFieldCode(), value));
        } else if (isDateTimeField(fieldType)) {
            index.setFieldValueDatetime(toLocalDateTime(objectCode, fieldDef.getFieldCode(), value));
        } else if (isDateField(fieldType)) {
            index.setFieldValueDate(toLocalDate(objectCode, fieldDef.getFieldCode(), value));
        } else {
            index.setFieldValueText(String.valueOf(value));
        }
        return index;
    }

    private boolean isIndexable(ProjectFieldDefDO fieldDef) {
        return Boolean.TRUE.equals(fieldDef.getSearchable())
                || Boolean.TRUE.equals(fieldDef.getSortable())
                || Boolean.TRUE.equals(fieldDef.getGroupable());
    }

    private boolean isEnabled(ProjectFieldDefDO fieldDef) {
        return fieldDef.getStatus() == null || fieldDef.getStatus() == 0;
    }

    private boolean isNumberField(String fieldType) {
        return "decimal".equals(fieldType) || "number".equals(fieldType) || "money".equals(fieldType)
                || "percent".equals(fieldType) || "int".equals(fieldType) || "integer".equals(fieldType)
                || "long".equals(fieldType);
    }

    private boolean isDateField(String fieldType) {
        return "date".equals(fieldType);
    }

    private boolean isDateTimeField(String fieldType) {
        return "datetime".equals(fieldType) || "date_time".equals(fieldType);
    }

    private BigDecimal toBigDecimal(String objectCode, String fieldCode, Object value) {
        if (value instanceof BigDecimal) {
            return (BigDecimal) value;
        }
        if (value instanceof Number || value instanceof String) {
            try {
                return new BigDecimal(String.valueOf(value).trim());
            } catch (NumberFormatException ex) {
                throw invalidValue(objectCode, fieldCode, value, ex);
            }
        }
        throw invalidValue(objectCode, fieldCode, value, null);
    }

    private LocalDate toLocalDate(String objectCode, String fieldCode, Object value) {
        if (value instanceof LocalDate) {
            return (LocalDate) value;
        }
        if (value instanceof LocalDateTime) {
            return ((LocalDateTime) value).toLocalDate();
        }
        if (value instanceof String) {
            try {
                return LocalDate.parse(((String) value).trim());
            } catch (DateTimeParseException ex) {
                throw invalidValue(objectCode, fieldCode, value, ex);
            }
        }
        throw invalidValue(objectCode, fieldCode, value, null);
    }

    private LocalDateTime toLocalDateTime(String objectCode, String fieldCode, Object value) {
        if (value instanceof LocalDateTime) {
            return (LocalDateTime) value;
        }
        if (value instanceof LocalDate) {
            return ((LocalDate) value).atStartOfDay();
        }
        if (value instanceof String) {
            String text = ((String) value).trim();
            try {
                if (text.length() == 10) {
                    return LocalDate.parse(text).atStartOfDay();
                }
                return LocalDateTime.parse(text.replace(' ', 'T'));
            } catch (DateTimeParseException ex) {
                throw invalidValue(objectCode, fieldCode, value, ex);
            }
        }
        throw invalidValue(objectCode, fieldCode, value, null);
    }

    private IllegalArgumentException invalidValue(String objectCode, String fieldCode, Object value, Exception cause) {
        return new IllegalArgumentException("Invalid custom index value, objectCode=" + objectCode
                + ", fieldCode=" + fieldCode + ", value=" + value, cause);
    }

    private void validateKey(String objectCode, Long dataId) {
        if (objectCode == null || objectCode.trim().isEmpty()) {
            throw new IllegalArgumentException("objectCode cannot be blank");
        }
        if (dataId == null) {
            throw new IllegalArgumentException("dataId cannot be null");
        }
    }

}
