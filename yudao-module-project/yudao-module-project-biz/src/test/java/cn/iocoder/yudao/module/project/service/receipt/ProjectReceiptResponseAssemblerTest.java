package cn.iocoder.yudao.module.project.service.receipt;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.receipt.vo.ProjectReceiptRecordRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectReceiptResponseAssemblerTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectReceiptResponseAssembler assembler;
    @Mock private ProjectBaseMapper projectBaseMapper;

    @Test
    void fillPage_keepsAuthorizedRecordsAndReadsOnlyTheirProjectIds() {
        ProjectReceiptRecordRespVO first = new ProjectReceiptRecordRespVO().setId(1L).setProjectId(10L);
        ProjectReceiptRecordRespVO second = new ProjectReceiptRecordRespVO().setId(2L).setProjectId(10L);
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L))).thenReturn(
                Collections.singletonList(ProjectBaseDO.builder().id(10L).projectCode("XM-2026-001").projectName("维修项目").build()));
        PageResult<ProjectReceiptRecordRespVO> page = new PageResult<>(Arrays.asList(first, second), 8L);
        assertSame(page, assembler.fill(page));
        assertEquals("XM-2026-001", first.getProjectCode());
        assertEquals("维修项目", second.getProjectName());
        assertEquals(10L, first.getProjectId());
        assertEquals(8L, page.getTotal());
        verify(projectBaseMapper).selectNamesByAuthorizedIds(Collections.singletonList(10L));
        verifyNoMoreInteractions(projectBaseMapper);
    }

    @Test
    void fillMissingProject_doesNotUseInternalIdAsBusinessCode() {
        ProjectReceiptRecordRespVO response = new ProjectReceiptRecordRespVO().setProjectId(10L);
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L))).thenReturn(Collections.emptyList());
        assertSame(response, assembler.fill(response));
        assertNull(response.getProjectCode());
        assertEquals(10L, response.getProjectId());
    }
}
