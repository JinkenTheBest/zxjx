package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessHandoverRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectProcessHandoverResponseAssemblerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectProcessHandoverResponseAssembler assembler;
    @Spy
    private ProjectResponseNameAssembler projectNameAssembler = new ProjectResponseNameAssembler();
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectProcessTaskMapper processTaskMapper;
    @Mock
    private AdminUserApi adminUserApi;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(projectNameAssembler, "projectBaseMapper", projectBaseMapper);
    }

    @Test
    void assemble_mapsDistinctTaskAndUserIdsAndPreservesReviewHistory() {
        ProjectProcessHandoverReviewDO first = review(9L);
        ProjectProcessHandoverReviewDO second = review(8L);
        Map<Long, AdminUserRespDTO> users = new HashMap<>();
        users.put(30L, user(30L, "提交人"));
        users.put(40L, user(40L, "历史审核人"));
        when(adminUserApi.getUserMap(Arrays.asList(30L, 40L))).thenReturn(users);
        when(processTaskMapper.selectNamesByAuthorizedIds(Arrays.asList(20L, 21L)))
                .thenReturn(Arrays.asList(ProjectProcessTaskDO.builder().id(20L).projectId(10L)
                                .processName("装配").ownerUserId(999L).build(),
                        ProjectProcessTaskDO.builder().id(21L).projectId(10L).processName("试验").build()));
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(10L).projectName("检修项目").build()));

        List<ProjectProcessHandoverRespVO> result = assembler.assemble(Arrays.asList(first, second));

        assertEquals(Arrays.asList(9L, 8L), Arrays.asList(result.get(0).getId(), result.get(1).getId()));
        for (ProjectProcessHandoverRespVO response : result) {
            assertEquals("检修项目", response.getProjectName());
            assertEquals("装配", response.getPreviousTaskName());
            assertEquals("试验", response.getNextTaskName());
            assertEquals("提交人", response.getSubmittedByName());
            assertEquals("历史审核人", response.getReviewerUserName());
            assertEquals(20L, response.getPreviousTaskId());
            assertEquals(21L, response.getNextTaskId());
            assertEquals(30L, response.getSubmittedBy());
            assertEquals(40L, response.getReviewerUserId());
            assertEquals(2, response.getReviewRound());
            assertEquals("rejected", response.getStatus());
            assertEquals(first.getSubmittedAt(), response.getSubmittedAt());
            assertEquals(first.getReviewedAt(), response.getReviewedAt());
            assertEquals("尺寸不符", response.getRejectReason());
            assertEquals("请返工", response.getReviewRemark());
            assertEquals(first.getAttachmentUrls(), response.getAttachmentUrls());
        }
        verify(processTaskMapper).selectNamesByAuthorizedIds(Arrays.asList(20L, 21L));
        verify(adminUserApi).getUserMap(Arrays.asList(30L, 40L));
        verify(projectBaseMapper).selectNamesByAuthorizedIds(Collections.singletonList(10L));
        verifyNoMoreInteractions(processTaskMapper, adminUserApi, projectBaseMapper);
    }

    @Test
    void assemble_emptyRecordsAndNullRelationsDoNotQuery() {
        assertTrue(assembler.assemble(Collections.emptyList()).isEmpty());
        ProjectProcessHandoverRespVO response = assembler.assemble(Collections.singletonList(
                ProjectProcessHandoverReviewDO.builder().id(9L).build())).get(0);
        assertEquals(9L, response.getId());
        assertNull(response.getReviewerUserName());
        verifyNoInteractions(processTaskMapper, adminUserApi, projectBaseMapper);
    }

    @Test
    void assemble_unavailableTasksAndUsersRemainUnnamedWithoutChangingHistory() {
        when(processTaskMapper.selectNamesByAuthorizedIds(Arrays.asList(20L, 21L))).thenReturn(Collections.emptyList());
        when(adminUserApi.getUserMap(Arrays.asList(30L, 40L))).thenReturn(Collections.emptyMap());
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L)))
                .thenReturn(Collections.emptyList());

        ProjectProcessHandoverRespVO response = assembler.assemble(Collections.singletonList(review(9L))).get(0);

        assertNull(response.getPreviousTaskName());
        assertNull(response.getNextTaskName());
        assertNull(response.getSubmittedByName());
        assertNull(response.getReviewerUserName());
        assertNull(response.getProjectName());
        assertEquals(40L, response.getReviewerUserId());
        assertEquals("rejected", response.getStatus());
        verify(processTaskMapper).selectNamesByAuthorizedIds(Arrays.asList(20L, 21L));
        verifyNoMoreInteractions(processTaskMapper);
    }

    @Test
    void assemble_lookupFailurePropagates() {
        IllegalStateException failure = new IllegalStateException("query failed");
        when(processTaskMapper.selectNamesByAuthorizedIds(Arrays.asList(20L, 21L))).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> assembler.assemble(Collections.singletonList(review(9L)))));
    }

    private AdminUserRespDTO user(Long id, String name) {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(id);
        user.setNickname(name);
        return user;
    }

    private ProjectProcessHandoverReviewDO review(Long id) {
        return ProjectProcessHandoverReviewDO.builder().id(id).projectId(10L)
                .previousTaskId(20L).nextTaskId(21L).submittedBy(30L).reviewerUserId(40L)
                .reviewRound(2).status("rejected").submittedAt(LocalDateTime.of(2026, 8, 30, 10, 0))
                .reviewedAt(LocalDateTime.of(2026, 8, 31, 10, 0)).rejectReason("尺寸不符")
                .reviewRemark("请返工").attachmentUrls(Collections.singletonList("/handover.jpg")).build();
    }
}
