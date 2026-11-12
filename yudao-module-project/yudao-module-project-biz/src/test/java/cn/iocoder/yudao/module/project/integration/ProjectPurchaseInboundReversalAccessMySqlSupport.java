package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkServiceImpl;
import cn.iocoder.yudao.module.bpm.api.event.BpmProcessInstanceStatusEvent;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.project.controller.admin.material.ProjectInboundReversalController;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectInboundReversalSubmitReqVO;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.*;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigService;
import cn.iocoder.yudao.module.project.service.material.*;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.AfterEach;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.PURCHASE_INBOUND;

/** 复用真实采购确认/批次及B1权限/租户/事务；BPM实例创建、结果事件、权限来源和日志为替身。 */
abstract class ProjectPurchaseInboundReversalAccessMySqlSupport extends ProjectPurchaseInboundAccessMySqlSupport {
    ProjectInboundReversalService reversals;
    ProjectInboundReversalController reversalController;
    ProjectStockBalanceService stock;
    ProjectStockLedgerMapper ledgers;
    BpmProcessInstanceApi bpm;
    final AtomicInteger instances = new AtomicInteger();

    @Override void configureAccess(SqlSessionTemplate session, ProjectPurchaseInboundService target, PermissionCommonApi permissions) throws Exception {
        super.configureAccess(session, target, permissions);
        String schema = read("db/schema.sql").replace("`", "");
        for (String table : Collections.singletonList("project_inbound_reversal")) {
            assertTrue(verified); jdbc.execute("DROP TABLE IF EXISTS " + table); jdbc.execute(tableDdl(schema, table));
        }
        for (Class<?> mapper : Arrays.asList(ProjectInboundReversalMapper.class, ProjectInboundReversalFactsMapper.class,
                ProjectProductInboundMapper.class, ProjectProductInboundItemMapper.class)) session.getConfiguration().addMapper(mapper);
        stock = (ProjectStockBalanceService) ReflectionTestUtils.getField(target, "stockService");
        ledgers = session.getMapper(ProjectStockLedgerMapper.class);
        ProjectInboundReversalSourceService source = new ProjectInboundReversalSourceService();
        set(source, "purchaseMapper", inbounds); set(source, "productMapper", session.getMapper(ProjectProductInboundMapper.class));
        set(source, "planMapper", plans); set(source, "projectMapper", session.getMapper(ProjectBaseMapper.class));
        set(source, "inboundBatchService", inboundBatches); set(source, "fifoMapper", session.getMapper(ProjectStockFifoMapper.class));
        set(source, "factsMapper", session.getMapper(ProjectInboundReversalFactsMapper.class)); set(source, "traceService", batchTrace);
        set(source, "purchaseService", service); set(source, "productService", mock(ProjectProductInboundService.class));
        wirePurchaseAccess(source, session, target);
        ProjectApplicationProcessConfigService config = mock(ProjectApplicationProcessConfigService.class);
        when(config.getInboundReversalProcessKey()).thenReturn("company_reversal_test");
        bpm = mock(BpmProcessInstanceApi.class);
        when(bpm.createProcessInstance(anyLong(), any())).thenAnswer(call -> "company-flow-" + instances.incrementAndGet());
        ProjectInboundReversalService application = new ProjectInboundReversalService();
        set(application, "reversalMapper", session.getMapper(ProjectInboundReversalMapper.class)); set(application, "sourceService", proxy(source));
        set(application, "processConfigService", config); set(application, "processInstanceApi", bpm);
        set(application, "operationLogService", mock(ProjectOperationLogService.class)); reversals = proxy(application);
        ProjectInboundReversalQueryService queries = new ProjectInboundReversalQueryService();
        set(queries, "reversalMapper", session.getMapper(ProjectInboundReversalMapper.class)); set(queries, "purchaseMapper", inbounds);
        set(queries, "purchaseItemMapper", session.getMapper(ProjectPurchaseInboundItemMapper.class));
        set(queries, "productMapper", session.getMapper(ProjectProductInboundMapper.class)); set(queries, "productItemMapper", session.getMapper(ProjectProductInboundItemMapper.class));
        set(queries, "planMapper", plans); set(queries, "projectMapper", session.getMapper(ProjectBaseMapper.class));
        set(queries, "warehouseMapper", session.getMapper(ProjectWarehouseMapper.class));
        AdminUserApi users = mock(AdminUserApi.class); when(users.getUserMap(anyCollection())).thenReturn(Collections.emptyMap());
        set(queries, "adminUserApi", users); wirePurchaseAccess(queries, session, target);
        context.close(); context = new AnnotationConfigApplicationContext();
        context.getBeanFactory().registerSingleton("ss", new SecurityFrameworkServiceImpl(permissions));
        context.getBeanFactory().registerSingleton("reversalService", reversals); context.getBeanFactory().registerSingleton("queryService", queries);
        context.register(Security.class, ProjectInboundReversalController.class); context.refresh();
        reversalController = context.getBean(ProjectInboundReversalController.class); grant("query", "update");
    }

