package cn.iocoder.yudao.module.project.service.print.adapter;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.dispatch.ProjectDispatchHistoryDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.dispatch.ProjectDispatchHistoryMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectPrintProductionAdaptersTest extends BaseMockitoUnitTest {

    private static final Set<String> DISPATCH_FIELDS = orderedSet(
            "id", "projectId", "processTaskId", "actionType", "fromOwnerDeptId", "fromOwnerUserId",
            "toOwnerDeptId", "toOwnerUserId", "reason", "operatorUserId", "operateTime", "remark");
    private static final Set<String> ACCEPTANCE_FIELDS = orderedSet(
            "id", "acceptanceNo", "projectId", "processTaskId", "acceptanceType", "sourceAcceptanceId",
            "reworkId", "status", "result", "acceptanceDate", "inspectorUserId", "batchQty", "qualifiedQty",
            "unqualifiedQty", "attachmentUrls", "remark");
    private static final Set<String> REWORK_FIELDS = orderedSet(
            "id", "reworkNo", "projectId", "acceptanceId", "roundNo", "status", "reason", "requirement",
            "startTime", "finishTime", "verifyAcceptanceId", "costAmount", "attachmentUrls", "remark");

    @InjectMocks
    private ProjectPrintDispatchAdapter dispatchAdapter;
    @InjectMocks
    private ProjectPrintAcceptanceAdapter acceptanceAdapter;
    @InjectMocks
    private ProjectPrintReworkAdapter reworkAdapter;

    @Mock
    private ProjectDispatchHistoryMapper dispatchHistoryMapper;
    @Mock
    private ProjectAcceptanceRecordMapper acceptanceRecordMapper;
    @Mock
    private ProjectReworkRecordMapper reworkRecordMapper;

    @Test
    void testDispatchMetadata() {
        assertEquals("project_dispatch_history", dispatchAdapter.getObjectCode());
        assertEquals(new ArrayList<>(DISPATCH_FIELDS), new ArrayList<>(dispatchAdapter.getFixedFieldCodes()));
    }

    @Test
    void testDispatchLoadFieldData() {
        LocalDateTime operateTime = LocalDateTime.of(2026, 7, 15, 9, 30);
        Map<String, Object> customData = Collections.singletonMap("workshop", "A-01");
        ProjectDispatchHistoryDO record = ProjectDispatchHistoryDO.builder()
                .id(1L)
                .projectId(2L)
                .processTaskId(3L)
                .actionType("dispatch")
                .fromOwnerDeptId(4L)
                .fromOwnerUserId(5L)
                .toOwnerDeptId(6L)
                .toOwnerUserId(7L)
                .reason("生产派工")
                .operatorUserId(8L)
                .operateTime(operateTime)
                .customData(customData)
                .remark("加急")
                .build();
        when(dispatchHistoryMapper.selectById(1L)).thenReturn(record);

        ProjectPrintFieldData result = dispatchAdapter.loadFieldData(1L);

        Map<String, Object> expected = new LinkedHashMap<>();
        expected.put("id", 1L);
        expected.put("projectId", 2L);
        expected.put("processTaskId", 3L);
        expected.put("actionType", "dispatch");
        expected.put("fromOwnerDeptId", 4L);
        expected.put("fromOwnerUserId", 5L);
        expected.put("toOwnerDeptId", 6L);
        expected.put("toOwnerUserId", 7L);
        expected.put("reason", "生产派工");
        expected.put("operatorUserId", 8L);
        expected.put("operateTime", operateTime);
        expected.put("remark", "加急");
        assertEquals(LinkedHashMap.class, result.getFixedFields().getClass());
        assertEquals(expected, result.getFixedFields());
        assertEquals(new ArrayList<>(DISPATCH_FIELDS), new ArrayList<>(result.getFixedFields().keySet()));
        assertSame(customData, result.getCustomFields());
        verify(dispatchHistoryMapper).selectById(1L);
    }

    @Test
    void testDispatchLoadFieldDataMissing() {
        assertNull(dispatchAdapter.loadFieldData(99L));
        verify(dispatchHistoryMapper).selectById(99L);
    }

    @Test
    void testAcceptanceMetadata() {
        assertEquals("project_acceptance_record", acceptanceAdapter.getObjectCode());
        assertEquals(new ArrayList<>(ACCEPTANCE_FIELDS), new ArrayList<>(acceptanceAdapter.getFixedFieldCodes()));
    }

    @Test
    void testAcceptanceLoadFieldData() {
        LocalDate acceptanceDate = LocalDate.of(2026, 7, 15);
        Map<String, Object> customData = Collections.singletonMap("inspectionStandard", "GB-01");
        ProjectAcceptanceRecordDO record = ProjectAcceptanceRecordDO.builder()
                .id(10L)
                .acceptanceNo("AC-001")
                .projectId(11L)
                .processTaskId(12L)
                .acceptanceType("initial")
                .sourceAcceptanceId(13L)
                .reworkId(14L)
                .status("qualified")
                .result("qualified")
                .acceptanceDate(acceptanceDate)
                .inspectorUserId(15L)
                .batchQty(new BigDecimal("100.0000"))
                .qualifiedQty(new BigDecimal("98.0000"))
                .unqualifiedQty(new BigDecimal("2.0000"))
                .attachmentUrls(Arrays.asList("a.pdf", "b.pdf"))
                .customData(customData)
                .remark("首检")
                .build();
        when(acceptanceRecordMapper.selectById(10L)).thenReturn(record);

        ProjectPrintFieldData result = acceptanceAdapter.loadFieldData(10L);

        Map<String, Object> expected = new LinkedHashMap<>();
        expected.put("id", 10L);
        expected.put("acceptanceNo", "AC-001");
        expected.put("projectId", 11L);
        expected.put("processTaskId", 12L);
        expected.put("acceptanceType", "initial");
        expected.put("sourceAcceptanceId", 13L);
        expected.put("reworkId", 14L);
        expected.put("status", "qualified");
        expected.put("result", "qualified");
        expected.put("acceptanceDate", acceptanceDate);
        expected.put("inspectorUserId", 15L);
        expected.put("batchQty", new BigDecimal("100.0000"));
        expected.put("qualifiedQty", new BigDecimal("98.0000"));
        expected.put("unqualifiedQty", new BigDecimal("2.0000"));
        expected.put("attachmentUrls", Arrays.asList("a.pdf", "b.pdf"));
        expected.put("remark", "首检");
        assertEquals(LinkedHashMap.class, result.getFixedFields().getClass());
        assertEquals(expected, result.getFixedFields());
        assertEquals(new ArrayList<>(ACCEPTANCE_FIELDS), new ArrayList<>(result.getFixedFields().keySet()));
        assertSame(customData, result.getCustomFields());
        verify(acceptanceRecordMapper).selectById(10L);
    }

    @Test
    void testAcceptanceLoadFieldDataMissing() {
        assertNull(acceptanceAdapter.loadFieldData(99L));
        verify(acceptanceRecordMapper).selectById(99L);
    }

    @Test
    void testReworkMetadata() {
        assertEquals("project_rework_record", reworkAdapter.getObjectCode());
        assertEquals(new ArrayList<>(REWORK_FIELDS), new ArrayList<>(reworkAdapter.getFixedFieldCodes()));
    }

    @Test
    void testReworkLoadFieldData() {
        LocalDateTime startTime = LocalDateTime.of(2026, 7, 15, 10, 0);
        LocalDateTime finishTime = LocalDateTime.of(2026, 7, 15, 15, 0);
        Map<String, Object> customData = Collections.singletonMap("team", "返工一组");
        ProjectReworkRecordDO record = ProjectReworkRecordDO.builder()
                .id(20L)
                .reworkNo("RW-001")
                .projectId(21L)
                .acceptanceId(22L)
                .roundNo(2)
                .status("pending_recheck")
                .reason("尺寸偏差")
                .requirement("重新加工")
                .startTime(startTime)
                .finishTime(finishTime)
                .verifyAcceptanceId(23L)
                .costAmount(new BigDecimal("50.0000"))
                .attachmentUrls(Collections.singletonList("rework.jpg"))
                .customData(customData)
                .remark("二次返工")
                .build();
        when(reworkRecordMapper.selectById(20L)).thenReturn(record);

        ProjectPrintFieldData result = reworkAdapter.loadFieldData(20L);

        Map<String, Object> expected = new LinkedHashMap<>();
        expected.put("id", 20L);
        expected.put("reworkNo", "RW-001");
        expected.put("projectId", 21L);
        expected.put("acceptanceId", 22L);
        expected.put("roundNo", 2);
        expected.put("status", "pending_recheck");
        expected.put("reason", "尺寸偏差");
        expected.put("requirement", "重新加工");
        expected.put("startTime", startTime);
        expected.put("finishTime", finishTime);
        expected.put("verifyAcceptanceId", 23L);
        expected.put("costAmount", new BigDecimal("50.0000"));
        expected.put("attachmentUrls", Collections.singletonList("rework.jpg"));
        expected.put("remark", "二次返工");
        assertEquals(LinkedHashMap.class, result.getFixedFields().getClass());
        assertEquals(expected, result.getFixedFields());
        assertEquals(new ArrayList<>(REWORK_FIELDS), new ArrayList<>(result.getFixedFields().keySet()));
        assertSame(customData, result.getCustomFields());
        verify(reworkRecordMapper).selectById(20L);
    }

    @Test
    void testReworkLoadFieldDataMissing() {
        assertNull(reworkAdapter.loadFieldData(99L));
        verify(reworkRecordMapper).selectById(99L);
    }

    private static Set<String> orderedSet(String... values) {
        return Collections.unmodifiableSet(new java.util.LinkedHashSet<>(Arrays.asList(values)));
    }

}
