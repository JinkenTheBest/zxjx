package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationContextDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationReceiptSnapshotDTO;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Collections;

import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingReconciliationPolicy.DRAFTABLE_ORDER_STATUSES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectOutsourcingReconciliationContextServiceTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectOutsourcingReconciliationContextService service;

    @Mock
    private ProjectOutsourcingOrderMapper orderMapper;
    @Mock
    private ProjectOutsourcingReconciliationReceiptSnapshotService receipts;
    @Mock
    private ProjectResponseNameAssembler projectNames;

    @Test
    void optionsPreservePaginationAndOnlyExposeNecessaryCandidateFields() {
        PageParam page = new PageParam().setPageNo(2).setPageSize(10);
        when(orderMapper.selectReconciliationOrderOptions(11L, "OUT", page, DRAFTABLE_ORDER_STATUSES))
                .thenReturn(new PageResult<>(Collections.singletonList(order()), 21L));

        PageResult<ProjectOutsourcingReconciliationContextDTO.Order> result = service.getOrderOptions(11L, "OUT", page);

        assertEquals(21L, result.getTotal());
        ProjectOutsourcingReconciliationContextDTO.Order option = result.getList().get(0);
        assertEquals(22L, option.getId());
        assertEquals("OUT-22", option.getOrderNo());
        assertEquals(11L, option.getProjectId());
        assertEquals("PARTIALLY_RECEIVED", option.getStatus());
        assertNull(option.getVendorNameSnapshot());
        verify(projectNames).fill(result);
        verifyNoInteractions(receipts);
    }

    @Test
    void orderAndReceiptDetailsUseIndependentQueryPermissions() {
        when(orderMapper.selectVisibleReconciliationOrder(22L)).thenReturn(order());
        ProjectOutsourcingReconciliationReceiptSnapshotDTO receipt =
                new ProjectOutsourcingReconciliationReceiptSnapshotDTO().setId(33L);
        when(receipts.readVisible(11L, 22L)).thenReturn(Collections.singletonList(receipt));

        ProjectOutsourcingReconciliationContextDTO orderOnly = service.getOrderContext(22L, true, false);
        assertEquals("授权供应商", orderOnly.getOrder().getVendorNameSnapshot());
        assertEquals(new BigDecimal("7.5000"), orderOnly.getOrder().getProductQtySnapshot());
        assertNull(orderOnly.getReceipts());
        assertTrue(JsonUtils.toJsonString(orderOnly).contains("\"receipts\":null"));
        verifyNoInteractions(receipts);

        ProjectOutsourcingReconciliationContextDTO receiptOnly = service.getOrderContext(22L, false, true);
        assertNull(receiptOnly.getOrder().getVendorNameSnapshot());
        assertNull(receiptOnly.getOrder().getProductQtySnapshot());
        assertSame(receipt, receiptOnly.getReceipts().get(0));
    }

    @Test
    void invisibleOrderCannotBeUsedToReadReceipts() {
        ServiceException error = assertThrows(ServiceException.class, () -> service.getOrderContext(22L, true, true));
        assertEquals(OUTSOURCING_ORDER_NOT_EXISTS.getCode(), error.getCode());
        verifyNoInteractions(receipts, projectNames);
    }

    private ProjectOutsourcingOrderDO order() {
        return ProjectOutsourcingOrderDO.builder().id(22L).projectId(11L).orderNo("OUT-22")
                .status("PARTIALLY_RECEIVED").vendorNameSnapshot("授权供应商")
                .productQtySnapshot(new BigDecimal("7.5000")).build();
    }
}
