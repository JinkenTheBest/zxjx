package cn.iocoder.yudao.module.project.controller.admin.technical;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.technical.vo.ProjectTechnicalPreparePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.technical.vo.ProjectTechnicalPrepareRespVO;
import cn.iocoder.yudao.module.project.controller.admin.technical.vo.ProjectTechnicalPrepareSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.technical.ProjectTechnicalPrepareDO;
import cn.iocoder.yudao.module.project.enums.ProjectTechnicalPrepareStatusEnum;
import cn.iocoder.yudao.module.project.service.technical.ProjectTechnicalPrepareService;
import cn.iocoder.yudao.module.project.service.technical.ProjectTechnicalPrepareResponseAssembler;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.web.bind.annotation.RequestParam;

import java.lang.reflect.Method;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectTechnicalPrepareControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectTechnicalPrepareController projectTechnicalPrepareController;

    @Mock
    private ProjectTechnicalPrepareService projectTechnicalPrepareService;
    @Mock
    private ProjectTechnicalPrepareResponseAssembler projectTechnicalPrepareResponseAssembler;
    @Mock
    private ProjectResponseNameAssembler projectNameAssembler;

    @Test
    void testCreateTechnicalPrepare() {
        ProjectTechnicalPrepareSaveReqVO createReqVO = saveReqVO();
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            when(projectTechnicalPrepareService.createTechnicalPrepare(eq(30L), eq(createReqVO))).thenReturn(100L);

            CommonResult<Long> result = projectTechnicalPrepareController.createTechnicalPrepare(createReqVO);

            assertTrue(result.isSuccess());
            assertEquals(100L, result.getData());
            verify(projectTechnicalPrepareService).createTechnicalPrepare(eq(30L), eq(createReqVO));
        }
    }

    @Test
    void testUpdateTechnicalPrepare() {
        ProjectTechnicalPrepareSaveReqVO updateReqVO = saveReqVO();
        updateReqVO.setId(100L);

        CommonResult<Boolean> result = projectTechnicalPrepareController.updateTechnicalPrepare(updateReqVO);

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectTechnicalPrepareService).updateTechnicalPrepare(eq(updateReqVO));
    }

    @Test
    void testConfirmTechnicalPrepare() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result =
                    projectTechnicalPrepareController.confirmTechnicalPrepare(100L, "技术确认");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectTechnicalPrepareService).confirmTechnicalPrepare(eq(30L), eq(100L), eq("技术确认"));
        }
    }

    @Test
    void testReturnTechnicalPrepare() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result =
                    projectTechnicalPrepareController.returnTechnicalPrepare(100L, "资料不全");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectTechnicalPrepareService).returnTechnicalPrepare(eq(30L), eq(100L), eq("资料不全"));
        }
    }

    @Test
    void testVoidTechnicalPrepare() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectTechnicalPrepareController.voidTechnicalPrepare(100L, "重复创建");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectTechnicalPrepareService).voidTechnicalPrepare(eq(30L), eq(100L), eq("重复创建"));
        }
    }

    @Test
    void testDangerousActionReasonRequestParamContract() throws NoSuchMethodException {
        assertReasonRequired("confirmTechnicalPrepare", false);
        assertReasonRequired("returnTechnicalPrepare", true);
        assertReasonRequired("voidTechnicalPrepare", true);
    }

    @Test
    void testGetTechnicalPrepare() {
        when(projectTechnicalPrepareService.validateTechnicalPrepare(eq(100L))).thenReturn(technicalPrepareDO());
        when(projectNameAssembler.fill(any(ProjectTechnicalPrepareRespVO.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CommonResult<ProjectTechnicalPrepareRespVO> result =
                projectTechnicalPrepareController.getTechnicalPrepare(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("JS-001", result.getData().getPrepareNo());
        assertEquals(ProjectTechnicalPrepareStatusEnum.PENDING.getStatus(), result.getData().getStatus());
        assertEquals(41L, result.getData().getTechnicalOwnerUserId());
        assertEquals("图纸说明", result.getData().getDrawingDescription());
        assertEquals("资料不全", result.getData().getReturnReason());
        assertEquals("https://example.com/drawing.pdf", result.getData().getDrawingUrl());
        assertEquals("按图纸工艺执行", result.getData().getProcessRequirement());
        assertEquals("技术交底完成", result.getData().getTechnicalRequirement());
        assertEquals("断电挂牌", result.getData().getSafetyRequirement());
        assertEquals(Collections.singletonMap("source", "manual"), result.getData().getCustomData());
        assertEquals("技术准备", result.getData().getRemark());
        verify(projectTechnicalPrepareService).validateTechnicalPrepare(eq(100L));
        verify(projectTechnicalPrepareResponseAssembler).fill(argThat(rows -> rows.size() == 1
                && rows.get(0) == result.getData()));
    }

    @Test
    void testGetTechnicalPreparePage() {
        ProjectTechnicalPreparePageReqVO pageReqVO = new ProjectTechnicalPreparePageReqVO();
        PageResult<ProjectTechnicalPrepareDO> pageResult =
                new PageResult<>(Collections.singletonList(technicalPrepareDO()), 1L);
        when(projectTechnicalPrepareService.getTechnicalPreparePage(eq(pageReqVO))).thenReturn(pageResult);
        when(projectNameAssembler.fill(any(PageResult.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CommonResult<PageResult<ProjectTechnicalPrepareRespVO>> result =
                projectTechnicalPrepareController.getTechnicalPreparePage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("JS-001", result.getData().getList().get(0).getPrepareNo());
        assertEquals("图纸说明", result.getData().getList().get(0).getDrawingDescription());
        assertEquals("资料不全", result.getData().getList().get(0).getReturnReason());
        verify(projectTechnicalPrepareService).getTechnicalPreparePage(eq(pageReqVO));
        verify(projectTechnicalPrepareResponseAssembler).fill(result.getData().getList());
    }

    private ProjectTechnicalPrepareSaveReqVO saveReqVO() {
        ProjectTechnicalPrepareSaveReqVO reqVO = new ProjectTechnicalPrepareSaveReqVO();
        reqVO.setPrepareNo("JS-001");
        reqVO.setProjectId(10L);
        reqVO.setDrawingUrl("https://example.com/drawing.pdf");
        reqVO.setDrawingDescription("图纸说明");
        reqVO.setTechnicalOwnerUserId(41L);
        reqVO.setProcessRequirement("按图纸工艺执行");
        reqVO.setTechnicalRequirement("技术交底完成");
        reqVO.setSafetyRequirement("断电挂牌");
        reqVO.setRemark("技术准备");
        return reqVO;
    }

    private ProjectTechnicalPrepareDO technicalPrepareDO() {
        return ProjectTechnicalPrepareDO.builder()
                .id(100L)
                .prepareNo("JS-001")
                .projectId(10L)
                .status(ProjectTechnicalPrepareStatusEnum.PENDING.getStatus())
                .drawingUrl("https://example.com/drawing.pdf")
                .drawingDescription("图纸说明")
                .technicalOwnerUserId(41L)
                .returnReason("资料不全")
                .processRequirement("按图纸工艺执行")
                .technicalRequirement("技术交底完成")
                .safetyRequirement("断电挂牌")
                .customData(Collections.singletonMap("source", "manual"))
                .remark("技术准备")
                .build();
    }

    private void assertReasonRequired(String methodName, boolean required) throws NoSuchMethodException {
        Method method = ProjectTechnicalPrepareController.class.getDeclaredMethod(
                methodName, Long.class, String.class);
        RequestParam requestParam = method.getParameters()[1].getAnnotation(RequestParam.class);
        assertNotNull(requestParam);
        if (required) {
            assertTrue(requestParam.required());
        } else {
            assertFalse(requestParam.required());
        }
    }

}
