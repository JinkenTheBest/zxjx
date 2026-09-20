package cn.iocoder.yudao.module.project.controller.admin.operationlog;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.operationlog.vo.ProjectOperationLogPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.operationlog.vo.ProjectOperationLogRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogResponseAssembler;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ProjectOperationLogControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectOperationLogController controller;

    @Mock
    private ProjectOperationLogService service;

    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;
    @Mock
    private ProjectBaseMapper projectBaseMapper;

    private ProjectOperationLogResponseAssembler responseAssembler;

    @BeforeEach
    void setUpAssemblers() {
        ProjectResponseNameAssembler projectNameAssembler = new ProjectResponseNameAssembler();
        ReflectionTestUtils.setField(projectNameAssembler, "projectBaseMapper", projectBaseMapper);
        responseAssembler = new ProjectOperationLogResponseAssembler();
        ReflectionTestUtils.setField(responseAssembler, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(responseAssembler, "deptApi", deptApi);
        ReflectionTestUtils.setField(controller, "projectNameAssembler", projectNameAssembler);
        ReflectionTestUtils.setField(controller, "responseAssembler", responseAssembler);
    }

    @Test
    void testGetOperationLogPage_mapsMetadataWithoutSnapshots() {
        LocalDateTime operatedAt = LocalDateTime.of(2026, 7, 30, 10, 20);
        ProjectOperationLogDO log = ProjectOperationLogDO.builder()
                .id(1L)
                .objectCode("project_delivery_signoff")
                .bizId(20L)
                .projectId(10L)
                .actionType("delivery_signoff")
                .actionName("客户签收")
                .reason("现场签收")
                .operatorUserId(30L)
                .operatorDeptId(40L)
                .operateTime(operatedAt)
                .beforeSnapshot(Collections.singletonMap("status", "confirmed"))
                .afterSnapshot(Collections.singletonMap("signoffNo", "QS-2026"))
                .build();
        ProjectOperationLogPageReqVO reqVO = new ProjectOperationLogPageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(20);
        reqVO.setProjectId(10L);
        reqVO.setObjectCode("project_delivery_signoff");
        reqVO.setBizId(20L);
        when(service.getOperationLogPage(reqVO))
                .thenReturn(new PageResult<>(Collections.singletonList(log), 1L));
        stubNames();

        CommonResult<PageResult<ProjectOperationLogRespVO>> result = controller.getOperationLogPage(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(1, result.getData().getList().size());
        ProjectOperationLogRespVO response = result.getData().getList().get(0);
        assertEquals("delivery_signoff", response.getActionType());
        assertEquals("客户签收", response.getActionName());
        assertEquals("QS-2026", response.getBizNo());
        assertEquals(30L, response.getOperatorUserId());
        assertEquals(40L, response.getOperatorDeptId());
        assertEquals("操作人员", response.getOperatorUserName());
        assertEquals("操作时部门", response.getOperatorDeptName());
        assertEquals(operatedAt, response.getOperateTime());
        verify(service).getOperationLogPage(reqVO);
    }

    @Test
    void testGetOperationLogList_requiresProjectBaseQueryPermission() throws Exception {
        Method method = ProjectOperationLogController.class.getMethod(
                "getOperationLogPage", ProjectOperationLogPageReqVO.class);

        assertNull(method.getAnnotation(PreAuthorize.class));
    }

    @Test
    void testResponseContractDoesNotExposeSnapshots() {
        assertThrows(NoSuchMethodException.class,
                () -> ProjectOperationLogRespVO.class.getMethod("getBeforeSnapshot"));
        assertThrows(NoSuchMethodException.class,
                () -> ProjectOperationLogRespVO.class.getMethod("getAfterSnapshot"));
    }

    @Test
    void testGetProjectOperationLogPageDelegatesWithProjectAndPage() throws Exception {
        PageParam pageParam = new PageParam().setPageNo(2).setPageSize(5);
        ProjectOperationLogDO log = ProjectOperationLogDO.builder().id(11L).projectId(10L).bizId(10L)
                .objectCode("project").actionType("project_update").operatorUserId(30L).operatorDeptId(40L)
                .afterSnapshot(Collections.singletonMap("projectName", "维修项目")).build();
        when(service.getProjectOperationLogPage(10L, pageParam))
                .thenReturn(new PageResult<>(Collections.singletonList(log), 1L));
        stubNames();

        CommonResult<PageResult<ProjectOperationLogRespVO>> result =
                controller.getProjectOperationLogPage(10L, pageParam);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("project_update", result.getData().getList().get(0).getActionType());
        assertEquals("操作人员", result.getData().getList().get(0).getOperatorUserName());
        assertEquals("操作时部门", result.getData().getList().get(0).getOperatorDeptName());
        assertEquals("维修项目", result.getData().getList().get(0).getBizDescription());
        verify(service).getProjectOperationLogPage(10L, pageParam);
        Method method = ProjectOperationLogController.class.getMethod(
                "getProjectOperationLogPage", Long.class, PageParam.class);
        assertEquals("/project-page", method.getAnnotation(GetMapping.class).value()[0]);
        assertNull(method.getAnnotation(PreAuthorize.class));
        assertEquals("projectId", method.getParameters()[0].getAnnotation(RequestParam.class).value());
    }

    @Test
    void testGetContractOperationLogPageDelegatesAndPropagatesServiceFailure() throws Exception {
        PageParam pageParam = new PageParam().setPageNo(1).setPageSize(10);
        PageResult<ProjectOperationLogDO> expected = new PageResult<>(Collections.emptyList(), 0L);
        when(service.getContractOperationLogPage(20L, pageParam)).thenReturn(expected);

        CommonResult<PageResult<ProjectOperationLogRespVO>> result =
                controller.getContractOperationLogPage(20L, pageParam);

        assertTrue(result.isSuccess());
        assertEquals(0L, result.getData().getTotal());
        verifyNoInteractions(adminUserApi, deptApi, projectBaseMapper);
        verify(service).getContractOperationLogPage(20L, pageParam);
        Method method = ProjectOperationLogController.class.getMethod(
                "getContractOperationLogPage", Long.class, PageParam.class);
        assertEquals("/contract-page", method.getAnnotation(GetMapping.class).value()[0]);
        assertNull(method.getAnnotation(PreAuthorize.class));
        assertEquals("contractId", method.getParameters()[0].getAnnotation(RequestParam.class).value());

        RuntimeException failure = new RuntimeException("service failure");
        when(service.getContractOperationLogPage(20L, pageParam)).thenThrow(failure);
        assertThrows(RuntimeException.class, () -> controller.getContractOperationLogPage(20L, pageParam));
        verify(service, org.mockito.Mockito.times(2)).getContractOperationLogPage(20L, pageParam);
    }

    @Test
    void testControllerBaseMappingRemainsStable() {
        assertEquals("/project/operation-log",
                ProjectOperationLogController.class.getAnnotation(RequestMapping.class).value()[0]);
    }

    @Test
    void testContractPageFillsOnlyReturnedRecordsInOneBatch() {
        PageParam pageParam = new PageParam().setPageNo(2).setPageSize(2);
        ProjectOperationLogDO first = ProjectOperationLogDO.builder().id(12L).bizId(20L)
                .objectCode("project_contract").operatorUserId(30L).operatorDeptId(40L)
                .afterSnapshot(Collections.singletonMap("contractNo", "HT-2026")).build();
        ProjectOperationLogDO second = ProjectOperationLogDO.builder().id(11L).bizId(20L)
                .objectCode("project_contract").operatorUserId(30L).operatorDeptId(40L)
                .beforeSnapshot(Collections.singletonMap("contractNo", "HT-2025")).build();
        when(service.getContractOperationLogPage(20L, pageParam))
                .thenReturn(new PageResult<>(Arrays.asList(first, second), 8L));
        stubNames();

        PageResult<ProjectOperationLogRespVO> result = controller.getContractOperationLogPage(20L, pageParam).getData();

        assertEquals(8L, result.getTotal());
        assertEquals(12L, result.getList().get(0).getId());
        assertEquals(11L, result.getList().get(1).getId());
        assertEquals("HT-2026", result.getList().get(0).getBizNo());
        assertEquals("HT-2025", result.getList().get(1).getBizNo());
        for (ProjectOperationLogRespVO response : result.getList()) {
            assertEquals(20L, response.getBizId());
            assertEquals(30L, response.getOperatorUserId());
            assertEquals(40L, response.getOperatorDeptId());
            assertEquals("操作人员", response.getOperatorUserName());
            assertEquals("操作时部门", response.getOperatorDeptName());
        }
        verify(adminUserApi).getUserMap(Collections.singletonList(30L));
        verify(deptApi).getDeptMap(Collections.singletonList(40L));
        verifyNoMoreInteractions(adminUserApi, deptApi);
    }

    @Test
    void testAssemblerKeepsMissingNamesNullWithoutReplacingIds() {
        ProjectOperationLogRespVO missing = new ProjectOperationLogRespVO();
        missing.setOperatorUserId(31L);
        missing.setOperatorDeptId(41L);
        ProjectOperationLogRespVO optional = new ProjectOperationLogRespVO();
        PageResult<ProjectOperationLogRespVO> page = new PageResult<>(Arrays.asList(missing, optional), 2L);

        assertSame(page, responseAssembler.fill(page));

        assertEquals(31L, missing.getOperatorUserId());
        assertEquals(41L, missing.getOperatorDeptId());
        assertNull(missing.getOperatorUserName());
        assertNull(missing.getOperatorDeptName());
        assertNull(optional.getOperatorUserName());
        assertNull(optional.getOperatorDeptName());
        verify(adminUserApi).getUserMap(Collections.singletonList(31L));
        verify(deptApi).getDeptMap(Collections.singletonList(41L));
        verifyNoMoreInteractions(adminUserApi, deptApi);
    }

    @Test
    void testAssemblerSkipsLookupsForRecordsWithoutAssociations() {
        responseAssembler.fill(new PageResult<>(Collections.singletonList(new ProjectOperationLogRespVO()), 1L));

        verifyNoInteractions(adminUserApi, deptApi);
    }

    @Test
    void testNameLookupFailureIsNotConvertedToSuccessfulEmptyNames() {
        ProjectOperationLogRespVO response = new ProjectOperationLogRespVO();
        response.setOperatorUserId(30L);
        RuntimeException failure = new IllegalStateException("user lookup failed");
        when(adminUserApi.getUserMap(Collections.singletonList(30L))).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> responseAssembler.fill(new PageResult<>(Collections.singletonList(response), 1L))));
    }

    @Test
    void testRejectedBusinessQueryDoesNotLoadNames() {
        PageParam pageParam = new PageParam();
        RuntimeException failure = new IllegalStateException("record is not visible");
        when(service.getProjectOperationLogPage(10L, pageParam)).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> controller.getProjectOperationLogPage(10L, pageParam)));
        verifyNoInteractions(adminUserApi, deptApi, projectBaseMapper);
    }

    @Test
    void testAssemblerTranslatesKnownActionWithoutChangingOriginalLog() {
        ProjectOperationLogDO log = ProjectOperationLogDO.builder().id(88L).bizId(99L)
                .objectCode("project_outsourcing_issue").actionType("outsourcing_issue_create")
                .actionName("Create outsourcing issue").build();

        ProjectOperationLogRespVO response = responseAssembler.assemble(
                new PageResult<>(Collections.singletonList(log), 1L)).getList().get(0);

        assertEquals("创建外协发料单", response.getActionName());
        assertEquals("outsourcing_issue_create", response.getActionType());
        assertEquals("Create outsourcing issue", log.getActionName());
        assertEquals(99L, response.getBizId());
        verifyNoInteractions(adminUserApi, deptApi, projectBaseMapper);
    }

    private void stubNames() {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("操作人员");
        user.setDeptId(99L);
        DeptRespDTO dept = new DeptRespDTO();
        dept.setId(40L);
        dept.setName("操作时部门");
        when(adminUserApi.getUserMap(Collections.singletonList(30L)))
                .thenReturn(Collections.singletonMap(30L, user));
        when(deptApi.getDeptMap(Collections.singletonList(40L)))
                .thenReturn(Collections.singletonMap(40L, dept));
    }
}
