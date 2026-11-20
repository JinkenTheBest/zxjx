package cn.iocoder.yudao.module.project.service.purchase;

import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundRespVO;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanPurchaseItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanPurchaseItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBalanceServiceImpl;
import cn.iocoder.yudao.module.project.service.material.ProjectUnifiedStockService;
import cn.iocoder.yudao.module.project.service.material.ProjectStockInboundBatchService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseServiceImpl;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** 真实H2或隔离MySQL、租户插件、采购计划锁、入库Mapper及库存事务；来源明细、项目、日志和事件发布为替身。 */
class ProjectPurchaseInboundWarehouseIntegrationTest {
    private static final String MYSQL_URL = "jdbc:mysql://127.0.0.1:13342/ph2_029_purchase_inbound?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai";
    private static final List<String> FIXTURE_TABLES = Arrays.asList("project_purchase_inbound_item", "project_purchase_inbound",
            "project_stock_ledger", "project_stock_balance", "project_stock_batch", "project_material", "project_warehouse", "project_plan_approval");
    private JdbcTemplate jdbc;
    private boolean mysql;
    private boolean cleanupAllowed;
    private DataSourceTransactionManager tx;
    private ProjectPurchaseInboundService service;
    private ProjectPurchaseInboundService inbound;
    private ProjectStockInboundBatchService inboundBatches;
    private ProjectPlanApprovalMapper plans;
    private ProjectOperationLogService operationLogService;

