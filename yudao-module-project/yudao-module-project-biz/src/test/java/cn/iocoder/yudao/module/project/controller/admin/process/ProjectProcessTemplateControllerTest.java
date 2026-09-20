package cn.iocoder.yudao.module.project.controller.admin.process;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplatePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplateRespVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplateSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateItemDO;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTemplateService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.math.BigDecimal;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectProcessTemplateControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectProcessTemplateController projectProcessTemplateController;

    @Mock
    private ProjectProcessTemplateService projectProcessTemplateService;

    @Test
    void testCreateProcessTemplate() {
        ProjectProcessTemplateSaveReqVO createReqVO = saveReqVO();
        when(projectProcessTemplateService.createProcessTemplate(eq(createReqVO))).thenReturn(100L);

        CommonResult<Long> result = projectProcessTemplateController.createProcessTemplate(createReqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
    }

    @Test
    void testUpdateProcessTemplate() {
        ProjectProcessTemplateSaveReqVO updateReqVO = saveReqVO();
        updateReqVO.setId(100L);

        CommonResult<Boolean> result = projectProcessTemplateController.updateProcessTemplate(updateReqVO);

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectProcessTemplateService).updateProcessTemplate(eq(updateReqVO));
    }

    @Test
    void testDeleteProcessTemplate_usesLoginUserAndReason() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectProcessTemplateController.deleteProcessTemplate(100L,
                    "  obsolete  ");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectProcessTemplateService).deleteProcessTemplate(eq(100L), eq(30L), eq("  obsolete  "));
        }
    }

    @Test
    void testGetProcessTemplate_includesItems() {
        ProjectProcessTemplateDO template = templateDO(100L);
        ProjectProcessTemplateItemDO item = templateItemDO(200L, 100L);
        when(projectProcessTemplateService.validateProcessTemplate(eq(100L))).thenReturn(template);
        when(projectProcessTemplateService.getProcessTemplateItemList(eq(100L)))
                .thenReturn(Collections.singletonList(item));

        CommonResult<ProjectProcessTemplateRespVO> result =
                projectProcessTemplateController.getProcessTemplate(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("GX-MAIN", result.getData().getTemplateCode());
        assertEquals(1, result.getData().getItems().size());
        assertEquals(200L, result.getData().getItems().get(0).getId());
        assertEquals("disassemble", result.getData().getItems().get(0).getProcessCode());
        assertBigDecimal("40.0000", result.getData().getItems().get(0).getWeightPercent());
        verify(projectProcessTemplateService).validateProcessTemplate(eq(100L));
    }

    @Test
    void testGetProcessTemplatePage() {
        ProjectProcessTemplatePageReqVO pageReqVO = new ProjectProcessTemplatePageReqVO();
        PageResult<ProjectProcessTemplateDO> pageResult = new PageResult<>(
                Collections.singletonList(templateDO(100L)), 1L);
        when(projectProcessTemplateService.getProcessTemplatePage(eq(pageReqVO))).thenReturn(pageResult);

        CommonResult<PageResult<ProjectProcessTemplateRespVO>> result =
                projectProcessTemplateController.getProcessTemplatePage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals(100L, result.getData().getList().get(0).getId());
        assertEquals("GX-MAIN", result.getData().getList().get(0).getTemplateCode());
        verify(projectProcessTemplateService).getProcessTemplatePage(eq(pageReqVO));
    }

    private ProjectProcessTemplateSaveReqVO saveReqVO() {
        ProjectProcessTemplateSaveReqVO reqVO = new ProjectProcessTemplateSaveReqVO();
        reqVO.setTemplateCode("GX-MAIN");
        reqVO.setTemplateName("Main repair process");
        reqVO.setEnabled(true);
        reqVO.setItems(Collections.singletonList(new ProjectProcessTemplateSaveReqVO.Item()));
        return reqVO;
    }

    private ProjectProcessTemplateDO templateDO(Long id) {
        return ProjectProcessTemplateDO.builder()
                .id(id)
                .templateCode("GX-MAIN")
                .templateName("Main repair process")
                .enabled(true)
                .remark("default")
                .build();
    }

    private ProjectProcessTemplateItemDO templateItemDO(Long id, Long templateId) {
        return ProjectProcessTemplateItemDO.builder()
                .id(id)
                .templateId(templateId)
                .processCode("disassemble")
                .processName("Disassemble")
                .sortNo(1)
                .weightPercent(new BigDecimal("40.0000"))
                .defaultOwnerDeptId(20L)
                .defaultOwnerUserId(30L)
                .remark("first")
                .build();
    }

    private void assertBigDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
