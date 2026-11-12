package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.*;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingRepairQuantityPolicy;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ProjectOutsourcingRepairQuantityPolicyTest {
    private final List<ProjectOutsourcingOrderItemDO> orderItems = Arrays.asList(
        ProjectOutsourcingOrderItemDO.builder().id(1L).itemRole("INPUT").materialId(10L).unitSnapshot("件").build(),
        ProjectOutsourcingOrderItemDO.builder().id(2L).itemRole("OUTPUT").returnOfItemId(1L).materialId(10L).unitSnapshot("件").build());
    @Test void goodThreeBadTwoConsumeExactlyFiveVirtualIssuedUnits() {
        Map<Long, BigDecimal> current = ProjectOutsourcingRepairQuantityPolicy.currentByInput(orderItems, Arrays.asList(
            row(2L,"REPAIRED_RETURN","3"), row(1L,"UNUSED_INPUT_RETURN","2")));
        assertEquals(new BigDecimal("5"), current.get(1L));
        assertDoesNotThrow(() -> ProjectOutsourcingRepairQuantityPolicy.validateWithinIssued(map("5"), Collections.emptyMap(), current));
    }
    @Test void cumulativeAndUnissuedQuantitiesCannotBeReturned() {
        assertThrows(ServiceException.class, () -> ProjectOutsourcingRepairQuantityPolicy.validateWithinIssued(map("5"), map("3"), map("3")));
        assertThrows(ServiceException.class, () -> ProjectOutsourcingRepairQuantityPolicy.validateWithinIssued(Collections.emptyMap(), Collections.emptyMap(), map("1")));
        assertDoesNotThrow(() -> ProjectOutsourcingRepairQuantityPolicy.validateWithinIssued(map("5"), map("3"), map("2")));
    }
    @Test void processingConsumptionAndWrongProductAreRejected() {
        assertThrows(ServiceException.class, () -> ProjectOutsourcingRepairQuantityPolicy.currentByInput(orderItems, Collections.singletonList(row(2L,"PROCESSED_OUTPUT","1"))));
        ProjectOutsourcingReceiptItemDO wrong = row(2L,"REPAIRED_RETURN","1"); wrong.setMaterialId(11L);
        assertThrows(ServiceException.class, () -> ProjectOutsourcingRepairQuantityPolicy.currentByInput(orderItems, Collections.singletonList(wrong)));
    }
    @Test void priorGoodAndBadReturnsAreCombinedWithoutChangingSourceValues() {
        Map<Long,BigDecimal> returned = new HashMap<>(); returned.put(1L,new BigDecimal("2")); returned.put(2L,new BigDecimal("3"));
        assertEquals(new BigDecimal("5"), ProjectOutsourcingRepairQuantityPolicy.confirmedByInput(orderItems, returned).get(1L));
        assertEquals(new BigDecimal("3"), returned.get(2L));
    }
    private Map<Long,BigDecimal> map(String qty) { return Collections.singletonMap(1L,new BigDecimal(qty)); }
    private ProjectOutsourcingReceiptItemDO row(Long item, String type, String qty) {
        return ProjectOutsourcingReceiptItemDO.builder().orderItemId(item).itemType(type).quantity(new BigDecimal(qty)).materialId(10L).unitSnapshot("件").build();
    }
}
