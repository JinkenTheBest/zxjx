package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplatePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplateSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTemplateItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTemplateMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TEMPLATE_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TEMPLATE_ITEM_EMPTY;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TEMPLATE_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TEMPLATE_WEIGHT_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectProcessTemplateServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectProcessTemplateServiceImpl projectProcessTemplateService;

    @Mock
    private ProjectProcessTemplateMapper projectProcessTemplateMapper;
    @Mock
    private ProjectProcessTemplateItemMapper projectProcessTemplateItemMapper;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @ParameterizedTest
    @ValueSource(strings = {"amountNull", "amountNegative", "amountPrecision", "qtyZero", "qtyNegative", "qtyPrecision", "startNull", "endNull", "dateReversed"})
    void rejectsInvalidPlanBeforeWriting(String invalid) {
        ProjectProcessTemplateSaveReqVO req = createTemplateReqVO("GX-INVALID");
        ProjectProcessTemplateSaveReqVO.Item item = req.getItems().get(0);
        switch (invalid) {
            case "amountNull": item.setInitialLaborAmount(null); break;
            case "amountNegative": item.setInitialLaborAmount(new BigDecimal("-1")); break;
            case "amountPrecision": item.setInitialLaborAmount(new BigDecimal("0.001")); break;
            case "qtyZero": item.setTargetQty(BigDecimal.ZERO); break;
            case "qtyNegative": item.setTargetQty(new BigDecimal("-1")); break;
            case "qtyPrecision": item.setTargetQty(new BigDecimal("0.00001")); break;
            case "startNull": item.setPlanStartDate(null); break;
            case "endNull": item.setPlanFinishDate(null); break;
            case "dateReversed": item.setPlanFinishDate(item.getPlanStartDate().minusDays(1)); break;
        }
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> projectProcessTemplateService.createProcessTemplate(req));
        verify(projectProcessTemplateMapper, never()).insert(any(ProjectProcessTemplateDO.class));
        verifyNoInteractions(projectProcessTemplateItemMapper);
    }

    @Test
    void zeroAmountAndSameDayAreValidAndMappedWithoutMultiplication() {
        ProjectProcessTemplateSaveReqVO req = createTemplateReqVO("GX-ZERO");
        req.getItems().get(1).setInitialLaborAmount(BigDecimal.ZERO);
        req.getItems().get(1).setPlanFinishDate(req.getItems().get(1).getPlanStartDate());
        projectProcessTemplateService.createProcessTemplate(req);
        ArgumentCaptor<List<ProjectProcessTemplateItemDO>> captor = itemListCaptor();
        verify(projectProcessTemplateItemMapper).insertBatch(captor.capture());
        assertBigDecimal("300", captor.getValue().get(0).getInitialLaborAmount());
        assertBigDecimal("10", captor.getValue().get(0).getTargetQty());
        assertBigDecimal("0", captor.getValue().get(1).getInitialLaborAmount());
        assertEquals(req.getItems().get(1).getPlanStartDate(), captor.getValue().get(1).getPlanFinishDate());
    }

    @Test
    void testCreateProcessTemplate_success() {
        ProjectProcessTemplateSaveReqVO createReqVO = createTemplateReqVO("GX-MAIN");
        doAnswer(invocation -> {
            ProjectProcessTemplateDO template = invocation.getArgument(0);
            template.setId(100L);
            return 1;
        }).when(projectProcessTemplateMapper).insert(any(ProjectProcessTemplateDO.class));

        Long templateId = projectProcessTemplateService.createProcessTemplate(createReqVO);

        assertEquals(100L, templateId);
        ArgumentCaptor<List<ProjectProcessTemplateItemDO>> itemCaptor = itemListCaptor();
        verify(projectProcessTemplateItemMapper).insertBatch(itemCaptor.capture());
        assertEquals(2, itemCaptor.getValue().size());
        assertEquals(100L, itemCaptor.getValue().get(0).getTemplateId());
        assertEquals("disassemble", itemCaptor.getValue().get(0).getProcessCode());
        assertBigDecimal("40.0000", itemCaptor.getValue().get(0).getWeightPercent());
    }

    @Test
    void testCreateProcessTemplate_codeDuplicate() {
        ProjectProcessTemplateSaveReqVO createReqVO = createTemplateReqVO("GX-DUP");
        when(projectProcessTemplateMapper.selectByTemplateCode(eq("GX-DUP"))).thenReturn(new ProjectProcessTemplateDO());

        assertServiceException(() -> projectProcessTemplateService.createProcessTemplate(createReqVO),
                PROCESS_TEMPLATE_CODE_DUPLICATE);
    }

    @Test
    void testCreateProcessTemplate_itemEmpty() {
        ProjectProcessTemplateSaveReqVO createReqVO = createTemplateReqVO("GX-EMPTY");
        createReqVO.setItems(Collections.emptyList());

        assertServiceException(() -> projectProcessTemplateService.createProcessTemplate(createReqVO),
                PROCESS_TEMPLATE_ITEM_EMPTY);
    }

    @Test
    void testCreateProcessTemplate_weightInvalid() {
        ProjectProcessTemplateSaveReqVO createReqVO = createTemplateReqVO("GX-BAD-WEIGHT");
        createReqVO.getItems().get(0).setWeightPercent(new BigDecimal("-0.0001"));

        assertServiceException(() -> projectProcessTemplateService.createProcessTemplate(createReqVO),
                PROCESS_TEMPLATE_WEIGHT_INVALID);
    }

    @Test
    void testUpdateProcessTemplate_success() {
        ProjectProcessTemplateSaveReqVO updateReqVO = createTemplateReqVO("GX-UPDATE");
        updateReqVO.setId(100L);
        updateReqVO.getItems().get(0).setInitialLaborAmount(new BigDecimal("113"));
        updateReqVO.getItems().get(0).setTaxRate(new BigDecimal("13"));
        when(projectProcessTemplateMapper.selectByIdForUpdate(eq(100L))).thenReturn(ProjectProcessTemplateDO.builder()
                .id(100L).templateCode("GX-OLD").build());
        when(projectProcessTemplateMapper.updateById(any(ProjectProcessTemplateDO.class))).thenReturn(1);

        projectProcessTemplateService.updateProcessTemplate(updateReqVO);

        InOrder inOrder = inOrder(projectProcessTemplateMapper, projectProcessTemplateItemMapper);
        inOrder.verify(projectProcessTemplateMapper).selectByIdForUpdate(eq(100L));
        inOrder.verify(projectProcessTemplateMapper).updateById(any(ProjectProcessTemplateDO.class));
        inOrder.verify(projectProcessTemplateItemMapper).deleteByTemplateId(eq(100L));
        verify(projectProcessTemplateMapper).updateById(any(ProjectProcessTemplateDO.class));
        ArgumentCaptor<List<ProjectProcessTemplateItemDO>> rows = itemListCaptor();
        inOrder.verify(projectProcessTemplateItemMapper).insertBatch(rows.capture());
        assertBigDecimal("113", rows.getValue().get(0).getInitialLaborAmount());
        assertBigDecimal("13", rows.getValue().get(0).getTaxRate());
        assertBigDecimal("100", rows.getValue().get(0).getNetInitialLaborAmount());
        assertBigDecimal("0", rows.getValue().get(1).getTaxRate());
        assertNull(rows.getValue().get(1).getNetInitialLaborAmount());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateProcessTemplate_nonSingleAffectedRowsFailsBeforeReplacingItems(int actualRows) {
        ProjectProcessTemplateSaveReqVO updateReqVO = createTemplateReqVO("GX-UPDATE");
        updateReqVO.setId(100L);
        when(projectProcessTemplateMapper.selectByIdForUpdate(eq(100L))).thenReturn(ProjectProcessTemplateDO.builder()
                .id(100L).templateCode("GX-OLD").build());
        when(projectProcessTemplateMapper.updateById(any(ProjectProcessTemplateDO.class))).thenReturn(actualRows);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectProcessTemplateService.updateProcessTemplate(updateReqVO));

        assertEquals("Persistence write failed: operation=update process template, actualRows=" + actualRows
                + ", expectedRows=1", failure.getMessage());
        verifyNoInteractions(projectProcessTemplateItemMapper);
    }

    @Test
    void testDeleteProcessTemplate_logsSnapshotAfterPersistence() {
        String normalizedReason = supplementaryText(500);
        ProjectProcessTemplateDO template = ProjectProcessTemplateDO.builder()
                .id(100L)
                .templateCode("GX-DELETE")
                .templateName("待删除工序模板")
                .enabled(true)
                .remark("旧配置")
                .build();
        List<ProjectProcessTemplateItemDO> items = Arrays.asList(
                ProjectProcessTemplateItemDO.builder().id(201L).templateId(100L)
                        .processCode("cut").processName("下料").sortNo(1).build(),
                ProjectProcessTemplateItemDO.builder().id(202L).templateId(100L)
                        .processCode("weld").processName("焊接").sortNo(2).build());
        when(projectProcessTemplateMapper.selectByIdForUpdate(eq(100L))).thenReturn(template);
        when(projectProcessTemplateItemMapper.selectListByTemplateId(eq(100L))).thenReturn(items);
        when(projectProcessTemplateItemMapper.deleteByTemplateId(eq(100L))).thenReturn(2);
        when(projectProcessTemplateMapper.deleteById(eq(100L))).thenReturn(1);

        projectProcessTemplateService.deleteProcessTemplate(100L, 30L, "  " + normalizedReason + "  ");

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder inOrder = inOrder(projectProcessTemplateMapper, projectProcessTemplateItemMapper,
                projectOperationLogService);
        inOrder.verify(projectProcessTemplateMapper).selectByIdForUpdate(eq(100L));
        inOrder.verify(projectProcessTemplateItemMapper).deleteByTemplateId(eq(100L));
        inOrder.verify(projectProcessTemplateMapper).deleteById(eq(100L));
        inOrder.verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_process_template", log.getObjectCode());
        assertEquals(100L, log.getBizId());
        assertEquals("process_template_delete", log.getActionType());
        assertEquals(normalizedReason, log.getReason());
        assertEquals(30L, log.getOperatorUserId());
        assertEquals(100L, log.getBeforeSnapshot().get("id"));
        assertEquals("GX-DELETE", log.getBeforeSnapshot().get("templateCode"));
        assertEquals("待删除工序模板", log.getBeforeSnapshot().get("templateName"));
        assertEquals(true, log.getBeforeSnapshot().get("enabled"));
        assertEquals("旧配置", log.getBeforeSnapshot().get("remark"));
        assertEquals(2, ((List<?>) log.getBeforeSnapshot().get("items")).size());
        assertEquals(Collections.singletonMap("deleted", true), log.getAfterSnapshot());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteProcessTemplate_nonSingleAffectedRowsFailsWithActualRows(int actualRows) {
        when(projectProcessTemplateMapper.selectByIdForUpdate(eq(100L)))
                .thenReturn(ProjectProcessTemplateDO.builder().id(100L).templateCode("GX-DELETE").build());
        when(projectProcessTemplateMapper.deleteById(eq(100L))).thenReturn(actualRows);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectProcessTemplateService.deleteProcessTemplate(100L, 30L, "obsolete"));

        assertEquals("Persistence write failed: operation=delete process template, actualRows=" + actualRows
                + ", expectedRows=1", failure.getMessage());
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testDeleteProcessTemplate_itemDeleteCountMismatchFailsBeforeTemplateDelete() {
        when(projectProcessTemplateMapper.selectByIdForUpdate(eq(100L)))
                .thenReturn(ProjectProcessTemplateDO.builder().id(100L).templateCode("GX-DELETE").build());
        when(projectProcessTemplateItemMapper.selectListByTemplateId(eq(100L))).thenReturn(Arrays.asList(
                ProjectProcessTemplateItemDO.builder().id(201L).templateId(100L).build(),
                ProjectProcessTemplateItemDO.builder().id(202L).templateId(100L).build()));
        when(projectProcessTemplateItemMapper.deleteByTemplateId(eq(100L))).thenReturn(1);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectProcessTemplateService.deleteProcessTemplate(100L, 30L, "obsolete"));

        assertEquals("Persistence write failed: operation=delete process template items, actualRows=1, "
                + "expectedRows=2", failure.getMessage());
        verify(projectProcessTemplateMapper, never()).deleteById(eq(100L));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testDeleteProcessTemplate_blankReasonFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectProcessTemplateService.deleteProcessTemplate(100L, 30L, "  \t  "));

        assertEquals("reason must not be blank", failure.getMessage());
        verifyNoInteractions(projectProcessTemplateMapper, projectProcessTemplateItemMapper,
                projectOperationLogService);
    }

    @Test
    void testDeleteProcessTemplate_reasonOver500CodePointsFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectProcessTemplateService.deleteProcessTemplate(100L, 30L, supplementaryText(501)));

        assertEquals("reason cannot exceed 500 characters", failure.getMessage());
        verifyNoInteractions(projectProcessTemplateMapper, projectProcessTemplateItemMapper,
                projectOperationLogService);
    }

    @Test
    void testDeleteProcessTemplate_notExists() {
        assertServiceException(() -> projectProcessTemplateService.deleteProcessTemplate(100L, 30L, "obsolete"),
                PROCESS_TEMPLATE_NOT_EXISTS);

        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testGetProcessTemplatePage() {
        ProjectProcessTemplatePageReqVO pageReqVO = new ProjectProcessTemplatePageReqVO();
        PageResult<ProjectProcessTemplateDO> pageResult = new PageResult<>(
                Collections.singletonList(ProjectProcessTemplateDO.builder().id(100L).build()), 1L);
        when(projectProcessTemplateMapper.selectPage(eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectProcessTemplateDO> result = projectProcessTemplateService.getProcessTemplatePage(pageReqVO);

        assertPojoEquals(pageResult, result);
    }

    private ProjectProcessTemplateSaveReqVO createTemplateReqVO(String templateCode) {
        ProjectProcessTemplateSaveReqVO reqVO = new ProjectProcessTemplateSaveReqVO();
        reqVO.setTemplateCode(templateCode);
        reqVO.setTemplateName("维修主流程");
        reqVO.setEnabled(true);
        ProjectProcessTemplateSaveReqVO.Item first = new ProjectProcessTemplateSaveReqVO.Item();
        first.setProcessCode("disassemble");
        first.setProcessName("拆解");
        first.setSortNo(1);
        first.setWeightPercent(new BigDecimal("40.0000"));
        first.setDefaultOwnerDeptId(200L);
        first.setDefaultOwnerUserId(300L);
        ProjectProcessTemplateSaveReqVO.Item second = new ProjectProcessTemplateSaveReqVO.Item();
        second.setProcessCode("assemble");
        second.setProcessName("装配");
        second.setSortNo(2);
        second.setWeightPercent(new BigDecimal("60.0000"));
        for (ProjectProcessTemplateSaveReqVO.Item item : Arrays.asList(first, second)) {
            item.setInitialLaborAmount(new BigDecimal("300.00"));
            item.setTargetQty(new BigDecimal("10.0000"));
            item.setPlanStartDate(java.time.LocalDate.of(2026, 9, 23));
            item.setPlanFinishDate(java.time.LocalDate.of(2026, 9, 25));
        }
        reqVO.setItems(java.util.Arrays.asList(first, second));
        return reqVO;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private ArgumentCaptor<List<ProjectProcessTemplateItemDO>> itemListCaptor() {
        return ArgumentCaptor.forClass((Class) List.class);
    }

    private void assertBigDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private static String supplementaryText(int codePointCount) {
        return String.join("", Collections.nCopies(codePointCount, "\uD83D\uDEE0"));
    }

}