    @BeforeEach void setup() throws Exception {
        TenantContextHolder.setTenantId(1L);
        LoginUser user = new LoginUser(); user.setId(7L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        mysql = Boolean.getBoolean("ph2.purchase.mysql");
        DataSource ds;
        if (mysql) {
            verifyDockerTarget();
            if (!MYSQL_URL.equals(System.getenv("PH2_029_PURCHASE_MYSQL_URL")))
                throw new IllegalStateException("采购 MySQL 补证：JDBC 必须指向指定本机临时专库，禁止建表或清理");
            DriverManagerDataSource mysqlDataSource = new DriverManagerDataSource(MYSQL_URL, "root", "");
            mysqlDataSource.setDriverClassName("com.mysql.cj.jdbc.Driver");
            ds = mysqlDataSource;
        } else {
            JdbcDataSource h2 = new JdbcDataSource();
            h2.setURL("jdbc:h2:mem:purchase_inbound_" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
            ds = h2;
        }
        jdbc = new JdbcTemplate(ds);
        verifyDatabaseTarget();
        cleanupAllowed = true;
        if (mysql) {
            System.out.println("采购 MySQL 补证：" + jdbc.queryForMap("select database() as database_name, version() as server_version, @@transaction_isolation as transaction_isolation"));
            dropFixtureTables();
        }
        String engine = mysql ? " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4" : "";
        String audit = ",creator varchar(64),updater varchar(64),create_time timestamp,update_time timestamp,deleted bit default 0,tenant_id bigint default 1";
        executeDdl("create table project_warehouse(id bigint primary key,code varchar(64),name varchar(200),initial_price_required bit not null default 1,status int" + audit + ")" + engine);
        executeDdl("create table project_material(id bigint primary key,material_code varchar(64),material_name varchar(200),spec_model varchar(200),unit varchar(20),safe_stock decimal(18,4),max_stock decimal(18,4),current_stock decimal(18,4),available_stock decimal(18,4),reference_price decimal(18,2),warning_level varchar(32),status int,custom_data varchar(2000)" + audit + ")" + engine);
        executeDdl("create table project_stock_balance(id bigint auto_increment primary key,material_id bigint,project_id bigint,warehouse_code varchar(64),warehouse_name varchar(200),current_qty decimal(18,4),available_qty decimal(18,4),locked_qty decimal(18,4),unit varchar(20),version int,remark varchar(255)" + audit + ",unique(tenant_id,material_id,project_id,warehouse_code,deleted))" + engine);
        executeDdl("create table project_stock_ledger(id bigint auto_increment primary key,material_id bigint,project_id bigint,biz_type varchar(64),biz_no varchar(64),biz_id bigint,biz_item_id bigint,direction varchar(16),warehouse_code varchar(64),warehouse_name varchar(200),change_qty decimal(18,4),before_qty decimal(18,4),after_qty decimal(18,4),before_available_qty decimal(18,4),after_available_qty decimal(18,4),quantity_scope varchar(16),total_before_qty decimal(18,4),total_after_qty decimal(18,4),total_before_available_qty decimal(18,4),total_after_available_qty decimal(18,4),scope_changes varchar(4000),unit_price decimal(18,2),amount decimal(18,2),idempotency_key varchar(128) unique,reverse_flag bit,reverse_source_id bigint,creator varchar(64),create_time timestamp,deleted bit default 0,tenant_id bigint default 1)" + engine);
        executeDdl("create table project_stock_batch(id bigint auto_increment primary key,source_type varchar(50) not null,source_id bigint not null,source_document_id bigint,purchase_plan_item_id bigint,stock_ledger_id bigint not null,warehouse_id bigint not null,warehouse_code varchar(64) not null,warehouse_name varchar(200) not null,material_id bigint not null,material_code varchar(64),material_name varchar(255) not null,spec_model varchar(200),unit varchar(64),inbound_time timestamp not null,inbound_qty decimal(18,4) not null,remaining_qty decimal(18,4) not null,original_unit_price decimal(24,8) not null,effective_unit_price decimal(24,8) not null,price_version int not null default 0" + audit + ",unique(tenant_id,source_type,source_id),unique(tenant_id,stock_ledger_id))" + engine);
        executeDdl("create table project_purchase_inbound(id bigint auto_increment primary key,inbound_no varchar(100),project_id bigint,plan_approval_id bigint,plan_no varchar(100),inbound_date date,total_qty decimal(18,4),status varchar(32),confirm_user_id bigint,confirm_time timestamp,reverse_user_id bigint,reverse_time timestamp,reverse_reason varchar(500),remark varchar(500)" + audit + ")" + engine);
        executeDdl("create table project_purchase_inbound_item(id bigint auto_increment primary key,inbound_id bigint,plan_item_id bigint,material_id bigint,warehouse_id bigint,warehouse_code varchar(64),warehouse_name varchar(200),material_name varchar(200),spec_model varchar(200),unit varchar(20),qty decimal(18,4),unit_price decimal(18,2),amount decimal(18,2)" + audit + ")" + engine);
        executeDdl("create table project_plan_approval(id bigint primary key,plan_no varchar(100),project_id bigint,source_id bigint,plan_type varchar(32),manual_material_purchase bit,supplier varchar(200),amount decimal(18,2),budget decimal(18,2),status varchar(32),process_instance_id varchar(100),applicant_user_id bigint,applicant_dept_id bigint,submit_time timestamp,approve_time timestamp,content varchar(2000),reason varchar(500),attachment_urls varchar(2000),custom_data varchar(2000),remark varchar(500),first_node_completed_at timestamp,first_node_task_id varchar(100),first_node_definition_key varchar(100)" + audit + ")" + engine);
        MybatisConfiguration config = new MybatisConfiguration();
        for (Class<?> mapper : Arrays.asList(ProjectWarehouseMapper.class, ProjectMaterialMapper.class, ProjectStockBalanceMapper.class,
                ProjectStockLedgerMapper.class, ProjectPurchaseInboundMapper.class, ProjectPurchaseInboundItemMapper.class,
                ProjectPlanApprovalMapper.class, ProjectStockBatchMapper.class, ProjectStockInboundBatchMapper.class,
                ProjectStockFifoMapper.class)) config.addMapper(mapper);
        MybatisPlusInterceptor plugins = new MybatisPlusInterceptor();
        plugins.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(ds); factory.setConfiguration(config); factory.setPlugins(plugins);
        GlobalConfig global = new GlobalConfig(); global.setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO)); factory.setGlobalConfig(global);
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
        ProjectStockBalanceServiceImpl stock = new ProjectStockBalanceServiceImpl();
        ReflectionTestUtils.setField(stock, "projectStockBalanceMapper", balances);
        ReflectionTestUtils.setField(stock, "projectStockLedgerMapper", session.getMapper(ProjectStockLedgerMapper.class));
        ReflectionTestUtils.setField(stock, "unifiedStockService", proxy(unified));
        ReflectionTestUtils.setField(stock, "warehouseService", warehouses);
        ReflectionTestUtils.setField(stock, "applicationEventPublisher", mock(ApplicationEventPublisher.class));
        ProjectStockInboundBatchService batchTarget = new ProjectStockInboundBatchService();
        ReflectionTestUtils.setField(batchTarget, "sourceMapper", session.getMapper(ProjectStockInboundBatchMapper.class));
        ReflectionTestUtils.setField(batchTarget, "batchMapper", session.getMapper(ProjectStockBatchMapper.class));
        ReflectionTestUtils.setField(batchTarget, "fifoMapper", session.getMapper(ProjectStockFifoMapper.class));
        ReflectionTestUtils.setField(batchTarget, "warehouseService", warehouses);
        ReflectionTestUtils.setField(batchTarget, "unifiedStockService", proxy(unified)); inboundBatches = proxy(batchTarget);
        inbound = new ProjectPurchaseInboundService();
        ReflectionTestUtils.setField(inbound, "inboundMapper", session.getMapper(ProjectPurchaseInboundMapper.class));
        ReflectionTestUtils.setField(inbound, "itemMapper", session.getMapper(ProjectPurchaseInboundItemMapper.class));
        ReflectionTestUtils.setField(inbound, "materialMapper", materials);
        ReflectionTestUtils.setField(inbound, "stockService", proxy(stock));
        ReflectionTestUtils.setField(inbound, "inboundBatchService", inboundBatches);
        ReflectionTestUtils.setField(inbound, "warehouseService", warehouses);
        plans = session.getMapper(ProjectPlanApprovalMapper.class);
        ReflectionTestUtils.setField(inbound, "planMapper", plans);
        ProjectPlanPurchaseItemMapper planItems = mock(ProjectPlanPurchaseItemMapper.class);
        when(planItems.selectListByPlanApprovalId(100L)).thenReturn(Arrays.asList(source(101L, "2", "5.00"), source(102L, "3", "6.00")));
        ReflectionTestUtils.setField(inbound, "planItemMapper", planItems);
        ProjectBaseMapper projects = mock(ProjectBaseMapper.class);
        ProjectBaseDO project = ProjectBaseDO.builder().id(200L).projectName("项目甲").build();
        when(projects.selectById(200L)).thenReturn(project); when(projects.selectByIdForUpdate(200L)).thenReturn(project);
        ReflectionTestUtils.setField(inbound, "projectMapper", projects);
        ProjectPurchaseInboundSourceService sourceService = new ProjectPurchaseInboundSourceService();
        ReflectionTestUtils.setField(sourceService, "planItemMapper", planItems);
        ReflectionTestUtils.setField(sourceService, "inboundMapper", session.getMapper(ProjectPurchaseInboundMapper.class));
        ReflectionTestUtils.setField(sourceService, "itemMapper", session.getMapper(ProjectPurchaseInboundItemMapper.class));
        ReflectionTestUtils.setField(sourceService, "projectMapper", projects);
        ReflectionTestUtils.setField(inbound, "sourceService", sourceService);
        operationLogService = mock(ProjectOperationLogService.class);
        ReflectionTestUtils.setField(inbound, "operationLogService", operationLogService);
        service = proxy(inbound);
        jdbc.update("insert into project_plan_approval(id,plan_no,project_id,plan_type,status) values(100,'CG-100',200,'purchase','approved')");
        jdbc.update("insert into project_warehouse(id,code,name,status) values(11,'A','甲仓',0),(12,'B','乙仓',0),(13,'C','未选仓',0)");
        jdbc.update("insert into project_material(id,material_code,material_name,unit,current_stock,available_stock,reference_price,status) values(20,'M20','物料','件',60,60,5,0)");
        jdbc.update("insert into project_stock_balance(material_id,project_id,warehouse_code,warehouse_name,current_qty,available_qty,locked_qty,unit,version) values(20,0,'A','甲仓',10,10,0,'件',1),(20,0,'B','乙仓',20,20,0,'件',1),(20,0,'C','未选仓',30,30,0,'件',1)");
    }

