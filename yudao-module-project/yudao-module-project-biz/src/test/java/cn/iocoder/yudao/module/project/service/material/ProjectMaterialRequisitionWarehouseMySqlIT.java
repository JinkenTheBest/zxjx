package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.bpm.api.event.BpmProcessInstanceStatusEvent;
import cn.iocoder.yudao.module.bpm.enums.task.BpmProcessInstanceStatusEnum;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.service.approval.*;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseServiceImpl;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Import({ProjectMaterialRequisitionServiceImpl.class,ProjectMaterialRequisitionOwnershipPolicy.class,ProjectMaterialRequisitionStockService.class,ProjectStockBalanceServiceImpl.class,
        ProjectUnifiedStockService.class,ProjectWarehouseServiceImpl.class,ProjectStockFifoService.class,ProjectMaterialRequisitionPostingService.class,
        ProjectApplicationApprovalServiceImpl.class,ProjectMaterialRequisitionApprovalEventListener.class,
        ProjectRequisitionWarehouseTestSupport.Configuration.class,JacksonAutoConfiguration.class})
@MapperScan(basePackageClasses={ProjectMaterialMapper.class,ProjectWarehouseMapper.class})
@TestPropertySource(properties={"spring.datasource.url=jdbc:mysql://127.0.0.1:13345/ph2_032_requisition_posting?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root","spring.datasource.password=","spring.sql.init.mode=never"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements="SELECT 1",executionPhase=Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectMaterialRequisitionWarehouseMySqlIT extends ProjectRequisitionWarehouseTestSupport {
    @Test void saveAndEditKeepTwoWarehousesForSameMaterial() {
        Long id=create(A,B);
        List<ProjectMaterialRequisitionItemDO> rows=service.getMaterialRequisitionItemList(id);
        rows.sort(Comparator.comparing(ProjectMaterialRequisitionItemDO::getId));
        assertEquals(2,rows.size()); assertEquals(A,rows.get(0).getWarehouseId().longValue());
        assertEquals("WH_A",rows.get(0).getWarehouseCode()); assertEquals("甲仓",rows.get(0).getWarehouseName());
        assertEquals(B,rows.get(1).getWarehouseId().longValue()); decimal("6",rows.get(0).getAmount());
        ProjectMaterialRequisitionSaveReqVO update=request(B,A); update.setId(id);
        service.updateMyMaterialRequisition(30L,update);
        rows=service.getMaterialRequisitionItemList(id);
        rows.sort(Comparator.comparing(ProjectMaterialRequisitionItemDO::getId));
        assertEquals(B,rows.get(0).getWarehouseId().longValue()); assertEquals(A,rows.get(1).getWarehouseId().longValue());
        balances("10","20"); assertEquals(0,count("project_stock_ledger"));
    }
    @Test void missingWarehouseRejectsEntireDraft() {
        assertThrows(ServiceException.class,()->create(A,null));
        assertEquals(0,count("project_material_requisition")); assertEquals(0,count("project_material_requisition_item"));
    }
    @Test void foreignOrDisabledWarehouseCannotBeSaved() {
        assertThrows(ServiceException.class,()->create(A,FOREIGN));
        jdbc.update("UPDATE project_warehouse SET status=1 WHERE id=?",B);
        assertThrows(ServiceException.class,()->create(B)); assertEquals(0,count("project_material_requisition"));
    }
    @Test void invalidEditRollsBackOldRowsAndHeader() {
        Long id=create(A,B); String number=service.getMaterialRequisition(id).getRequisitionNo();
        ProjectMaterialRequisitionSaveReqVO update=request(FOREIGN); update.setId(id);
        assertThrows(ServiceException.class,()->service.updateMaterialRequisition(30L,update));
        assertEquals(number,service.getMaterialRequisition(id).getRequisitionNo());
        assertEquals(2,service.getMaterialRequisitionItemList(id).size());
        assertEquals(new HashSet<>(Arrays.asList(A,B)),new HashSet<>(Arrays.asList(
                service.getMaterialRequisitionItemList(id).get(0).getWarehouseId(),
                service.getMaterialRequisitionItemList(id).get(1).getWarehouseId())));
    }
    @Test void submitRevalidatesWarehouseBeforeStartingBpm() {
        Long id=create(A); jdbc.update("UPDATE project_warehouse SET status=1 WHERE id=?",A);
        assertThrows(ServiceException.class,()->service.submitMyMaterialRequisition(30L,id,Collections.emptyMap()));
        verifyNoInteractions(bpm); assertEquals("draft",service.getMaterialRequisition(id).getApprovalStatus());
    }
    @Test void approvalEventUsesEachWarehouseAndExplicitOperatorWithoutLoginContext() {
        Long id=create(A,B); processing(id); SecurityContextHolder.clearContext();
        listener.onApplicationEvent(event(BpmProcessInstanceStatusEnum.APPROVE.getStatus()));
        balances("7","17"); assertEquals("confirmed",service.getMaterialRequisition(id).getApprovalStatus());
        assertEquals(2,count("project_stock_ledger"));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_ledger WHERE creator='77' AND tenant_id=?",Integer.class,TENANT));
        verify(costs).createForNewlyApprovedMaterialRequisition(any(),eq(new BigDecimal("12.00")),any(),eq(77L)); verify(stats).recalculateProjectCost(100L);
        assertEquals(2,count("project_stock_batch_consumption"));
        listener.onApplicationEvent(event(BpmProcessInstanceStatusEnum.APPROVE.getStatus()));
        balances("7","17"); assertEquals(2,count("project_stock_ledger"));
        verify(costs,times(1)).createForNewlyApprovedMaterialRequisition(any(),eq(new BigDecimal("12.00")),any(),eq(77L));
        verify(costs).requireMaterialRequisitionCost(any(),any());
    }
    @Test void insufficientChosenWarehouseCannotBorrowAndRollsBackWholeApproval() {
        Long id=create(B,A); processing(id);
        jdbc.update("UPDATE project_material_requisition_item SET qty=15,amount=30 WHERE requisition_id=? AND warehouse_id=?",id,A);
        ServiceException error=assertThrows(ServiceException.class,()->listener.onApplicationEvent(event(BpmProcessInstanceStatusEnum.APPROVE.getStatus())));
        assertEquals("领料审批失败：所选仓库批次库存不足，申请数量 15，批次可出库数量 10",error.getMessage()); balances("10","20");
        assertEquals(0,count("project_stock_ledger")); assertEquals("processing",service.getMaterialRequisition(id).getApprovalStatus());
        verifyNoInteractions(costs,stats,operationLog);
    }
    @Test void disabledAfterSubmitRejectsApprovalWithoutStockWrite() {
        Long id=create(A); processing(id); jdbc.update("UPDATE project_warehouse SET status=1 WHERE id=?",A);
        ServiceException error=assertThrows(ServiceException.class,()->service.approveMaterialRequisition(id,77L));
        assertTrue(error.getMessage().contains("停用"),error.getMessage());
        balances("10","20"); assertEquals(0,count("project_stock_ledger"));
    }
    @Test void tailDatabaseFailureRollsBackEarlierLedgerBalancesAndStatus() {
        Long id=create(A,B); processing(id);
        jdbc.execute("CREATE TRIGGER ph2030_requisition_tail_failure BEFORE INSERT ON project_stock_ledger FOR EACH ROW BEGIN IF NEW.warehouse_code='WH_B' THEN IF (SELECT COUNT(*) FROM project_stock_ledger WHERE warehouse_code='WH_A' AND tenant_id=993030)=1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='PH2-030 已存在首行流水后注入失败'; ELSE SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='PH2-030 未执行首行'; END IF; END IF; END");
        RuntimeException error=assertThrows(RuntimeException.class,()->service.approveMaterialRequisition(id,77L));
        assertTrue(error instanceof ServiceException);
        assertTrue(error.getMessage().startsWith("批次FIFO出库失败："),error.getMessage());
        assertTrue(trace.errors.stream().anyMatch(e->e.contains("SQLState=45000") && e.contains("已存在首行流水") && e.contains("insert into project_stock_ledger")),trace.errors.toString());
        assertEquals(0,count("project_stock_batch_consumption"));
        balances("10","20"); assertEquals(0,count("project_stock_ledger"));
        assertEquals("processing",service.getMaterialRequisition(id).getApprovalStatus());
    }
    @Test void directReplayKeepsInventoryButRejectsChangedWarehouse() {
        Long id=create(A); processing(id); service.approveMaterialRequisition(id,77L);
        service.approveMaterialRequisition(id,77L); balances("7","20"); assertEquals(1,count("project_stock_ledger"));
        jdbc.update("UPDATE project_material_requisition_item SET warehouse_id=?,warehouse_code='WH_B',warehouse_name='乙仓' WHERE requisition_id=?",B,id);
        assertThrows(ServiceException.class,()->service.approveMaterialRequisition(id,77L)); balances("7","20");
    }
    @Test void missingExplicitApprovalOperatorIsRejectedBeforePosting() {
        Long id=create(A); processing(id);
        ServiceException error=assertThrows(ServiceException.class,()->service.approveMaterialRequisition(id,null));
        assertTrue(error.getMessage().contains("操作人")); balances("10","20");
        assertEquals(0,count("project_stock_ledger")); assertEquals("processing",service.getMaterialRequisition(id).getApprovalStatus());
    }
    @Test void incompletePriorLedgersCannotRepairStatusOrDeductAgain() {
        Long id=create(A,B); processing(id); service.approveMaterialRequisition(id,77L);
        jdbc.update("DELETE FROM project_stock_ledger WHERE biz_id=? AND warehouse_code='WH_B'",id);
        processing(id);
        ServiceException error=assertThrows(ServiceException.class,()->service.approveMaterialRequisition(id,77L));
        assertTrue(error.getMessage().contains("不一致")); balances("7","17");
        assertEquals(1,count("project_stock_ledger")); assertEquals("processing",service.getMaterialRequisition(id).getApprovalStatus());
    }
    @Test void newFifoLedgerWithoutItemIdMustRejectWithoutDeductingAgain() {
        Long id=create(A); processing(id); service.approveMaterialRequisition(id,77L);
        jdbc.update("UPDATE project_stock_ledger SET biz_item_id=NULL WHERE biz_id=?",id);
        assertThrows(ServiceException.class,()->service.approveMaterialRequisition(id,77L)); balances("7","20");
        jdbc.update("UPDATE project_stock_ledger SET warehouse_code='WH_B' WHERE biz_id=?",id);
        assertThrows(ServiceException.class,()->service.approveMaterialRequisition(id,77L));
        balances("7","20");
    }
    @Test void unrelatedEventDoesNotDeductInventory() {
        Long id=create(A); processing(id);
        BpmProcessInstanceStatusEvent event=event(BpmProcessInstanceStatusEnum.APPROVE.getStatus());
        event.setProcessDefinitionKey("unrelated"); listener.onApplicationEvent(event);
        balances("10","20"); assertEquals(0,count("project_stock_ledger")); verifyNoInteractions(costs,stats);
    }
    private BpmProcessInstanceStatusEvent event(int status) {
        BpmProcessInstanceStatusEvent event=new BpmProcessInstanceStatusEvent(this);
        event.setId("process-030"); event.setProcessDefinitionKey(ProjectMaterialRequisitionServiceImpl.PROCESS_KEY);
        event.setStatus(status); event.setOperatorUserId(77L); event.setOriginalReason("同意"); return event;
    }
}
