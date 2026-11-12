package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockFifoMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Collections;

import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_STOCK_NOT_ENOUGH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectStockFifoApprovalShortageTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectStockFifoService service;
    @Mock
    private ProjectWarehouseService warehouseService;
    @Mock
    private ProjectUnifiedStockService unifiedStockService;
    @Mock
    private ProjectStockBalanceService stockBalanceService;
    @Mock
    private ProjectStockFifoMapper fifoMapper;

    @Test
    void approvalWithNoRemainingBatchReportsRequestedAndAvailableQuantity() {
        TenantContextHolder.setTenantId(166L);
        try {
            ProjectStockFifoReqDTO request = ProjectStockFifoReqDTO.builder()
                    .bizType(ProjectBizTypeConstants.MATERIAL_REQUISITION).bizId(24L)
                    .projectId(0L).operatorUserId(77L)
                    .lines(Collections.singletonList(ProjectStockFifoReqDTO.Line.builder()
                            .bizItemId(1L).warehouseId(2L).materialId(3L).qty(new BigDecimal("1.0000")).build()))
                    .build();
            when(warehouseService.requireAvailableInOrder(any(), eq("批次FIFO出库")))
                    .thenReturn(Collections.singletonMap(2L, ProjectWarehouseDO.builder().id(2L).build()));
            when(fifoMapper.lockBatches(166L, 2L, 3L)).thenReturn(Collections.emptyList());

            ServiceException error = assertThrows(ServiceException.class, () -> service.consumeForNewlyApproved(request));

            assertEquals(MATERIAL_STOCK_NOT_ENOUGH.getCode(), error.getCode());
            assertEquals("领料审批失败：所选仓库批次库存不足，申请数量 1，批次可出库数量 0", error.getMessage());
            verifyNoInteractions(stockBalanceService);
        } finally {
            TenantContextHolder.clear();
        }
    }
}