    @AfterEach void cleanup() {
        TenantContextHolder.clear(); SecurityContextHolder.clearContext();
        if (cleanupAllowed) dropFixtureTables();
    }

    private void verifyDatabaseTarget() {
        if (mysql && (!(jdbc.getDataSource() instanceof DriverManagerDataSource)
                || !MYSQL_URL.equals(((DriverManagerDataSource) jdbc.getDataSource()).getUrl())
                || !"ph2_029_purchase_inbound".equals(jdbc.queryForObject("select database()", String.class))))
            throw new IllegalStateException("采购 MySQL 补证：实际 JDBC 目标或专库不符，禁止建表或清理");
    }

    private void executeDdl(String sql) {
        verifyDatabaseTarget();
        jdbc.execute(sql);
    }

    private void verifyDockerTarget() throws Exception {
        assertEquals("desktop-linux", dockerOutput("context", "show"));
        assertEquals("npipe:////./pipe/dockerDesktopLinuxEngine", dockerOutput("--context", "desktop-linux", "context", "inspect", "desktop-linux", "--format", "{{.Endpoints.docker.Host}}"));
        String identity = dockerOutput("--context", "desktop-linux", "inspect", "ph2-029-purchase-inbound-mysql-20261027", "--format",
                "{{.Name}}|{{json .Config.Labels}}|{{json .HostConfig.PortBindings}}|{{.State.Running}}|{{json .Mounts}}");
        String[] parts = identity.split("\\|", -1); assertEquals(5, parts.length);
        assertEquals("/ph2-029-purchase-inbound-mysql-20261027", parts[0]);
        com.fasterxml.jackson.databind.ObjectMapper json = new com.fasterxml.jackson.databind.ObjectMapper();
        assertEquals("PH2-029", json.readTree(parts[1]).path("codex.task").asText()); assertEquals("purchase-inbound-test", json.readTree(parts[1]).path("purpose").asText());
        com.fasterxml.jackson.databind.JsonNode ports = json.readTree(parts[2]).path("3306/tcp"); assertEquals(1, ports.size());
        assertEquals("127.0.0.1", ports.get(0).path("HostIp").asText()); assertEquals("13342", ports.get(0).path("HostPort").asText()); assertEquals("true", parts[3]);
        for (com.fasterxml.jackson.databind.JsonNode mount : json.readTree(parts[4])) assertNotEquals("bind", mount.path("Type").asText());
    }

