package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListColumnDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListColumnDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListColumnDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListViewDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFieldDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectListColumnDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectListViewDefMapper;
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
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FIELD_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.LIST_COLUMN_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.LIST_VIEW_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectListColumnDefServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectListColumnDefServiceImpl projectListColumnDefService;

    @Mock
    private ProjectListColumnDefMapper projectListColumnDefMapper;
    @Mock
    private ProjectListViewDefMapper projectListViewDefMapper;
    @Mock
    private ProjectFieldDefMapper projectFieldDefMapper;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @Test
    void testCreateListColumnDef_successWithDefaults() {
        ProjectListColumnDefSaveReqVO reqVO = saveReqVO()
                .setAlign(null)
                .setVisible(null)
                .setSortable(null)
                .setSummary(null)
                .setSortNo(null);
        when(projectListViewDefMapper.selectById(eq(10L))).thenReturn(listViewDef());
        when(projectFieldDefMapper.selectByObjectCodeAndFieldCode(eq("cost_apply"), eq("amount")))
                .thenReturn(ProjectFieldDefDO.builder().id(20L).build());
        doAnswer(invocation -> {
            ProjectListColumnDefDO listColumnDef = invocation.getArgument(0);
            listColumnDef.setId(100L);
            return 1;
        }).when(projectListColumnDefMapper).insert(any(ProjectListColumnDefDO.class));

        Long id = projectListColumnDefService.createListColumnDef(reqVO);

        assertEquals(100L, id);
        ArgumentCaptor<ProjectListColumnDefDO> captor = ArgumentCaptor.forClass(ProjectListColumnDefDO.class);
        verify(projectListColumnDefMapper).insert(captor.capture());
        ProjectListColumnDefDO inserted = captor.getValue();
        assertEquals(10L, inserted.getViewId());
        assertEquals("amount", inserted.getFieldCode());
        assertEquals("Amount", inserted.getTitle());
        assertEquals(120, inserted.getWidth());
        assertEquals("left", inserted.getAlign());
        assertTrue(inserted.getVisible());
        assertFalse(inserted.getSortable());
        assertFalse(inserted.getSummary());
        assertEquals(0, inserted.getSortNo());
    }

    @Test
    void testCreateListColumnDef_viewNotExists() {
        assertServiceException(() -> projectListColumnDefService.createListColumnDef(saveReqVO()),
                LIST_VIEW_NOT_EXISTS);
        verify(projectListColumnDefMapper, never()).insert(any(ProjectListColumnDefDO.class));
    }

    @Test
    void testCreateListColumnDef_fieldNotExistsForViewObject() {
        when(projectListViewDefMapper.selectById(eq(10L))).thenReturn(listViewDef());

        assertServiceException(() -> projectListColumnDefService.createListColumnDef(saveReqVO()),
                FIELD_DEF_NOT_EXISTS);
        verify(projectListColumnDefMapper, never()).insert(any(ProjectListColumnDefDO.class));
    }

    @Test
    void testUpdateListColumnDef_success() {
        ProjectListColumnDefSaveReqVO reqVO = saveReqVO().setId(100L)
                .setTitle("Apply Amount")
                .setFixed("right")
                .setAlign("right")
                .setVisible(false)
                .setSortable(false)
                .setSummary(true)
                .setSortNo(30);
        when(projectListColumnDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectListColumnDefDO.builder().id(100L).build());
        when(projectListViewDefMapper.selectById(eq(10L))).thenReturn(listViewDef());
        when(projectFieldDefMapper.selectByObjectCodeAndFieldCode(eq("cost_apply"), eq("amount")))
                .thenReturn(ProjectFieldDefDO.builder().id(20L).build());
        when(projectListColumnDefMapper.updateById(any(ProjectListColumnDefDO.class))).thenReturn(1);

        projectListColumnDefService.updateListColumnDef(reqVO);

        ArgumentCaptor<ProjectListColumnDefDO> captor = ArgumentCaptor.forClass(ProjectListColumnDefDO.class);
        verify(projectListColumnDefMapper).updateById(captor.capture());
        assertEquals(100L, captor.getValue().getId());
        assertEquals("Apply Amount", captor.getValue().getTitle());
        assertEquals("right", captor.getValue().getFixed());
        assertEquals("right", captor.getValue().getAlign());
        assertEquals(Boolean.FALSE, captor.getValue().getVisible());
        assertEquals(Boolean.FALSE, captor.getValue().getSortable());
        assertEquals(Boolean.TRUE, captor.getValue().getSummary());
        assertEquals(30, captor.getValue().getSortNo());
    }

    @Test
    void testUpdateListColumnDef_notExists() {
        ProjectListColumnDefSaveReqVO reqVO = saveReqVO().setId(100L);

        assertServiceException(() -> projectListColumnDefService.updateListColumnDef(reqVO),
                LIST_COLUMN_DEF_NOT_EXISTS);
        verify(projectListColumnDefMapper, never()).updateById(any(ProjectListColumnDefDO.class));
    }

    @Test
    void testUpdateListColumnDef_fieldNotExistsForViewObject() {
        ProjectListColumnDefSaveReqVO reqVO = saveReqVO().setId(100L);
        when(projectListColumnDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectListColumnDefDO.builder().id(100L).build());
        when(projectListViewDefMapper.selectById(eq(10L))).thenReturn(listViewDef());

        assertServiceException(() -> projectListColumnDefService.updateListColumnDef(reqVO),
                FIELD_DEF_NOT_EXISTS);
        verify(projectListColumnDefMapper, never()).updateById(any(ProjectListColumnDefDO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateListColumnDef_nonSingleAffectedRowsFails(int actualRows) {
        ProjectListColumnDefSaveReqVO reqVO = saveReqVO().setId(100L);
        when(projectListColumnDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectListColumnDefDO.builder().id(100L).build());
        when(projectListViewDefMapper.selectById(eq(10L))).thenReturn(listViewDef());
        when(projectFieldDefMapper.selectByObjectCodeAndFieldCode(eq("cost_apply"), eq("amount")))
                .thenReturn(ProjectFieldDefDO.builder().id(20L).build());
        when(projectListColumnDefMapper.updateById(any(ProjectListColumnDefDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectListColumnDefService.updateListColumnDef(reqVO),
                "updateListColumnDef", actualRows);
    }

    @Test
    void testDeleteListColumnDef_successLogsCompleteSnapshotAfterPersistence() {
        List<String> formats = new ArrayList<>(Collections.singletonList("currency"));
        Map<String, Object> formatConfig = new LinkedHashMap<>();
        formatConfig.put("formats", formats);
        ProjectListColumnDefDO listColumnDef = ProjectListColumnDefDO.builder()
                .id(100L)
                .viewId(10L)
                .fieldCode("amount")
                .title("Amount")
                .width(120)
                .fixed("left")
                .align("center")
                .visible(true)
                .sortable(true)
                .summary(false)
                .formatConfig(formatConfig)
                .sortNo(10)
                .build();
        Map<String, Object> expectedSnapshot = listColumnDefSnapshot(listColumnDef);
        expectedSnapshot.put("formatConfig",
                Collections.singletonMap("formats", Collections.singletonList("currency")));
        when(projectListColumnDefMapper.selectByIdForUpdate(eq(100L))).thenReturn(listColumnDef);
        doAnswer(invocation -> {
            formats.set(0, "mutated after snapshot");
            return 1;
        }).when(projectListColumnDefMapper).deleteById(eq(100L));
        String reason = supplementaryText(500);

        projectListColumnDefService.deleteListColumnDef(100L, 30L, "\u00a0" + reason + "\u2003");

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectListColumnDefMapper, projectOperationLogService);
        order.verify(projectListColumnDefMapper).selectByIdForUpdate(eq(100L));
        order.verify(projectListColumnDefMapper).deleteById(eq(100L));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_list_column_def", log.getObjectCode());
        assertEquals(100L, log.getBizId());
        assertEquals("list_column_def_delete", log.getActionType());
        assertEquals("删除列表列定义", log.getActionName());
        assertEquals(reason, log.getReason());
        assertEquals(30L, log.getOperatorUserId());
        assertSnapshotContains(expectedSnapshot, log.getBeforeSnapshot());
        assertEquals(Collections.singletonMap("deleted", true), log.getAfterSnapshot());
    }

    @Test
    void testDeleteListColumnDef_notExists() {
        assertServiceException(() -> projectListColumnDefService.deleteListColumnDef(100L, 30L, "cleanup"),
                LIST_COLUMN_DEF_NOT_EXISTS);
        verify(projectListColumnDefMapper, never()).deleteById(any(Long.class));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteListColumnDef_nonSingleAffectedRowsFailsWithoutSuccessLog(int actualRows) {
        when(projectListColumnDefMapper.selectByIdForUpdate(eq(100L)))
                .thenReturn(ProjectListColumnDefDO.builder().id(100L).viewId(10L).build());
        when(projectListColumnDefMapper.deleteById(eq(100L))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectListColumnDefService.deleteListColumnDef(100L, 30L, "cleanup"),
                "deleteListColumnDef", actualRows);

        verify(projectListColumnDefMapper).deleteById(eq(100L));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " \t ", "\u00a0\u2003"})
    void testDeleteListColumnDef_blankReasonFailsBeforeLookup(String reason) {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectListColumnDefService.deleteListColumnDef(100L, 30L, reason));

        assertEquals("reason cannot be blank", failure.getMessage());
        verifyNoInteractions(projectListColumnDefMapper, projectListViewDefMapper,
                projectFieldDefMapper, projectOperationLogService);
    }

    @Test
    void testDeleteListColumnDef_reasonOver500CodePointsFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectListColumnDefService.deleteListColumnDef(100L, 30L, supplementaryText(501)));

        assertEquals("reason cannot exceed 500 code points", failure.getMessage());
        verifyNoInteractions(projectListColumnDefMapper, projectListViewDefMapper,
                projectFieldDefMapper, projectOperationLogService);
    }

    @Test
    void testDeleteListColumnDef_missingOperatorFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectListColumnDefService.deleteListColumnDef(100L, null, "cleanup"));

        assertEquals("operatorUserId cannot be null", failure.getMessage());
        verifyNoInteractions(projectListColumnDefMapper, projectListViewDefMapper,
                projectFieldDefMapper, projectOperationLogService);
    }

    @Test
    void testGetListColumnDef_notExists() {
        assertServiceException(() -> projectListColumnDefService.getListColumnDef(100L),
                LIST_COLUMN_DEF_NOT_EXISTS);
    }

    @Test
    void testGetListColumnDefPage_delegatesMapper() {
        ProjectListColumnDefPageReqVO reqVO = new ProjectListColumnDefPageReqVO()
                .setViewId(10L)
                .setFieldCode("amount")
                .setTitle("Amount")
                .setAlign("right")
                .setVisible(true)
                .setSortable(false)
                .setSummary(true);
        PageResult<ProjectListColumnDefDO> pageResult = new PageResult<>(
                Collections.singletonList(ProjectListColumnDefDO.builder().id(100L).build()), 1L);
        when(projectListColumnDefMapper.selectPage(eq(reqVO))).thenReturn(pageResult);

        PageResult<ProjectListColumnDefDO> result = projectListColumnDefService.getListColumnDefPage(reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(100L, result.getList().get(0).getId());
        verify(projectListColumnDefMapper).selectPage(eq(reqVO));
    }

    private ProjectListColumnDefSaveReqVO saveReqVO() {
        return new ProjectListColumnDefSaveReqVO()
                .setViewId(10L)
                .setFieldCode("amount")
                .setTitle("Amount")
                .setWidth(120)
                .setFixed("left")
                .setAlign("center")
                .setVisible(true)
                .setSortable(true)
                .setSummary(false)
                .setFormatConfig(Collections.singletonMap("precision", 2))
                .setSortNo(10);
    }

    private ProjectListViewDefDO listViewDef() {
        return ProjectListViewDefDO.builder()
                .id(10L)
                .objectCode("cost_apply")
                .viewCode("cost_apply_list")
                .build();
    }

    private static Map<String, Object> listColumnDefSnapshot(ProjectListColumnDefDO listColumnDef) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", listColumnDef.getId());
        snapshot.put("viewId", listColumnDef.getViewId());
        snapshot.put("fieldCode", listColumnDef.getFieldCode());
        snapshot.put("title", listColumnDef.getTitle());
        snapshot.put("width", listColumnDef.getWidth());
        snapshot.put("fixed", listColumnDef.getFixed());
        snapshot.put("align", listColumnDef.getAlign());
        snapshot.put("visible", listColumnDef.getVisible());
        snapshot.put("sortable", listColumnDef.getSortable());
        snapshot.put("summary", listColumnDef.getSummary());
        snapshot.put("formatConfig", listColumnDef.getFormatConfig());
        snapshot.put("sortNo", listColumnDef.getSortNo());
        return snapshot;
    }

    private static void assertSnapshotContains(Map<String, Object> expected, Map<String, Object> actual) {
        assertTrue(actual.keySet().containsAll(expected.keySet()));
        expected.forEach((key, value) -> assertEquals(value, actual.get(key), key));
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
