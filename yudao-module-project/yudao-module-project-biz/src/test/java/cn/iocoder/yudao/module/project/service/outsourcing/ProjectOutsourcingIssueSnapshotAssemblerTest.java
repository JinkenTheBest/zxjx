package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueItemDO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ProjectOutsourcingIssueSnapshotAssemblerTest {

    private final ProjectOutsourcingIssueSnapshotAssembler assembler =
            new ProjectOutsourcingIssueSnapshotAssembler();

    @Test
    @SuppressWarnings("unchecked")
    void testSnapshot_capturesLargeIssueAndItemFacts() {
        LocalDateTime confirmedAt = LocalDateTime.of(2026, 7, 28, 10, 11, 12);
        LocalDateTime reversedAt = LocalDateTime.of(2026, 7, 28, 13, 14, 15);
        String largeRemark = repeat("R", 500);
        String largeWarehouseName = repeat("W", 255);
        ProjectOutsourcingIssueDO issue = issue(confirmedAt, reversedAt, largeRemark);
        ProjectOutsourcingIssueItemDO item = item(largeWarehouseName);

        Map<String, Object> snapshot = assembler.snapshot(issue, Collections.singletonList(item));
        List<Map<String, Object>> itemSnapshots = (List<Map<String, Object>>) snapshot.get("items");
        Map<String, Object> itemSnapshot = itemSnapshots.get(0);

        assertAll(
                () -> assertEquals(Long.MAX_VALUE, snapshot.get("id")),
                () -> assertEquals("ISSUE-9223372036854775807", snapshot.get("issueNo")),
                () -> assertEquals(801L, snapshot.get("orderId")),
                () -> assertEquals(802L, snapshot.get("projectId")),
                () -> assertEquals("REVERSED", snapshot.get("status")),
                () -> assertEquals("request-confirm-100", snapshot.get("requestId")),
                () -> assertEquals(803L, snapshot.get("confirmedBy")),
                () -> assertEquals(confirmedAt, snapshot.get("confirmedAt")),
                () -> assertEquals("request-reverse-100", snapshot.get("reverseRequestId")),
                () -> assertEquals(804L, snapshot.get("reversedBy")),
                () -> assertEquals(reversedAt, snapshot.get("reversedAt")),
                () -> assertEquals("reverse reason", snapshot.get("reverseReason")),
                () -> assertEquals(largeRemark, snapshot.get("remark")),
                () -> assertEquals(1, itemSnapshots.size()),
                () -> assertEquals(901L, itemSnapshot.get("id")),
                () -> assertEquals(902L, itemSnapshot.get("orderItemId")),
                () -> assertEquals(903L, itemSnapshot.get("materialId")),
                () -> assertEquals("MAT-903", itemSnapshot.get("materialCodeSnapshot")),
                () -> assertEquals("Material 903", itemSnapshot.get("materialNameSnapshot")),
                () -> assertEquals("SPEC-903", itemSnapshot.get("specModelSnapshot")),
                () -> assertEquals("kg", itemSnapshot.get("unitSnapshot")),
                () -> assertEquals(new BigDecimal("99999999999999.9999"), itemSnapshot.get("quantity")),
                () -> assertEquals(new BigDecimal("9999999999999999.99"),
                        itemSnapshot.get("inventoryUnitCost")),
                () -> assertEquals("WH-SOURCE", itemSnapshot.get("sourceWarehouseCode")),
                () -> assertEquals(largeWarehouseName, itemSnapshot.get("sourceWarehouseName")),
                () -> assertEquals("outsourcing:904", itemSnapshot.get("targetWarehouseCode")),
                () -> assertEquals("Vendor 904", itemSnapshot.get("targetWarehouseName")),
                () -> assertEquals(905L, itemSnapshot.get("sourceStockLedgerId")),
                () -> assertEquals(906L, itemSnapshot.get("targetStockLedgerId")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testSnapshot_freezesMapValuesWhenSourceObjectsAreMutated() {
        ProjectOutsourcingIssueDO issue = issue(
                LocalDateTime.of(2026, 7, 28, 10, 11, 12),
                LocalDateTime.of(2026, 7, 28, 13, 14, 15), "original remark");
        ProjectOutsourcingIssueItemDO item = item("Original warehouse");
        List<ProjectOutsourcingIssueItemDO> items = new ArrayList<>();
        items.add(item);

        Map<String, Object> snapshot = assembler.snapshot(issue, items);
        issue.setRemark("mutated remark");
        issue.setStatus("MUTATED");
        item.setQuantity(new BigDecimal("1.0000"));
        item.setMaterialCodeSnapshot("MUTATED-CODE");
        item.setMaterialNameSnapshot("Mutated material");
        item.setSpecModelSnapshot("MUTATED-SPEC");
        item.setUnitSnapshot("piece");
        item.setSourceWarehouseName("Mutated warehouse");
        item.setSourceStockLedgerId(999L);
        items.clear();

        List<Map<String, Object>> itemSnapshots = (List<Map<String, Object>>) snapshot.get("items");
        Map<String, Object> itemSnapshot = itemSnapshots.get(0);
        assertAll(
                () -> assertEquals("REVERSED", snapshot.get("status")),
                () -> assertEquals("original remark", snapshot.get("remark")),
                () -> assertEquals(1, itemSnapshots.size()),
                () -> assertEquals("MAT-903", itemSnapshot.get("materialCodeSnapshot")),
                () -> assertEquals("Material 903", itemSnapshot.get("materialNameSnapshot")),
                () -> assertEquals("SPEC-903", itemSnapshot.get("specModelSnapshot")),
                () -> assertEquals("kg", itemSnapshot.get("unitSnapshot")),
                () -> assertEquals(new BigDecimal("99999999999999.9999"), itemSnapshot.get("quantity")),
                () -> assertEquals("Original warehouse", itemSnapshot.get("sourceWarehouseName")),
                () -> assertEquals(905L, itemSnapshot.get("sourceStockLedgerId")));
    }

    private static ProjectOutsourcingIssueDO issue(LocalDateTime confirmedAt, LocalDateTime reversedAt,
                                                    String remark) {
        return ProjectOutsourcingIssueDO.builder()
                .id(Long.MAX_VALUE)
                .issueNo("ISSUE-9223372036854775807")
                .orderId(801L)
                .projectId(802L)
                .status("REVERSED")
                .requestId("request-confirm-100")
                .confirmedBy(803L)
                .confirmedAt(confirmedAt)
                .reverseRequestId("request-reverse-100")
                .reversedBy(804L)
                .reversedAt(reversedAt)
                .reverseReason("reverse reason")
                .remark(remark)
                .build();
    }

    private static ProjectOutsourcingIssueItemDO item(String sourceWarehouseName) {
        return ProjectOutsourcingIssueItemDO.builder()
                .id(901L)
                .issueId(Long.MAX_VALUE)
                .orderItemId(902L)
                .materialId(903L)
                .materialCodeSnapshot("MAT-903")
                .materialNameSnapshot("Material 903")
                .specModelSnapshot("SPEC-903")
                .unitSnapshot("kg")
                .quantity(new BigDecimal("99999999999999.9999"))
                .inventoryUnitCost(new BigDecimal("9999999999999999.99"))
                .sourceWarehouseCode("WH-SOURCE")
                .sourceWarehouseName(sourceWarehouseName)
                .targetWarehouseCode("outsourcing:904")
                .targetWarehouseName("Vendor 904")
                .sourceStockLedgerId(905L)
                .targetStockLedgerId(906L)
                .build();
    }

    private static String repeat(String value, int count) {
        StringBuilder result = new StringBuilder(value.length() * count);
        for (int i = 0; i < count; i++) {
            result.append(value);
        }
        return result.toString();
    }

}
