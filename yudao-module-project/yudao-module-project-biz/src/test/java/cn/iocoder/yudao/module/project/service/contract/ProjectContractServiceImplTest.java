package cn.iocoder.yudao.module.project.service.contract;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractRespVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.contract.ProjectContractDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.contract.ProjectContractMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectContractStatusEnum;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.springframework.dao.DuplicateKeyException;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_NO_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_FINANCIAL_FIELD_FORBIDDEN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectContractServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectContractServiceImpl projectContractService;

    @Mock
    private ProjectContractMapper projectContractMapper;
    @Mock
    private ProjectContractCustomerService contractCustomerService;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectCustomIndexService projectCustomIndexService;
    @Mock
    private ProjectOperationLogService projectOperationLogService;
    @Spy
    private ProjectContractFinancialFieldPolicy projectContractFinancialFieldPolicy =
            new ProjectContractFinancialFieldPolicy();

    @Test
    void testCreateContract_manualNumberAndOptionalAttachments() {
        ProjectContractSaveReqVO reqVO = saveReqVO("  HT-2026-001  ");
        reqVO.setAttachmentUrls(Arrays.asList("/files/a.pdf", "/files/b.pdf"));
        when(projectContractMapper.selectByContractNo(eq("HT-2026-001"))).thenReturn(null);
        doAnswer(invocation -> {
            ProjectContractDO contract = invocation.getArgument(0);
            contract.setId(10L);
            return 1;
        }).when(projectContractMapper).insert(any(ProjectContractDO.class));

        Long id = projectContractService.createContract(reqVO);

        assertEquals(10L, id);
        ArgumentCaptor<ProjectContractDO> captor = ArgumentCaptor.forClass(ProjectContractDO.class);
        verify(projectContractMapper).insert(captor.capture());
        assertEquals("HT-2026-001", captor.getValue().getContractNo());
        assertEquals(ProjectContractStatusEnum.ACTIVE.getStatus(), captor.getValue().getStatus());
        assertEquals(reqVO.getAttachmentUrls(), captor.getValue().getAttachmentUrls());
        verify(projectCustomIndexService).refreshIndex(eq("project_contract"), eq(10L),
                eq(reqVO.getCustomData()));
    }

    @Test
    void testCreateContract_allowsNoAttachment() {
        ProjectContractSaveReqVO reqVO = saveReqVO("HT-2026-002");
        reqVO.setAttachmentUrls(null);
        doAnswer(invocation -> {
            ProjectContractDO contract = invocation.getArgument(0);
            contract.setId(11L);
            return 1;
        }).when(projectContractMapper).insert(any(ProjectContractDO.class));

        assertEquals(11L, projectContractService.createContract(reqVO));
    }

    @Test
    void testCreateContract_normalizes500CodePointRemark() {
        String remark = emojiText(500);
        ProjectContractSaveReqVO reqVO = saveReqVO("HT-2026-REMARK-500");
        reqVO.setRemark("\u2003" + remark + "\u3000");
        doAnswer(invocation -> {
            ProjectContractDO contract = invocation.getArgument(0);
            contract.setId(12L);
            return 1;
        }).when(projectContractMapper).insert(any(ProjectContractDO.class));

        projectContractService.createContract(reqVO);

        ArgumentCaptor<ProjectContractDO> captor = ArgumentCaptor.forClass(ProjectContractDO.class);
        verify(projectContractMapper).insert(captor.capture());
        assertEquals(remark, captor.getValue().getRemark());
        verify(projectCustomIndexService).refreshIndex(eq("project_contract"), eq(12L),
                eq(reqVO.getCustomData()));
    }

    @Test
    void testCreateContract_rejects501CodePointRemarkBeforePersistenceAndIndex() {
        ProjectContractSaveReqVO reqVO = saveReqVO("HT-2026-REMARK-501");
        reqVO.setRemark(emojiText(501));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> projectContractService.createContract(reqVO));

        assertEquals("remark cannot exceed 500 characters", error.getMessage());
        verifyNoInteractions(projectContractMapper, projectCustomIndexService);
    }

    @Test
    void testCreateContract_rejectsBlankNumber() {
        ProjectContractSaveReqVO reqVO = saveReqVO("   ");

        assertServiceException(() -> projectContractService.createContract(reqVO), CONTRACT_NO_INVALID);

        verifyNoInteractions(projectContractMapper, projectCustomIndexService);
    }

    @Test
    void testCreateContract_rejectsNestedFinancialCustomDataBeforePersistence() {
        ProjectContractSaveReqVO reqVO = saveReqVO("HT-2026-FINANCIAL");
        reqVO.setCustomData(Collections.<String, Object>singletonMap("nested",
                Collections.singletonList(Collections.singletonMap("profit-rate", 1))));

        assertServiceException(() -> projectContractService.createContract(reqVO),
                CONTRACT_FINANCIAL_FIELD_FORBIDDEN);

        verifyNoInteractions(projectContractMapper, projectCustomIndexService);
    }

    @Test
    void testCreateContract_rejectsExistingTenantNumber() {
        ProjectContractSaveReqVO reqVO = saveReqVO("HT-2026-001");
        when(projectContractMapper.selectByContractNo(eq("HT-2026-001")))
                .thenReturn(ProjectContractDO.builder().id(99L).contractNo("HT-2026-001").build());

        assertServiceException(() -> projectContractService.createContract(reqVO), CONTRACT_NO_DUPLICATE);

        verify(projectContractMapper, never()).insert(any(ProjectContractDO.class));
    }

    @Test
    void testCreateContract_convertsDatabaseUniqueConflict() {
        ProjectContractSaveReqVO reqVO = saveReqVO("HT-2026-001");
        doThrow(new DuplicateKeyException("uk_project_contract_no"))
                .when(projectContractMapper).insert(any(ProjectContractDO.class));

        assertServiceException(() -> projectContractService.createContract(reqVO), CONTRACT_NO_DUPLICATE);

        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreateContract_nonSingleAffectedRowsFailsBeforeIndex(int actualRows) {
        ProjectContractSaveReqVO reqVO = saveReqVO("HT-2026-CREATE-ROWS");
        when(projectContractMapper.insert(any(ProjectContractDO.class))).thenReturn(actualRows);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> projectContractService.createContract(reqVO));

        assertEquals("Persistence write failed: operation=createContract, actualRows=" + actualRows
                        + ", expectedRows=1",
                error.getMessage());
        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
    }

    @Test
    void testUpdateContract_preservesSystemStatus() {
        ProjectContractSaveReqVO reqVO = saveReqVO(" HT-2026-NEW ");
        String remark = emojiText(500);
        reqVO.setRemark("\u2003" + remark + "\u3000");
        ProjectContractDO existing = ProjectContractDO.builder().id(10L).contractNo("HT-2026-OLD")
                .status(ProjectContractStatusEnum.ACTIVE.getStatus()).build();
        when(projectContractMapper.selectByIdForUpdate(eq(10L))).thenReturn(existing);
        when(projectContractMapper.updateById(any(ProjectContractDO.class))).thenReturn(1);

        projectContractService.updateContract(10L, reqVO);

        ArgumentCaptor<ProjectContractDO> captor = ArgumentCaptor.forClass(ProjectContractDO.class);
        verify(projectContractMapper).updateById(captor.capture());
        assertEquals(10L, captor.getValue().getId());
        assertEquals("HT-2026-NEW", captor.getValue().getContractNo());
        assertEquals(ProjectContractStatusEnum.ACTIVE.getStatus(), captor.getValue().getStatus());
        assertEquals(remark, captor.getValue().getRemark());
        verify(projectCustomIndexService).refreshIndex(eq("project_contract"), eq(10L),
                eq(reqVO.getCustomData()));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateContract_nonSingleAffectedRowsFailsBeforeIndex(int actualRows) {
        ProjectContractSaveReqVO reqVO = saveReqVO("HT-2026-UPDATE-ROWS");
        when(projectContractMapper.selectByIdForUpdate(eq(10L))).thenReturn(ProjectContractDO.builder()
                .id(10L).contractNo("HT-2026-OLD").status(ProjectContractStatusEnum.ACTIVE.getStatus()).build());
        when(projectContractMapper.updateById(any(ProjectContractDO.class))).thenReturn(actualRows);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> projectContractService.updateContract(10L, reqVO));

        assertEquals("Persistence write failed: operation=updateContract, actualRows=" + actualRows
                        + ", expectedRows=1",
                error.getMessage());
        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
    }

    @Test
    void testUpdateContract_rejects501CodePointRemarkBeforePersistenceAndIndex() {
        ProjectContractSaveReqVO reqVO = saveReqVO("HT-2026-UPDATE-REMARK");
        reqVO.setRemark(emojiText(501));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> projectContractService.updateContract(10L, reqVO));

        assertEquals("remark cannot exceed 500 characters", error.getMessage());
        verifyNoInteractions(projectContractMapper, projectCustomIndexService);
    }

    @Test
    void testUpdateContract_rejectsFinancialCustomDataBeforePersistence() {
        ProjectContractSaveReqVO reqVO = saveReqVO("HT-2026-FINANCIAL-UPDATE");
        reqVO.setCustomData(Collections.<String, Object>singletonMap("income.amount", 1));

        assertServiceException(() -> projectContractService.updateContract(10L, reqVO),
                CONTRACT_FINANCIAL_FIELD_FORBIDDEN);

        verifyNoInteractions(projectContractMapper, projectCustomIndexService);
    }

    @Test
    void testUpdateContract_rejectsAnotherContractNumber() {
        ProjectContractSaveReqVO reqVO = saveReqVO("HT-2026-002");
        when(projectContractMapper.selectByIdForUpdate(eq(10L))).thenReturn(ProjectContractDO.builder()
                .id(10L).contractNo("HT-2026-001").status(ProjectContractStatusEnum.ACTIVE.getStatus()).build());
        when(projectContractMapper.selectByContractNo(eq("HT-2026-002")))
                .thenReturn(ProjectContractDO.builder().id(20L).contractNo("HT-2026-002").build());

        assertServiceException(() -> projectContractService.updateContract(10L, reqVO), CONTRACT_NO_DUPLICATE);
    }

    @Test
    void testUpdateContract_missing() {
        assertServiceException(() -> projectContractService.updateContract(10L, saveReqVO("HT-2026-001")),
                CONTRACT_NOT_EXISTS);
    }

    @Test
    void testVoidContract_updatesStatusAndWritesOperationLog() {
        when(projectContractMapper.selectByIdForUpdate(eq(10L))).thenReturn(ProjectContractDO.builder()
                .id(10L).status(ProjectContractStatusEnum.ACTIVE.getStatus()).build());
        when(projectContractMapper.updateById(any(ProjectContractDO.class))).thenReturn(1);

        projectContractService.voidContract(10L, 30L);

        ArgumentCaptor<ProjectContractDO> captor = ArgumentCaptor.forClass(ProjectContractDO.class);
        verify(projectContractMapper).updateById(captor.capture());
        assertEquals(10L, captor.getValue().getId());
        assertEquals(ProjectContractStatusEnum.VOIDED.getStatus(), captor.getValue().getStatus());

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_contract", log.getObjectCode());
        assertEquals(10L, log.getBizId());
        assertNull(log.getProjectId());
        assertEquals(30L, log.getOperatorUserId());
        assertEquals("contract_void", log.getActionType());
        assertEquals("作废合同", log.getActionName());
        assertNull(log.getReason());
        assertEquals(ProjectContractStatusEnum.ACTIVE.getStatus(), log.getBeforeSnapshot().get("status"));
        assertEquals(ProjectContractStatusEnum.VOIDED.getStatus(), log.getAfterSnapshot().get("status"));
    }

    @Test
    void testVoidContract_rejectsRepeatedVoid() {
        when(projectContractMapper.selectByIdForUpdate(eq(10L))).thenReturn(ProjectContractDO.builder()
                .id(10L).status(ProjectContractStatusEnum.VOIDED.getStatus()).build());

        assertServiceException(() -> projectContractService.voidContract(10L, 30L), CONTRACT_STATUS_INVALID);

        verifyNoInteractions(projectOperationLogService);
    }

    @Test
    void testVoidContract_zeroAffectedRowsFailsBeforeOperationLog() {
        when(projectContractMapper.selectByIdForUpdate(eq(10L))).thenReturn(ProjectContractDO.builder()
                .id(10L).status(ProjectContractStatusEnum.ACTIVE.getStatus()).build());
        when(projectContractMapper.updateById(any(ProjectContractDO.class))).thenReturn(0);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> projectContractService.voidContract(10L, 30L));

        assertEquals("Persistence write failed: operation=voidContract, actualRows=0, expectedRows=1",
                error.getMessage());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testVoidContract_twoAffectedRowsFailsBeforeOperationLog() {
        when(projectContractMapper.selectByIdForUpdate(eq(10L))).thenReturn(ProjectContractDO.builder()
                .id(10L).status(ProjectContractStatusEnum.ACTIVE.getStatus()).build());
        when(projectContractMapper.updateById(any(ProjectContractDO.class))).thenReturn(2);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> projectContractService.voidContract(10L, 30L));

        assertEquals("Persistence write failed: operation=voidContract, actualRows=2, expectedRows=1",
                error.getMessage());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testVoidContract_snapshotsRecursivelyIsolateStructuredValues() {
        List<String> attachmentUrls = new ArrayList<>(Arrays.asList("/files/a.pdf", "/files/b.pdf"));
        List<Object> nestedItems = new ArrayList<>(Collections.singletonList("initial"));
        Map<String, Object> nested = new LinkedHashMap<>();
        nested.put("items", nestedItems);
        BigDecimal preciseAmount = new BigDecimal("123.4500");
        LocalDateTime preciseTime = LocalDateTime.of(2026, 7, 17, 12, 34, 56, 123456789);
        Map<String, Object> customData = new LinkedHashMap<>();
        customData.put("nested", nested);
        customData.put("amount", preciseAmount);
        customData.put("timestamp", preciseTime);
        ProjectContractDO contract = ProjectContractDO.builder()
                .id(10L)
                .contractNo("HT-2026-SNAPSHOT")
                .attachmentUrls(attachmentUrls)
                .status(ProjectContractStatusEnum.ACTIVE.getStatus())
                .customData(customData)
                .remark("normalized remark")
                .build();
        when(projectContractMapper.selectByIdForUpdate(eq(10L))).thenReturn(contract);
        when(projectContractMapper.updateById(any(ProjectContractDO.class))).thenReturn(1);

        projectContractService.voidContract(10L, 30L);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        Map<String, Object> before = logCaptor.getValue().getBeforeSnapshot();
        Map<String, Object> after = logCaptor.getValue().getAfterSnapshot();
        assertContractSnapshot(before, ProjectContractStatusEnum.ACTIVE.getStatus());
        assertContractSnapshot(after, ProjectContractStatusEnum.VOIDED.getStatus());

        List<String> beforeAttachments = (List<String>) before.get("attachmentUrls");
        List<String> afterAttachments = (List<String>) after.get("attachmentUrls");
        Map<String, Object> beforeCustomData = (Map<String, Object>) before.get("customData");
        Map<String, Object> afterCustomData = (Map<String, Object>) after.get("customData");
        Map<String, Object> beforeNested = (Map<String, Object>) beforeCustomData.get("nested");
        Map<String, Object> afterNested = (Map<String, Object>) afterCustomData.get("nested");
        List<Object> beforeItems = (List<Object>) beforeNested.get("items");
        List<Object> afterItems = (List<Object>) afterNested.get("items");
        assertNotSame(attachmentUrls, beforeAttachments);
        assertNotSame(beforeAttachments, afterAttachments);
        assertNotSame(customData, beforeCustomData);
        assertNotSame(beforeCustomData, afterCustomData);
        assertNotSame(nested, beforeNested);
        assertNotSame(beforeNested, afterNested);
        assertNotSame(nestedItems, beforeItems);
        assertNotSame(beforeItems, afterItems);
        assertEquals(preciseAmount, beforeCustomData.get("amount"));
        assertEquals(preciseAmount, afterCustomData.get("amount"));
        assertEquals(preciseTime, beforeCustomData.get("timestamp"));
        assertEquals(preciseTime, afterCustomData.get("timestamp"));

        attachmentUrls.add("/files/original-only.pdf");
        nestedItems.add("original-only");
        nested.put("originalOnly", true);
        customData.put("outerOriginalOnly", true);
        contract.setRemark("mutated original");
        assertEquals(Arrays.asList("/files/a.pdf", "/files/b.pdf"), beforeAttachments);
        assertEquals(Arrays.asList("/files/a.pdf", "/files/b.pdf"), afterAttachments);
        assertEquals(Collections.singletonList("initial"), beforeItems);
        assertEquals(Collections.singletonList("initial"), afterItems);
        assertFalse(beforeCustomData.containsKey("outerOriginalOnly"));
        assertFalse(afterCustomData.containsKey("outerOriginalOnly"));
        assertEquals("normalized remark", before.get("remark"));
        assertEquals("normalized remark", after.get("remark"));

        beforeAttachments.add("/files/before-only.pdf");
        beforeItems.add("before-only");
        beforeCustomData.put("beforeOnly", true);
        assertFalse(afterAttachments.contains("/files/before-only.pdf"));
        assertFalse(afterItems.contains("before-only"));
        assertFalse(afterCustomData.containsKey("beforeOnly"));

        afterAttachments.add("/files/after-only.pdf");
        afterItems.add("after-only");
        afterCustomData.put("afterOnly", true);
        assertFalse(beforeAttachments.contains("/files/after-only.pdf"));
        assertFalse(beforeItems.contains("after-only"));
        assertFalse(beforeCustomData.containsKey("afterOnly"));
    }

    @Test
    void testVoidContract_rejectsCyclicSnapshotBeforePersistence() {
        Map<String, Object> customData = new LinkedHashMap<>();
        customData.put("self", customData);
        when(projectContractMapper.selectByIdForUpdate(eq(10L))).thenReturn(ProjectContractDO.builder()
                .id(10L)
                .status(ProjectContractStatusEnum.ACTIVE.getStatus())
                .customData(customData)
                .build());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> projectContractService.voidContract(10L, 30L));

        assertEquals("Snapshot value contains a cycle: java.util.LinkedHashMap", error.getMessage());
        verify(projectContractMapper, never()).updateById(any(ProjectContractDO.class));
        verifyNoInteractions(projectOperationLogService);
    }

    @Test
    void testVoidContract_rejectsUnknownMutableSnapshotBeforePersistence() {
        Map<String, Object> customData = new LinkedHashMap<>();
        customData.put("mutable", new StringBuilder("value"));
        when(projectContractMapper.selectByIdForUpdate(eq(10L))).thenReturn(ProjectContractDO.builder()
                .id(10L)
                .status(ProjectContractStatusEnum.ACTIVE.getStatus())
                .customData(customData)
                .build());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> projectContractService.voidContract(10L, 30L));

        assertEquals("Unsupported mutable snapshot value type: java.lang.StringBuilder", error.getMessage());
        verify(projectContractMapper, never()).updateById(any(ProjectContractDO.class));
        verifyNoInteractions(projectOperationLogService);
    }

    @Test
    void testGetContractPage() {
        ProjectContractPageReqVO reqVO = new ProjectContractPageReqVO();
        PageResult<ProjectContractDO> expected = new PageResult<>(Collections.singletonList(
                ProjectContractDO.builder().id(10L).contractNo("HT-2026-001").build()), 1L);
        when(projectContractMapper.selectPageByProjectAccess(eq(reqVO))).thenReturn(expected);

        assertEquals(expected, projectContractService.getContractPage(reqVO));
    }

    @Test
    void testGetContractPage_preservesVisibleDatabaseTotalAndPageContents() {
        ProjectContractPageReqVO reqVO = new ProjectContractPageReqVO();
        ProjectContractDO visibleContract = ProjectContractDO.builder()
                .id(20L).contractNo("HT-2026-VISIBLE").build();
        when(projectContractMapper.selectPageByProjectAccess(eq(reqVO)))
                .thenReturn(new PageResult<>(Collections.singletonList(visibleContract), 3L));

        PageResult<ProjectContractDO> result = projectContractService.getContractPage(reqVO);

        assertEquals(Collections.singletonList(visibleContract), result.getList());
        assertEquals(3L, result.getTotal(),
                "total must come from the database page after visibility filtering, not the current list size");
    }

    @Test
    void testGetContractPage_doesNotLoadUnboundedProjectBaseRowsBeforePaging() {
        ProjectContractPageReqVO reqVO = new ProjectContractPageReqVO();
        PageResult<ProjectContractDO> expected = new PageResult<>(Collections.emptyList(), 0L);
        when(projectContractMapper.selectPageByProjectAccess(eq(reqVO))).thenReturn(expected);

        assertEquals(expected, projectContractService.getContractPage(reqVO));

        verify(projectBaseMapper, never()).selectListForDashboardSummary();
    }

    @Test
    void testUpdateContract_rejectsMixedVisibleAndInvisibleProjectsBeforeWrite() {
        when(projectContractMapper.selectByIdForUpdate(eq(10L))).thenReturn(
                ProjectContractDO.builder().id(10L).contractNo("HT-2026-001")
                        .status(ProjectContractStatusEnum.ACTIVE.getStatus()).build());
        when(projectBaseMapper.selectListByContractIds(any()))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder()
                                .id(100L).contractId(10L).build()),
                        Arrays.asList(ProjectBaseDO.builder().id(100L).contractId(10L).build(),
                                ProjectBaseDO.builder().id(101L).contractId(10L).build()));

        assertServiceException(() -> projectContractService.updateContract(10L, saveReqVO("HT-2026-002")),
                CONTRACT_NOT_EXISTS);

        verify(projectContractMapper, never()).updateById(any(ProjectContractDO.class));
        verifyNoInteractions(projectOperationLogService, projectCustomIndexService);
    }

    @Test
    void testVoidContract_rejectsMixedVisibleAndInvisibleProjectsBeforeWrite() {
        when(projectContractMapper.selectByIdForUpdate(eq(10L))).thenReturn(
                ProjectContractDO.builder().id(10L).status(ProjectContractStatusEnum.ACTIVE.getStatus()).build());
        when(projectBaseMapper.selectListByContractIds(any()))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder()
                                .id(100L).contractId(10L).build()),
                        Arrays.asList(ProjectBaseDO.builder().id(100L).contractId(10L).build(),
                                ProjectBaseDO.builder().id(101L).contractId(10L).build()));

        assertServiceException(() -> projectContractService.voidContract(10L, 30L), CONTRACT_NOT_EXISTS);

        verify(projectContractMapper, never()).updateById(any(ProjectContractDO.class));
        verifyNoInteractions(projectOperationLogService);
    }

    @Test
    void testValidateContract_rejectsContractAttachedOnlyToInvisibleProject() {
        when(projectContractMapper.selectById(eq(10L))).thenReturn(
                ProjectContractDO.builder().id(10L).contractNo("HT-2026-001").build());
        when(projectBaseMapper.selectListByContractIds(any()))
                .thenReturn(Collections.emptyList(), Collections.singletonList(
                        ProjectBaseDO.builder().id(100L).contractId(10L).build()));

        assertServiceException(() -> projectContractService.validateContract(10L), CONTRACT_NOT_EXISTS);

        verifyNoInteractions(projectOperationLogService, projectCustomIndexService);
    }

    @Test
    void testUpdateContract_rejectsContractAttachedOnlyToInvisibleProjectBeforeWrite() {
        when(projectContractMapper.selectByIdForUpdate(eq(10L))).thenReturn(
                ProjectContractDO.builder().id(10L).contractNo("HT-2026-001")
                        .status(ProjectContractStatusEnum.ACTIVE.getStatus()).build());
        when(projectBaseMapper.selectListByContractIds(any()))
                .thenReturn(Collections.emptyList(), Collections.singletonList(
                        ProjectBaseDO.builder().id(100L).contractId(10L).build()));

        assertServiceException(() -> projectContractService.updateContract(10L, saveReqVO("HT-2026-002")),
                CONTRACT_NOT_EXISTS);

        verify(projectContractMapper, never()).updateById(any(ProjectContractDO.class));
        verifyNoInteractions(projectOperationLogService, projectCustomIndexService);
    }

    @Test
    void testVoidContract_rejectsContractAttachedOnlyToInvisibleProjectBeforeWrite() {
        when(projectContractMapper.selectByIdForUpdate(eq(10L))).thenReturn(
                ProjectContractDO.builder().id(10L).status(ProjectContractStatusEnum.ACTIVE.getStatus()).build());
        when(projectBaseMapper.selectListByContractIds(any()))
                .thenReturn(Collections.emptyList(), Collections.singletonList(
                        ProjectBaseDO.builder().id(100L).contractId(10L).build()));

        assertServiceException(() -> projectContractService.voidContract(10L, 30L), CONTRACT_NOT_EXISTS);

        verify(projectContractMapper, never()).updateById(any(ProjectContractDO.class));
        verifyNoInteractions(projectOperationLogService);
    }

    @Test
    void testGetContractPage_delegatesVisibilityPredicateToMapper() {
        ProjectContractPageReqVO reqVO = new ProjectContractPageReqVO();
        when(projectContractMapper.selectPageByProjectAccess(eq(reqVO)))
                .thenReturn(new PageResult<>(Collections.emptyList(), 0L));

        PageResult<ProjectContractDO> result = projectContractService.getContractPage(reqVO);

        assertEquals(Collections.emptyList(), result.getList());
        assertEquals(0L, result.getTotal());
    }

    @Test
    void testValidateContract_rejectsContractFilteredByTenantBeforeProjectLookup() {
        assertServiceException(() -> projectContractService.validateContract(10L), CONTRACT_NOT_EXISTS);

        verifyNoInteractions(projectBaseMapper, projectOperationLogService, projectCustomIndexService);
    }

    @Test
    void testContractModelsDoNotExposeOrderFinancialFields() {
        List<Class<?>> modelTypes = Arrays.asList(ProjectContractDO.class, ProjectContractSaveReqVO.class,
                ProjectContractRespVO.class, ProjectContractPageReqVO.class);
        List<String> forbiddenFields = Arrays.asList("contractAmount", "totalCostAmount", "receivedAmount",
                "profitAmount", "profitRate", "costAmount", "incomeAmount");

        for (Class<?> modelType : modelTypes) {
            for (Field field : modelType.getDeclaredFields()) {
                if (modelType == ProjectContractRespVO.class && "contractAmount".equals(field.getName())) {
                    assertEquals(BigDecimal.class, field.getType(), "合同金额仅为响应中的项目汇总值");
                    continue;
                }
                assertFalse(forbiddenFields.contains(field.getName()),
                        modelType.getSimpleName() + " must not expose " + field.getName());
            }
        }
    }

    @Test
    void testCreateContractWithCustomerValidatesAndPersists() {
        ProjectContractSaveReqVO request = saveReqVO("HT-CUSTOMER");
        request.setCustomerId(7L);
        doAnswer(invocation -> {
            ProjectContractDO row = invocation.getArgument(0);
            row.setId(70L);
            assertEquals(7L, row.getCustomerId());
            return 1;
        }).when(projectContractMapper).insert(any(ProjectContractDO.class));
        assertEquals(70L, projectContractService.createContract(request));
        verify(contractCustomerService).validateCustomer(7L);
    }

    @Test
    void testUpdateCanClearExistingCustomer() {
        when(projectContractMapper.selectByIdForUpdate(10L)).thenReturn(ProjectContractDO.builder()
                .id(10L).contractNo("HT-CLEAR").customerId(7L).status("active").build());
        when(projectContractMapper.updateById(any(ProjectContractDO.class))).thenReturn(1);
        when(projectContractMapper.clearCustomerId(10L)).thenReturn(1);
        projectContractService.updateContract(10L, saveReqVO("HT-CLEAR"));
        verify(projectContractMapper).clearCustomerId(10L);
        verifyNoInteractions(contractCustomerService);
    }

    @Test
    void testInvalidCustomerFailsBeforeContractInsert() {
        ProjectContractSaveReqVO request = saveReqVO("HT-INVALID-CUSTOMER");
        request.setCustomerId(7L);
        doThrow(new IllegalArgumentException("客户不可用")).when(contractCustomerService).validateCustomer(7L);
        assertThrows(IllegalArgumentException.class, () -> projectContractService.createContract(request));
        verify(projectContractMapper, never()).insert(any(ProjectContractDO.class));
    }

    private ProjectContractSaveReqVO saveReqVO(String contractNo) {
        ProjectContractSaveReqVO reqVO = new ProjectContractSaveReqVO();
        reqVO.setContractNo(contractNo);
        reqVO.setRemark("框架采购合同");
        reqVO.setCustomData(Collections.<String, Object>singletonMap("region", "north"));
        return reqVO;
    }

    private void assertContractSnapshot(Map<String, Object> snapshot, String expectedStatus) {
        assertEquals(10L, snapshot.get("id"));
        assertEquals("HT-2026-SNAPSHOT", snapshot.get("contractNo"));
        assertEquals(Arrays.asList("/files/a.pdf", "/files/b.pdf"), snapshot.get("attachmentUrls"));
        assertEquals(expectedStatus, snapshot.get("status"));
        assertEquals("normalized remark", snapshot.get("remark"));
        Map<?, ?> customData = (Map<?, ?>) snapshot.get("customData");
        assertEquals(new BigDecimal("123.4500"), customData.get("amount"));
        assertEquals(LocalDateTime.of(2026, 7, 17, 12, 34, 56, 123456789), customData.get("timestamp"));
    }

    private String emojiText(int codePointCount) {
        return String.join("", Collections.nCopies(codePointCount, "\uD83D\uDE00"));
    }

}
