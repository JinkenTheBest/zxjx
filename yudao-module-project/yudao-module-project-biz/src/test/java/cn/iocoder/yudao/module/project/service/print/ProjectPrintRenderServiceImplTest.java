package cn.iocoder.yudao.module.project.service.print;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.print.vo.ProjectPrintPreviewRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.print.ProjectPrintTemplateDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFieldDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.print.ProjectPrintTemplateMapper;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintFieldData;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintObjectAdapter;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRINT_OBJECT_NOT_SUPPORTED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRINT_RECORD_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRINT_TEMPLATE_FIELD_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRINT_TEMPLATE_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class ProjectPrintRenderServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectPrintRenderServiceImpl projectPrintRenderService;

    @Mock
    private ProjectPrintTemplateMapper projectPrintTemplateMapper;
    @Mock
    private ProjectPrintFieldService projectPrintFieldService;

    @Test
    void testPreview_resolvesOnlyConfiguredFixedAndCustomFields() {
        ProjectPrintTemplateDO template = activeTemplate();
        when(projectPrintTemplateMapper.selectActiveByObjectCode(eq("project"))).thenReturn(template);
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("projectNo", "XM-2026-001");
        values.put("custom.serialNo", "SN-001");
        when(projectPrintFieldService.resolveFields(eq("project"), eq(200L),
                eq(Arrays.asList("projectNo", "custom.serialNo")))).thenReturn(values);

        ProjectPrintPreviewRespVO preview = projectPrintRenderService.preview("project", 200L);

        assertEquals(100L, preview.getTemplateId());
        assertEquals("project-contact", preview.getTemplateCode());
        assertEquals(3, preview.getVersion());
        assertEquals("project", preview.getObjectCode());
        assertEquals(200L, preview.getBizId());
        assertEquals("XM-2026-001", preview.getFields().get("projectNo"));
        assertEquals("SN-001", preview.getFields().get("custom.serialNo"));
        assertEquals(2, preview.getFields().size());
        assertEquals("项目编号", preview.getLabels().get("projectNo"));
        assertEquals("自定义序列号", preview.getLabels().get("custom.serialNo"));
    }

    @Test
    void testPreview_rejectsUnsupportedBusinessObject() {
        when(projectPrintTemplateMapper.selectActiveByObjectCode(eq("unknown")))
                .thenReturn(ProjectPrintTemplateDO.builder()
                        .id(100L).objectCode("unknown").activeFlag(true).fieldConfig(fieldConfig()).build());
        when(projectPrintFieldService.resolveFields(eq("unknown"), eq(200L),
                eq(Arrays.asList("projectNo", "custom.serialNo"))))
                .thenThrow(cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil
                        .exception(PRINT_OBJECT_NOT_SUPPORTED));

        assertServiceException(() -> projectPrintRenderService.preview("unknown", 200L),
                PRINT_OBJECT_NOT_SUPPORTED);
    }

    @Test
    void testPreview_rejectsMissingBusinessRecord() {
        when(projectPrintTemplateMapper.selectActiveByObjectCode(eq("project"))).thenReturn(activeTemplate());
        when(projectPrintFieldService.resolveFields(eq("project"), eq(404L),
                eq(Arrays.asList("projectNo", "custom.serialNo"))))
                .thenThrow(cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil
                        .exception(PRINT_RECORD_NOT_EXISTS));

        assertServiceException(() -> projectPrintRenderService.preview("project", 404L),
                PRINT_RECORD_NOT_EXISTS);
    }

    @Test
    void testPreview_rejectsMissingActiveTemplate() {
        when(projectPrintTemplateMapper.selectActiveByObjectCode(eq("project"))).thenReturn(null);

        assertServiceException(() -> projectPrintRenderService.preview("project", 200L),
                PRINT_TEMPLATE_NOT_EXISTS);
    }

    private ProjectPrintTemplateDO activeTemplate() {
        return ProjectPrintTemplateDO.builder()
                .id(100L)
                .objectCode("project")
                .templateCode("project-contact")
                .documentType("contact_sheet")
                .version(3)
                .activeFlag(true)
                .fieldConfig(fieldConfig())
                .build();
    }

    private Map<String, Object> fieldConfig() {
        Map<String, Object> fieldConfig = new LinkedHashMap<>();
        fieldConfig.put("fieldCodes", Arrays.asList("projectNo", "custom.serialNo"));
        Map<String, String> labels = new LinkedHashMap<>();
        labels.put("projectNo", "项目编号");
        labels.put("custom.serialNo", "自定义序列号");
        fieldConfig.put("labels", labels);
        return fieldConfig;
    }

}

