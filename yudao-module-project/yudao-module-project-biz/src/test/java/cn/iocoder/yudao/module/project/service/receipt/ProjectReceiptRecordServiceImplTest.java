package cn.iocoder.yudao.module.project.service.receipt;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.receipt.vo.ProjectReceiptRecordPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.receipt.vo.ProjectReceiptRecordSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.receipt.ProjectReceiptRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.receipt.ProjectReceiptRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.RECEIPT_RECORD_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.RECEIPT_RECORD_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.RECEIPT_RECORD_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectReceiptRecordServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectReceiptRecordServiceImpl projectReceiptRecordService;

    @Mock
    private ProjectReceiptRecordMapper projectReceiptRecordMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectCustomIndexService projectCustomIndexService;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @BeforeEach
    void setUpProjectExists() {
        lenient().when(projectBaseMapper.selectByIdForUpdate(anyLong()))
                .thenReturn(ProjectBaseDO.builder().id(1L).build());
    }

    @Test
    void testCreateReceiptRecord_success() {
        ProjectReceiptRecordSaveReqVO createReqVO = randomPojo(ProjectReceiptRecordSaveReqVO.class, o -> {
            o.setId(null);
            o.setReceiptNo("SK-001");
        });
        doAnswer(invocation -> {
            ProjectReceiptRecordDO receiptRecord = invocation.getArgument(0);
            receiptRecord.setId(100L);
            return 1;
        }).when(projectReceiptRecordMapper).insert(any(ProjectReceiptRecordDO.class));

        Long receiptRecordId = projectReceiptRecordService.createReceiptRecord(createReqVO);

        assertEquals(100L, receiptRecordId);
        ArgumentCaptor<ProjectReceiptRecordDO> captor = ArgumentCaptor.forClass(ProjectReceiptRecordDO.class);
        verify(projectReceiptRecordMapper).insert(captor.capture());
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(), captor.getValue().getApprovalStatus());
        verify(projectCustomIndexService).refreshIndex(eq("project_receipt_record"), eq(100L),
                eq(createReqVO.getCustomData()));
    }

    @Test
    void testCreateReceiptRecord_projectNotExistsStopsBeforeWrites() {
        ProjectReceiptRecordSaveReqVO createReqVO = randomPojo(ProjectReceiptRecordSaveReqVO.class, o -> {
            o.setId(null);
            o.setProjectId(901L);
            o.setReceiptNo("SK-PROJECT-MISSING");
        });
        when(projectBaseMapper.selectByIdForUpdate(eq(901L))).thenReturn(null);

        assertServiceException(() -> projectReceiptRecordService.createReceiptRecord(createReqVO),
                PROJECT_NOT_EXISTS);

        verify(projectReceiptRecordMapper, never()).insert(any(ProjectReceiptRecordDO.class));
        verifyNoInteractions(projectCustomIndexService, projectOperationLogService);
    }

    @Test
    void testCreateReceiptRecord_receiptNoDuplicate() {
        ProjectReceiptRecordSaveReqVO createReqVO = randomPojo(ProjectReceiptRecordSaveReqVO.class, o -> {
            o.setId(null);
            o.setReceiptNo("SK-DUP");
        });
        when(projectReceiptRecordMapper.selectByReceiptNo(eq("SK-DUP"))).thenReturn(new ProjectReceiptRecordDO());

        assertServiceException(() -> projectReceiptRecordService.createReceiptRecord(createReqVO), RECEIPT_RECORD_NO_DUPLICATE);
    }

    @Test
    void testUpdateReceiptRecord_successWhenDraft() {
        ProjectReceiptRecordDO dbReceiptRecord = randomPojo(ProjectReceiptRecordDO.class, o -> {
            o.setId(10L);
            o.setReceiptNo("SK-OLD");
            o.setProcessInstanceId("process-1");
            o.setApprovalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus());
        });
        ProjectReceiptRecordSaveReqVO updateReqVO = randomPojo(ProjectReceiptRecordSaveReqVO.class, o -> {
            o.setId(dbReceiptRecord.getId());
            o.setReceiptNo("SK-NEW");
        });
        when(projectReceiptRecordMapper.selectById(eq(dbReceiptRecord.getId()))).thenReturn(dbReceiptRecord);

        projectReceiptRecordService.updateReceiptRecord(updateReqVO);

        ArgumentCaptor<ProjectReceiptRecordDO> captor = ArgumentCaptor.forClass(ProjectReceiptRecordDO.class);
        verify(projectReceiptRecordMapper).updateById(captor.capture());
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(), captor.getValue().getApprovalStatus());
        assertEquals("process-1", captor.getValue().getProcessInstanceId());
        verify(projectCustomIndexService).refreshIndex(eq("project_receipt_record"), eq(10L),
                eq(updateReqVO.getCustomData()));
    }

    @Test
    void testUpdateReceiptRecord_projectNotExistsStopsBeforeWrites() {
        ProjectReceiptRecordDO dbReceiptRecord = ProjectReceiptRecordDO.builder()
                .id(10L)
                .projectId(200L)
                .receiptNo("SK-OLD")
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        ProjectReceiptRecordSaveReqVO updateReqVO = randomPojo(ProjectReceiptRecordSaveReqVO.class, o -> {
            o.setId(10L);
            o.setProjectId(901L);
            o.setReceiptNo("SK-PROJECT-MISSING");
        });
        when(projectReceiptRecordMapper.selectById(eq(10L))).thenReturn(dbReceiptRecord);
        when(projectBaseMapper.selectByIdForUpdate(eq(901L))).thenReturn(null);

        assertServiceException(() -> projectReceiptRecordService.updateReceiptRecord(updateReqVO),
                PROJECT_NOT_EXISTS);

        verify(projectReceiptRecordMapper, never()).updateById(any(ProjectReceiptRecordDO.class));
        verifyNoInteractions(projectCustomIndexService, projectOperationLogService);
    }

    @Test
    void testUpdateReceiptRecord_notExists() {
        ProjectReceiptRecordSaveReqVO updateReqVO = randomPojo(ProjectReceiptRecordSaveReqVO.class, o -> o.setId(randomLongId()));

        assertServiceException(() -> projectReceiptRecordService.updateReceiptRecord(updateReqVO), RECEIPT_RECORD_NOT_EXISTS);
    }

    @Test
    void testUpdateReceiptRecord_statusInvalid() {
        ProjectReceiptRecordDO dbReceiptRecord = randomPojo(ProjectReceiptRecordDO.class, o -> {
            o.setId(10L);
            o.setApprovalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus());
        });
        ProjectReceiptRecordSaveReqVO updateReqVO = randomPojo(ProjectReceiptRecordSaveReqVO.class,
                o -> o.setId(dbReceiptRecord.getId()));
        when(projectReceiptRecordMapper.selectById(eq(dbReceiptRecord.getId()))).thenReturn(dbReceiptRecord);

        assertServiceException(() -> projectReceiptRecordService.updateReceiptRecord(updateReqVO), RECEIPT_RECORD_STATUS_INVALID);
    }

    @Test
    void testUpdateReceiptRecord_receiptNoDuplicate() {
        ProjectReceiptRecordDO dbReceiptRecord = randomPojo(ProjectReceiptRecordDO.class, o -> {
            o.setId(10L);
            o.setReceiptNo("SK-OLD");
            o.setApprovalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus());
        });
        ProjectReceiptRecordDO duplicateReceiptRecord = randomPojo(ProjectReceiptRecordDO.class, o -> {
            o.setId(20L);
            o.setReceiptNo("SK-DUP");
        });
        ProjectReceiptRecordSaveReqVO updateReqVO = randomPojo(ProjectReceiptRecordSaveReqVO.class, o -> {
            o.setId(dbReceiptRecord.getId());
            o.setReceiptNo("SK-DUP");
        });
        when(projectReceiptRecordMapper.selectById(eq(dbReceiptRecord.getId()))).thenReturn(dbReceiptRecord);
        when(projectReceiptRecordMapper.selectByReceiptNo(eq("SK-DUP"))).thenReturn(duplicateReceiptRecord);

        assertServiceException(() -> projectReceiptRecordService.updateReceiptRecord(updateReqVO), RECEIPT_RECORD_NO_DUPLICATE);
    }

    @Test
    void testDeleteReceiptRecord_successWhenDraft() {
        Long id = 100L;
        Long operatorUserId = 30L;
        String normalizedReason = supplementaryText(500);
        ProjectReceiptRecordDO dbReceiptRecord = ProjectReceiptRecordDO.builder()
                .id(id)
                .receiptNo("SK-001")
                .projectId(20L)
                .receiptAmount(new BigDecimal("1200.50"))
                .receiptDate(LocalDate.of(2026, 7, 16))
                .payerName("示例客户")
                .processInstanceId("process-1")
                .approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .remark("首付款")
                .customData(Collections.singletonMap("channel", "bank"))
                .build();
        when(projectReceiptRecordMapper.selectByIdForUpdate(eq(id))).thenReturn(dbReceiptRecord);
        when(projectReceiptRecordMapper.deleteById(eq(id))).thenReturn(1);

        projectReceiptRecordService.deleteReceiptRecord(id, operatorUserId, "  " + normalizedReason + "  ");

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectReceiptRecordMapper, projectCustomIndexService, projectOperationLogService);
        order.verify(projectReceiptRecordMapper).selectByIdForUpdate(eq(id));
        order.verify(projectReceiptRecordMapper).deleteById(eq(id));
        order.verify(projectCustomIndexService).deleteIndex(eq("project_receipt_record"), eq(id));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_receipt_record", log.getObjectCode());
        assertEquals(id, log.getBizId());
        assertEquals(20L, log.getProjectId());
        assertEquals("receipt_record_delete", log.getActionType());
        assertEquals("删除回款记录草稿", log.getActionName());
        assertEquals(normalizedReason, log.getReason());
        assertEquals(operatorUserId, log.getOperatorUserId());
        assertSnapshotContains(receiptRecordSnapshot(dbReceiptRecord), log.getBeforeSnapshot());
        assertEquals(Collections.singletonMap("deleted", true), log.getAfterSnapshot());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteReceiptRecord_nonSingleAffectedRowsFailsWithActualRows(int actualRows) {
        Long id = 100L;
        ProjectReceiptRecordDO dbReceiptRecord = ProjectReceiptRecordDO.builder()
                .id(id).approvalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus()).build();
        when(projectReceiptRecordMapper.selectByIdForUpdate(eq(id))).thenReturn(dbReceiptRecord);
        when(projectReceiptRecordMapper.deleteById(eq(id))).thenReturn(actualRows);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectReceiptRecordService.deleteReceiptRecord(id, 30L, "duplicate"));

        assertEquals("Persistence write failed: operation=delete receipt record, actualRows=" + actualRows
                + ", expectedRows=1", failure.getMessage());
        verify(projectReceiptRecordMapper).deleteById(eq(id));
        verify(projectCustomIndexService, never()).deleteIndex(any(), any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testDeleteReceiptRecord_blankReasonFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectReceiptRecordService.deleteReceiptRecord(100L, 30L, "  \t  "));

        assertEquals("reason must not be blank", failure.getMessage());
        verifyNoInteractions(projectReceiptRecordMapper, projectCustomIndexService, projectOperationLogService);
    }

    @Test
    void testDeleteReceiptRecord_reasonOver500CodePointsFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectReceiptRecordService.deleteReceiptRecord(100L, 30L, supplementaryText(501)));

        assertEquals("reason cannot exceed 500 characters", failure.getMessage());
        verifyNoInteractions(projectReceiptRecordMapper, projectCustomIndexService, projectOperationLogService);
    }

    @Test
    void testDeleteReceiptRecord_statusInvalid() {
        Long id = randomLongId();
        when(projectReceiptRecordMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectReceiptRecordDO.builder()
                .id(id).approvalStatus(ProjectApprovalStatusEnum.APPROVED.getStatus()).build());

        assertServiceException(() -> projectReceiptRecordService.deleteReceiptRecord(id, 30L, "duplicate"),
                RECEIPT_RECORD_STATUS_INVALID);
    }

    @Test
    void testGetReceiptRecordPage() {
        ProjectReceiptRecordPageReqVO pageReqVO = new ProjectReceiptRecordPageReqVO();
        ProjectReceiptRecordDO receiptRecord = randomPojo(ProjectReceiptRecordDO.class);
        PageResult<ProjectReceiptRecordDO> pageResult = new PageResult<>(Collections.singletonList(receiptRecord), 1L);
        when(projectReceiptRecordMapper.selectPage(eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectReceiptRecordDO> result = projectReceiptRecordService.getReceiptRecordPage(pageReqVO);

        assertPojoEquals(pageResult, result);
    }

    private static Map<String, Object> receiptRecordSnapshot(ProjectReceiptRecordDO receiptRecord) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", receiptRecord.getId());
        snapshot.put("receiptNo", receiptRecord.getReceiptNo());
        snapshot.put("projectId", receiptRecord.getProjectId());
        snapshot.put("receiptAmount", receiptRecord.getReceiptAmount());
        snapshot.put("receiptDate", receiptRecord.getReceiptDate());
        snapshot.put("payerName", receiptRecord.getPayerName());
        snapshot.put("processInstanceId", receiptRecord.getProcessInstanceId());
        snapshot.put("approvalStatus", receiptRecord.getApprovalStatus());
        snapshot.put("remark", receiptRecord.getRemark());
        snapshot.put("customData", receiptRecord.getCustomData());
        return snapshot;
    }

    private static void assertSnapshotContains(Map<String, Object> expected, Map<String, Object> actual) {
        assertTrue(actual.keySet().containsAll(expected.keySet()));
        expected.forEach((key, value) -> assertEquals(value, actual.get(key), key));
    }

    private static String supplementaryText(int codePointCount) {
        return String.join("", Collections.nCopies(codePointCount, "\uD83D\uDEE0"));
    }

}
