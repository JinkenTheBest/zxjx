package cn.iocoder.yudao.module.project.service.print;

import cn.iocoder.yudao.module.project.controller.admin.print.vo.ProjectPrintPreviewRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.print.ProjectPrintTemplateDO;
import cn.iocoder.yudao.module.project.dal.mysql.print.ProjectPrintTemplateMapper;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRINT_TEMPLATE_FIELD_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRINT_TEMPLATE_NOT_EXISTS;

@Service
@Validated
public class ProjectPrintRenderServiceImpl implements ProjectPrintRenderService {

    private static final String FIELD_CODES_KEY = "fieldCodes";
    private static final String LABELS_KEY = "labels";

    @Resource
    private ProjectPrintTemplateMapper projectPrintTemplateMapper;
    @Resource
    private ProjectPrintFieldService projectPrintFieldService;

    @Override
    public ProjectPrintPreviewRespVO preview(String objectCode, Long bizId) {
        ProjectPrintTemplateDO template = projectPrintTemplateMapper.selectActiveByObjectCode(objectCode);
        if (template == null) {
            throw exception(PRINT_TEMPLATE_NOT_EXISTS);
        }
        List<String> fieldCodes = getFieldCodes(template.getFieldConfig());
        Map<String, Object> fields = projectPrintFieldService.resolveFields(objectCode, bizId, fieldCodes);
        Map<String, String> labels = getLabels(template.getFieldConfig(), fieldCodes);

        ProjectPrintPreviewRespVO preview = new ProjectPrintPreviewRespVO();
        preview.setTemplateId(template.getId());
        preview.setTemplateCode(template.getTemplateCode());
        preview.setDocumentType(template.getDocumentType());
        preview.setVersion(template.getVersion());
        preview.setObjectCode(template.getObjectCode());
        preview.setBizId(bizId);
        preview.setFields(fields);
        preview.setLabels(labels);
        return preview;
    }

    private List<String> getFieldCodes(Map<String, Object> fieldConfig) {
        if (fieldConfig == null || !(fieldConfig.get(FIELD_CODES_KEY) instanceof List)) {
            throw exception(PRINT_TEMPLATE_FIELD_INVALID);
        }
        List<?> configuredFields = (List<?>) fieldConfig.get(FIELD_CODES_KEY);
        List<String> fieldCodes = new ArrayList<>(configuredFields.size());
        for (Object configuredField : configuredFields) {
            if (!(configuredField instanceof String)) {
                throw exception(PRINT_TEMPLATE_FIELD_INVALID);
            }
            fieldCodes.add((String) configuredField);
        }
        return fieldCodes;
    }

    private Map<String, String> getLabels(Map<String, Object> fieldConfig, List<String> fieldCodes) {
        Object configuredLabels = fieldConfig.get(LABELS_KEY);
        if (!(configuredLabels instanceof Map)) {
            throw exception(PRINT_TEMPLATE_FIELD_INVALID);
        }
        Map<?, ?> labelConfig = (Map<?, ?>) configuredLabels;
        Map<String, String> labels = new LinkedHashMap<>();
        for (String fieldCode : fieldCodes) {
            Object label = labelConfig.get(fieldCode);
            if (!(label instanceof String) || ((String) label).trim().isEmpty()) {
                throw exception(PRINT_TEMPLATE_FIELD_INVALID);
            }
            labels.put(fieldCode, (String) label);
        }
        return labels;
    }

}
