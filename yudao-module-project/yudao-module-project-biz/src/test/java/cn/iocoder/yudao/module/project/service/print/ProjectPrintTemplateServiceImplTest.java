package cn.iocoder.yudao.module.project.service.print;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.print.vo.ProjectPrintTemplatePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.print.vo.ProjectPrintTemplateSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.print.ProjectPrintTemplateDO;
import cn.iocoder.yudao.module.project.dal.mysql.print.ProjectPrintTemplateMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRINT_TEMPLATE_FIELD_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRINT_TEMPLATE_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRINT_TEMPLATE_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectPrintTemplateServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectPrintTemplateServiceImpl projectPrintTemplateService;

    @Mock
    private ProjectPrintTemplateMapper projectPrintTemplateMapper;
    @Mock
    private ProjectPrintFieldService projectPrintFieldService;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @Test
    void testCreateTemplate_appendsInactiveVersion() {
        ProjectPrintTemplateSaveReqVO reqVO = saveReqVO();
        when(projectPrintTemplateMapper.selectMaxVersion(eq("project"), eq("project-contact"))).thenReturn(2);
        doAnswer(invocation -> {
            ProjectPrintTemplateDO template = invocation.getArgument(0);
            template.setId(100L);
            return 1;
        }).when(projectPrintTemplateMapper).insert(any(ProjectPrintTemplateDO.class));

        Long id = projectPrintTemplateService.createTemplate(reqVO);

        assertEquals(100L, id);
        verify(projectPrintFieldService).validateFields(eq("project"),
                eq(Arrays.asList("projectNo", "custom.serialNo")));
        ArgumentCaptor<ProjectPrintTemplateDO> captor = ArgumentCaptor.forClass(ProjectPrintTemplateDO.class);
        verify(projectPrintTemplateMapper).insert(captor.capture());
        assertEquals("project", captor.getValue().getObjectCode());
        assertEquals("project-contact", captor.getValue().getTemplateCode());
        assertEquals(3, captor.getValue().getVersion());
        assertFalse(captor.getValue().getActiveFlag());
    }

    @Test
    void testCreateTemplate_rejectsInvalidFixedField() {
        ProjectPrintTemplateSaveReqVO reqVO = saveReqVO();
        reqVO.setFields(Arrays.asList(field("unknownFixed", "未知字段")));
        doThrow(cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil
                .exception(PRINT_TEMPLATE_FIELD_INVALID))
                .when(projectPrintFieldService).validateFields(eq("project"), eq(Arrays.asList("unknownFixed")));

        assertServiceException(() -> projectPrintTemplateService.createTemplate(reqVO),
                PRINT_TEMPLATE_FIELD_INVALID);

        verify(projectPrintTemplateMapper, never()).insert(any(ProjectPrintTemplateDO.class));
    }

    @Test
    void testCreateTemplate_rejectsUndefinedCustomField() {
        ProjectPrintTemplateSaveReqVO reqVO = saveReqVO();
        reqVO.setFields(Arrays.asList(field("custom.undefined", "未定义自定义字段")));
        doThrow(cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil
                .exception(PRINT_TEMPLATE_FIELD_INVALID))
                .when(projectPrintFieldService).validateFields(eq("project"), eq(Arrays.asList("custom.undefined")));

        assertServiceException(() -> projectPrintTemplateService.createTemplate(reqVO),
                PRINT_TEMPLATE_FIELD_INVALID);

        verify(projectPrintTemplateMapper, never()).insert(any(ProjectPrintTemplateDO.class));
    }

    @Test
    void testUpdateTemplate_appendsInactiveVersionWithoutChangingHistory() {
        ProjectPrintTemplateDO existing = ProjectPrintTemplateDO.builder()
                .id(99L)
                .objectCode("project")
                .templateCode("project-contact")
                .version(2)
                .activeFlag(true)
                .build();
        ProjectPrintTemplateSaveReqVO reqVO = saveReqVO();
        reqVO.setId(99L);
        reqVO.setObjectCode("other-object");
        reqVO.setTemplateCode("other-template");
        when(projectPrintTemplateMapper.selectByIdForUpdate(eq(99L))).thenReturn(existing);
        when(projectPrintTemplateMapper.selectMaxVersion(eq("project"), eq("project-contact"))).thenReturn(2);

        projectPrintTemplateService.updateTemplate(reqVO);

        verify(projectPrintFieldService).validateFields(eq("project"),
                eq(Arrays.asList("projectNo", "custom.serialNo")));
        ArgumentCaptor<ProjectPrintTemplateDO> captor = ArgumentCaptor.forClass(ProjectPrintTemplateDO.class);
        verify(projectPrintTemplateMapper).insert(captor.capture());
        assertNull(captor.getValue().getId());
        assertEquals("project", captor.getValue().getObjectCode());
        assertEquals("project-contact", captor.getValue().getTemplateCode());
        assertEquals(3, captor.getValue().getVersion());
        assertFalse(captor.getValue().getActiveFlag());
        verify(projectPrintTemplateMapper, never()).updateById(any(ProjectPrintTemplateDO.class));
        verify(projectPrintTemplateMapper, never()).deleteById(eq(99L));
    }

    @Test
    void testEnableVersion_succeedsWhenNoPreviousActiveTemplateExists() {
        String normalizedRemark = supplementaryText(500);
        ProjectPrintTemplateDO target = ProjectPrintTemplateDO.builder()
                .id(100L)
                .objectCode("project")
                .templateCode("project-contact")
                .version(1)
                .activeFlag(false)
                .build();
        when(projectPrintTemplateMapper.selectById(eq(100L))).thenReturn(target);
        when(projectPrintTemplateMapper.selectListByObjectCodeForUpdate(eq("project")))
                .thenReturn(Collections.singletonList(target));
        when(projectPrintTemplateMapper.deactivateByObjectCode(eq("project"))).thenReturn(0);
        when(projectPrintTemplateMapper.updateActiveFlag(eq(100L), eq(true))).thenReturn(1);

        projectPrintTemplateService.enableVersion(100L, 30L, "  " + normalizedRemark + "  ");

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder inOrder = inOrder(projectPrintTemplateMapper, projectOperationLogService);
        inOrder.verify(projectPrintTemplateMapper).selectById(eq(100L));
        inOrder.verify(projectPrintTemplateMapper).selectListByObjectCodeForUpdate(eq("project"));
        inOrder.verify(projectPrintTemplateMapper).deactivateByObjectCode(eq("project"));
        inOrder.verify(projectPrintTemplateMapper).updateActiveFlag(eq(100L), eq(true));
        inOrder.verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_print_template", log.getObjectCode());
        assertEquals(100L, log.getBizId());
        assertEquals("print_template_enable", log.getActionType());
        assertEquals(normalizedRemark, log.getRemark());
        assertEquals(30L, log.getOperatorUserId());
        assertNull(log.getBeforeSnapshot().get("activeTemplateId"));
        assertNull(log.getBeforeSnapshot().get("activeVersion"));
        assertEquals(100L, log.getBeforeSnapshot().get("targetTemplateId"));
        assertEquals(1, log.getBeforeSnapshot().get("targetVersion"));
        assertEquals(false, log.getBeforeSnapshot().get("targetActive"));
        assertEquals(100L, log.getAfterSnapshot().get("activeTemplateId"));
        assertEquals(1, log.getAfterSnapshot().get("activeVersion"));
        assertEquals(100L, log.getAfterSnapshot().get("targetTemplateId"));
        assertEquals(1, log.getAfterSnapshot().get("targetVersion"));
        assertEquals(true, log.getAfterSnapshot().get("targetActive"));
    }

    @Test
    void testEnableVersion_disablesPreviousObjectTemplateBeforeEnablingTarget() {
        ProjectPrintTemplateDO previousActive = ProjectPrintTemplateDO.builder()
                .id(99L)
                .objectCode("project")
                .templateCode("project-contact")
                .version(2)
                .activeFlag(true)
                .build();
        ProjectPrintTemplateDO target = ProjectPrintTemplateDO.builder()
                .id(100L)
                .objectCode("project")
                .templateCode("project-contact")
                .version(3)
                .activeFlag(false)
                .build();
        when(projectPrintTemplateMapper.selectById(eq(100L))).thenReturn(target);
        when(projectPrintTemplateMapper.selectListByObjectCodeForUpdate(eq("project")))
                .thenReturn(Arrays.asList(previousActive, target));
        when(projectPrintTemplateMapper.deactivateByObjectCode(eq("project"))).thenReturn(1);
        when(projectPrintTemplateMapper.updateActiveFlag(eq(100L), eq(true))).thenReturn(1);

        projectPrintTemplateService.enableVersion(100L, 30L);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder inOrder = inOrder(projectPrintTemplateMapper, projectOperationLogService);
        inOrder.verify(projectPrintTemplateMapper).selectById(eq(100L));
        inOrder.verify(projectPrintTemplateMapper).selectListByObjectCodeForUpdate(eq("project"));
        inOrder.verify(projectPrintTemplateMapper).deactivateByObjectCode(eq("project"));
        inOrder.verify(projectPrintTemplateMapper).updateActiveFlag(eq(100L), eq(true));
        inOrder.verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_print_template", log.getObjectCode());
        assertEquals(100L, log.getBizId());
        assertEquals("print_template_enable", log.getActionType());
        assertEquals(30L, log.getOperatorUserId());
        assertEquals("project", log.getBeforeSnapshot().get("objectCode"));
        assertEquals("project-contact", log.getBeforeSnapshot().get("templateCode"));
        assertEquals(99L, log.getBeforeSnapshot().get("activeTemplateId"));
        assertEquals(2, log.getBeforeSnapshot().get("activeVersion"));
        assertEquals(100L, log.getBeforeSnapshot().get("targetTemplateId"));
        assertEquals(3, log.getBeforeSnapshot().get("targetVersion"));
        assertEquals(false, log.getBeforeSnapshot().get("targetActive"));
        assertEquals("project", log.getAfterSnapshot().get("objectCode"));
        assertEquals("project-contact", log.getAfterSnapshot().get("templateCode"));
        assertEquals(100L, log.getAfterSnapshot().get("activeTemplateId"));
        assertEquals(3, log.getAfterSnapshot().get("activeVersion"));
        assertEquals(100L, log.getAfterSnapshot().get("targetTemplateId"));
        assertEquals(3, log.getAfterSnapshot().get("targetVersion"));
        assertEquals(true, log.getAfterSnapshot().get("targetActive"));
    }

    @Test
    void testEnableVersion_rejectsWhenTargetDisappearedBeforeObjectLock() {
        ProjectPrintTemplateDO target = ProjectPrintTemplateDO.builder()
                .id(100L)
                .objectCode("project")
                .activeFlag(false)
                .build();
        when(projectPrintTemplateMapper.selectById(eq(100L))).thenReturn(target);
        when(projectPrintTemplateMapper.selectListByObjectCodeForUpdate(eq("project")))
                .thenReturn(Collections.emptyList());

        assertServiceException(() -> projectPrintTemplateService.enableVersion(100L, 30L),
                PRINT_TEMPLATE_NOT_EXISTS);

        verify(projectPrintTemplateMapper, never()).deactivateByObjectCode(eq("project"));
        verify(projectPrintTemplateMapper, never()).updateActiveFlag(eq(100L), eq(true));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testEnableVersion_rejectsWhenTargetUpdateIsNotSingleRow(int actualRows) {
        ProjectPrintTemplateDO target = ProjectPrintTemplateDO.builder()
                .id(100L)
                .objectCode("project")
                .activeFlag(false)
                .build();
        when(projectPrintTemplateMapper.selectById(eq(100L))).thenReturn(target);
        when(projectPrintTemplateMapper.selectListByObjectCodeForUpdate(eq("project")))
                .thenReturn(Collections.singletonList(target));
        when(projectPrintTemplateMapper.deactivateByObjectCode(eq("project"))).thenReturn(0);
        when(projectPrintTemplateMapper.updateActiveFlag(eq(100L), eq(true))).thenReturn(actualRows);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectPrintTemplateService.enableVersion(100L, 30L, null));

        assertEquals("Persistence write failed: operation=activate print template version, actualRows=" + actualRows
                + ", expectedRows=1", failure.getMessage());
        verify(projectPrintTemplateMapper).deactivateByObjectCode(eq("project"));
        verify(projectPrintTemplateMapper).updateActiveFlag(eq(100L), eq(true));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testEnableVersion_rejectsUnexpectedDeactivateRows(int actualRows) {
        ProjectPrintTemplateDO previousActive = ProjectPrintTemplateDO.builder()
                .id(99L).objectCode("project").version(2).activeFlag(true).build();
        ProjectPrintTemplateDO target = ProjectPrintTemplateDO.builder()
                .id(100L).objectCode("project").version(3).activeFlag(false).build();
        when(projectPrintTemplateMapper.selectById(eq(100L))).thenReturn(target);
        when(projectPrintTemplateMapper.selectListByObjectCodeForUpdate(eq("project")))
                .thenReturn(Arrays.asList(previousActive, target));
        when(projectPrintTemplateMapper.deactivateByObjectCode(eq("project"))).thenReturn(actualRows);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectPrintTemplateService.enableVersion(100L, 30L, null));

        assertEquals("Persistence write failed: operation=deactivate print template versions, actualRows="
                + actualRows + ", expectedRows=1", failure.getMessage());
        verify(projectPrintTemplateMapper, never()).updateActiveFlag(eq(100L), eq(true));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testEnableVersion_rejectsMultipleActiveVersionsBeforeWrites() {
        ProjectPrintTemplateDO firstActive = ProjectPrintTemplateDO.builder()
                .id(98L).objectCode("project").activeFlag(true).build();
        ProjectPrintTemplateDO secondActive = ProjectPrintTemplateDO.builder()
                .id(99L).objectCode("project").activeFlag(true).build();
        ProjectPrintTemplateDO target = ProjectPrintTemplateDO.builder()
                .id(100L).objectCode("project").activeFlag(false).build();
        when(projectPrintTemplateMapper.selectById(eq(100L))).thenReturn(target);
        when(projectPrintTemplateMapper.selectListByObjectCodeForUpdate(eq("project")))
                .thenReturn(Arrays.asList(firstActive, secondActive, target));

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectPrintTemplateService.enableVersion(100L, 30L, null));

        assertEquals("Invalid print template active version count: objectCode=project, actual=2, expectedAtMost=1",
                failure.getMessage());
        verify(projectPrintTemplateMapper, never()).deactivateByObjectCode(eq("project"));
        verify(projectPrintTemplateMapper, never()).updateActiveFlag(eq(100L), eq(true));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testEnableVersion_remarkOver500CodePointsFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectPrintTemplateService.enableVersion(100L, 30L, supplementaryText(501)));

        assertEquals("remark cannot exceed 500 characters", failure.getMessage());
        verifyNoInteractions(projectPrintTemplateMapper, projectOperationLogService);
    }

    @Test
    void testGetTemplate_returnsTemplate() {
        ProjectPrintTemplateDO template = ProjectPrintTemplateDO.builder().id(100L).build();
        when(projectPrintTemplateMapper.selectById(eq(100L))).thenReturn(template);

        ProjectPrintTemplateDO result = projectPrintTemplateService.getTemplate(100L);

        assertSame(template, result);
        verify(projectPrintTemplateMapper).selectById(eq(100L));
    }

    @Test
    void testGetTemplate_rejectsMissingTemplate() {
        when(projectPrintTemplateMapper.selectById(eq(100L))).thenReturn(null);

        assertServiceException(() -> projectPrintTemplateService.getTemplate(100L),
                PRINT_TEMPLATE_NOT_EXISTS);

        verify(projectPrintTemplateMapper).selectById(eq(100L));
    }

    @Test
    void testGetTemplatePage_delegatesToMapper() {
        ProjectPrintTemplatePageReqVO reqVO = new ProjectPrintTemplatePageReqVO();
        PageResult<ProjectPrintTemplateDO> pageResult = new PageResult<>(Collections.emptyList(), 0L);
        when(projectPrintTemplateMapper.selectPage(eq(reqVO))).thenReturn(pageResult);

        PageResult<ProjectPrintTemplateDO> result = projectPrintTemplateService.getTemplatePage(reqVO);

        assertSame(pageResult, result);
        verify(projectPrintTemplateMapper).selectPage(eq(reqVO));
    }

    private ProjectPrintTemplateSaveReqVO saveReqVO() {
        ProjectPrintTemplateSaveReqVO reqVO = new ProjectPrintTemplateSaveReqVO();
        reqVO.setObjectCode("project");
        reqVO.setTemplateCode("project-contact");
        reqVO.setTemplateName("工作联系单");
        reqVO.setDocumentType("contact_sheet");
        reqVO.setFields(Arrays.asList(
                field("projectNo", "项目编号"),
                field("custom.serialNo", "自定义序列号")));
        return reqVO;
    }

    private ProjectPrintTemplateSaveReqVO.Field field(String fieldCode, String label) {
        ProjectPrintTemplateSaveReqVO.Field field = new ProjectPrintTemplateSaveReqVO.Field();
        field.setFieldCode(fieldCode);
        field.setLabel(label);
        return field;
    }

    private static String supplementaryText(int codePointCount) {
        return String.join("", Collections.nCopies(codePointCount, "\uD83D\uDEE0"));
    }

}
