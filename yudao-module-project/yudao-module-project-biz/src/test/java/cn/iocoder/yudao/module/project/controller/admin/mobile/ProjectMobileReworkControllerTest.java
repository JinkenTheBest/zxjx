package cn.iocoder.yudao.module.project.controller.admin.mobile;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkFinishReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.framework.datapermission.rule.ProjectResourceDataPermissionRule;
import cn.iocoder.yudao.module.project.service.quality.ProjectReworkService;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.project.service.quality.ProjectQualityResponseAssembler;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectMobileReworkControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectMobileReworkController controller;

    @Mock
    private ProjectReworkService reworkService;

    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectProcessTaskMapper processTaskMapper;
    @Mock
    private ProjectAcceptanceRecordMapper acceptanceRecordMapper;
    @Mock
    private ProjectReworkRecordMapper reworkRecordMapper;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private PermissionCommonApi permissionApi;

    @BeforeEach
    void setUpAssemblers() {
        ProjectResponseNameAssembler projectNameAssembler = new ProjectResponseNameAssembler();
        ReflectionTestUtils.setField(projectNameAssembler, "projectBaseMapper", projectBaseMapper);
        ProjectQualityResponseAssembler qualityResponseAssembler = new ProjectQualityResponseAssembler();
        ReflectionTestUtils.setField(qualityResponseAssembler, "processTaskMapper", processTaskMapper);
        ReflectionTestUtils.setField(qualityResponseAssembler, "acceptanceRecordMapper", acceptanceRecordMapper);
        ReflectionTestUtils.setField(qualityResponseAssembler, "reworkRecordMapper", reworkRecordMapper);
        ReflectionTestUtils.setField(qualityResponseAssembler, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(controller, "projectNameAssembler", projectNameAssembler);
        ReflectionTestUtils.setField(controller, "qualityResponseAssembler", qualityResponseAssembler);
    }

    @Test
    void testGetAndPageDelegateToDataPermissionProtectedServiceQueries() {
        ProjectReworkRecordDO record = ProjectReworkRecordDO.builder()
                .id(7L).reworkNo("FX-001").projectId(10L).acceptanceId(101L)
                .roundNo(1).status("pending_rectification").build();
        ProjectReworkPageReqVO pageReqVO = new ProjectReworkPageReqVO();
        when(reworkService.validateReworkRecord(eq(7L))).thenReturn(record);
        when(reworkService.getReworkRecordPage(eq(pageReqVO)))
                .thenReturn(new PageResult<>(Collections.singletonList(record), 1L));
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(10L).projectName("检修项目").build()));
        when(acceptanceRecordMapper.selectBatchIds(Collections.singletonList(101L)))
                .thenReturn(Collections.singletonList(ProjectAcceptanceRecordDO.builder()
                        .id(101L).acceptanceNo("YS-001").build()));

        ProjectReworkRespVO detail = controller.getReworkRecord(7L).getData();
        PageResult<ProjectReworkRespVO> page = controller.getReworkRecordPage(pageReqVO).getData();
        assertEquals("FX-001", detail.getReworkNo());
        assertEquals(1L, page.getTotal());
        assertEquals(10L, detail.getProjectId());
        assertEquals("检修项目", detail.getProjectName());
        assertEquals(101L, detail.getAcceptanceId());
        assertEquals("YS-001", detail.getAcceptanceNo());
        assertEquals("检修项目", page.getList().get(0).getProjectName());
        assertEquals("YS-001", page.getList().get(0).getAcceptanceNo());
        verify(reworkService).validateReworkRecord(eq(7L));
        verify(reworkService).getReworkRecordPage(eq(pageReqVO));
    }

    @Test
    void testFinishUsesCurrentLoginUserAndExistingDomainCommand() {
        ProjectReworkFinishReqVO reqVO = new ProjectReworkFinishReqVO();
        reqVO.setRemark("返工完成");

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            assertTrue(controller.finishRework(7L, reqVO).getData());
        }

        verify(reworkService).finishRework(eq(7L), eq(30L), eq(reqVO));
    }

    @Test
    void testMobileReadsUseDataRulesAndFinishRequiresExistingUpdatePermission() throws Exception {
        assertNull(ProjectMobileReworkController.class.getAnnotation(PreAuthorize.class));
        assertNull(ProjectMobileReworkController.class.getDeclaredMethod("getReworkRecord", Long.class)
                .getAnnotation(PreAuthorize.class));
        assertNull(ProjectMobileReworkController.class
                .getDeclaredMethod("getReworkRecordPage", ProjectReworkPageReqVO.class)
                .getAnnotation(PreAuthorize.class));
        Method finishMethod = ProjectMobileReworkController.class
                .getDeclaredMethod("finishRework", Long.class, ProjectReworkFinishReqVO.class);
        PreAuthorize finishPermission = finishMethod.getAnnotation(PreAuthorize.class);
        assertNotNull(finishPermission);
        assertEquals("@ss.hasPermission('project:rework-record:update')", finishPermission.value());

        ProjectResourceDataPermissionRule rule = new ProjectResourceDataPermissionRule(permissionApi);
        assertTrue(rule.getTableNames().contains("project_rework_record"));
        assertTrue(TenantBaseDO.class.isAssignableFrom(ProjectReworkRecordDO.class));
        assertFalse(ProjectMobileReworkController.class.isAnnotationPresent(javax.annotation.security.PermitAll.class));
    }

}
