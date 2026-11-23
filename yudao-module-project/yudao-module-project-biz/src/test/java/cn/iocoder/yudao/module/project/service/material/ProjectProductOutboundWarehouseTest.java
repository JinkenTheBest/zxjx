package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductOutboundSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseServiceImpl;
import cn.iocoder.yudao.module.project.integration.ProjectProductOutboundBatchMySqlSupport;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import javax.sql.DataSource;
import java.time.LocalDate;
import java.util.*;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WAREHOUSE_DISABLED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WAREHOUSE_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WAREHOUSE_PARAMETER_INVALID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 成品出库真实业务、Mapper、目录、库存及事务；履约容量/日志作为外部依赖替身。 */
class ProjectProductOutboundWarehouseTest {
    private JdbcTemplate jdbc;
    private DataSourceTransactionManager tx;
    private ProjectProductOutboundService service;
    private ProjectFulfillmentProgressService fulfillment;
    private ProjectCustomIndexService indexes;
    private ProjectStockBalanceServiceImpl stock;

    @BeforeEach void setup() throws Exception {
        TenantContextHolder.setTenantId(1L);
        LoginUser user = new LoginUser(); user.setId(7L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        DataSource ds = ProjectProductOutboundBatchMySqlSupport.legacyDocumentDataSource();
        jdbc = new JdbcTemplate(ds);
        String audit = ",creator varchar(64),updater varchar(64),create_time timestamp,update_time timestamp,deleted bit default 0,tenant_id bigint default 1";
        jdbc.execute("create table project_warehouse(id bigint primary key,code varchar(64),name varchar(200),status int" + audit + ")");
        jdbc.execute("create table project_material(id bigint primary key,material_code varchar(64),material_name varchar(200),spec_model varchar(200),unit varchar(20),safe_stock decimal(18,4),max_stock decimal(18,4),current_stock decimal(18,4),available_stock decimal(18,4),reference_price decimal(18,2),tax_rate decimal(11,8),net_reference_price decimal(24,8),warning_level varchar(32),status int,custom_data varchar(2000)" + audit + ")");
        jdbc.execute("create table project_stock_balance(id bigint auto_increment primary key,material_id bigint,project_id bigint,warehouse_code varchar(64),warehouse_name varchar(200),current_qty decimal(18,4),available_qty decimal(18,4),locked_qty decimal(18,4),unit varchar(20),version int,remark varchar(255)" + audit + ",unique(tenant_id,material_id,project_id,warehouse_code,deleted))");
        jdbc.execute("create table project_stock_ledger(id bigint auto_increment primary key,material_id bigint,project_id bigint,biz_type varchar(64),biz_no varchar(64),biz_id bigint,biz_item_id bigint,direction varchar(16),warehouse_code varchar(64),warehouse_name varchar(200),change_qty decimal(18,4),before_qty decimal(18,4),after_qty decimal(18,4),before_available_qty decimal(18,4),after_available_qty decimal(18,4),quantity_scope varchar(16),total_before_qty decimal(18,4),total_after_qty decimal(18,4),total_before_available_qty decimal(18,4),total_after_available_qty decimal(18,4),scope_changes varchar(4000),unit_price decimal(18,2),amount decimal(18,2),tax_rate decimal(11,8),net_unit_price decimal(24,8),net_amount decimal(42,12),idempotency_key varchar(128) unique,reverse_flag bit,reverse_source_id bigint,creator varchar(64),create_time timestamp,deleted bit default 0,tenant_id bigint default 1)");
        jdbc.execute("create table project_product_outbound(id bigint auto_increment primary key,outbound_no varchar(64),project_id bigint,customer_name varchar(200),vehicle_no varchar(64),outbound_date date,warehouse_code varchar(64),warehouse_name varchar(200),total_qty decimal(18,4),status varchar(32),confirm_user_id bigint,confirm_time timestamp,reversed bit,reverse_source_id bigint,reverse_reason varchar(500),idempotency_key varchar(128),signoff_status varchar(32),signoff_time timestamp,warranty_start_date date,warranty_end_date date,custom_data varchar(2000),remark varchar(500)" + audit + ")");
        jdbc.execute("create table project_product_outbound_item(id bigint auto_increment primary key,outbound_id bigint,material_id bigint,warehouse_id bigint,warehouse_code varchar(64),warehouse_name varchar(200),product_name varchar(200),spec_model varchar(200),unit varchar(20),qty decimal(18,4),unit_price decimal(18,2),amount decimal(18,2),tax_rate decimal(11,8),net_unit_price decimal(24,8),net_amount decimal(24,8),remark varchar(500),deleted bit default 0,tenant_id bigint default 1)");
        String schema=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("db/schema.sql")),java.nio.charset.StandardCharsets.UTF_8);
        for(String table:Arrays.asList("project_stock_batch","project_stock_batch_consumption","project_operation_log")){
            java.util.regex.Matcher ddl=java.util.regex.Pattern.compile("CREATE TABLE IF NOT EXISTS "+table+"\\s*\\([\\s\\S]+?\\) ENGINE[^;]*;").matcher(schema);assertTrue(ddl.find());jdbc.execute(ddl.group());
        }
        jdbc.execute("ALTER TABLE project_stock_ledger MODIFY unit_price DECIMAL(24,8),MODIFY amount DECIMAL(42,12)");
        MybatisConfiguration config = new MybatisConfiguration();
        GlobalConfig global = new GlobalConfig(); global.setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO));
        global.setMetaObjectHandler(new cn.iocoder.yudao.framework.mybatis.core.handler.DefaultDBFieldHandler());
        com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils.setGlobalConfig(config,global);
        for (Class<?> mapper : Arrays.asList(ProjectWarehouseMapper.class, ProjectMaterialMapper.class, ProjectStockBalanceMapper.class,
                ProjectStockLedgerMapper.class, ProjectStockFifoMapper.class,ProjectStockBatchFactsMapper.class,ProjectStockBatchMapper.class,ProjectStockBatchConsumptionMapper.class,ProjectStockInitializationMapper.class,ProjectOperationLogMapper.class, ProjectProductOutboundMapper.class, ProjectProductOutboundItemMapper.class)) config.addMapper(mapper);
        MybatisPlusInterceptor plugins = new MybatisPlusInterceptor();
        plugins.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(ds); factory.setConfiguration(config); factory.setPlugins(plugins);
        factory.setGlobalConfig(global);
        SqlSessionTemplate session = new SqlSessionTemplate(factory.getObject());
        ProjectMaterialMapper materials = session.getMapper(ProjectMaterialMapper.class);
        ProjectStockBalanceMapper balances = session.getMapper(ProjectStockBalanceMapper.class);
        ProjectWarehouseServiceImpl warehouses = new ProjectWarehouseServiceImpl();
        ReflectionTestUtils.setField(warehouses, "warehouseMapper", session.getMapper(ProjectWarehouseMapper.class));
        tx = new DataSourceTransactionManager(ds);
        ProjectUnifiedStockService unified = new ProjectUnifiedStockService();
        ReflectionTestUtils.setField(unified, "materialMapper", materials);
        ReflectionTestUtils.setField(unified, "balanceMapper", balances);
        ReflectionTestUtils.setField(unified, "warehouseService", warehouses);
        stock = spy(new ProjectStockBalanceServiceImpl());
        ReflectionTestUtils.setField(stock, "projectStockBalanceMapper", balances);
        ReflectionTestUtils.setField(stock, "projectStockLedgerMapper", session.getMapper(ProjectStockLedgerMapper.class));
        ReflectionTestUtils.setField(stock, "unifiedStockService", proxy(unified));
        ReflectionTestUtils.setField(stock, "warehouseService", warehouses);
        ReflectionTestUtils.setField(stock, "applicationEventPublisher", mock(ApplicationEventPublisher.class));
        ProjectProductOutboundServiceImpl outbound = new ProjectProductOutboundServiceImpl();
        ReflectionTestUtils.setField(outbound, "projectProductOutboundMapper", session.getMapper(ProjectProductOutboundMapper.class));
        ReflectionTestUtils.setField(outbound, "projectProductOutboundItemMapper", session.getMapper(ProjectProductOutboundItemMapper.class));
        ReflectionTestUtils.setField(outbound, "projectMaterialMapper", materials);
        ReflectionTestUtils.setField(outbound, "projectStockBalanceService", proxy(stock));
        fulfillment = mock(ProjectFulfillmentProgressService.class);
        ReflectionTestUtils.setField(outbound, "projectFulfillmentProgressService", fulfillment);
        indexes = mock(ProjectCustomIndexService.class);
        ReflectionTestUtils.setField(outbound, "projectCustomIndexService", indexes);
        ReflectionTestUtils.setField(outbound, "projectOperationLogService", mock(ProjectOperationLogService.class));
        if (org.springframework.util.ReflectionUtils.findField(outbound.getClass(), "warehouseService") != null)
            ReflectionTestUtils.setField(outbound, "warehouseService", warehouses);
        ProjectStockFifoService fifo=new ProjectStockFifoService();ReflectionTestUtils.setField(fifo,"warehouseService",warehouses);ReflectionTestUtils.setField(fifo,"unifiedStockService",proxy(unified));ReflectionTestUtils.setField(fifo,"stockBalanceService",proxy(stock));ReflectionTestUtils.setField(fifo,"fifoMapper",session.getMapper(ProjectStockFifoMapper.class));ReflectionTestUtils.setField(fifo,"consumptionMapper",session.getMapper(ProjectStockBatchConsumptionMapper.class));
        if(org.springframework.util.ReflectionUtils.findField(outbound.getClass(),"fifoService")!=null){
            ReflectionTestUtils.setField(outbound,"fifoService",proxy(fifo));Object reverse=Class.forName("cn.iocoder.yudao.module.project.service.material.ProjectStockFifoReversalService").newInstance();
            ReflectionTestUtils.setField(reverse,"warehouseService",warehouses);ReflectionTestUtils.setField(reverse,"unifiedStockService",proxy(unified));ReflectionTestUtils.setField(reverse,"stockBalanceService",proxy(stock));ReflectionTestUtils.setField(reverse,"fifoMapper",session.getMapper(ProjectStockFifoMapper.class));ReflectionTestUtils.setField(reverse,"factsMapper",session.getMapper(ProjectStockBatchFactsMapper.class));ReflectionTestUtils.setField(outbound,"fifoReversalService",proxy(reverse));
        }
        service = proxy(outbound);
        jdbc.update("insert into project_warehouse(id,code,name,status,tenant_id) values(11,'A','物料库',0,1),(12,'B','成品库',0,1),(13,'C','停用库',1,1),(14,'D','外租户',0,2)");
        jdbc.update("insert into project_material(id,material_code,material_name,unit,current_stock,available_stock,reference_price) values(20,'M20','物料','件',0,0,5)");
        ProjectOperationLogServiceImpl logs=new ProjectOperationLogServiceImpl();ReflectionTestUtils.setField(logs,"projectOperationLogMapper",session.getMapper(ProjectOperationLogMapper.class));
        ProjectStockInitializationService initialization=new ProjectStockInitializationService();ReflectionTestUtils.setField(initialization,"warehouseService",warehouses);ReflectionTestUtils.setField(initialization,"unifiedStockService",proxy(unified));ReflectionTestUtils.setField(initialization,"stockBalanceService",proxy(stock));ReflectionTestUtils.setField(initialization,"operationLogService",logs);ReflectionTestUtils.setField(initialization,"stockBatchMapper",session.getMapper(ProjectStockBatchMapper.class));ReflectionTestUtils.setField(initialization,"initializationMapper",session.getMapper(ProjectStockInitializationMapper.class));
        for(int i=0;i<2;i++){cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectStockInitializationReqVO req=new cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectStockInitializationReqVO();req.setWarehouseId(i==0?"11":"12");req.setMaterialId("20");req.setQuantity(new BigDecimal(i==0?"10":"20"));req.setUnitPrice(new BigDecimal("5"));proxy(initialization).confirm(req);}
        clearInvocations(stock);
    }

    @AfterEach void cleanup() throws Exception {
        TenantContextHolder.clear(); SecurityContextHolder.clearContext();
        if (jdbc != null) ProjectProductOutboundBatchMySqlSupport.cleanLegacyDocumentDatabase(jdbc);
    }

    @Test void createStoresCurrentWarehouseForEveryRowAndIgnoresClientHeader() {
        Long id = service.createProductOutbound(request(11L, 11L));
        assertNull(service.getProductOutbound(id).getWarehouseCode());
        assertNull(service.getProductOutbound(id).getWarehouseName());
        List<ProjectProductOutboundItemDO> items = service.getProductOutboundItemList(id);
        assertEquals(2, items.size());
        assertEquals(Collections.singleton("A"), items.stream().map(ProjectProductOutboundItemDO::getWarehouseCode).collect(java.util.stream.Collectors.toSet()));
        assertEquals(Collections.singleton("物料库"), items.stream().map(ProjectProductOutboundItemDO::getWarehouseName).collect(java.util.stream.Collectors.toSet()));
        assertEquals(2, items.stream().map(ProjectProductOutboundItemDO::getId).distinct().count());
        assertStock("10", "20", "30", 0);
    }

    @Test void updateChangesRowsAndActuallyClearsLegacyHeader() {
        Long id = service.createProductOutbound(request(11L, 11L));
        jdbc.update("update project_product_outbound set warehouse_code='legacy',warehouse_name='旧主单仓' where id=?", id);
        ProjectProductOutboundSaveReqVO edit = request(11L, 11L); edit.setId(id);
        service.updateProductOutbound(edit);
        assertNull(jdbc.queryForObject("select warehouse_code from project_product_outbound where id=?", String.class, id));
        assertNull(jdbc.queryForObject("select warehouse_name from project_product_outbound where id=?", String.class, id));
        assertEquals(11L, jdbc.queryForObject("select warehouse_id from project_product_outbound_item where outbound_id=? and remark='first' and deleted=0", Long.class, id));
    }

    @ParameterizedTest @NullSource @ValueSource(longs = {0, -1, 13, 14, 99})
    void invalidSecondWarehouseCannotPersistPartialDraft(Long warehouse) {
        ServiceException error = assertThrows(ServiceException.class, () -> service.createProductOutbound(request(11L, warehouse)));
        assertTrue(error.getMessage().contains("仓库"));
        assertEquals(0, count("project_product_outbound")); assertEquals(0, count("project_product_outbound_item"));
        assertStock("10", "20", "30", 0);
    }

    @Test void confirmOnlySelectedRowsAndRepeatedConfirmDoesNotPostAgain() {
        Long id = service.createProductOutbound(request(11L, 11L));
        service.confirmProductOutbound(id, 7L); service.confirmProductOutbound(id, 7L);
        assertStock("5", "20", "25", 2);
        assertEquals("confirmed", service.getProductOutbound(id).getStatus());
        assertEquals(2, jdbc.queryForObject("select count(*) from project_stock_ledger where project_id=200", Integer.class));
    }

    @Test void disabledWarehouseAtConfirmStopsBeforeAnyPosting() {
        Long id = service.createProductOutbound(request(11L, 11L));
        jdbc.update("update project_warehouse set status=1 where id=11");
        assertTrue(assertThrows(ServiceException.class, () -> service.confirmProductOutbound(id, 7L)).getMessage().contains("已停用"));
        verify(stock, never()).decreaseStock(any(ProjectStockAdjustReqDTO.class));
        assertStock("10", "20", "30", 0); assertEquals("draft", service.getProductOutbound(id).getStatus());
    }

    @Test void inconsistentStoredWarehouseCodeFailsInsteadOfSwitchingWarehouse() {
        Long id = service.createProductOutbound(request(11L, 11L));
        jdbc.update("update project_product_outbound_item set warehouse_code='B' where warehouse_id=11");
        assertTrue(assertThrows(ServiceException.class, () -> service.confirmProductOutbound(id, 7L)).getMessage().contains("不一致"));
        verify(stock, never()).decreaseStock(any(ProjectStockAdjustReqDTO.class));
        assertStock("10", "20", "30", 0);
    }

    @Test void failureAfterStockRowsRollsBackAllBalancesLedgersAndStatus() {
        Long id = service.createProductOutbound(request(11L, 11L));
        doAnswer(call -> { assertStock("5", "20", "25", 2); throw new IllegalStateException("履约结果保存失败"); })
                .when(fulfillment).reconcileAfterOutbound(200L, 7L);
        assertThrows(IllegalStateException.class, () -> service.confirmProductOutbound(id, 7L));
        assertStock("10", "20", "30", 0); assertEquals("draft", service.getProductOutbound(id).getStatus());
    }

    @Test void failedEditAfterRowWritesRestoresOriginalDocumentAndItems() {
        Long id = service.createProductOutbound(request(11L, 11L));
        jdbc.update("update project_product_outbound set warehouse_code='A',warehouse_name='原头仓' where id=?", id);
        List<Map<String, Object>> beforeDoc = jdbc.queryForList("select * from project_product_outbound order by id");
        List<Map<String, Object>> beforeItems = jdbc.queryForList("select * from project_product_outbound_item order by id");
        doAnswer(call -> {
            assertNull(jdbc.queryForObject("select warehouse_code from project_product_outbound where id=?", String.class, id));
            assertDecimal("11", jdbc.queryForObject("select sum(qty) from project_product_outbound_item where deleted=0", BigDecimal.class));
            throw new IllegalStateException("出库索引保存失败");
        }).when(indexes).refreshIndex(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.eq(id), org.mockito.ArgumentMatchers.any());
        ProjectProductOutboundSaveReqVO edit = request(11L, 11L); edit.setId(id); edit.getItems().get(0).setQty(new BigDecimal("8"));
        assertThrows(IllegalStateException.class, () -> service.updateProductOutbound(edit));
        assertEquals(beforeDoc, jdbc.queryForList("select * from project_product_outbound order by id"));
        assertEquals(beforeItems, jdbc.queryForList("select * from project_product_outbound_item order by id"));
        assertStock("10", "20", "30", 0);
    }

    @ParameterizedTest @ValueSource(ints = {1, 2})
    void reverseRechecksAvailabilityAndTenantBeforeAnyStockChanges(int invalidState) {
        Long id = service.createProductOutbound(request(11L, 11L)); service.confirmProductOutbound(id, 7L);
        jdbc.update(invalidState == 1 ? "update project_warehouse set status=1 where id=11" : "update project_warehouse set tenant_id=2 where id=11");
        ServiceException error = assertThrows(ServiceException.class, () -> service.reverseProductOutbound(id, 7L, "原单录错"));
        assertTrue(error.getMessage().contains(invalidState == 1 ? "已停用" : "不属于当前租户"));
        verify(stock, never()).increaseStock(any(ProjectStockAdjustReqDTO.class));
        assertStock("5", "20", "25", 2); assertEquals("confirmed", service.getProductOutbound(id).getStatus());
    }

    @Test void reverseUsesOriginalWarehouseAndLinksOriginalLedger() {
        Long id = service.createProductOutbound(request(11L, 11L)); service.confirmProductOutbound(id, 7L);
        service.reverseProductOutbound(id, 7L, "原单数量有误");
        assertStock("10", "20", "30", 4);
        assertEquals(2, jdbc.queryForObject("select count(*) from project_stock_ledger r join project_stock_ledger s on r.reverse_source_id=s.id where r.reverse_flag=1 and r.warehouse_code=s.warehouse_code and r.biz_item_id=s.biz_item_id", Integer.class));
        assertThrows(ServiceException.class, () -> service.reverseProductOutbound(id, 7L, "重试"));
        assertStock("10", "20", "30", 4);
    }

    @Test void insufficientSelectedWarehouseDoesNotBorrowFromOtherWarehouse() {
        ProjectProductOutboundSaveReqVO request = request(11L, 11L);
        request.getItems().get(0).setQty(new BigDecimal("11"));
        Long id = service.createProductOutbound(request);
        ServiceException error = assertThrows(ServiceException.class, () -> service.confirmProductOutbound(id, 7L));
        assertEquals(cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_STOCK_NOT_ENOUGH.getCode(), error.getCode());
        assertStock("10", "20", "30", 0); assertEquals("draft", service.getProductOutbound(id).getStatus());
    }

    @Test void invalidEditKeepsOriginalDraftAndRows() {
        Long id = service.createProductOutbound(request(11L, 11L));
        ProjectProductOutboundSaveReqVO edit = request(11L, 14L); edit.setId(id);
        List<Map<String, Object>> beforeDoc = jdbc.queryForList("select * from project_product_outbound order by id");
        List<Map<String, Object>> beforeItems = jdbc.queryForList("select * from project_product_outbound_item order by id");
        assertThrows(ServiceException.class, () -> service.updateProductOutbound(edit));
        assertEquals(beforeDoc, jdbc.queryForList("select * from project_product_outbound order by id"));
        assertEquals(beforeItems, jdbc.queryForList("select * from project_product_outbound_item order by id"));
        assertStock("10", "20", "30", 0);
    }

    @ParameterizedTest @NullSource
    @ValueSource(strings = {"", " ", "not-a-warehouse", "11.0", "9223372036854775808", "0", "-1", "13", "14", "99"})
    void invalidCurrentWarehouseRejectsCreateAndEditWithoutWrites(String warehouseId) {
        int expectedCode = "13".equals(warehouseId) ? WAREHOUSE_DISABLED.getCode()
                : "14".equals(warehouseId) || "99".equals(warehouseId) ? WAREHOUSE_NOT_EXISTS.getCode()
                : WAREHOUSE_PARAMETER_INVALID.getCode();
        Long id = service.createProductOutbound(request(11L, 11L));
        List<Map<String, Object>> beforeDoc = jdbc.queryForList("select * from project_product_outbound order by id");
        List<Map<String, Object>> beforeItems = jdbc.queryForList("select * from project_product_outbound_item order by id");
        ProjectProductOutboundSaveReqVO create = request(11L, 11L);
        create.setOutboundNo("CK-INVALID"); create.setWarehouseId(warehouseId);
        ServiceException createError = assertThrows(ServiceException.class, () -> service.createProductOutbound(create));
        assertEquals(expectedCode, createError.getCode());
        assertTrue(createError.getMessage().contains("成品出库") && createError.getMessage().contains("仓库"));
        ProjectProductOutboundSaveReqVO edit = request(11L, 11L);
        edit.setId(id); edit.setWarehouseId(warehouseId);
        ServiceException editError = assertThrows(ServiceException.class, () -> service.updateProductOutbound(edit));
        assertEquals(expectedCode, editError.getCode());
        assertTrue(editError.getMessage().contains("成品出库") && editError.getMessage().contains("仓库"));
        assertEquals(beforeDoc, jdbc.queryForList("select * from project_product_outbound order by id"));
        assertEquals(beforeItems, jdbc.queryForList("select * from project_product_outbound_item order by id"));
        verify(stock, never()).decreaseStock(any(ProjectStockAdjustReqDTO.class));
        assertStock("10", "20", "30", 0);
    }

    @ParameterizedTest @ValueSource(longs = {11, 12})
    void mixedOrAllOtherWarehouseRequestCannotCreateOrReplaceCurrentWarehouseRows(Long firstWarehouse) {
        Long id = service.createProductOutbound(request(11L, 11L));
        ProjectProductOutboundSaveReqVO create = request(firstWarehouse, 12L);
        create.setOutboundNo("CK-OTHER");
        assertTrue(assertThrows(ServiceException.class, () -> service.createProductOutbound(create)).getMessage().contains("当前仓库"));
        ProjectProductOutboundSaveReqVO edit = request(firstWarehouse, 12L); edit.setId(id);
        List<Map<String, Object>> beforeItems = jdbc.queryForList("select * from project_product_outbound_item order by id");
        assertTrue(assertThrows(ServiceException.class, () -> service.updateProductOutbound(edit)).getMessage().contains("当前仓库"));
        assertEquals(1, count("project_product_outbound"));
        assertEquals(beforeItems, jdbc.queryForList("select * from project_product_outbound_item order by id"));
        assertStock("10", "20", "30", 0);
    }

    @Test void confirmStoredMixedWarehousesRejectsBeforeStockWithoutChangingHistory() {
        Long id = service.createProductOutbound(request(11L, 11L));
        jdbc.update("update project_product_outbound_item set warehouse_id=12,warehouse_code='B',warehouse_name='成品库' where remark='second'");
        List<Map<String, Object>> beforeItems = jdbc.queryForList("select * from project_product_outbound_item order by id");
        assertTrue(assertThrows(ServiceException.class, () -> service.confirmProductOutbound(id, 7L)).getMessage().contains("同一仓库"));
        verify(stock, never()).decreaseStock(any(ProjectStockAdjustReqDTO.class));
        assertEquals(beforeItems, jdbc.queryForList("select * from project_product_outbound_item order by id"));
        assertEquals("draft", service.getProductOutbound(id).getStatus());
        assertStock("10", "20", "30", 0);
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void editCannotRebindAnotherWarehouseOrHistoricalMixedDocument(boolean mixed) {
        ProjectProductOutboundSaveReqVO original = request(12L, 12L); original.setWarehouseId("12");
        Long id = service.createProductOutbound(original);
        if (mixed) jdbc.update("update project_product_outbound_item set warehouse_id=11,warehouse_code='A',warehouse_name='物料库' where remark='second'");
        List<Map<String, Object>> beforeDoc = jdbc.queryForList("select * from project_product_outbound order by id");
        List<Map<String, Object>> beforeItems = jdbc.queryForList("select * from project_product_outbound_item order by id");
        ProjectProductOutboundSaveReqVO edit = request(11L, 11L); edit.setId(id);
        assertTrue(assertThrows(ServiceException.class, () -> service.updateProductOutbound(edit)).getMessage().contains("当前仓库"));
        assertEquals(beforeDoc, jdbc.queryForList("select * from project_product_outbound order by id"));
        assertEquals(beforeItems, jdbc.queryForList("select * from project_product_outbound_item order by id"));
        assertStock("10", "20", "30", 0);
    }

    @Test void separateWarehouseDocumentsPostAndReverseOnlyTheirOwnStock() {
        Long first = service.createProductOutbound(request(11L, 11L));
        ProjectProductOutboundSaveReqVO secondRequest = request(12L, 12L);
        secondRequest.setWarehouseId("12"); secondRequest.setOutboundNo("CK-SECOND");
        Long second = service.createProductOutbound(secondRequest);
        service.confirmProductOutbound(first, 7L); service.confirmProductOutbound(second, 7L);
        service.confirmProductOutbound(first, 7L); service.confirmProductOutbound(second, 7L);
        assertStock("5", "15", "20", 4);
        service.reverseProductOutbound(first, 7L, "第一单取消");
        assertStock("10", "15", "25", 6);
        service.reverseProductOutbound(second, 7L, "第二单取消");
        assertStock("10", "20", "30", 8);
        assertEquals(4, jdbc.queryForObject("select count(*) from project_stock_ledger r join project_stock_ledger s on r.reverse_source_id=s.id where r.reverse_flag=1 and r.warehouse_code=s.warehouse_code and r.biz_item_id=s.biz_item_id", Integer.class));
    }

    @Test void historicalConfirmedMixedDocumentCanReverseItsOriginalWarehouseRows() {
        Long id = service.createProductOutbound(request(11L, 11L));
        // 构造旧规则下已经确认的混仓单及真实源流水；新规则不允许再确认这种草稿。
        jdbc.update("update project_product_outbound_item set warehouse_id=12,warehouse_code='B',warehouse_name='成品库' where remark='second'");
        new TransactionTemplate(tx).execute(status -> {
            for (ProjectProductOutboundItemDO item : service.getProductOutboundItemList(id)) {
                stock.decreaseStock(ProjectStockAdjustReqDTO.builder().materialId(item.getMaterialId())
                        .projectId(200L).bizType(ProjectBizTypeConstants.PRODUCT_OUTBOUND).bizNo("CK-TEST")
                        .bizId(id).bizItemId(item.getId()).warehouseCode(item.getWarehouseCode())
                        .warehouseName(item.getWarehouseName()).unit(item.getUnit()).qty(item.getQty())
                        .unitPrice(item.getUnitPrice()).amount(item.getAmount())
                        .idempotencyKey(ProjectBizTypeConstants.PRODUCT_OUTBOUND + ":" + id + ":" + item.getId()).build());
            }
            jdbc.update("update project_product_outbound set status='confirmed' where id=?", id);
            return null;
        });
        assertStock("8", "17", "25", 2);
        List<Map<String, Object>> beforeItems = jdbc.queryForList("select * from project_product_outbound_item order by id");
        service.reverseProductOutbound(id, 7L, "历史出库取消");
        assertStock("10", "20", "30", 4);
        assertEquals("reversed", service.getProductOutbound(id).getStatus());
        assertEquals(beforeItems, jdbc.queryForList("select * from project_product_outbound_item order by id"));
        assertEquals(2, jdbc.queryForObject("select count(*) from project_stock_ledger r join project_stock_ledger s on r.reverse_source_id=s.id where r.reverse_flag=1 and r.warehouse_code=s.warehouse_code and r.biz_item_id=s.biz_item_id", Integer.class));
    }

    private ProjectProductOutboundSaveReqVO request(Long a, Long b) {
        ProjectProductOutboundSaveReqVO req = new ProjectProductOutboundSaveReqVO();
        req.setWarehouseId("11"); req.setOutboundNo("CK-TEST"); req.setProjectId(200L); req.setOutboundDate(LocalDate.of(2026,10,22));
        req.setWarehouseCode("forged"); req.setWarehouseName("伪造头仓");
        req.setItems(Arrays.asList(item(a, "2", "first"), item(b, "3", "second"))); return req;
    }
    private ProjectProductOutboundSaveReqVO.Item item(Long warehouse, String qty, String remark) {
        ProjectProductOutboundSaveReqVO.Item item = new ProjectProductOutboundSaveReqVO.Item();
        item.setWarehouseId(warehouse); item.setMaterialId(20L); item.setProductName("产品");
        item.setUnit("件"); item.setQty(new BigDecimal(qty)); item.setUnitPrice(new BigDecimal("5.00")); item.setRemark(remark); return item;
    }
    private int count(String table) { return jdbc.queryForObject("select count(*) from " + table, Integer.class); }
    private void assertStock(String a, String b, String total, int ledgers) {
        assertDecimal(a, jdbc.queryForObject("select current_qty from project_stock_balance where warehouse_code='A'", BigDecimal.class));
        assertDecimal(b, jdbc.queryForObject("select current_qty from project_stock_balance where warehouse_code='B'", BigDecimal.class));
        assertDecimal(total, jdbc.queryForObject("select current_stock from project_material where id=20", BigDecimal.class));
        assertEquals(ledgers + 2, count("project_stock_ledger")); // 两条真实初始化来源流水，业务增量断言不变。
    }
    private void assertDecimal(String expected, BigDecimal actual) { assertEquals(0, new BigDecimal(expected).compareTo(actual)); }
    @SuppressWarnings("unchecked") private <T> T proxy(T target) {
        ProxyFactory factory = new ProxyFactory(target); factory.setProxyTargetClass(true);
        factory.addAdvice(new TransactionInterceptor(tx, new AnnotationTransactionAttributeSource())); return (T) factory.getProxy();
    }
}
