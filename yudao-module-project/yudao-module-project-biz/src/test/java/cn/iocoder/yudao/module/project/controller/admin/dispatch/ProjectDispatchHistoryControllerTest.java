package cn.iocoder.yudao.module.project.controller.admin.dispatch;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.dispatch.vo.ProjectDispatchHistoryPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.dispatch.vo.ProjectDispatchHistoryRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.dispatch.ProjectDispatchHistoryDO;
import cn.iocoder.yudao.module.project.enums.ProjectDispatchActionEnum;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchHistoryService;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchHistoryResponseAssembler;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectDispatchHistoryControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectDispatchHistoryController projectDispatchHistoryController;

    @Mock
    private ProjectDispatchHistoryService projectDispatchHistoryService;

    @Mock
    private ProjectProcessTaskMapper processTaskMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;

    @BeforeEach
    void setUpNameAssemblers() {
        ProjectDispatchHistoryResponseAssembler assembler = new ProjectDispatchHistoryResponseAssembler();
        ReflectionTestUtils.setField(assembler, "processTaskMapper", processTaskMapper);
        ReflectionTestUtils.setField(projectDispatchHistoryController, "dispatchHistoryResponseAssembler", assembler);
        ProjectResponseNameAssembler projectNames = new ProjectResponseNameAssembler();
        ReflectionTestUtils.setField(projectNames, "projectBaseMapper", projectBaseMapper);
        ReflectionTestUtils.setField(projectDispatchHistoryController, "projectNameAssembler", projectNames);
        when(processTaskMapper.selectBatchIds(Collections.singletonList(20L)))
                .thenReturn(Collections.singletonList(ProjectProcessTaskDO.builder().id(20L)
                        .processName("装配").build()));
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(10L)
                        .projectName("检修项目").build()));
    }

    @Test
    void testGetDispatchHistory() {
        ProjectDispatchHistoryDO history = dispatchHistoryDO();
        when(projectDispatchHistoryService.validateDispatchHistory(eq(100L))).thenReturn(history);

        CommonResult<ProjectDispatchHistoryRespVO> result =
                projectDispatchHistoryController.getDispatchHistory(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("装配", result.getData().getProcessName());
        assertEquals("检修项目", result.getData().getProjectName());
        assertEquals(ProjectDispatchActionEnum.DISPATCH.getAction(), result.getData().getActionType());
        assertEquals(30L, result.getData().getToOwnerUserId());
        assertEquals("原部门", result.getData().getFromOwnerDeptName());
        assertEquals("原负责人", result.getData().getFromOwnerUserName());
        assertEquals("新部门", result.getData().getToOwnerDeptName());
        assertEquals("新负责人", result.getData().getToOwnerUserName());
        assertEquals("首次派工", result.getData().getReason());
        assertEquals(new BigDecimal("42.5000"), result.getData().getTransferProgress());
        assertEquals(history.getBeforeSnapshot(), result.getData().getBeforeSnapshot());
        assertEquals(history.getAfterSnapshot(), result.getData().getAfterSnapshot());
        assertEquals(history.getOperateTime(), result.getData().getOperateTime());
        verify(projectDispatchHistoryService).validateDispatchHistory(eq(100L));
    }

    @Test
    void testGetDispatchHistoryPage() {
        ProjectDispatchHistoryPageReqVO pageReqVO = new ProjectDispatchHistoryPageReqVO();
        PageResult<ProjectDispatchHistoryDO> pageResult =
                new PageResult<>(Collections.singletonList(dispatchHistoryDO()), 1L);
        when(projectDispatchHistoryService.getDispatchHistoryPage(eq(pageReqVO))).thenReturn(pageResult);

        CommonResult<PageResult<ProjectDispatchHistoryRespVO>> result =
                projectDispatchHistoryController.getDispatchHistoryPage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("装配", result.getData().getList().get(0).getProcessName());
        assertEquals("检修项目", result.getData().getList().get(0).getProjectName());
        assertEquals(ProjectDispatchActionEnum.DISPATCH.getAction(), result.getData().getList().get(0).getActionType());
        verify(projectDispatchHistoryService).getDispatchHistoryPage(eq(pageReqVO));
    }

    private ProjectDispatchHistoryDO dispatchHistoryDO() {
        return ProjectDispatchHistoryDO.builder()
                .id(100L)
                .projectId(10L)
                .processTaskId(20L)
                .actionType(ProjectDispatchActionEnum.DISPATCH.getAction())
                .toOwnerDeptId(21L)
                .toOwnerUserId(30L)
                .operatorUserId(40L)
                .reason("首次派工")
                .fromOwnerDeptName("原部门")
                .fromOwnerUserName("原负责人")
                .toOwnerDeptName("新部门")
                .toOwnerUserName("新负责人")
                .transferProgress(new BigDecimal("42.5000"))
                .operateTime(LocalDateTime.of(2026, 8, 27, 10, 0))
                .beforeSnapshot(new LinkedHashMap<>(Collections.singletonMap("ownerUserId", null)))
                .afterSnapshot(new LinkedHashMap<>(Collections.singletonMap("ownerUserId", 30L)))
                .build();
    }

}