    private String dockerOutput(String... args) throws Exception {
        List<String> command = new ArrayList<>(); command.add("docker"); command.addAll(Arrays.asList(args));
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        if (!process.waitFor(10, TimeUnit.SECONDS)) { process.destroyForcibly(); fail("PH2-029旧回归Docker核验超时，拒绝清表"); }
        String output; try (Scanner scanner = new Scanner(process.getInputStream(), "UTF-8").useDelimiter("\\A")) { output = scanner.hasNext() ? scanner.next().trim() : ""; }
        assertEquals(0, process.exitValue(), output); return output;
    }

    private void dropFixtureTables() {
        for (String table : FIXTURE_TABLES) executeDdl("drop table if exists " + table);
    }

    @Test void sameMaterialFromTwoSourceLinesPersistsCurrentWarehouseAndReadsBack() {
        Long id = service.create(request(11L, 11L), 7L);
        ProjectPurchaseInboundRespVO read = service.get(id);
        assertEquals("draft", read.getStatus()); assertEquals(2, read.getItems().size());
        assertLine(read.getItems().get(0), 101L, 11L, "A", "甲仓", "2", "5.00");
        assertLine(read.getItems().get(1), 102L, 11L, "A", "甲仓", "3", "6.00");
        assertNotEquals(read.getItems().get(0).getId(), read.getItems().get(1).getId());
        assertEquals(1, count("project_purchase_inbound")); assertEquals(2, count("project_purchase_inbound_item"));
        assertStock("10", "20", "60", 0);
    }

