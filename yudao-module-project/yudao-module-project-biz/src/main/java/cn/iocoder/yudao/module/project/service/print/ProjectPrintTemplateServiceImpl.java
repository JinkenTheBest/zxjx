package cn.iocoder.yudao.module.project.service.print;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.print.vo.ProjectPrintTemplatePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.print.vo.ProjectPrintTemplateSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.print.ProjectPrintTemplateDO;
import cn.iocoder.yudao.module.project.dal.mysql.print.ProjectPrintTemplateMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRINT_TEMPLATE_NOT_EXISTS;

@Service
@Validated
public class ProjectPrintTemplateServiceImpl implements ProjectPrintTemplateService {

    private static final String FIELD_CODES_KEY = "fieldCodes";
    private static final String FIELD_LABELS_KEY = "labels";
    private static final int REMARK_MAX_LENGTH = 500;

    @Resource
    private ProjectPrintTemplateMapper projectPrintTemplateMapper;
    @Resource
    private ProjectPrintFieldService projectPrintFieldService;
    @Resource
    private ProjectOperationLogService projectOperationLogService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createTemplate(ProjectPrintTemplateSaveReqVO reqVO) {
        List<String> fieldCodes = getFieldCodes(reqVO);
        projectPrintFieldService.validateFields(reqVO.getObjectCode(), fieldCodes);
        ProjectPrintTemplateDO template = buildTemplate(reqVO, reqVO.getObjectCode(), reqVO.getTemplateCode(),
                nextVersion(reqVO.getObjectCode(), reqVO.getTemplateCode()), fieldCodes);
        projectPrintTemplateMapper.insert(template);
        return template.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateTemplate(ProjectPrintTemplateSaveReqVO reqVO) {
        ProjectPrintTemplateDO existing = projectPrintTemplateMapper.selectByIdForUpdate(reqVO.getId());
        if (existing == null) {
            throw exception(PRINT_TEMPLATE_NOT_EXISTS);
        }
        List<String> fieldCodes = getFieldCodes(reqVO);
        projectPrintFieldService.validateFields(existing.getObjectCode(), fieldCodes);
        ProjectPrintTemplateDO template = buildTemplate(reqVO, existing.getObjectCode(), existing.getTemplateCode(),
                nextVersion(existing.getObjectCode(), existing.getTemplateCode()), fieldCodes);
        projectPrintTemplateMapper.insert(template);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void enableVersion(Long id, Long operatorUserId, String remark) {
        validateOperatorUserId(operatorUserId);
        String normalizedRemark = normalizeOptionalRemark(remark);
        ProjectPrintTemplateDO snapshot = projectPrintTemplateMapper.selectById(id);
        if (snapshot == null) {
            throw exception(PRINT_TEMPLATE_NOT_EXISTS);
        }
        List<ProjectPrintTemplateDO> lockedTemplates =
                projectPrintTemplateMapper.selectListByObjectCodeForUpdate(snapshot.getObjectCode());
        ProjectPrintTemplateDO target = lockedTemplates.stream()
                .filter(template -> id.equals(template.getId()))
                .findFirst()
                .orElseThrow(() -> exception(PRINT_TEMPLATE_NOT_EXISTS));
        List<ProjectPrintTemplateDO> activeTemplates = lockedTemplates.stream()
                .filter(template -> Boolean.TRUE.equals(template.getActiveFlag()))
                .collect(Collectors.toList());
        if (activeTemplates.size() > 1) {
            throw new IllegalStateException("Invalid print template active version count: objectCode="
                    + target.getObjectCode() + ", actual=" + activeTemplates.size() + ", expectedAtMost=1");
        }
        ProjectPrintTemplateDO previousActive = activeTemplates.isEmpty() ? null : activeTemplates.get(0);
        Map<String, Object> beforeSnapshot = buildVersionSnapshot(target, previousActive,
                Boolean.TRUE.equals(target.getActiveFlag()));
        int deactivatedRows = projectPrintTemplateMapper.deactivateByObjectCode(target.getObjectCode());
        int expectedDeactivatedRows = previousActive == null ? 0 : 1;
        if (deactivatedRows != expectedDeactivatedRows) {
            throw persistenceWriteFailure("deactivate print template versions", deactivatedRows,
                    expectedDeactivatedRows);
        }
        int activatedRows = projectPrintTemplateMapper.updateActiveFlag(id, true);
        if (activatedRows != 1) {
            throw persistenceWriteFailure("activate print template version", activatedRows, 1);
        }
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode("project_print_template")
                .bizId(id)
                .actionType("print_template_enable")
                .actionName("启用打印模板版本")
                .remark(normalizedRemark)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(buildVersionSnapshot(target, target, true))
                .build());
    }

    @Override
    public ProjectPrintTemplateDO getTemplate(Long id) {
        ProjectPrintTemplateDO template = projectPrintTemplateMapper.selectById(id);
        if (template == null) {
            throw exception(PRINT_TEMPLATE_NOT_EXISTS);
        }
        return template;
    }

    @Override
    public PageResult<ProjectPrintTemplateDO> getTemplatePage(ProjectPrintTemplatePageReqVO reqVO) {
        return projectPrintTemplateMapper.selectPage(reqVO);
    }

    private int nextVersion(String objectCode, String templateCode) {
        Integer maxVersion = projectPrintTemplateMapper.selectMaxVersion(objectCode, templateCode);
        return maxVersion == null ? 1 : maxVersion + 1;
    }

    private ProjectPrintTemplateDO buildTemplate(ProjectPrintTemplateSaveReqVO reqVO, String objectCode,
            String templateCode, int version, List<String> fieldCodes) {
        return ProjectPrintTemplateDO.builder()
                .objectCode(objectCode)
                .templateCode(templateCode)
                .templateName(reqVO.getTemplateName())
                .documentType(reqVO.getDocumentType())
                .version(version)
                .activeFlag(false)
                .contentConfig(reqVO.getContentConfig())
                .fieldConfig(buildFieldConfig(reqVO, fieldCodes))
                .remark(reqVO.getRemark())
                .build();
    }

    private List<String> getFieldCodes(ProjectPrintTemplateSaveReqVO reqVO) {
        return reqVO.getFields().stream()
                .map(ProjectPrintTemplateSaveReqVO.Field::getFieldCode)
                .collect(Collectors.toList());
    }

    private Map<String, Object> buildFieldConfig(ProjectPrintTemplateSaveReqVO reqVO, List<String> fieldCodes) {
        Map<String, String> labels = new LinkedHashMap<>();
        reqVO.getFields().forEach(field -> labels.put(field.getFieldCode(), field.getLabel()));
        Map<String, Object> fieldConfig = new LinkedHashMap<>();
        fieldConfig.put(FIELD_CODES_KEY, fieldCodes);
        fieldConfig.put(FIELD_LABELS_KEY, labels);
        return fieldConfig;
    }

    private Map<String, Object> buildVersionSnapshot(ProjectPrintTemplateDO target,
            ProjectPrintTemplateDO activeTemplate, boolean targetActive) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("objectCode", target.getObjectCode());
        snapshot.put("templateCode", target.getTemplateCode());
        snapshot.put("activeTemplateId", activeTemplate == null ? null : activeTemplate.getId());
        snapshot.put("activeVersion", activeTemplate == null ? null : activeTemplate.getVersion());
        snapshot.put("targetTemplateId", target.getId());
        snapshot.put("targetVersion", target.getVersion());
        snapshot.put("targetActive", targetActive);
        return snapshot;
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId must not be null");
        }
    }

    private String normalizeOptionalRemark(String remark) {
        String normalizedRemark = trimUnicodeWhitespace(remark);
        if (normalizedRemark != null
                && normalizedRemark.codePointCount(0, normalizedRemark.length()) > REMARK_MAX_LENGTH) {
            throw new IllegalArgumentException("remark cannot exceed 500 characters");
        }
        return normalizedRemark;
    }

    private IllegalStateException persistenceWriteFailure(String operation, int actualRows, int expectedRows) {
        return new IllegalStateException("Persistence write failed: operation=" + operation
                + ", actualRows=" + actualRows + ", expectedRows=" + expectedRows);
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

}
