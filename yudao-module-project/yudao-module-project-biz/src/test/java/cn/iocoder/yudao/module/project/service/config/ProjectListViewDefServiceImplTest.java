package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListViewDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListViewDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListViewDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectObjectDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectListViewDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.LIST_VIEW_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.LIST_VIEW_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OBJECT_DEF_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectListViewDefServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectListViewDefServiceImpl projectListViewDefService;

    @Mock
    private ProjectListViewDefMapper projectListViewDefMapper;
    @Mock
    private ProjectObjectDefMapper projectObjectDefMapper;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @Test
    void testCreateListViewDef_successWithDefaults() {
        ProjectListViewDefSaveReqVO reqVO = saveReqVO()
                .setOwnerType(null)
                .setDefaultFlag(null)
                .setPageSize(null);
        when(projectObjectDefMapper.selectByObjectCode(eq("cost_apply")))
                .thenReturn(ProjectObjectDefDO.builder().id(10L).build());
        doAnswer(invocation -> {
            ProjectListViewDefDO listViewDef = invocation.getArgument(0);
            listViewDef.setId(100L);
            return 1;
        }).when(projectListViewDefMapper).insert(any(ProjectListViewDefDO.class));

        Long id = projectListViewDefService.createListViewDef(reqVO);

        assertEquals(100L, id);
        ArgumentCaptor<ProjectListViewDefDO> captor = ArgumentCaptor.forClass(ProjectListViewDefDO.class);
        verify(projectListViewDefMapper).insert(captor.capture());
        ProjectListViewDefDO inserted = captor.getValue();
        assertEquals("cost_apply", inserted.getObjectCode());
        assertEquals("cost_apply_list", inserted.getViewCode());
        assertEquals("Cost Apply List", inserted.getViewName());
        assertEquals("list", inserted.getScene());
        assertEquals(0, inserted.getOwnerType());
        assertFalse(inserted.getDefaultFlag());
        assertEquals(20, inserted.getPageSize());
    }

    @Test
    void testCreateListViewDef_objectNotExists() {
        assertServiceException(() -> projectListViewDefService.createListViewDef(saveReqVO()),
                OBJECT_DEF_NOT_EXISTS);
        verify(projectListViewDefMapper, never()).insert(any(ProjectListViewDefDO.class));
    }

    @Test
    void testCreateListViewDef_duplicateCode() {
        ProjectListViewDefSaveReqVO reqVO = saveReqVO();
        when(projectObjectDefMapper.selectByObjectCode(eq("cost_apply")))
                .thenReturn(ProjectObjectDefDO.builder().id(10L).build());
        when(projectListViewDefMapper.selectByViewCode(eq("cost_apply_list")))
                .thenReturn(ProjectListViewDefDO.builder().id(99L).build());

        assertServiceException(() -> projectListViewDefService.createListViewDef(reqVO),
                LIST_VIEW_CODE_DUPLICATE);
        verify(projectListViewDefMapper, never()).insert(any(ProjectListViewDefDO.class));
    }

    @Test
    void testUpdateListViewDef_success() {
        ProjectListViewDefSaveReqVO reqVO = saveReqVO().setId(100L)
                .setViewName("Cost Apply Approval List")
                .setScene("approve")
                .setOwnerType(1)
                .setOwnerId(20L)
                .setDefaultFlag(true)
                .setPageSize(50);
        when(projectListViewDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectListViewDefDO.builder().id(100L).build());
        when(projectObjectDefMapper.selectByObjectCode(eq("cost_apply")))
                .thenReturn(ProjectObjectDefDO.builder().id(10L).build());
        when(projectListViewDefMapper.updateById(any(ProjectListViewDefDO.class))).thenReturn(1);

        projectListViewDefService.updateListViewDef(reqVO);

        ArgumentCaptor<ProjectListViewDefDO> captor = ArgumentCaptor.forClass(ProjectListViewDefDO.class);
        verify(projectListViewDefMapper).updateById(captor.capture());
        assertEquals(100L, captor.getValue().getId());
        assertEquals("Cost Apply Approval List", captor.getValue().getViewName());
        assertEquals("approve", captor.getValue().getScene());
        assertEquals(1, captor.getValue().getOwnerType());
        assertEquals(20L, captor.getValue().getOwnerId());
        assertEquals(Boolean.TRUE, captor.getValue().getDefaultFlag());
        assertEquals(50, captor.getValue().getPageSize());
    }

    @Test
    void testUpdateListViewDef_notExists() {
        ProjectListViewDefSaveReqVO reqVO = saveReqVO().setId(100L);

        assertServiceException(() -> projectListViewDefService.updateListViewDef(reqVO),
                LIST_VIEW_NOT_EXISTS);
        verify(projectListViewDefMapper, never()).updateById(any(ProjectListViewDefDO.class));
    }

    @Test
    void testUpdateListViewDef_duplicateOtherId() {
        ProjectListViewDefSaveReqVO reqVO = saveReqVO().setId(100L);
        when(projectListViewDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectListViewDefDO.builder().id(100L).build());
        when(projectObjectDefMapper.selectByObjectCode(eq("cost_apply")))
                .thenReturn(ProjectObjectDefDO.builder().id(10L).build());
        when(projectListViewDefMapper.selectByViewCode(eq("cost_apply_list")))
                .thenReturn(ProjectListViewDefDO.builder().id(101L).build());

        assertServiceException(() -> projectListViewDefService.updateListViewDef(reqVO),
                LIST_VIEW_CODE_DUPLICATE);
        verify(projectListViewDefMapper, never()).updateById(any(ProjectListViewDefDO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateListViewDef_nonSingleAffectedRowsFails(int actualRows) {
        ProjectListViewDefSaveReqVO reqVO = saveReqVO().setId(100L);
        when(projectListViewDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectListViewDefDO.builder().id(100L).build());
        when(projectObjectDefMapper.selectByObjectCode(eq("cost_apply")))
                .thenReturn(ProjectObjectDefDO.builder().id(10L).build());
        when(projectListViewDefMapper.updateById(any(ProjectListViewDefDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectListViewDefService.updateListViewDef(reqVO),
                "updateListViewDef", actualRows);
    }

    @Test
    void testDeleteListViewDef_logsCompleteSnapshotAfterDelete() {
        List<String> filterStatuses = new ArrayList<>(Collections.singletonList("draft"));
        Map<String, Object> filterConfig = new LinkedHashMap<>();
        filterConfig.put("statuses", filterStatuses);
        List<String> sortFields = new ArrayList<>(Collections.singletonList("createTime"));
        Map<String, Object> sortConfig = new LinkedHashMap<>();
        sortConfig.put("fields", sortFields);
        ProjectListViewDefDO listViewDef = ProjectListViewDefDO.builder()
                .id(100L)
                .objectCode("cost_apply")
                .viewCode("cost_apply_list")
                .viewName("Cost Apply List")
                .scene("list")
                .ownerType(1)
                .ownerId(20L)
                .defaultFlag(true)
                .filterConfig(filterConfig)
                .sortConfig(sortConfig)
                .pageSize(50)
                .build();
        when(projectListViewDefMapper.selectByIdForUpdate(eq(100L)))
                .thenReturn(listViewDef);
        doAnswer(invocation -> {
            filterStatuses.set(0, "mutated after snapshot");
            sortFields.set(0, "mutated after snapshot");
            return 1;
        }).when(projectListViewDefMapper).deleteById(eq(100L));
        String reason = supplementaryText(500);

        projectListViewDefService.deleteListViewDef(100L, 30L, "\u00a0" + reason + "\u2003");

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder inOrder = inOrder(projectListViewDefMapper, projectOperationLogService);
        inOrder.verify(projectListViewDefMapper).selectByIdForUpdate(eq(100L));
        inOrder.verify(projectListViewDefMapper).deleteById(eq(100L));
        inOrder.verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_list_view_def", log.getObjectCode());
        assertEquals(100L, log.getBizId());
        assertEquals("list_view_def_delete", log.getActionType());
        assertEquals("删除列表视图定义", log.getActionName());
        assertEquals(reason, log.getReason());
        assertEquals(30L, log.getOperatorUserId());
        assertEquals(100L, log.getBeforeSnapshot().get("id"));
        assertEquals("cost_apply", log.getBeforeSnapshot().get("objectCode"));
        assertEquals("cost_apply_list", log.getBeforeSnapshot().get("viewCode"));
        assertEquals("Cost Apply List", log.getBeforeSnapshot().get("viewName"));
        assertEquals("list", log.getBeforeSnapshot().get("scene"));
        assertEquals(1, log.getBeforeSnapshot().get("ownerType"));
        assertEquals(20L, log.getBeforeSnapshot().get("ownerId"));
        assertEquals(Boolean.TRUE, log.getBeforeSnapshot().get("defaultFlag"));
        Map<?, ?> snapshotFilter = (Map<?, ?>) log.getBeforeSnapshot().get("filterConfig");
        Map<?, ?> snapshotSort = (Map<?, ?>) log.getBeforeSnapshot().get("sortConfig");
        assertEquals(Collections.singletonList("draft"), snapshotFilter.get("statuses"));
        assertEquals(Collections.singletonList("createTime"), snapshotSort.get("fields"));
        assertEquals(50, log.getBeforeSnapshot().get("pageSize"));
        assertEquals(Collections.singletonMap("deleted", true), log.getAfterSnapshot());
    }

    @Test
    void testDeleteListViewDef_notExists() {
        assertServiceException(() -> projectListViewDefService.deleteListViewDef(100L, 30L, "cleanup"),
                LIST_VIEW_NOT_EXISTS);
        verify(projectListViewDefMapper, never()).deleteById(any(Long.class));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteListViewDef_nonSingleAffectedRowsFailsWithoutSuccessLog(int actualRows) {
        when(projectListViewDefMapper.selectByIdForUpdate(eq(100L)))
                .thenReturn(ProjectListViewDefDO.builder().id(100L).build());
        when(projectListViewDefMapper.deleteById(eq(100L))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectListViewDefService.deleteListViewDef(100L, 30L, "cleanup"),
                "deleteListViewDef", actualRows);

        verify(projectListViewDefMapper).deleteById(eq(100L));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " \t ", "\u00a0\u2003"})
    void testDeleteListViewDef_blankReasonFailsBeforeLookup(String reason) {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectListViewDefService.deleteListViewDef(100L, 30L, reason));

        assertEquals("reason cannot be blank", failure.getMessage());
        verifyNoInteractions(projectListViewDefMapper, projectObjectDefMapper, projectOperationLogService);
    }

    @Test
    void testDeleteListViewDef_reasonOver500CodePointsFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectListViewDefService.deleteListViewDef(100L, 30L, supplementaryText(501)));

        assertEquals("reason cannot exceed 500 code points", failure.getMessage());
        verifyNoInteractions(projectListViewDefMapper, projectObjectDefMapper, projectOperationLogService);
    }

    @Test
    void testDeleteListViewDef_missingOperatorFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectListViewDefService.deleteListViewDef(100L, null, "cleanup"));

        assertEquals("operatorUserId cannot be null", failure.getMessage());
        verifyNoInteractions(projectListViewDefMapper, projectObjectDefMapper, projectOperationLogService);
    }

    @Test
    void testGetListViewDef_notExists() {
        assertServiceException(() -> projectListViewDefService.getListViewDef(100L),
                LIST_VIEW_NOT_EXISTS);
    }

    @Test
    void testGetListViewDefPage_delegatesMapper() {
        ProjectListViewDefPageReqVO reqVO = new ProjectListViewDefPageReqVO()
                .setObjectCode("cost_apply")
                .setViewCode("cost_apply_list")
                .setViewName("Cost Apply")
                .setScene("list")
                .setOwnerType(0)
                .setDefaultFlag(false);
        PageResult<ProjectListViewDefDO> pageResult = new PageResult<>(
                Collections.singletonList(ProjectListViewDefDO.builder().id(100L).build()), 1L);
        when(projectListViewDefMapper.selectPage(eq(reqVO))).thenReturn(pageResult);

        PageResult<ProjectListViewDefDO> result = projectListViewDefService.getListViewDefPage(reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(100L, result.getList().get(0).getId());
        verify(projectListViewDefMapper).selectPage(eq(reqVO));
    }

    private ProjectListViewDefSaveReqVO saveReqVO() {
        return new ProjectListViewDefSaveReqVO()
                .setObjectCode("cost_apply")
                .setViewCode("cost_apply_list")
                .setViewName("Cost Apply List")
                .setScene("list")
                .setOwnerType(0)
                .setDefaultFlag(false)
                .setFilterConfig(Collections.singletonMap("status", "draft"))
                .setSortConfig(Collections.singletonMap("createTime", "desc"))
                .setPageSize(20);
    }

    private static void assertPersistenceFailure(Runnable action, String operation, int actualRows) {
        IllegalStateException failure = assertThrows(IllegalStateException.class, action::run);
        assertEquals("Persistence write failed: operation=" + operation + ", actualRows=" + actualRows
                + ", expectedRows=1", failure.getMessage());
    }

    private static String supplementaryText(int codePointCount) {
        return String.join("", Collections.nCopies(codePointCount, "\uD83D\uDEE0"));
    }

}