    @Test void confirmChangesOnlySelectedWarehousesAndRetryDoesNotPostAgain() {
        Long id = service.create(request(11L, 11L), 7L);
        service.confirm(id, 7L); service.confirm(id, 7L);
        assertStock("15", "20", "65", 2);
        assertEquals("confirmed", service.get(id).getStatus());
        assertEquals(2, jdbc.queryForObject("select count(*) from project_stock_ledger where project_id=200 and material_id=20 and biz_id=? and direction='in' and reverse_flag=0", Integer.class, id));
        assertDecimal("28", jdbc.queryForObject("select sum(amount) from project_stock_ledger", BigDecimal.class));
        assertEquals(2, jdbc.queryForObject("select count(*) from project_stock_ledger l join project_purchase_inbound_item i on l.biz_item_id=i.id where l.warehouse_code=i.warehouse_code and l.change_qty=i.qty", Integer.class));
        assertEquals(2, count("project_stock_batch"));
    }

    @Test void logFailureAfterConfirmWritesRollsBackDocumentStockAndLedgerTogether() {
        Long id = service.create(request(11L, 11L), 7L);
        Map<String, List<Map<String, Object>>> before = snapshot();
        IllegalStateException failure = new IllegalStateException("采购入库确认日志写入失败");
        doAnswer(call -> {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
            assertStock("15", "20", "65", 2); assertEquals("confirmed", service.get(id).getStatus());
            throw failure;
        }).when(operationLogService).createOperationLog(any());
        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.confirm(id, 7L)));
        assertEquals(before, snapshot());
        assertStock("10", "20", "60", 0); assertEquals("draft", service.get(id).getStatus());
    }

    @Test void reverseReturnsToOriginalWarehousesAndPreservesSourceLedgerOnRetry() {
        Long id = service.create(request(11L, 11L), 7L); service.confirm(id, 7L);
        List<Map<String, Object>> originals = jdbc.queryForList("select * from project_stock_ledger where reverse_flag=0 order by id");
        service.reverse(id, 7L, "原单录错"); service.reverse(id, 7L, "原单录错");
        assertStock("10", "20", "60", 4); assertEquals("reversed", service.get(id).getStatus());
        assertEquals(originals, jdbc.queryForList("select * from project_stock_ledger where reverse_flag=0 order by id"));
        assertEquals(2, jdbc.queryForObject("select count(*) from project_stock_ledger r join project_stock_ledger s on r.reverse_source_id=s.id where r.reverse_flag=1 and s.reverse_flag=0 and r.direction='out' and r.warehouse_code=s.warehouse_code and r.material_id=s.material_id and r.biz_item_id=s.biz_item_id and r.biz_id=s.biz_id and r.change_qty=-s.change_qty and r.idempotency_key=concat('reverse:',s.idempotency_key)", Integer.class));
        assertEquals(2, count("project_purchase_inbound_item"));
    }

    @Test void logFailureAfterEditRestoresOriginalHeaderAndItems() {
        Long id = service.create(request(11L, 11L), 7L);
        Map<String, List<Map<String, Object>>> before = snapshot();
        IllegalStateException failure = new IllegalStateException("采购入库编辑日志写入失败");
        doAnswer(call -> {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
            assertEquals("RK-EDIT", jdbc.queryForObject("select inbound_no from project_purchase_inbound where id=?", String.class, id));
            assertEquals(11L, jdbc.queryForObject("select warehouse_id from project_purchase_inbound_item where inbound_id=? and plan_item_id=101 and deleted=0", Long.class, id));
            assertEquals(1, jdbc.queryForObject("select count(*) from project_purchase_inbound_item where inbound_id=? and deleted=0", Integer.class, id));
            assertDecimal("2", jdbc.queryForObject("select total_qty from project_purchase_inbound where id=?", BigDecimal.class, id));
            throw failure;
        }).when(operationLogService).createOperationLog(any());
        ProjectPurchaseInboundSaveReqVO edit = sourceRequest("RK-EDIT", 11L, 0); edit.setId(id); edit.setRemark("编辑后备注");
        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.update(edit, 7L)));
        assertEquals(before, snapshot());
        assertStock("10", "20", "60", 0);
    }

    @Test void twoWarehousesCanReceiveDifferentCompleteSourceLinesSeparately() {
        Long first = service.create(sourceRequest("RK-A", 11L, 0), 7L); service.confirm(first, 7L);
        Long second = service.create(sourceRequest("RK-B", 12L, 1), 7L); service.confirm(second, 7L);
        assertStock("12", "23", "65", 2);
        assertEquals("confirmed", service.get(first).getStatus()); assertEquals("confirmed", service.get(second).getStatus());
        assertLine(service.get(first).getItems().get(0), 101L, 11L, "A", "甲仓", "2", "5.00");
        assertLine(service.get(second).getItems().get(0), 102L, 12L, "B", "乙仓", "3", "6.00");
    }

    @Test void confirmedSourceCannotBeSavedUpdatedOrConfirmedAgainButDraftsDoNotReserveIt() {
        Long first = service.create(sourceRequest("RK-FIRST", 11L, 0), 7L);
        Long duplicate = service.create(sourceRequest("RK-DUPLICATE", 12L, 0), 7L);
        Long other = service.create(sourceRequest("RK-OTHER", 12L, 1), 7L);
        service.confirm(first, 7L);
        assertTrue(assertThrows(ServiceException.class, () -> service.create(sourceRequest("RK-NEW", 12L, 0), 7L)).getMessage().contains("重复入库"));
        ProjectPurchaseInboundSaveReqVO edit = sourceRequest("RK-OTHER", 12L, 0); edit.setId(other);
        assertTrue(assertThrows(ServiceException.class, () -> service.update(edit, 7L)).getMessage().contains("重复入库"));
        assertTrue(assertThrows(ServiceException.class, () -> service.confirm(duplicate, 7L)).getMessage().contains("重复入库"));
        assertEquals("draft", service.get(duplicate).getStatus());
        assertEquals(102L, service.get(other).getItems().get(0).getPlanItemId());
        assertStock("12", "20", "62", 1);
    }

    @Test void concurrentConfirmationSerializesOnRealPlanLockAndRejectsDuplicateSource() throws Exception {
        Long first = service.create(sourceRequest("RK-RACE-A", 11L, 0), 7L);
        Long second = service.create(sourceRequest("RK-RACE-B", 12L, 0), 7L);
        CountDownLatch posted = new CountDownLatch(1), release = new CountDownLatch(1);
        CountDownLatch secondQueryEntered = new CountDownLatch(1), secondQueryReturned = new CountDownLatch(1);
        AtomicReference<Thread> contender = new AtomicReference<>();
        // 仅在真实Mapper的锁查询前后观察线程，查询仍委托真实SQL执行，不模拟锁或查询结果。
        ProjectPlanApprovalMapper observedPlans = mock(ProjectPlanApprovalMapper.class);
        when(observedPlans.selectByIdForUpdate(100L)).thenAnswer(call -> {
            boolean secondThread = Thread.currentThread() == contender.get();
            if (secondThread) secondQueryEntered.countDown();
            try { return plans.selectByIdForUpdate(call.getArgument(0)); }
            finally { if (secondThread) secondQueryReturned.countDown(); }
        });
        ReflectionTestUtils.setField(inbound, "planMapper", observedPlans);
        doAnswer(call -> {
            assertStock("12", "20", "62", 1); posted.countDown();
            assertTrue(release.await(10, TimeUnit.SECONDS), "等待释放首笔确认事务超时"); return null;
        }).when(operationLogService).createOperationLog(any());
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Throwable> firstResult = executor.submit(() -> confirmInThread(first));
            assertTrue(posted.await(10, TimeUnit.SECONDS), "首笔确认未完成事务内过账");
            Future<Throwable> secondResult = executor.submit(() -> {
                contender.set(Thread.currentThread()); return confirmInThread(second);
            });
            assertTrue(secondQueryEntered.await(5, TimeUnit.SECONDS), "第二笔确认未进入采购计划锁查询");
            assertFalse(secondQueryReturned.await(200, TimeUnit.MILLISECONDS), "首事务释放前第二笔计划锁查询不应返回");
            release.countDown(); assertNull(firstResult.get(10, TimeUnit.SECONDS));
            Throwable duplicate = secondResult.get(10, TimeUnit.SECONDS);
            assertTrue(duplicate instanceof ServiceException); assertTrue(duplicate.getMessage().contains("重复入库"));
            assertEquals("confirmed", service.get(first).getStatus()); assertEquals("draft", service.get(second).getStatus());
            assertStock("12", "20", "62", 1);
        } finally {
            release.countDown(); executor.shutdownNow(); assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    @Test void mixedWarehouseSaveAndCrossWarehouseEditCannotRewriteRows() {
        assertThrows(ServiceException.class, () -> service.create(request(11L, 12L), 7L));
        assertEquals(0, count("project_purchase_inbound")); assertEquals(0, count("project_purchase_inbound_item"));
        Long id = service.create(request(11L, 11L), 7L); Map<String, List<Map<String, Object>>> before = snapshot();
        ProjectPurchaseInboundSaveReqVO edit = request(12L, 12L); edit.setId(id);
        assertThrows(ServiceException.class, () -> service.update(edit, 7L)); assertEquals(before, snapshot());
    }

    @Test void legacyMixedDocumentCannotBeEditedOrConfirmed() {
        Long id = service.create(request(11L, 11L), 7L);
        jdbc.update("update project_purchase_inbound_item set warehouse_id=12,warehouse_code='B',warehouse_name='乙仓' where inbound_id=? and plan_item_id=102", id);
        Map<String, List<Map<String, Object>>> before = snapshot();
        ProjectPurchaseInboundSaveReqVO edit = request(11L, 11L); edit.setId(id);
        assertThrows(ServiceException.class, () -> service.update(edit, 7L));
        assertThrows(ServiceException.class, () -> service.confirm(id, 7L)); assertEquals(before, snapshot());
    }

    private Throwable confirmInThread(Long id) {
        TenantContextHolder.setTenantId(1L); LoginUser user = new LoginUser(); user.setId(7L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        try { service.confirm(id, 7L); return null; }
        catch (Throwable failure) { return failure; }
        finally { TenantContextHolder.clear(); SecurityContextHolder.clearContext(); }
    }

    private ProjectPurchaseInboundSaveReqVO sourceRequest(String number, Long warehouseId, int index) {
        ProjectPurchaseInboundSaveReqVO req = request(warehouseId, warehouseId); req.setInboundNo(number);
        req.setItems(Collections.singletonList(req.getItems().get(index))); return req;
    }

    private ProjectPurchaseInboundSaveReqVO request(Long firstWarehouse, Long secondWarehouse) {
        ProjectPurchaseInboundSaveReqVO req = new ProjectPurchaseInboundSaveReqVO();
        req.setOwnerType("PROJECT");
        req.setWarehouseId(firstWarehouse.toString());
        req.setInboundNo("RK-TEST"); req.setProjectId(200L); req.setPlanApprovalId(100L); req.setInboundDate(LocalDate.of(2026, 10, 22)); req.setRemark("原备注");
        req.setItems(Arrays.asList(item(101L, firstWarehouse, "2"), item(102L, secondWarehouse, "3"))); return req;
    }
    private ProjectPurchaseInboundSaveReqVO.Item item(Long sourceId, Long warehouseId, String qty) {
        ProjectPurchaseInboundSaveReqVO.Item item = new ProjectPurchaseInboundSaveReqVO.Item();
        item.setPlanItemId(sourceId); item.setWarehouseId(warehouseId); item.setQty(new BigDecimal(qty)); return item;
    }
    private ProjectPlanPurchaseItemDO source(Long id, String qty, String price) {
        return ProjectPlanPurchaseItemDO.builder().id(id).planApprovalId(100L).ownerType("PROJECT").projectId(200L)
                .materialId(20L).materialName("物料").unit("件").qty(new BigDecimal(qty)).unitPrice(new BigDecimal(price)).build();
    }
    private void assertLine(ProjectPurchaseInboundRespVO.Item item, Long sourceId, Long warehouseId, String code, String name, String qty, String price) {
        assertEquals(sourceId, item.getPlanItemId()); assertEquals(20L, item.getMaterialId());
        assertEquals(warehouseId, item.getWarehouseId()); assertEquals(code, item.getWarehouseCode()); assertEquals(name, item.getWarehouseName());
        assertDecimal(qty, item.getQty()); assertDecimal(price, item.getUnitPrice());
    }
    private Map<String, List<Map<String, Object>>> snapshot() {
        Map<String, List<Map<String, Object>>> result = new LinkedHashMap<>();
        for (String table : Arrays.asList("project_purchase_inbound", "project_purchase_inbound_item", "project_material", "project_stock_balance", "project_stock_ledger"))
            result.put(table, jdbc.queryForList("select * from " + table + " order by id"));
        return result;
    }
    private int count(String table) { return jdbc.queryForObject("select count(*) from " + table, Integer.class); }
    private void assertStock(String a, String b, String total, int ledgers) {
        for (String column : Arrays.asList("current_qty", "available_qty")) {
            assertDecimal(a, jdbc.queryForObject("select " + column + " from project_stock_balance where warehouse_code='A'", BigDecimal.class));
            assertDecimal(b, jdbc.queryForObject("select " + column + " from project_stock_balance where warehouse_code='B'", BigDecimal.class));
            assertDecimal("30", jdbc.queryForObject("select " + column + " from project_stock_balance where warehouse_code='C'", BigDecimal.class));
        }
        assertDecimal(total, jdbc.queryForObject("select current_stock from project_material where id=20", BigDecimal.class));
        assertDecimal(total, jdbc.queryForObject("select available_stock from project_material where id=20", BigDecimal.class));
        assertEquals(3, count("project_stock_balance")); assertEquals(ledgers, count("project_stock_ledger"));
    }
    private void assertDecimal(String expected, BigDecimal actual) { assertEquals(0, new BigDecimal(expected).compareTo(actual)); }
    @SuppressWarnings("unchecked") private <T> T proxy(T target) {
        ProxyFactory factory = new ProxyFactory(target); factory.setProxyTargetClass(true);
        factory.addAdvice(new TransactionInterceptor(tx, new AnnotationTransactionAttributeSource())); return (T) factory.getProxy();
    }
}
