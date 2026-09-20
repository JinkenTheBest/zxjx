package cn.iocoder.yudao.module.project.controller.admin.print;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.print.vo.ProjectPrintPreviewRespVO;
import cn.iocoder.yudao.module.project.controller.admin.print.vo.ProjectPrintTemplatePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.print.vo.ProjectPrintTemplateRespVO;
import cn.iocoder.yudao.module.project.controller.admin.print.vo.ProjectPrintTemplateSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.print.ProjectPrintTemplateDO;
import cn.iocoder.yudao.module.project.service.print.ProjectPrintRenderService;
import cn.iocoder.yudao.module.project.service.print.ProjectPrintTemplateService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectPrintTemplateControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectPrintTemplateController projectPrintTemplateController;

    @Mock
    private ProjectPrintTemplateService projectPrintTemplateService;
    @Mock
    private ProjectPrintRenderService projectPrintRenderService;

    @Test
    void testCreateTemplate() {
        ProjectPrintTemplateSaveReqVO reqVO = new ProjectPrintTemplateSaveReqVO();
        when(projectPrintTemplateService.createTemplate(eq(reqVO))).thenReturn(100L);

        CommonResult<Long> result = projectPrintTemplateController.createTemplate(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
        verify(projectPrintTemplateService).createTemplate(eq(reqVO));
    }

    @Test
    void testUpdateTemplate() {
        ProjectPrintTemplateSaveReqVO reqVO = new ProjectPrintTemplateSaveReqVO();

        CommonResult<Boolean> result = projectPrintTemplateController.updateTemplate(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectPrintTemplateService).updateTemplate(eq(reqVO));
    }

    @Test
    void testEnableVersion_usesLoginUserAndRemark() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectPrintTemplateController.enableVersion(100L, "  approved  ");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectPrintTemplateService).enableVersion(eq(100L), eq(30L), eq("  approved  "));
        }
    }

    @Test
    void testGetTemplate() {
        ProjectPrintTemplateDO template = templateDO();
        when(projectPrintTemplateService.getTemplate(eq(100L))).thenReturn(template);

        CommonResult<ProjectPrintTemplateRespVO> result = projectPrintTemplateController.getTemplate(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("project-contact", result.getData().getTemplateCode());
        assertEquals(3, result.getData().getVersion());
        verify(projectPrintTemplateService).getTemplate(eq(100L));
    }

    @Test
    void testGetTemplatePage() {
        ProjectPrintTemplatePageReqVO reqVO = new ProjectPrintTemplatePageReqVO();
        PageResult<ProjectPrintTemplateDO> pageResult = new PageResult<>(
                Collections.singletonList(templateDO()), 1L);
        when(projectPrintTemplateService.getTemplatePage(eq(reqVO))).thenReturn(pageResult);

        CommonResult<PageResult<ProjectPrintTemplateRespVO>> result =
                projectPrintTemplateController.getTemplatePage(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals(100L, result.getData().getList().get(0).getId());
        assertEquals("project-contact", result.getData().getList().get(0).getTemplateCode());
        verify(projectPrintTemplateService).getTemplatePage(eq(reqVO));
    }

    @Test
    void testPreview() {
        ProjectPrintPreviewRespVO preview = new ProjectPrintPreviewRespVO();
        preview.setTemplateId(100L);
        when(projectPrintRenderService.preview(eq("project"), eq(200L))).thenReturn(preview);

        CommonResult<ProjectPrintPreviewRespVO> result =
                projectPrintTemplateController.preview("project", 200L);

        assertTrue(result.isSuccess());
        assertSame(preview, result.getData());
        verify(projectPrintRenderService).preview(eq("project"), eq(200L));
    }

    private ProjectPrintTemplateDO templateDO() {
        return ProjectPrintTemplateDO.builder()
                .id(100L)
                .objectCode("project")
                .templateCode("project-contact")
                .templateName("工作联系单")
                .documentType("contact_sheet")
                .version(3)
                .activeFlag(true)
                .build();
    }

}
