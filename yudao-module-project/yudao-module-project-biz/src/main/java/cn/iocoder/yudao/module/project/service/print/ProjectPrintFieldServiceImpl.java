package cn.iocoder.yudao.module.project.service.print;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFieldDefMapper;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintFieldData;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintObjectAdapter;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRINT_OBJECT_NOT_SUPPORTED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRINT_RECORD_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRINT_TEMPLATE_FIELD_INVALID;

@Service
@Validated
public class ProjectPrintFieldServiceImpl implements ProjectPrintFieldService {

    private static final String CUSTOM_FIELD_PREFIX = "custom.";

    private final Map<String, ProjectPrintObjectAdapter> adapterRegistry;
    private final ProjectFieldDefMapper projectFieldDefMapper;

    public ProjectPrintFieldServiceImpl(List<ProjectPrintObjectAdapter> adapters,
            ProjectFieldDefMapper projectFieldDefMapper) {
        this.adapterRegistry = registerAdapters(adapters);
        this.projectFieldDefMapper = projectFieldDefMapper;
    }

    @Override
    public void validateFields(String objectCode, List<String> fieldCodes) {
        ProjectPrintObjectAdapter adapter = getAdapter(objectCode);
        if (fieldCodes == null) {
            throw exception(PRINT_TEMPLATE_FIELD_INVALID);
        }
        for (String fieldCode : fieldCodes) {
            validateField(objectCode, adapter, fieldCode);
        }
    }

    @Override
    public Map<String, Object> resolveFields(String objectCode, Long bizId, List<String> fieldCodes) {
        ProjectPrintObjectAdapter adapter = getAdapter(objectCode);
        validateFields(objectCode, fieldCodes);
        ProjectPrintFieldData fieldData = adapter.loadFieldData(bizId);
        if (fieldData == null) {
            throw exception(PRINT_RECORD_NOT_EXISTS);
        }
        Map<String, Object> resolvedFields = new LinkedHashMap<>();
        for (String fieldCode : fieldCodes) {
            if (isCustomField(fieldCode)) {
                resolvedFields.put(fieldCode, getValue(fieldData.getCustomFields(),
                        fieldCode.substring(CUSTOM_FIELD_PREFIX.length())));
            } else {
                resolvedFields.put(fieldCode, getValue(fieldData.getFixedFields(), fieldCode));
            }
        }
        return resolvedFields;
    }

    private Map<String, ProjectPrintObjectAdapter> registerAdapters(List<ProjectPrintObjectAdapter> adapters) {
        Map<String, ProjectPrintObjectAdapter> registry = new LinkedHashMap<>();
        for (ProjectPrintObjectAdapter adapter : adapters) {
            ProjectPrintObjectAdapter existing = registry.put(adapter.getObjectCode(), adapter);
            if (existing != null) {
                throw new IllegalStateException("Duplicate print object adapter: " + adapter.getObjectCode());
            }
        }
        return registry;
    }

    private ProjectPrintObjectAdapter getAdapter(String objectCode) {
        ProjectPrintObjectAdapter adapter = adapterRegistry.get(objectCode);
        if (adapter == null) {
            throw exception(PRINT_OBJECT_NOT_SUPPORTED);
        }
        return adapter;
    }

    private void validateField(String objectCode, ProjectPrintObjectAdapter adapter, String fieldCode) {
        if (isCustomField(fieldCode)) {
            String customFieldCode = fieldCode.substring(CUSTOM_FIELD_PREFIX.length());
            ProjectFieldDefDO fieldDef = projectFieldDefMapper
                    .selectByObjectCodeAndFieldCode(objectCode, customFieldCode);
            if (fieldDef == null || !CommonStatusEnum.isEnable(fieldDef.getStatus())) {
                throw exception(PRINT_TEMPLATE_FIELD_INVALID);
            }
            return;
        }
        if (fieldCode == null || !adapter.getFixedFieldCodes().contains(fieldCode)) {
            throw exception(PRINT_TEMPLATE_FIELD_INVALID);
        }
    }

    private boolean isCustomField(String fieldCode) {
        return fieldCode != null && fieldCode.startsWith(CUSTOM_FIELD_PREFIX)
                && fieldCode.length() > CUSTOM_FIELD_PREFIX.length();
    }

    private Object getValue(Map<String, Object> values, String fieldCode) {
        return values == null ? null : values.get(fieldCode);
    }

}
