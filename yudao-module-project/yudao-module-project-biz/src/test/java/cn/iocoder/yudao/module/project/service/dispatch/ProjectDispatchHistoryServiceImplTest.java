package cn.iocoder.yudao.module.project.service.dispatch;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.dispatch.vo.ProjectDispatchHistoryPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.dispatch.ProjectDispatchHistoryDO;
import cn.iocoder.yudao.module.project.dal.mysql.dispatch.ProjectDispatchHistoryMapper;
import cn.iocoder.yudao.module.project.enums.ProjectDispatchActionEnum;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.DISPATCH_ACTION_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.DISPATCH_HISTORY_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectDispatchHistoryServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectDispatchHistoryServiceImpl projectDispatchHistoryService;

    @Mock
    private ProjectDispatchHistoryMapper projectDispatchHistoryMapper;

    @Mock
    private AdminUserApi adminUserApi;

    @Mock
    private DeptApi deptApi;

    @BeforeEach
    void setUp() {
        when(adminUserApi.getUser(any(Long.class))).thenAnswer(invocation -> {
            AdminUserRespDTO user = new AdminUserRespDTO();
            user.setId(invocation.getArgument(0));
            user.setNickname("用户-" + invocation.getArgument(0));
            return user;
        });
        when(deptApi.getDept(any(Long.class))).thenAnswer(invocation -> {
            DeptRespDTO dept = new DeptRespDTO();
            dept.setId(invocation.getArgument(0));
            dept.setName("部门-" + invocation.getArgument(0));
            return dept;
        });
    }

    @Test
    void testDispatchHistory_contractContainsHistoricalReadableNames() {
        Set<String> fieldNames = Arrays.stream(ProjectDispatchHistoryDO.class.getDeclaredFields())
                .map(field -> field.getName())
                .collect(Collectors.toSet());

        assertTrue(fieldNames.containsAll(Arrays.asList(
                "fromOwnerDeptName",
                "fromOwnerUserName",
                "toOwnerDeptName",
                "toOwnerUserName",
                "operatorUserName")));
    }

    @Test
    void testRecordDispatch_success() {
        ProjectDispatchRecordReqDTO reqDTO = ProjectDispatchRecordReqDTO.builder()
                .projectId(10L)
                .processTaskId(100L)
                .actionType(ProjectDispatchActionEnum.DISPATCH.getAction())
                .fromOwnerDeptId(null)
                .fromOwnerUserId(null)
                .toOwnerDeptId(20L)
                .toOwnerUserId(30L)
                .operatorUserId(40L)
                .reason("首次派工")
                .transferProgress(new BigDecimal("35.5000"))
                .beforeSnapshot(Collections.singletonMap("ownerUserId", null))
                .afterSnapshot(Collections.singletonMap("ownerUserId", 30L))
                .remark("主负责人")
                .build();
        doAnswer(invocation -> {
            ProjectDispatchHistoryDO history = invocation.getArgument(0);
            history.setId(200L);
            return 1;
        }).when(projectDispatchHistoryMapper).insert(any(ProjectDispatchHistoryDO.class));

        Long historyId = projectDispatchHistoryService.recordDispatch(reqDTO);

        assertEquals(200L, historyId);
        ArgumentCaptor<ProjectDispatchHistoryDO> captor =
                ArgumentCaptor.forClass(ProjectDispatchHistoryDO.class);
        verify(projectDispatchHistoryMapper).insert(captor.capture());
        assertEquals(ProjectDispatchActionEnum.DISPATCH.getAction(), captor.getValue().getActionType());
        assertEquals(10L, captor.getValue().getProjectId());
        assertEquals(100L, captor.getValue().getProcessTaskId());
        assertEquals(20L, captor.getValue().getToOwnerDeptId());
        assertEquals(30L, captor.getValue().getToOwnerUserId());
        assertEquals(40L, captor.getValue().getOperatorUserId());
        assertEquals(new BigDecimal("35.5000"), captor.getValue().getTransferProgress());
        assertEquals("部门-20", captor.getValue().getToOwnerDeptName());
        assertEquals("用户-30", captor.getValue().getToOwnerUserName());
        assertEquals("用户-40", captor.getValue().getOperatorUserName());
        assertNotSame(reqDTO.getBeforeSnapshot(), captor.getValue().getBeforeSnapshot());
        assertNotSame(reqDTO.getAfterSnapshot(), captor.getValue().getAfterSnapshot());
        assertEquals(null, captor.getValue().getBeforeSnapshot().get("ownerUserId"));
        assertEquals(30L, captor.getValue().getAfterSnapshot().get("ownerUserId"));
        assertNotNull(captor.getValue().getOperateTime());
    }

    @ParameterizedTest
    @ValueSource(strings = {"dispatch", "supplement", "reassign", "withdraw"})
    void testRecordDispatch_preservesAuditFieldsForEveryActionAndHighLongIds(String actionType) {
        Long projectId = 9007199254740993L;
        Long processTaskId = 9007199254740995L;
        Long fromDeptId = 9007199254740997L;
        Long fromUserId = 9007199254740999L;
        Long toDeptId = 9007199254741001L;
        Long toUserId = 9007199254741003L;
        Long operatorUserId = 9007199254741005L;
        Map<String, Object> beforeNested = new LinkedHashMap<>();
        beforeNested.put("ownerUserId", fromUserId);
        Map<String, Object> afterNested = new LinkedHashMap<>();
        afterNested.put("ownerUserId", toUserId);
        Map<String, Object> beforeSnapshot = new LinkedHashMap<>();
        beforeSnapshot.put("assignment", beforeNested);
        Map<String, Object> afterSnapshot = new LinkedHashMap<>();
        afterSnapshot.put("assignment", afterNested);
        ProjectDispatchRecordReqDTO reqDTO = ProjectDispatchRecordReqDTO.builder()
                .projectId(projectId)
                .processTaskId(processTaskId)
                .actionType(actionType)
                .fromOwnerDeptId(fromDeptId)
                .fromOwnerUserId(fromUserId)
                .toOwnerDeptId(toDeptId)
                .toOwnerUserId(toUserId)
                .operatorUserId(operatorUserId)
                .reason("审计原因")
                .transferProgress(new BigDecimal("88.1250"))
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(afterSnapshot)
                .build();
        doAnswer(invocation -> {
            ProjectDispatchHistoryDO history = invocation.getArgument(0);
            history.setId(9007199254741007L);
            return 1;
        }).when(projectDispatchHistoryMapper).insert(any(ProjectDispatchHistoryDO.class));

        projectDispatchHistoryService.recordDispatch(reqDTO);

        ArgumentCaptor<ProjectDispatchHistoryDO> captor =
                ArgumentCaptor.forClass(ProjectDispatchHistoryDO.class);
        verify(projectDispatchHistoryMapper).insert(captor.capture());
        ProjectDispatchHistoryDO history = captor.getValue();
        assertEquals(actionType, history.getActionType());
        assertEquals(projectId, history.getProjectId());
        assertEquals(processTaskId, history.getProcessTaskId());
        assertEquals(fromDeptId, history.getFromOwnerDeptId());
        assertEquals(fromUserId, history.getFromOwnerUserId());
        assertEquals(toDeptId, history.getToOwnerDeptId());
        assertEquals(toUserId, history.getToOwnerUserId());
        assertEquals(operatorUserId, history.getOperatorUserId());
        assertEquals(new BigDecimal("88.1250"), history.getTransferProgress());
        assertEquals("部门-" + fromDeptId, history.getFromOwnerDeptName());
        assertEquals("用户-" + fromUserId, history.getFromOwnerUserName());
        assertEquals("部门-" + toDeptId, history.getToOwnerDeptName());
        assertEquals("用户-" + toUserId, history.getToOwnerUserName());
        assertEquals("用户-" + operatorUserId, history.getOperatorUserName());
        assertEquals("审计原因", history.getReason());
        assertNotSame(beforeSnapshot, history.getBeforeSnapshot());
        assertNotSame(beforeNested, history.getBeforeSnapshot().get("assignment"));
        assertNotSame(afterSnapshot, history.getAfterSnapshot());
        assertNotSame(afterNested, history.getAfterSnapshot().get("assignment"));
        beforeNested.put("ownerUserId", 1L);
        afterNested.put("ownerUserId", 2L);
        assertEquals(fromUserId, ((Map<?, ?>) history.getBeforeSnapshot().get("assignment")).get("ownerUserId"));
        assertEquals(toUserId, ((Map<?, ?>) history.getAfterSnapshot().get("assignment")).get("ownerUserId"));
    }

    @Test
    void testRecordDispatch_nameResolutionFailureIsExplicitAndDoesNotPartiallyWrite() {
        IllegalStateException expected = new IllegalStateException("directory unavailable");
        when(adminUserApi.getUser(eq(40L))).thenThrow(expected);
        ProjectDispatchRecordReqDTO reqDTO = ProjectDispatchRecordReqDTO.builder()
                .projectId(10L)
                .processTaskId(100L)
                .actionType(ProjectDispatchActionEnum.REASSIGN.getAction())
                .fromOwnerDeptId(20L)
                .fromOwnerUserId(30L)
                .toOwnerDeptId(21L)
                .toOwnerUserId(31L)
                .operatorUserId(40L)
                .build();

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectDispatchHistoryService.recordDispatch(reqDTO));

        assertSame(expected, failure);
        verifyNoInteractions(projectDispatchHistoryMapper);
    }

    @Test
    void testGetDispatchHistory_returnsPersistedHistoricalNamesWithoutCurrentLookup() {
        when(projectDispatchHistoryMapper.selectById(eq(201L))).thenReturn(ProjectDispatchHistoryDO.builder()
                .id(201L)
                .fromOwnerDeptName("旧部门")
                .fromOwnerUserName("旧负责人")
                .toOwnerDeptName("新部门")
                .toOwnerUserName("新负责人")
                .operatorUserName("操作人")
                .build());

        ProjectDispatchHistoryDO result = projectDispatchHistoryService.getDispatchHistory(201L);

        assertEquals("旧部门", result.getFromOwnerDeptName());
        assertEquals("旧负责人", result.getFromOwnerUserName());
        assertEquals("新部门", result.getToOwnerDeptName());
        assertEquals("新负责人", result.getToOwnerUserName());
        assertEquals("操作人", result.getOperatorUserName());
        org.mockito.Mockito.verifyNoInteractions(adminUserApi, deptApi);
    }

    @Test
    void testGetDispatchHistory_hidesPersistedAuditPayloadFromCustomData() {
        Map<String, Object> persistedCustomData = new LinkedHashMap<>();
        persistedCustomData.put("line", "A");
        persistedCustomData.put("__projectDispatchHistoryAudit", new LinkedHashMap<>());
        when(projectDispatchHistoryMapper.selectById(eq(200L))).thenReturn(ProjectDispatchHistoryDO.builder()
                .id(200L)
                .customData(persistedCustomData)
                .build());

        ProjectDispatchHistoryDO result = projectDispatchHistoryService.getDispatchHistory(200L);

        assertEquals("A", result.getCustomData().get("line"));
        assertFalse(result.getCustomData().containsKey("__projectDispatchHistoryAudit"));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testRecordDispatch_nonSingleAffectedRowsFailsWithActualRows(int actualRows) {
        ProjectDispatchRecordReqDTO reqDTO = ProjectDispatchRecordReqDTO.builder()
                .projectId(10L)
                .processTaskId(100L)
                .actionType(ProjectDispatchActionEnum.DISPATCH.getAction())
                .operatorUserId(40L)
                .build();
        doAnswer(invocation -> {
            ProjectDispatchHistoryDO history = invocation.getArgument(0);
            history.setId(200L);
            return actualRows;
        }).when(projectDispatchHistoryMapper).insert(any(ProjectDispatchHistoryDO.class));

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectDispatchHistoryService.recordDispatch(reqDTO));

        assertEquals("Persistence write failed: operation=insert project dispatch history, actualRows="
                + actualRows + ", expectedRows=1", failure.getMessage());
        verify(projectDispatchHistoryMapper).insert(any(ProjectDispatchHistoryDO.class));
    }

    @Test
    void testRecordDispatch_generatedIdMissingFails() {
        ProjectDispatchRecordReqDTO reqDTO = ProjectDispatchRecordReqDTO.builder()
                .projectId(10L)
                .processTaskId(100L)
                .actionType(ProjectDispatchActionEnum.DISPATCH.getAction())
                .operatorUserId(40L)
                .build();
        when(projectDispatchHistoryMapper.insert(any(ProjectDispatchHistoryDO.class))).thenReturn(1);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectDispatchHistoryService.recordDispatch(reqDTO));

        assertEquals("Persistence write failed: operation=insert project dispatch history, actualRows=1, "
                + "expectedRows=1, generatedId=null", failure.getMessage());
    }

    @Test
    void testHasEffectiveDispatchHistory_matchingLatestOwnerChange() {
        when(projectDispatchHistoryMapper.selectLatestOwnerChangeByProcessTaskId(eq(100L)))
                .thenReturn(ProjectDispatchHistoryDO.builder()
                        .actionType(ProjectDispatchActionEnum.REASSIGN.getAction())
                        .toOwnerDeptId(20L)
                        .toOwnerUserId(30L)
                        .build());

        assertTrue(projectDispatchHistoryService.hasEffectiveDispatchHistory(100L, 20L, 30L));
    }

    @Test
    void testHasEffectiveDispatchHistory_latestWithdrawIsNotEffective() {
        when(projectDispatchHistoryMapper.selectLatestOwnerChangeByProcessTaskId(eq(100L)))
                .thenReturn(ProjectDispatchHistoryDO.builder()
                        .actionType(ProjectDispatchActionEnum.WITHDRAW.getAction())
                        .fromOwnerDeptId(20L)
                        .fromOwnerUserId(30L)
                        .build());

        assertFalse(projectDispatchHistoryService.hasEffectiveDispatchHistory(100L, 20L, 30L));
    }

    @Test
    void testHasEffectiveDispatchHistory_latestOwnerDoesNotMatch() {
        when(projectDispatchHistoryMapper.selectLatestOwnerChangeByProcessTaskId(eq(100L)))
                .thenReturn(ProjectDispatchHistoryDO.builder()
                        .actionType(ProjectDispatchActionEnum.DISPATCH.getAction())
                        .toOwnerDeptId(21L)
                        .toOwnerUserId(31L)
                        .build());

        assertFalse(projectDispatchHistoryService.hasEffectiveDispatchHistory(100L, 20L, 30L));
    }

    @Test
    void testRecordDispatch_actionInvalid() {
        ProjectDispatchRecordReqDTO reqDTO = ProjectDispatchRecordReqDTO.builder()
                .projectId(10L)
                .processTaskId(100L)
                .actionType("bad")
                .build();

        assertServiceException(() -> projectDispatchHistoryService.recordDispatch(reqDTO), DISPATCH_ACTION_INVALID);
    }

    @Test
    void testValidateDispatchHistory_notExists() {
        assertServiceException(() -> projectDispatchHistoryService.validateDispatchHistory(100L),
                DISPATCH_HISTORY_NOT_EXISTS);
    }

    @Test
    void testGetDispatchHistoryPage() {
        ProjectDispatchHistoryPageReqVO pageReqVO = new ProjectDispatchHistoryPageReqVO();
        ProjectDispatchHistoryDO history = ProjectDispatchHistoryDO.builder()
                .id(100L)
                .actionType(ProjectDispatchActionEnum.REASSIGN.getAction())
                .build();
        PageResult<ProjectDispatchHistoryDO> pageResult = new PageResult<>(Collections.singletonList(history), 1L);
        when(projectDispatchHistoryMapper.selectPage(eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectDispatchHistoryDO> result = projectDispatchHistoryService.getDispatchHistoryPage(pageReqVO);

        assertPojoEquals(pageResult, result);
    }

}
