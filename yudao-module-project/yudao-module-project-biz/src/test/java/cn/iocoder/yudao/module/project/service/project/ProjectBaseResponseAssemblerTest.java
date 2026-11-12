package cn.iocoder.yudao.module.project.service.project;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.contract.ProjectContractDO;
import cn.iocoder.yudao.module.project.dal.mysql.contract.ProjectContractMapper;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ProjectBaseResponseAssemblerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectBaseResponseAssembler assembler;
    @Mock
    private cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper projectProcessTaskMapper;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;
    @Mock
    private ProjectContractMapper projectContractMapper;

    @Mock
    private cn.iocoder.yudao.module.project.service.customer.ProjectCustomerAssociationService customerAssociationService;
    @Mock
    private cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper projectWorkReportMapper;
    @Mock
    private ProjectAcceptanceProgressQuery projectAcceptanceProgressQuery;

    @Test
    void fill_batchesGeneratedQuantityLocksWithoutLockingOtherProjects() {
        ProjectBaseRespVO first = new ProjectBaseRespVO(); first.setId(100L);
        ProjectBaseRespVO second = new ProjectBaseRespVO(); second.setId(101L);
        when(projectProcessTaskMapper.selectGeneratedProjectIds(Arrays.asList(100L, 101L)))
                .thenReturn(Collections.singletonList(cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO.builder().projectId(100L).build()));
        assembler.fill(Arrays.asList(first, second));
        assertEquals(true, first.getProcessQuantityLocked());
        assertEquals(false, second.getProcessQuantityLocked());
        verify(projectProcessTaskMapper).selectGeneratedProjectIds(Arrays.asList(100L, 101L));
        verifyNoMoreInteractions(projectProcessTaskMapper);
    }

    @Test
    void fill_batchesReferencedNamesWithoutChangingRowsOrValues() {
        ProjectBaseRespVO first = response(100L);
        ProjectBaseRespVO second = response(101L);
        List<ProjectBaseRespVO> rows = Arrays.asList(first, second);
        AdminUserRespDTO user = new AdminUserRespDTO().setId(10L).setNickname("张工");
        DeptRespDTO dept = new DeptRespDTO().setId(20L).setName("技术部");
        when(adminUserApi.getUserMap(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonMap(10L, user));
        when(deptApi.getDeptMap(Collections.singletonList(20L)))
                .thenReturn(Collections.singletonMap(20L, dept));
        when(projectContractMapper.selectList(ArgumentMatchers.<SFunction<ProjectContractDO, ?>>any(),
                eq(Collections.singletonList(30L))))
                .thenReturn(Collections.singletonList(ProjectContractDO.builder().id(30L).contractNo("HT-001").build()));

        assembler.fill(rows);

        assertEquals(Arrays.asList(first, second), rows);
        assertEquals(100L, first.getId());
        assertEquals(101L, second.getId());
        for (ProjectBaseRespVO row : rows) {
            assertEquals("张工", row.getOwnerUserName());
            assertEquals("技术部", row.getOwnerDeptName());
            assertEquals("HT-001", row.getContractNo());
            assertEquals(10L, row.getOwnerUserId());
            assertEquals(20L, row.getOwnerDeptId());
            assertEquals(30L, row.getContractId());
            assertEquals(new BigDecimal("12.5000"), row.getProductQty());
            assertEquals("opened", row.getStatus());
        }
        verify(adminUserApi).getUserMap(Collections.singletonList(10L));
        verify(deptApi).getDeptMap(Collections.singletonList(20L));
        verify(projectContractMapper).selectList(ArgumentMatchers.<SFunction<ProjectContractDO, ?>>any(),
                eq(Collections.singletonList(30L)));
        verifyNoMoreInteractions(adminUserApi, deptApi, projectContractMapper);
    }

    @Test
    void fill_missingReferencesLeaveNamesAbsentAndKeepIds() {
        ProjectBaseRespVO row = response(100L);
        when(adminUserApi.getUserMap(Collections.singletonList(10L))).thenReturn(Collections.emptyMap());
        when(deptApi.getDeptMap(Collections.singletonList(20L))).thenReturn(Collections.emptyMap());
        when(projectContractMapper.selectList(ArgumentMatchers.<SFunction<ProjectContractDO, ?>>any(),
                eq(Collections.singletonList(30L))))
                .thenReturn(Collections.emptyList());

        assembler.fill(Collections.singletonList(row));

        assertNull(row.getOwnerUserName());
        assertNull(row.getOwnerDeptName());
        assertNull(row.getContractNo());
        assertEquals(10L, row.getOwnerUserId());
        assertEquals(20L, row.getOwnerDeptId());
        assertEquals(30L, row.getContractId());
    }

    @Test
    void fill_emptyOrUnassociatedRowsDoNotQuery() {
        assembler.fill(Collections.emptyList());
        assembler.fill(Collections.singletonList(new ProjectBaseRespVO()));

        verifyNoInteractions(adminUserApi, deptApi, projectContractMapper);
    }

    @Test
    void fill_lookupFailureIsNotHidden() {
        IllegalStateException failure = new IllegalStateException("user lookup failed");
        when(adminUserApi.getUserMap(Collections.singletonList(10L))).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> assembler.fill(Collections.singletonList(response(100L)))));
    }

    private ProjectBaseRespVO response(Long id) {
        ProjectBaseRespVO row = new ProjectBaseRespVO();
        row.setId(id);
        row.setOwnerUserId(10L);
        row.setOwnerDeptId(20L);
        row.setContractId(30L);
        row.setProductQty(new BigDecimal("12.5000"));
        row.setStatus("opened");
        return row;
    }
}
