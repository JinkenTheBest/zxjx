package cn.iocoder.yudao.module.project.service.approval;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskRespVO;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectApprovalResponseNameAssemblerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectApprovalResponseNameAssembler assembler;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;

    @Test
    void fill_batchesNamesAndPreservesApplicationIdsAmountsOrderAndTotal() {
        ProjectApprovalTaskRespVO first = application(9L);
        ProjectApprovalTaskRespVO second = application(8L);
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("申请人");
        user.setDeptId(999L);
        DeptRespDTO dept = new DeptRespDTO();
        dept.setId(40L);
        dept.setName("申请部门");
        when(adminUserApi.getUserMap(Collections.singletonList(30L)))
                .thenReturn(Collections.singletonMap(30L, user));
        when(deptApi.getDeptMap(Collections.singletonList(40L)))
                .thenReturn(Collections.singletonMap(40L, dept));
        PageResult<ProjectApprovalTaskRespVO> page = new PageResult<>(Arrays.asList(first, second), 21L);

        assertSame(page, assembler.fill(page));

        assertEquals(21L, page.getTotal());
        assertEquals(Arrays.asList(9L, 8L), Arrays.asList(first.getApplicationId(), second.getApplicationId()));
        for (ProjectApprovalTaskRespVO row : page.getList()) {
            assertEquals("申请人", row.getApplicantUserName());
            assertEquals("申请部门", row.getApplicantDeptName());
            assertEquals(30L, row.getApplicantUserId());
            assertEquals(40L, row.getApplicantDeptId());
            assertEquals("processing", row.getApprovalStatus());
            assertEquals(new BigDecimal("123.45"), row.getAmount());
        }
        verify(adminUserApi).getUserMap(Collections.singletonList(30L));
        verify(deptApi).getDeptMap(Collections.singletonList(40L));
        verifyNoMoreInteractions(adminUserApi, deptApi);
    }

    @Test
    void fill_emptyOrUnlinkedResponseDoesNotQuery() {
        assertNull(assembler.fill((ProjectApprovalTaskRespVO) null));
        PageResult<ProjectApprovalTaskRespVO> page = new PageResult<>(Collections.emptyList(), 0L);
        assertSame(page, assembler.fill(page));
        ProjectApprovalTaskRespVO response = new ProjectApprovalTaskRespVO().setApplicationId(9L);
        assertSame(response, assembler.fill(response));
        assertNull(response.getApplicantUserName());
        assertNull(response.getApplicantDeptName());
        verifyNoInteractions(adminUserApi, deptApi);
    }

    @Test
    void fill_unavailableNamesRemainNullWithoutFallbackLookup() {
        when(adminUserApi.getUserMap(Collections.singletonList(30L))).thenReturn(Collections.emptyMap());
        when(deptApi.getDeptMap(Collections.singletonList(40L))).thenReturn(Collections.emptyMap());

        ProjectApprovalTaskRespVO response = assembler.fill(application(9L));

        assertNull(response.getApplicantUserName());
        assertNull(response.getApplicantDeptName());
        assertEquals(30L, response.getApplicantUserId());
        assertEquals(40L, response.getApplicantDeptId());
        verify(adminUserApi).getUserMap(Collections.singletonList(30L));
        verify(deptApi).getDeptMap(Collections.singletonList(40L));
        verifyNoMoreInteractions(adminUserApi, deptApi);
    }

    @Test
    void fill_queryFailurePropagates() {
        IllegalStateException failure = new IllegalStateException("user query failed");
        when(adminUserApi.getUserMap(Collections.singletonList(30L))).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class, () -> assembler.fill(application(9L))));
    }

    private ProjectApprovalTaskRespVO application(Long id) {
        return new ProjectApprovalTaskRespVO().setApplicationId(id).setApplicantUserId(30L)
                .setApplicantDeptId(40L).setApprovalStatus("processing").setAmount(new BigDecimal("123.45"));
    }
}