    private void wirePurchaseAccess(Object value, SqlSessionTemplate session, Object target) {
        for (String field : Arrays.asList("purchaseSourceService", "companySourceService", "purchaseItemMapper")) {
            Object dependency = "purchaseItemMapper".equals(field) ? session.getMapper(ProjectPurchaseInboundItemMapper.class)
                    : ReflectionTestUtils.getField(target, "purchaseSourceService".equals(field) ? "sourceService" : field);
            set(value, field, dependency);
        }
    }

    long confirmed(long... sourceIds) {
        long id = service.create(request("COMPANY", null, 11, sourceIds), 7L); service.confirm(id, 7L);
        assertEquals(sourceIds.length, jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_batch b JOIN project_purchase_inbound_item i ON i.id=b.source_id JOIN project_stock_ledger l ON l.id=b.stock_ledger_id WHERE b.source_type=? AND b.source_document_id=? AND b.purchase_plan_item_id=i.plan_item_id AND HEX(l.biz_type)=HEX(b.source_type) AND l.biz_id=b.source_document_id AND l.biz_item_id=b.source_id AND b.inbound_qty=i.qty AND b.remaining_qty=i.qty AND b.original_unit_price=i.unit_price AND b.effective_unit_price=i.unit_price AND b.price_version=0", Integer.class, PURCHASE_INBOUND, id), "原采购确认必须生成完整真实批次");
        return id;
    }
    ProjectInboundReversalSubmitReqVO submitRequest(long source, String key, String reason) {
        ProjectInboundReversalSubmitReqVO request = new ProjectInboundReversalSubmitReqVO();
        request.setSourceType(PURCHASE_INBOUND); request.setSourceDocumentId(source); request.setWarehouseId(11L);
        request.setRequestKey(key); request.setReason(reason); return request;
    }
    long submit(long source, String key, String reason) { return Long.parseLong(reversalController.submit(submitRequest(source,key,reason)).getData()); }
    BpmProcessInstanceStatusEvent event(long id, boolean approved) {
        String instance = jdbc.queryForObject("SELECT process_instance_id FROM project_inbound_reversal WHERE id=?", String.class, id);
        return new BpmProcessInstanceStatusEvent(this).setId(instance).setBusinessKey("inbound_reversal:"+id)
                .setProcessDefinitionKey("company_reversal_test").setStatus(approved ? 2 : 3).setOperatorUserId(7L).setOriginalReason(approved ? "同意" : "原因不充分");
    }
    void decide(long id, boolean approved) { reversals.onResult(event(id, approved)); }
    String state(long id) { return jdbc.queryForObject("SELECT approval_status FROM project_inbound_reversal WHERE id=?", String.class, id); }
    ProjectStockAdjustReqDTO posting(long id, boolean reverse) {
        Map<String,Object> line = jdbc.queryForMap("SELECT * FROM project_purchase_inbound_item WHERE inbound_id=? ORDER BY id LIMIT 1", id);
        String key = PURCHASE_INBOUND+":"+id+":"+line.get("id");
        return ProjectStockAdjustReqDTO.builder().bizType(PURCHASE_INBOUND).bizId(id).bizItemId(((Number)line.get("id")).longValue())
                .materialId(((Number)line.get("material_id")).longValue()).warehouseCode("A").qty((BigDecimal)line.get("qty"))
                .unitPrice((BigDecimal)line.get("unit_price")).amount((BigDecimal)line.get("amount"))
                .idempotencyKey(reverse ? "reverse:"+key : key).reverseFlag(reverse).reverseSourceIdempotencyKey(reverse ? key : null).operatorUserId(7L).build();
    }
    String[] factsTables() { return new String[]{"project_purchase_inbound","project_purchase_inbound_item","project_stock_batch","project_stock_balance","project_stock_ledger","project_material","project_cost_ledger","project_company_cost"}; }
    @AfterEach void dropFailureTrigger() { if (verified) jdbc.execute("DROP TRIGGER IF EXISTS ph2029_reversal_fail"); }
}
