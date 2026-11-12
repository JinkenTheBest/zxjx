package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.*;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class ProjectNamedStockInitializationMySqlIT extends ProjectStockInitializationMySqlSupport {
    ProjectStockInitializationReqVO named(String name, String spec, String unit, String price) {
        ProjectStockInitializationReqVO request=req("3",price);request.setMaterialId(null);
        request.setMaterialName(name);request.setSpecModel(spec);request.setUnit(unit);return request;
    }
    @Test void namedInitializationReusesExactExistingArchive() {
        assertEquals("20",service.confirm(named("测试物料",null,"件","2")).getMaterialId());
        assertEquals(2,count("project_material"));
    }
    @Test void newArchiveOptionalFieldsAndUnknownPriceRemainNullAndReplay() {
        jdbc.update("UPDATE project_warehouse SET initial_price_required=0 WHERE id=11");
        ProjectStockInitializationReqVO request=named("成品甲",null,null,null);
        ProjectStockInitializationRespVO first=service.confirm(request);
        assertEquals(first,service.confirm(request));assertNull(first.getUnitPrice());assertNull(first.getAmount());
        assertEquals("",jdbc.queryForObject("SELECT unit FROM project_material WHERE id="+first.getMaterialId(),String.class));
        assertNull(jdbc.queryForObject("SELECT original_unit_price FROM project_stock_batch",BigDecimal.class));
        assertNull(jdbc.queryForObject("SELECT effective_unit_price FROM project_stock_batch",BigDecimal.class));
        assertNull(jdbc.queryForObject("SELECT unit_price FROM project_stock_ledger",BigDecimal.class));
        assertNull(jdbc.queryForObject("SELECT amount FROM project_stock_ledger",BigDecimal.class));
        assertEquals(3,count("project_material"));assertEquals(1,count("project_stock_ledger"));
        assertNull(read(()->batchTrace.traceBatch(11L,Long.valueOf(first.getBatchId()))).getBatch().getOriginalUnitPrice());
        request.setUnitPrice(BigDecimal.ONE);assertThrows(ServiceException.class,()->service.confirm(request));
        assertEquals(1,count("project_stock_ledger"));
    }
    @Test void requiredPriceAndSuppliedInvalidPriceRejectBeforeCreatingArchive() {
        assertThrows(ServiceException.class,()->service.confirm(named("新件",null,null,null)));
        jdbc.update("UPDATE project_warehouse SET initial_price_required=0 WHERE id=11");
        for(String price:Arrays.asList("0","-1","0.000000001"))
            assertThrows(ServiceException.class,()->service.confirm(named("新件",null,null,price)));
        assertEquals(2,count("project_material"));assertEmpty();
    }
    @Test void exactIdentityDoesNotMergeDifferentCaseSpecOrUnit() {
        ProjectStockInitializationRespVO a=service.confirm(named("Product","A","件","1"));
        ProjectStockInitializationRespVO b=service.confirm(named("product","A","件","1"));
        ProjectStockInitializationRespVO c=service.confirm(named("Product","B","件","1"));
        ProjectStockInitializationRespVO d=service.confirm(named("Product","A","套","1"));
        assertEquals(4,new HashSet<>(Arrays.asList(a.getMaterialId(),b.getMaterialId(),c.getMaterialId(),d.getMaterialId())).size());
        assertEquals(6,count("project_material"));
        assertEquals(a.getMaterialId(),service.confirm(namedInWarehouse("Product","A","件","12")).getMaterialId());
    }
    ProjectStockInitializationReqVO namedInWarehouse(String name,String spec,String unit,String warehouse) {
        ProjectStockInitializationReqVO request=named(name,spec,unit,"1");request.setWarehouseId(warehouse);return request;
    }
    @Test void namedSameWarehouseHistoricalBusinessStillBlocksInitialization() {
        jdbc.update("INSERT INTO project_stock_ledger(material_id,project_id,biz_type,biz_id,direction,warehouse_code,change_qty,before_qty,after_qty,idempotency_key,tenant_id) VALUES(20,0,'PRODUCT_INBOUND',90,'in','A',1,0,1,'old',1)");
        ServiceException error=assertThrows(ServiceException.class,()->service.confirm(named("测试物料",null,"件","1")));
        assertTrue(error.getMessage().contains("已有库存业务记录"));assertEquals(2,count("project_material"));assertEquals(0,count("project_stock_batch"));
    }
    @Test void batchFailureRollsBackNewArchiveAndAllStockFacts() {
        jdbc.execute("CREATE TRIGGER ph2035_init_fail BEFORE INSERT ON project_stock_batch FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='test batch failure'");
        assertThrows(ServiceException.class,()->service.confirm(named("新建失败",null,null,"1")));
        assertEquals(2,count("project_material"));assertEmpty();
    }
    @Test void concurrentNamedRequestsCreateOneArchiveAndOneStockFact() throws Exception {
        ExecutorService pool=Executors.newFixedThreadPool(2);trace.pause("init-first");
        try {
            Future<ProjectStockInitializationRespVO> a=worker(pool,"init-first",named("并发件",null,null,"2"));
            assertTrue(trace.reached.await(10,TimeUnit.SECONDS));
            Future<ProjectStockInitializationRespVO> c=worker(pool,"init-second",named("并发件",null,null,"2"));
            assertThrows(TimeoutException.class,()->c.get(300,TimeUnit.MILLISECONDS));
            trace.release();assertEquals(a.get(10,TimeUnit.SECONDS),c.get(10,TimeUnit.SECONDS));
            assertEquals(3,count("project_material"));assertEquals(1,count("project_stock_batch"));assertEquals(1,count("project_stock_ledger"));
        } finally { trace.release();pool.shutdownNow();assertTrue(pool.awaitTermination(10,TimeUnit.SECONDS)); }
    }
    ProjectStockFifoReqDTO outbound(String type,Long material) {
        return ProjectStockFifoReqDTO.builder().bizType(type).bizId(100L).bizNo("OUT100").projectId(101L).operatorUserId(30L)
                .lines(Collections.singletonList(ProjectStockFifoReqDTO.Line.builder().bizItemId(101L).warehouseId(11L).materialId(material).qty(BigDecimal.ONE).build())).build();
    }
    @Test void unknownProductCanConsumeReplayTraceAndRestoreButMaterialRequisitionCannot() {
        jdbc.update("UPDATE project_warehouse SET initial_price_required=0 WHERE id=11");
        ProjectStockInitializationRespVO init=service.confirm(named("无价成品",null,null,null));
        Long material=Long.valueOf(init.getMaterialId());
        ServiceException error=assertThrows(ServiceException.class,()->fifo.consume(outbound(ProjectBizTypeConstants.MATERIAL_REQUISITION,material)));
        assertTrue(error.getMessage().contains("未定价"));assertEquals(0,count("project_stock_batch_consumption"));
        ProjectStockFifoReqDTO request=outbound(ProjectBizTypeConstants.PRODUCT_OUTBOUND,material);
        ProjectStockFifoResultDTO used=fifo.consume(request);assertNull(used.getTotalAmount());assertNull(used.getBookingAmount());
        assertNull(used.getLines().get(0).getAmount());assertNull(used.getLines().get(0).getAllocations().get(0).getUnitPrice());
        assertEquals(used,fifo.consume(request));
        assertNull(read(()->batchTrace.traceBatch(11L,Long.valueOf(init.getBatchId()))).getConsumptions().get(0).getAmount());
        read(()->{assertTrue(reversal.restore(request));return null;});
        read(()->{assertTrue(reversal.restore(request));return null;});
        assertEquals(3,count("project_stock_ledger"));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_ledger WHERE unit_price IS NOT NULL OR amount IS NOT NULL",Integer.class));
        assertDecimal("3",jdbc.queryForObject("SELECT remaining_qty FROM project_stock_batch",BigDecimal.class));
        assertDecimal("3",jdbc.queryForObject("SELECT current_qty FROM project_stock_balance",BigDecimal.class));
    }
    @Test void migrationKeepsExistingFactsAndIsIdempotentOnDedicatedDatabase() throws Exception {
        service.confirm(req("3","1.23456789"));
        Map<String,List<Map<String,Object>>> before=new LinkedHashMap<>();
        for(String table:TABLES) if(!"project_warehouse".equals(table)) before.put(table,jdbc.queryForList("SELECT * FROM "+table+" ORDER BY id"));
        List<Map<String,Object>> warehouses=jdbc.queryForList("SELECT id,code,name,status FROM project_warehouse ORDER BY id");
        jdbc.execute("ALTER TABLE project_warehouse DROP COLUMN initial_price_required");
        jdbc.execute("ALTER TABLE project_stock_batch MODIFY original_unit_price DECIMAL(24,8) NOT NULL,MODIFY effective_unit_price DECIMAL(24,8) NOT NULL");
        jdbc.execute("ALTER TABLE project_stock_ledger MODIFY unit_price DECIMAL(24,8) NOT NULL DEFAULT 0,MODIFY amount DECIMAL(42,12) NOT NULL DEFAULT 0");
        jdbc.execute("ALTER TABLE project_stock_batch_consumption MODIFY unit_price DECIMAL(24,8) NOT NULL,MODIFY amount DECIMAL(42,12) NOT NULL");
        String script=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("db/project_phase2_named_stock_initialization_20261104.sql")),java.nio.charset.StandardCharsets.UTF_8).replaceAll("(?m)^--.*$","");
        try(java.sql.Connection connection=jdbc.getDataSource().getConnection();java.sql.Statement statement=connection.createStatement()) {
            for(int repeat=0;repeat<2;repeat++) for(String sql:script.split(";")) if(!sql.trim().isEmpty()) statement.execute(sql.trim());
        }
        for(Map.Entry<String,List<Map<String,Object>>> rows:before.entrySet()) assertEquals(rows.getValue(),jdbc.queryForList("SELECT * FROM "+rows.getKey()+" ORDER BY id"),rows.getKey()+" must retain every original value");
        assertEquals(warehouses,jdbc.queryForList("SELECT id,code,name,status FROM project_warehouse ORDER BY id"));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_warehouse WHERE initial_price_required<>1",Integer.class));
        assertEquals(6,jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND is_nullable='YES' AND ((table_name='project_stock_batch' AND column_name IN ('original_unit_price','effective_unit_price')) OR (table_name IN ('project_stock_ledger','project_stock_batch_consumption') AND column_name IN ('unit_price','amount')))",Integer.class));
    }

    @Test void zeroPricedInitializationCreatesTraceableFactsAndCannotInitializeAgain() {
        ProjectStockInitializationReqVO request=named("零库存有价",null,null,"2.12345678");request.setQuantity(BigDecimal.ZERO);
        ProjectStockInitializationRespVO first=service.confirm(request);
        assertEquals("0",first.getQuantity());assertEquals("0",first.getAmount());assertEquals("2.12345678",first.getUnitPrice());
        request.setQuantity(new BigDecimal("0.0000"));assertEquals(first,service.confirm(request));
        assertEquals(1,count("project_stock_balance"));assertEquals(1,count("project_stock_batch"));assertEquals(1,count("project_stock_ledger"));
        assertDecimal("0",jdbc.queryForObject("SELECT current_qty FROM project_stock_balance",BigDecimal.class));
        assertDecimal("0",jdbc.queryForObject("SELECT available_qty FROM project_stock_balance",BigDecimal.class));
        assertDecimal("0",jdbc.queryForObject("SELECT current_stock FROM project_material WHERE id="+first.getMaterialId(),BigDecimal.class));
        assertDecimal("0",jdbc.queryForObject("SELECT amount FROM project_stock_ledger",BigDecimal.class));
        ProjectStockBatchTraceDTO traced=read(()->batchTrace.traceBatch(11L,Long.valueOf(first.getBatchId())));
        assertDecimal("0",traced.getBatch().getInboundQty());assertDecimal("0",traced.getBatch().getRemainingQty());assertTrue(traced.getConsumptions().isEmpty());
        request.setQuantity(BigDecimal.ONE);assertThrows(ServiceException.class,()->service.confirm(request));
        request.setQuantity(BigDecimal.ZERO);jdbc.update("UPDATE project_stock_ledger SET idempotency_key='historical-zero'");
        ServiceException history=assertThrows(ServiceException.class,()->service.confirm(request));assertTrue(history.getMessage().contains("已有库存业务记录"));
        assertEquals(1,count("project_stock_batch"));assertEquals(1,count("project_stock_ledger"));
    }
    @Test void zeroUnpricedInitializationKeepsUnknownPriceAndAmountAndReplaysOnce() {
        jdbc.update("UPDATE project_warehouse SET initial_price_required=0 WHERE id=11");
        ProjectStockInitializationReqVO request=named("零库存未定价",null,null,null);request.setQuantity(BigDecimal.ZERO);
        ProjectStockInitializationRespVO first=service.confirm(request);assertEquals(first,service.confirm(request));
        assertEquals("0",first.getQuantity());assertNull(first.getUnitPrice());assertNull(first.getAmount());
        assertDecimal("0",jdbc.queryForObject("SELECT current_qty FROM project_stock_balance",BigDecimal.class));
        assertDecimal("0",jdbc.queryForObject("SELECT available_qty FROM project_stock_balance",BigDecimal.class));
        assertDecimal("0",jdbc.queryForObject("SELECT change_qty FROM project_stock_ledger",BigDecimal.class));
        assertNull(jdbc.queryForObject("SELECT unit_price FROM project_stock_ledger",BigDecimal.class));assertNull(jdbc.queryForObject("SELECT amount FROM project_stock_ledger",BigDecimal.class));
        ProjectStockBatchTraceDTO traced=read(()->batchTrace.traceBatch(11L,Long.valueOf(first.getBatchId())));
        assertDecimal("0",traced.getBatch().getInboundQty());assertDecimal("0",traced.getBatch().getRemainingQty());
        assertNull(traced.getBatch().getOriginalUnitPrice());assertNull(traced.getBatch().getEffectiveUnitPrice());
        assertEquals(1,count("project_stock_balance"));assertEquals(1,count("project_stock_ledger"));assertEquals(1,count("project_stock_batch"));
    }
    @Test void zeroInitializationRetainsPricePolicyAndOtherMovementsStillRequirePositiveQuantity() {
        ProjectStockInitializationReqVO request=named("数量边界",null,null,"1");request.setQuantity(new BigDecimal("-1"));
        assertThrows(ServiceException.class,()->service.confirm(request));
        request.setQuantity(BigDecimal.ZERO);request.setUnitPrice(null);assertThrows(ServiceException.class,()->service.confirm(request));
        jdbc.update("UPDATE project_warehouse SET initial_price_required=0 WHERE id=11");
        request.setUnitPrice(BigDecimal.ZERO);assertThrows(ServiceException.class,()->service.confirm(request));
        ProjectStockBalanceServiceImpl stock=new ProjectStockBalanceServiceImpl();
        for(String type:Arrays.asList(ProjectBizTypeConstants.PRODUCT_INBOUND,ProjectBizTypeConstants.PRODUCT_OUTBOUND,ProjectBizTypeConstants.MATERIAL_REQUISITION)) {
            ProjectStockAdjustReqDTO adjustment=ProjectStockAdjustReqDTO.builder().qty(BigDecimal.ZERO).bizType(type).build();
            assertThrows(ServiceException.class,()->stock.increaseStock(adjustment));assertThrows(ServiceException.class,()->stock.decreaseStock(adjustment));
        }
        ProjectStockAdjustReqDTO reverse=ProjectStockAdjustReqDTO.builder().qty(BigDecimal.ZERO).bizType("STOCK_INITIALIZATION").reverseFlag(true).build();
        assertThrows(ServiceException.class,()->stock.increaseStock(reverse));assertThrows(ServiceException.class,()->stock.decreaseStock(reverse));
        assertEquals(2,count("project_material"));assertEmpty();
    }

}
