package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceProgressEnum;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_BATCH_QUANTITY_OVERFLOW;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectAcceptanceProgressServiceImplTest extends BaseMockitoUnitTest {

    private static final Long PROJECT_ID = 10L;

    @InjectMocks
    private ProjectAcceptanceProgressServiceImpl progressService;

    @Mock
    private ProjectAcceptanceRecordMapper acceptanceRecordMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;

    @Test
    void testRecalculate_noEffectiveAcceptanceFactSetsPending() {
        stubAggregates(null, null);
        stubProjectUpdateSuccess();

        progressService.recalculateAcceptanceProgress(project("100"));

        assertUpdatedProgress(ProjectAcceptanceProgressEnum.PENDING.getProgress());
        verify(acceptanceRecordMapper).sumEffectiveQualifiedQtyByProjectId(eq(PROJECT_ID));
    }

    @Test
    void testRecalculate_allUnqualifiedFactSetsPartial() {
        stubAggregates("40", null);
        stubProjectUpdateSuccess();

        progressService.recalculateAcceptanceProgress(project("100"));

        assertUpdatedProgress(ProjectAcceptanceProgressEnum.PARTIAL.getProgress());
    }

    @Test
    void testRecalculate_effectiveQualifiedBelowProductSetsPartial() {
        stubAggregates("40", "40");
        stubProjectUpdateSuccess();

        progressService.recalculateAcceptanceProgress(project("100"));

        assertUpdatedProgress(ProjectAcceptanceProgressEnum.PARTIAL.getProgress());
    }

    @Test
    void testRecalculate_effectiveQualifiedEqualsProductSetsCompleted() {
        stubAggregates("100", "100.0000");
        stubProjectUpdateSuccess();

        progressService.recalculateAcceptanceProgress(project("100"));

        assertUpdatedProgress(ProjectAcceptanceProgressEnum.COMPLETED.getProgress());
    }

    @Test
    void testRecalculate_effectiveQualifiedAboveProductFailsLoudly() {
        stubAggregates("100", "100.0001");

        assertServiceException(() -> progressService.recalculateAcceptanceProgress(project("100")),
                ACCEPTANCE_BATCH_QUANTITY_OVERFLOW);

        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
    }

    @Test
    void testRecalculate_effectiveQualifiedAboveInitialBatchFailsLoudly() {
        stubAggregates("80", "80.0001");

        assertServiceException(() -> progressService.recalculateAcceptanceProgress(project("100")),
                ACCEPTANCE_BATCH_QUANTITY_OVERFLOW);

        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
    }

    @Test
    void testRecalculate_initialBatchAboveProductFailsLoudly() {
        stubAggregates("100.0001", "80");

        assertServiceException(() -> progressService.recalculateAcceptanceProgress(project("100")),
                ACCEPTANCE_BATCH_QUANTITY_OVERFLOW);

        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testRecalculate_projectAcceptanceStatusUnexpectedUpdateRowsFailsLoudly(int affectedRows) {
        stubAggregates("40", "40");
        when(projectBaseMapper.updateById(any(ProjectBaseDO.class))).thenReturn(affectedRows);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> progressService.recalculateAcceptanceProgress(project("100")));

        assertEquals("Failed to update acceptance progress for project 10: expected 1 updated row, actual rows="
                + affectedRows, error.getMessage());
    }

    private void stubAggregates(String initialBatchQty, String effectiveQualifiedQty) {
        when(acceptanceRecordMapper.sumEffectiveInitialBatchQtyByProjectId(eq(PROJECT_ID)))
                .thenReturn(decimal(initialBatchQty));
        when(acceptanceRecordMapper.sumEffectiveQualifiedQtyByProjectId(eq(PROJECT_ID)))
                .thenReturn(decimal(effectiveQualifiedQty));
    }

    private void stubProjectUpdateSuccess() {
        when(projectBaseMapper.updateById(any(ProjectBaseDO.class))).thenReturn(1);
    }

    private ProjectBaseDO project(String productQty) {
        return ProjectBaseDO.builder()
                .id(PROJECT_ID)
                .productQty(new BigDecimal(productQty))
                .status("pending_acceptance")
                .build();
    }

    private BigDecimal decimal(String value) {
        return value == null ? null : new BigDecimal(value);
    }

    private void assertUpdatedProgress(String expectedProgress) {
        ArgumentCaptor<ProjectBaseDO> captor = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).updateById(captor.capture());
        ProjectBaseDO update = captor.getValue();
        assertEquals(PROJECT_ID, update.getId());
        assertEquals(expectedProgress, update.getAcceptanceStatus());
        assertNull(update.getStatus(), "Acceptance progress must not mutate the project main status");
    }

}
