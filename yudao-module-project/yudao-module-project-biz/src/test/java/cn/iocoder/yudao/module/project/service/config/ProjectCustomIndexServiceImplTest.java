package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectCustomIndexDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectCustomIndexMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFieldDefMapper;
import cn.iocoder.yudao.module.project.service.contract.ProjectContractFinancialFieldPolicy;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.InOrder;
import org.mockito.Spy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_FINANCIAL_FIELD_FORBIDDEN;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectCustomIndexServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectCustomIndexServiceImpl projectCustomIndexService;

    @Mock
    private ProjectCustomIndexMapper projectCustomIndexMapper;
    @Mock
    private ProjectFieldDefMapper projectFieldDefMapper;
    @Spy
    private ProjectContractFinancialFieldPolicy projectContractFinancialFieldPolicy =
            new ProjectContractFinancialFieldPolicy();

    @Test
    void testRefreshIndex_insertsConfiguredIndexFieldsWithTypedColumns() {
        Map<String, Object> customData = new LinkedHashMap<>();
        customData.put("region", "east");
        customData.put("budget", "123.4500");
        customData.put("startDate", "2026-07-03");
        customData.put("checkedAt", "2026-07-03T10:15:30");
        customData.put("ignored", "not-indexed");
        customData.put("unknown", "missing-field-def");
        when(projectFieldDefMapper.selectListByObjectCode(eq("project_base"))).thenReturn(Arrays.asList(
                fieldDef("region", "string", true, false, false),
                fieldDef("budget", "decimal", false, true, false),
                fieldDef("startDate", "date", false, false, true),
                fieldDef("checkedAt", "datetime", true, false, false),
                fieldDef("ignored", "string", false, false, false)));

        projectCustomIndexService.refreshIndex("project_base", 100L, customData);

        ArgumentCaptor<Collection<ProjectCustomIndexDO>> captor = ArgumentCaptor.forClass(Collection.class);
        InOrder inOrder = inOrder(projectCustomIndexMapper);
        inOrder.verify(projectCustomIndexMapper).deleteByObjectCodeAndDataId(eq("project_base"), eq(100L));
        inOrder.verify(projectCustomIndexMapper).insertBatch(captor.capture());
        List<ProjectCustomIndexDO> indexList = (List<ProjectCustomIndexDO>) captor.getValue();
        assertEquals(4, indexList.size());

        ProjectCustomIndexDO region = find(indexList, "region");
        assertEquals("project_base", region.getObjectCode());
        assertEquals(100L, region.getDataId());
        assertEquals("east", region.getFieldValueText());

        ProjectCustomIndexDO budget = find(indexList, "budget");
        assertEquals(new BigDecimal("123.4500"), budget.getFieldValueNumber());

        ProjectCustomIndexDO startDate = find(indexList, "startDate");
        assertEquals(LocalDate.of(2026, 7, 3), startDate.getFieldValueDate());

        ProjectCustomIndexDO checkedAt = find(indexList, "checkedAt");
        assertEquals(LocalDateTime.of(2026, 7, 3, 10, 15, 30), checkedAt.getFieldValueDatetime());
    }

    @Test
    void testRefreshIndex_emptyCustomDataOnlyDeletesOldIndex() {
        projectCustomIndexService.refreshIndex("project_base", 100L, Collections.emptyMap());

        verify(projectCustomIndexMapper).deleteByObjectCodeAndDataId(eq("project_base"), eq(100L));
        verify(projectCustomIndexMapper, never()).insertBatch((Collection<ProjectCustomIndexDO>) org.mockito.Mockito.any());
    }

    @Test
    void testRefreshIndex_invalidNumberFailsBeforeMutatingIndex() {
        Map<String, Object> customData = new LinkedHashMap<>();
        customData.put("budget", "not-a-number");
        when(projectFieldDefMapper.selectListByObjectCode(eq("project_base"))).thenReturn(Collections.singletonList(
                fieldDef("budget", "decimal", true, false, false)));

        assertThrows(IllegalArgumentException.class,
                () -> projectCustomIndexService.refreshIndex("project_base", 100L, customData));

        verify(projectCustomIndexMapper, never()).deleteByObjectCodeAndDataId(eq("project_base"), eq(100L));
        verify(projectCustomIndexMapper, never()).insertBatch((Collection<ProjectCustomIndexDO>) org.mockito.Mockito.any());
    }

    @Test
    void testRefreshIndex_rejectsContractFinancialKeyBeforeDeletingOldIndex() {
        Map<String, Object> customData = new LinkedHashMap<>();
        customData.put("nested", Collections.singletonList(
                new Object[] {Collections.singletonMap(" total-cost.amount ", 1)}));

        assertServiceException(() -> projectCustomIndexService.refreshIndex(
                        "project_contract", 100L, customData),
                CONTRACT_FINANCIAL_FIELD_FORBIDDEN);

        verify(projectFieldDefMapper, never()).selectListByObjectCode(eq("project_contract"));
        verify(projectCustomIndexMapper, never()).deleteByObjectCodeAndDataId(eq("project_contract"), eq(100L));
        verify(projectCustomIndexMapper, never()).insertBatch(
                (Collection<ProjectCustomIndexDO>) org.mockito.Mockito.any());
    }

    @Test
    void testDeleteIndex_deletesByObjectAndDataId() {
        projectCustomIndexService.deleteIndex("project_base", 100L);

        verify(projectCustomIndexMapper).deleteByObjectCodeAndDataId(eq("project_base"), eq(100L));
    }

    private ProjectFieldDefDO fieldDef(String fieldCode, String fieldType,
            boolean searchable, boolean sortable, boolean groupable) {
        return ProjectFieldDefDO.builder()
                .objectCode("project_base")
                .fieldCode(fieldCode)
                .fieldType(fieldType)
                .searchable(searchable)
                .sortable(sortable)
                .groupable(groupable)
                .status(0)
                .build();
    }

    private ProjectCustomIndexDO find(List<ProjectCustomIndexDO> indexList, String fieldCode) {
        return indexList.stream()
                .filter(index -> fieldCode.equals(index.getFieldCode()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing index field: " + fieldCode));
    }

}
