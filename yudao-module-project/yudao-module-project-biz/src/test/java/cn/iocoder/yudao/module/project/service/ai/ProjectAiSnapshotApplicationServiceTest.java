package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisResultMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAiTaskStatusEnum;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectAiSnapshotApplicationServiceTest extends BaseMockitoUnitTest {

    private static final LocalDate SNAPSHOT_DATE = LocalDate.of(2026, 8, 24);

    @BeforeEach
    void setTenant() {
        TenantContextHolder.setTenantId(1001L);
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @InjectMocks
    private ProjectAiSnapshotApplicationService service;

    @Mock
    private ProjectAiSnapshotLockService lockService;
    @Mock
    private ProjectAiAnalysisResultMapper resultMapper;
    @Mock
    private PermissionCommonApi permissionApi;
    @Mock
    private AdminUserService adminUserService;
    @Mock
    private ProjectAiSnapshotExecutorService snapshotExecutorService;

    @Test
    void enqueueDailySnapshotsDeduplicatesUsersWithSameScope() {
        AdminUserDO first = AdminUserDO.builder().id(11L).status(CommonStatusEnum.ENABLE.getStatus()).build();
        AdminUserDO second = AdminUserDO.builder().id(12L).status(CommonStatusEnum.ENABLE.getStatus()).build();
        AdminUserDO disabled = AdminUserDO.builder().id(13L).status(CommonStatusEnum.DISABLE.getStatus()).build();
        when(adminUserService.getUserListAll()).thenReturn(Arrays.asList(first, second, disabled));
        when(permissionApi.getDeptDataPermission(eq(11L))).thenReturn(permission(false, false, 8L));
        when(permissionApi.getDeptDataPermission(eq(12L))).thenReturn(permission(false, false, 8L));
        when(lockService.acquire(any(), eq(SNAPSHOT_DATE), eq(ProjectAiSnapshotApplicationService.DAILY_TRIGGER)))
                .thenReturn(ProjectAiAnalysisTaskDO.builder()
                        .id(1L).status(ProjectAiTaskStatusEnum.RUNNING.getStatus()).build());

        assertEquals(1, service.enqueueDailySnapshots(SNAPSHOT_DATE));

        verify(permissionApi, never()).getDeptDataPermission(eq(13L));
        verify(lockService).acquire(any(), eq(SNAPSHOT_DATE), eq(ProjectAiSnapshotApplicationService.DAILY_TRIGGER));
    }

    @Test
    void enqueueDailySnapshotsFailsLoudWhenUsersCannotBeEnumerated() {
        when(adminUserService.getUserListAll()).thenReturn(null);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.enqueueDailySnapshots(SNAPSHOT_DATE));
        assertEquals(ProjectAiSnapshotApplicationService.SNAPSHOT_EXECUTION_FAILED, exception.getMessage());
        assertNull(exception.getCause());
        verify(lockService, never()).acquire(any(), any(), any());
    }

    @Test
    void enqueueDailySnapshotsDoesNotExposeUserEnumerationFailure() {
        when(adminUserService.getUserListAll())
                .thenThrow(new IllegalStateException("secret-value-from-provider"));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.enqueueDailySnapshots(SNAPSHOT_DATE));

        assertEquals(ProjectAiSnapshotApplicationService.SNAPSHOT_EXECUTION_FAILED, exception.getMessage());
        assertNull(exception.getCause());
        verify(lockService, never()).acquire(any(), any(), any());
    }

    @Test
    void scopeHashIsStableForDifferentDepartmentOrder() {
        ProjectAiSnapshotApplicationService.SnapshotScope first =
                service.buildSnapshotScope(1001L, 11L, permission(false, false, 9L, 2L));
        ProjectAiSnapshotApplicationService.SnapshotScope second =
                service.buildSnapshotScope(1001L, 11L, permission(false, false, 2L, 9L));

        assertEquals(first.getScopeKey(), second.getScopeKey());
    }

    @Test
    void selfScopesForDifferentUsersDoNotShareSnapshotIdentity() {
        ProjectAiSnapshotApplicationService.SnapshotScope first =
                service.buildSnapshotScope(1001L, 11L, permission(false, true, 8L));
        ProjectAiSnapshotApplicationService.SnapshotScope second =
                service.buildSnapshotScope(1001L, 12L, permission(false, true, 8L));

        org.junit.jupiter.api.Assertions.assertNotEquals(first.getScopeKey(), second.getScopeKey());
    }

    @Test
    void failSnapshotRejectsNonCanonicalErrorMessageBeforePersistence() {
        ProjectAiAnalysisTaskDO running = ProjectAiAnalysisTaskDO.builder()
                .id(1L).status(ProjectAiTaskStatusEnum.RUNNING.getStatus()).build();

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.failSnapshot(running, "secret-value-from-provider"));

        assertEquals(ProjectAiSnapshotApplicationService.SNAPSHOT_EXECUTION_FAILED, exception.getMessage());
        assertNull(exception.getCause());
        verify(lockService, never()).transitionToTerminal(any(), any(), any());
    }

    @Test
    void completeSnapshotAppendsResultForEachRunVersion() {
        ProjectAiAnalysisTaskDO previous = ProjectAiAnalysisTaskDO.builder()
                .id(40L).bizType("AI_ANALYSIS").bizId(0L).build();
        ProjectAiAnalysisTaskDO refreshed = ProjectAiAnalysisTaskDO.builder()
                .id(41L).bizType("AI_ANALYSIS").bizId(0L).build();
        when(lockService.transitionToTerminal(any(), eq(ProjectAiTaskStatusEnum.SUCCESS), isNull()))
                .thenReturn(true);

        service.completeSnapshot(previous, ProjectAiTaskStatusEnum.SUCCESS, "old",
                java.util.Collections.emptyMap(), java.util.Collections.emptyMap());
        service.completeSnapshot(refreshed, ProjectAiTaskStatusEnum.SUCCESS, "new",
                java.util.Collections.emptyMap(), java.util.Collections.emptyMap());

        ArgumentCaptor<ProjectAiAnalysisResultDO> results = ArgumentCaptor.forClass(ProjectAiAnalysisResultDO.class);
        verify(resultMapper, times(2)).insert(results.capture());
        assertEquals(40L, results.getAllValues().get(0).getTaskId());
        assertEquals(41L, results.getAllValues().get(1).getTaskId());
    }

    @Test
    void completeSnapshotDoesNotAppendResultAfterTerminalTransitionWasLost() {
        ProjectAiAnalysisTaskDO running = ProjectAiAnalysisTaskDO.builder()
                .id(42L).bizType("AI_ANALYSIS").bizId(0L).build();
        when(lockService.transitionToTerminal(eq(running), eq(ProjectAiTaskStatusEnum.SUCCESS), isNull()))
                .thenReturn(false);

        assertFalse(service.completeSnapshot(running, ProjectAiTaskStatusEnum.SUCCESS, "summary",
                java.util.Collections.emptyMap(), java.util.Collections.emptyMap()));

        verify(resultMapper, never()).insert(any(ProjectAiAnalysisResultDO.class));
    }

    private DeptDataPermissionRespDTO permission(boolean all, boolean self, Long... deptIds) {
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO();
        permission.setAll(all);
        permission.setSelf(self);
        permission.setDeptIds(new java.util.LinkedHashSet<>(Arrays.asList(deptIds)));
        return permission;
    }

}
