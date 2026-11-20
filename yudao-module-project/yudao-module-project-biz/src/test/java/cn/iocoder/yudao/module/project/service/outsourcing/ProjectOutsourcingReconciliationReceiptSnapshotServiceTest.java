package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptMapper;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationReceiptSnapshotDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_SETTLEMENT_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;

class ProjectOutsourcingReconciliationReceiptSnapshotServiceTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectOutsourcingReconciliationReceiptSnapshotService service;

    @Mock
    private ProjectOutsourcingReceiptMapper receiptMapper;
    @Mock
    private ProjectOutsourcingReceiptItemMapper receiptItemMapper;
    @Mock
    private ProjectOutsourcingOrderItemMapper orderItemMapper;

    @Test
    void freezesOriginalReceiptHeaderAndPreciseLineQuantitiesFromLockedRows() {
        long receiptId = 9007199254740993L;
        LocalDateTime confirmedAt = LocalDateTime.of(2026, 11, 20, 9, 30);
        ProjectOutsourcingReceiptDO header = ProjectOutsourcingReceiptDO.builder().id(receiptId)
                .projectId(11L).orderId(22L).status("CONFIRMED").receiptNo("RET-33")
                .remark("原收货备注").confirmedAt(confirmedAt).build();
        ProjectOutsourcingReceiptItemDO good = item(53L, receiptId, 42L, "REPAIRED_RETURN", "3.5000");
        ProjectOutsourcingReceiptItemDO bad = item(54L, receiptId, 41L, "UNUSED_INPUT_RETURN", "1.0000");
        when(orderItemMapper.selectListByOrderIdForUpdate(22L)).thenReturn(Arrays.asList(
                ProjectOutsourcingOrderItemDO.builder().id(41L).build(),
                ProjectOutsourcingOrderItemDO.builder().id(42L).build()));
        when(receiptMapper.selectConfirmedForReconciliationForUpdate(11L, 22L))
                .thenReturn(Collections.singletonList(header));
        when(receiptItemMapper.selectReconciliationTraceItems(Collections.singletonList(receiptId), true))
                .thenReturn(Arrays.asList(good, bad));

        List<ProjectOutsourcingReconciliationReceiptSnapshotDTO> snapshot = service.freeze(11L, 22L);
        header.setStatus("REVERSED").setRemark("反冲后改记");
        good.setQuantity(new BigDecimal("0.0000"));

        ProjectOutsourcingReconciliationReceiptSnapshotDTO stored = snapshot.get(0);
        assertEquals("CONFIRMED", stored.getStatus());
        assertEquals("RET-33", stored.getReceiptNo());
        assertEquals("原收货备注", stored.getRemark());
        assertEquals(confirmedAt, stored.getConfirmedAt());
        assertEquals(Long.valueOf(42L), stored.getItems().get(0).getOrderItemId());
        assertEquals(new BigDecimal("3.5000"), stored.getItems().get(0).getQuantity());
        assertEquals("UNUSED_INPUT_RETURN", stored.getItems().get(1).getItemType());

        String json = JsonUtils.toJsonString(snapshot);
        assertTrue(json.contains("\"id\":\"9007199254740993\""));
        assertTrue(json.contains("\"quantity\":\"3.5000\""));
        assertEquals(snapshot, JsonUtils.parseArray(json, ProjectOutsourcingReconciliationReceiptSnapshotDTO.class));
        org.mockito.InOrder locks = inOrder(orderItemMapper, receiptMapper, receiptItemMapper);
        locks.verify(orderItemMapper).selectListByOrderIdForUpdate(22L);
        locks.verify(receiptMapper).selectConfirmedForReconciliationForUpdate(11L, 22L);
        locks.verify(receiptItemMapper).selectReconciliationTraceItems(Collections.singletonList(receiptId), true);
    }

    @Test
    void rejectsCorruptReceiptLineLinkedToAnotherOrdersItemWhenFreezing() {
        when(orderItemMapper.selectListByOrderIdForUpdate(22L))
                .thenReturn(Collections.singletonList(ProjectOutsourcingOrderItemDO.builder().id(41L).build()));
        when(receiptMapper.selectConfirmedForReconciliationForUpdate(11L, 22L)).thenReturn(
                Collections.singletonList(ProjectOutsourcingReceiptDO.builder().id(33L).build()));
        when(receiptItemMapper.selectReconciliationTraceItems(Collections.singletonList(33L), true))
                .thenReturn(Collections.singletonList(item(53L, 33L, 99L, "REPAIRED_RETURN", "3.5000")));

        ServiceException error = assertThrows(ServiceException.class, () -> service.freeze(11L, 22L));
        assertEquals(OUTSOURCING_SETTLEMENT_INVALID.getCode(), error.getCode());
    }

    private ProjectOutsourcingReceiptItemDO item(long id, long receiptId, long orderItemId, String type, String qty) {
        return ProjectOutsourcingReceiptItemDO.builder().id(id).receiptId(receiptId).orderItemId(orderItemId)
                .itemType(type).quantity(new BigDecimal(qty)).unitSnapshot("件").build();
    }
}
