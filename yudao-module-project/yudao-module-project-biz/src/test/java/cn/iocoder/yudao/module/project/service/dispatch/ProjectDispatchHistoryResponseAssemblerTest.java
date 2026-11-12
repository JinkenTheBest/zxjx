package cn.iocoder.yudao.module.project.service.dispatch;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.dispatch.vo.ProjectDispatchHistoryRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectDispatchHistoryResponseAssemblerTest extends BaseMockitoUnitTest {

    @Mock private cn.iocoder.yudao.module.project.dal.mysql.labor.ProjectProcessLaborMapper processLaborMapper;

    @InjectMocks
    private ProjectDispatchHistoryResponseAssembler assembler;
    @Mock
    private ProjectProcessTaskMapper processTaskMapper;

    @Test
    void fill_batchesProcessNamesAndKeepsStoredNamesSnapshotsAndPageOrder() {
        ProjectDispatchHistoryRespVO first = history(9L);
        ProjectDispatchHistoryRespVO second = history(8L);
        when(processTaskMapper.selectBatchIds(Collections.singletonList(20L)))
                .thenReturn(Collections.singletonList(ProjectProcessTaskDO.builder().id(20L)
                        .processName("装配").ownerUserId(999L).build()));
        PageResult<ProjectDispatchHistoryRespVO> page = new PageResult<>(Arrays.asList(first, second), 21L);

        assertSame(page, assembler.fill(page));

        assertEquals(21L, page.getTotal());
        assertEquals(Arrays.asList(9L, 8L), Arrays.asList(first.getId(), second.getId()));
        for (ProjectDispatchHistoryRespVO row : page.getList()) {
            assertEquals("装配", row.getProcessName());
            assertEquals(20L, row.getProcessTaskId());
            assertEquals("原部门快照", row.getFromOwnerDeptName());
            assertEquals("原负责人快照", row.getFromOwnerUserName());
            assertEquals("新部门快照", row.getToOwnerDeptName());
            assertEquals("新负责人快照", row.getToOwnerUserName());
            assertEquals("操作人快照", row.getOperatorUserName());
            assertEquals(new BigDecimal("42.5000"), row.getTransferProgress());
            assertEquals(Collections.singletonMap("ownerUserId", 30L), row.getBeforeSnapshot());
        }
        verify(processTaskMapper).selectBatchIds(Collections.singletonList(20L));
        verifyNoMoreInteractions(processTaskMapper);
    }

    @Test
    void fill_emptyOrUnlinkedHistoryDoesNotQuery() {
        assertNull(assembler.fill((ProjectDispatchHistoryRespVO) null));
        PageResult<ProjectDispatchHistoryRespVO> page = new PageResult<>(Collections.emptyList(), 0L);
        assertSame(page, assembler.fill(page));
        ProjectDispatchHistoryRespVO row = new ProjectDispatchHistoryRespVO();
        assertSame(row, assembler.fill(row));
        assertNull(row.getProcessName());
        verifyNoInteractions(processTaskMapper);
    }

    @Test
    void fill_unavailableProcessDoesNotInventNameOrRetryWithoutScope() {
        when(processTaskMapper.selectBatchIds(Collections.singletonList(20L))).thenReturn(Collections.emptyList());

        ProjectDispatchHistoryRespVO row = assembler.fill(history(9L));

        assertNull(row.getProcessName());
        assertEquals(20L, row.getProcessTaskId());
        assertEquals("操作人快照", row.getOperatorUserName());
        verify(processTaskMapper).selectBatchIds(Collections.singletonList(20L));
        verifyNoMoreInteractions(processTaskMapper);
    }

    @Test
    void fill_queryFailurePropagates() {
        IllegalStateException failure = new IllegalStateException("process query failed");
        when(processTaskMapper.selectBatchIds(Collections.singletonList(20L))).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class, () -> assembler.fill(history(9L))));
    }

    private ProjectDispatchHistoryRespVO history(Long id) {
        ProjectDispatchHistoryRespVO row = new ProjectDispatchHistoryRespVO();
        row.setId(id);
        row.setProcessTaskId(20L);
        row.setFromOwnerDeptName("原部门快照");
        row.setFromOwnerUserName("原负责人快照");
        row.setToOwnerDeptName("新部门快照");
        row.setToOwnerUserName("新负责人快照");
        row.setOperatorUserName("操作人快照");
        row.setTransferProgress(new BigDecimal("42.5000"));
        row.setBeforeSnapshot(Collections.singletonMap("ownerUserId", 30L));
        return row;
    }
}