class ProjectPrintFieldServiceImplTest extends BaseMockitoUnitTest {

    @Mock
    private ProjectPrintObjectAdapter projectAdapter;
    @Mock
    private ProjectFieldDefMapper projectFieldDefMapper;

    @Test
    void testResolveFields_returnsOnlyRequestedWhitelistedFields() {
        when(projectAdapter.getObjectCode()).thenReturn("project");
        when(projectAdapter.getFixedFieldCodes()).thenReturn(Collections.singleton("projectNo"));
        when(projectFieldDefMapper.selectByObjectCodeAndFieldCode("project", "serialNo"))
                .thenReturn(ProjectFieldDefDO.builder().fieldCode("serialNo").status(0).build());
        Map<String, Object> fixedFields = Collections.singletonMap("projectNo", "XM-2026-001");
        Map<String, Object> customFields = Collections.singletonMap("serialNo", "SN-001");
        when(projectAdapter.loadFieldData(200L))
                .thenReturn(new ProjectPrintFieldData(fixedFields, customFields));
        ProjectPrintFieldService service = new ProjectPrintFieldServiceImpl(
                Collections.singletonList(projectAdapter), projectFieldDefMapper);

        Map<String, Object> result = service.resolveFields("project", 200L,
                Arrays.asList("projectNo", "custom.serialNo"));

        assertEquals(Arrays.asList("projectNo", "custom.serialNo"),
                Arrays.asList(result.keySet().toArray(new String[0])));
        assertEquals("XM-2026-001", result.get("projectNo"));
        assertEquals("SN-001", result.get("custom.serialNo"));
    }

    @Test
    void testValidateFields_rejectsUndeclaredFixedField() {
        when(projectAdapter.getObjectCode()).thenReturn("project");
        when(projectAdapter.getFixedFieldCodes()).thenReturn(Collections.singleton("projectNo"));
        ProjectPrintFieldService service = new ProjectPrintFieldServiceImpl(
                Collections.singletonList(projectAdapter), projectFieldDefMapper);

        assertServiceException(() -> service.validateFields("project", Collections.singletonList("unknown")),
                PRINT_TEMPLATE_FIELD_INVALID);
    }

    @Test
    void testValidateFields_rejectsDisabledCustomField() {
        when(projectAdapter.getObjectCode()).thenReturn("project");
        when(projectFieldDefMapper.selectByObjectCodeAndFieldCode("project", "serialNo"))
                .thenReturn(ProjectFieldDefDO.builder().fieldCode("serialNo").status(1).build());
        ProjectPrintFieldService service = new ProjectPrintFieldServiceImpl(
                Collections.singletonList(projectAdapter), projectFieldDefMapper);

        assertServiceException(() -> service.validateFields("project",
                Collections.singletonList("custom.serialNo")), PRINT_TEMPLATE_FIELD_INVALID);
    }

    @Test
    void testValidateFields_rejectsUndefinedCustomField() {
        when(projectAdapter.getObjectCode()).thenReturn("project");
        when(projectFieldDefMapper.selectByObjectCodeAndFieldCode("project", "serialNo"))
                .thenReturn(null);
        ProjectPrintFieldService service = new ProjectPrintFieldServiceImpl(
                Collections.singletonList(projectAdapter), projectFieldDefMapper);

        assertServiceException(() -> service.validateFields("project",
                Collections.singletonList("custom.serialNo")), PRINT_TEMPLATE_FIELD_INVALID);
    }

    @Test
    void testValidateFields_rejectsUnsupportedObject() {
        ProjectPrintFieldService service = new ProjectPrintFieldServiceImpl(
                Collections.emptyList(), projectFieldDefMapper);

        assertServiceException(() -> service.validateFields("unknown",
                Collections.singletonList("projectNo")), PRINT_OBJECT_NOT_SUPPORTED);
    }

    @Test
    void testResolveFields_rejectsMissingRecord() {
        when(projectAdapter.getObjectCode()).thenReturn("project");
        when(projectAdapter.getFixedFieldCodes()).thenReturn(Collections.singleton("projectNo"));
        when(projectAdapter.loadFieldData(404L)).thenReturn(null);
        ProjectPrintFieldService service = new ProjectPrintFieldServiceImpl(
                Collections.singletonList(projectAdapter), projectFieldDefMapper);

        assertServiceException(() -> service.resolveFields("project", 404L,
                Collections.singletonList("projectNo")), PRINT_RECORD_NOT_EXISTS);
    }

}
