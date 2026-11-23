package cn.iocoder.yudao.module.project.service.warehouse;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRuleFactoryImpl;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRule;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import java.lang.reflect.*;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 本机H2真实Mapper、租户及项目/部门权限插件；仅人员服务为替身。 */
abstract class ProjectWarehouseBatchQuerySupport {
    static final String ROOT="cn.iocoder.yudao.module.project.";
    JdbcTemplate jdbc;
    SqlSessionTemplate session;
    Object service;
    AdminUserApi users;
    @BeforeEach void setup() throws Exception {
        login(1L);
        JdbcDataSource ds=new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:ph2035_batch_"+UUID.randomUUID()+";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        jdbc=new JdbcTemplate(ds);
        String createAudit = ",creator VARCHAR(64),create_time TIMESTAMP,tenant_id BIGINT NOT NULL,deleted BIT DEFAULT 0";
        String fullAudit = createAudit + ",updater VARCHAR(64),update_time TIMESTAMP";
        jdbc.execute("CREATE TABLE project_warehouse(id BIGINT PRIMARY KEY,code VARCHAR(64),name VARCHAR(200),status INT" + fullAudit + ")");
        jdbc.update("INSERT INTO project_warehouse(id,code,name,status,tenant_id) VALUES(11,'WA','同名仓',0,1),(12,'WB','同名仓',0,1),(21,'WA','同名仓',0,2)");
        jdbc.execute("CREATE TABLE project_stock_batch(id BIGINT PRIMARY KEY,source_type VARCHAR(64),source_id BIGINT,source_document_id BIGINT,purchase_plan_item_id BIGINT,stock_ledger_id BIGINT,warehouse_id BIGINT,warehouse_code VARCHAR(64),warehouse_name VARCHAR(200),material_id BIGINT,material_code VARCHAR(64),material_name VARCHAR(200),spec_model VARCHAR(200),unit VARCHAR(32),inbound_time TIMESTAMP,inbound_qty DECIMAL(18,4),remaining_qty DECIMAL(18,4),original_unit_price DECIMAL(24,8),effective_unit_price DECIMAL(24,8),price_version INT" + fullAudit + ",UNIQUE(tenant_id,source_type,source_id),UNIQUE(tenant_id,stock_ledger_id))");
        jdbc.execute("CREATE TABLE project_stock_batch_consumption(id BIGINT PRIMARY KEY,batch_id BIGINT,stock_ledger_id BIGINT,biz_type VARCHAR(64),biz_id BIGINT,biz_item_id BIGINT,qty DECIMAL(18,4),unit_price DECIMAL(24,8),amount DECIMAL(42,12),price_version INT" + createAudit + ",UNIQUE(tenant_id,stock_ledger_id,batch_id))");
        jdbc.execute("CREATE TABLE project_stock_batch_price_revision(id BIGINT PRIMARY KEY,batch_id BIGINT,version INT,cost_adjustment_id BIGINT,before_unit_price DECIMAL(24,8),after_unit_price DECIMAL(24,8),reason VARCHAR(500)" + createAudit + ",UNIQUE(tenant_id,batch_id,version),UNIQUE(tenant_id,batch_id,cost_adjustment_id))");
        jdbc.execute("CREATE TABLE project_stock_ledger(id BIGINT PRIMARY KEY,material_id BIGINT,project_id BIGINT,biz_type VARCHAR(64),biz_no VARCHAR(64),biz_id BIGINT,biz_item_id BIGINT,direction VARCHAR(16),warehouse_code VARCHAR(64),warehouse_name VARCHAR(200),change_qty DECIMAL(18,4),before_qty DECIMAL(18,4),after_qty DECIMAL(18,4),before_available_qty DECIMAL(18,4),after_available_qty DECIMAL(18,4),quantity_scope VARCHAR(20),total_before_qty DECIMAL(18,4),total_after_qty DECIMAL(18,4),total_before_available_qty DECIMAL(18,4),total_after_available_qty DECIMAL(18,4),scope_changes VARCHAR(2000),unit_price DECIMAL(18,2),amount DECIMAL(18,2),idempotency_key VARCHAR(200),reverse_flag BIT,reverse_source_id BIGINT" + createAudit + ")");
        jdbc.execute("ALTER TABLE project_stock_ledger ALTER COLUMN unit_price DECIMAL(24,8)");
        jdbc.execute("ALTER TABLE project_stock_ledger ALTER COLUMN amount DECIMAL(42,12)");
        jdbc.execute("ALTER TABLE project_stock_ledger ADD tax_rate DECIMAL(11,8)");
        jdbc.execute("ALTER TABLE project_stock_ledger ADD net_unit_price DECIMAL(24,8)");
        jdbc.execute("ALTER TABLE project_stock_ledger ADD net_amount DECIMAL(42,12)");
        jdbc.execute("CREATE TABLE project_material(id BIGINT PRIMARY KEY,material_code VARCHAR(64),material_name VARCHAR(200),spec_model VARCHAR(200),unit VARCHAR(32)"+fullAudit+")");
        jdbc.execute("CREATE TABLE project_stock_balance(id BIGINT PRIMARY KEY,material_id BIGINT,project_id BIGINT,warehouse_code VARCHAR(64),current_qty DECIMAL(18,4),available_qty DECIMAL(18,4)"+fullAudit+")");
        jdbc.execute("CREATE TABLE project_base(id BIGINT PRIMARY KEY,owner_user_id BIGINT,owner_dept_id BIGINT,tenant_id BIGINT,deleted BIT DEFAULT 0)");
        jdbc.execute("CREATE TABLE project_operation_log(id BIGINT PRIMARY KEY,object_code VARCHAR(64),biz_id BIGINT,project_id BIGINT,action_type VARCHAR(64),operator_user_id BIGINT,operate_time TIMESTAMP,after_snapshot VARCHAR(2000)"+fullAudit+")");
        for(String table:Arrays.asList("project_purchase_inbound","project_product_inbound"))
            jdbc.execute("CREATE TABLE "+table+"(id BIGINT PRIMARY KEY,inbound_no VARCHAR(64),inbound_date DATE,confirm_user_id BIGINT,confirm_time TIMESTAMP,project_id BIGINT"+fullAudit+")");
        jdbc.execute("CREATE TABLE project_product_outbound(id BIGINT PRIMARY KEY,status VARCHAR(32) DEFAULT 'confirmed',outbound_no VARCHAR(64),outbound_date DATE,confirm_user_id BIGINT,confirm_time TIMESTAMP,project_id BIGINT"+fullAudit+")");
        jdbc.execute("CREATE TABLE project_material_requisition(id BIGINT PRIMARY KEY,requisition_no VARCHAR(64),project_id BIGINT,applicant_user_id BIGINT,applicant_dept_id BIGINT"+fullAudit+")");
        jdbc.update("INSERT INTO project_base(id,owner_user_id,owner_dept_id,tenant_id) VALUES(99,999,999,1)");
        jdbc.update("INSERT INTO project_material(id,material_code,material_name,unit,tenant_id) VALUES(71,'M71','轴承','件',1),(72,'M72','另一物料','件',1),(271,'M71','别租户','件',2)");
        jdbc.update("INSERT INTO project_stock_balance(id,material_id,project_id,warehouse_code,current_qty,available_qty,tenant_id) VALUES(1,71,0,'WA',99,88,1)");
        MybatisConfiguration config=new MybatisConfiguration();config.setMapUnderscoreToCamelCase(true);
        GlobalConfig global=new GlobalConfig();global.setDbConfig(new GlobalConfig.DbConfig());GlobalConfigUtils.setGlobalConfig(config,global);
        for(String name:Arrays.asList("material.ProjectStockBatchMapper","material.ProjectStockBatchConsumptionMapper","material.ProjectStockBatchPriceRevisionMapper","material.ProjectStockLedgerMapper","warehouse.ProjectWarehouseMapper","material.ProjectStockBatchFactsMapper"))
            config.addMapper(Class.forName(ROOT+"dal.mysql."+name));
        MybatisPlusInterceptor plugins=new MybatisPlusInterceptor();
        plugins.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));
        PermissionCommonApi permission=mock(PermissionCommonApi.class);
        when(permission.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(true).setDeptIds(Collections.singleton(7L)));
        ProjectDataPermissionConfiguration permissionConfig=new ProjectDataPermissionConfiguration();
        DeptDataPermissionRule department=new DeptDataPermissionRule(permission);permissionConfig.projectDeptDataPermissionRuleCustomizer().customize(department);
        new YudaoDataPermissionAutoConfiguration().dataPermissionRuleHandler(plugins,new DataPermissionRuleFactoryImpl(Arrays.asList(permissionConfig.projectResourceDataPermissionRule(permission),department)));
        MybatisSqlSessionFactoryBean factory=new MybatisSqlSessionFactoryBean();factory.setDataSource(ds);factory.setConfiguration(config);factory.setGlobalConfig(global);factory.setPlugins(plugins);
        session=new SqlSessionTemplate(factory.getObject());
        Object trace=Class.forName(ROOT+"service.material.ProjectStockBatchTraceService").newInstance();
        set(trace,"batchMapper",mapper("material.ProjectStockBatchMapper"));set(trace,"consumptionMapper",mapper("material.ProjectStockBatchConsumptionMapper"));set(trace,"priceRevisionMapper",mapper("material.ProjectStockBatchPriceRevisionMapper"));
        set(trace,"factsMapper",mapper("material.ProjectStockBatchFactsMapper"));set(trace,"warehouseMapper",mapper("warehouse.ProjectWarehouseMapper"));
        service=assertDoesNotThrow(()->Class.forName(ROOT+"service.warehouse.ProjectWarehouseBatchQueryService").newInstance(),"缺少仓库批次详情查询");
        users=mock(AdminUserApi.class);
        when(users.getUserList(anyCollection())).thenAnswer(invocation->{List<AdminUserRespDTO> result=new ArrayList<>();for(Object id:(Collection<?>)invocation.getArgument(0)){result.add(new AdminUserRespDTO().setId((Long)id).setNickname("人员"+id));}return result;});
        set(service,"factsMapper",mapper("material.ProjectStockBatchFactsMapper"));set(service,"traceService",trace);set(service,"userApi",users);
        set(service,"warehouseMapper",mapper("warehouse.ProjectWarehouseMapper"));
        if(org.springframework.util.ReflectionUtils.findField(service.getClass(),"fifoReversalService")!=null){
            Object reversal=Class.forName(ROOT+"service.material.ProjectStockFifoReversalService").newInstance();set(reversal,"factsMapper",mapper("material.ProjectStockBatchFactsMapper"));set(service,"fifoReversalService",reversal);
        }
        batch(101,1,11,"WA",501,901,"project_purchase_inbound","20","0","1.50000000");
        batch(102,1,11,"WA",502,902,"project_purchase_inbound","30","20","3.00000000");
        ledger(801,1,"WA","out","material_requisition",701,711,"-30");
        consumption(201,101,801,"material_requisition",701,711,"20","1.5");
        consumption(202,102,801,"material_requisition",701,711,"10","3");
        jdbc.update("INSERT INTO project_material_requisition(id,requisition_no,project_id,applicant_user_id,applicant_dept_id,tenant_id) VALUES(701,'LL-701',99,888,999,1)");
    }
    @AfterEach void cleanup(){TenantContextHolder.clear();SecurityContextHolder.clearContext();if(jdbc!=null)jdbc.execute("DROP ALL OBJECTS");}
    void login(long tenant){TenantContextHolder.setTenantId(tenant);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(30L).setUserType(UserTypeEnum.ADMIN.getValue()).setTenantId(tenant).setVisitTenantId(tenant),null,Collections.emptyList()));}
    Object mapper(String name)throws Exception{return session.getMapper(Class.forName(ROOT+"dal.mysql."+name));}
    void set(Object target,String field,Object value){ReflectionTestUtils.setField(target,field,value);}
    Object get(Object target,String field){return new BeanWrapperImpl(target).getPropertyValue(field);}
    Object call(String method,Object...args)throws Exception{try{return service.getClass().getMethod(method,Arrays.stream(args).map(Object::getClass).toArray(Class<?>[]::new)).invoke(service,args);}catch(InvocationTargetException e){if(e.getCause() instanceof Exception)throw (Exception)e.getCause();throw e;}}
    Object page(String warehouse,String material,int number,int size)throws Exception{Object req=Class.forName(ROOT+"controller.admin.warehouse.vo.ProjectWarehouseBatchPageReqVO").newInstance();BeanWrapperImpl w=new BeanWrapperImpl(req);w.setPropertyValue("warehouseId",warehouse);w.setPropertyValue("materialId",material);w.setPropertyValue("pageNo",number);w.setPropertyValue("pageSize",size);return call("getBatchPage",req);}
    Object detail(String id)throws Exception{return call("getBatchDetail","11",id);}
    List<?> rows(Object response,String field){return (List<?>)get(response,field);}
    void decimal(String expected,Object actual){assertTrue(actual instanceof String,"精确小数必须为字符串");assertEquals(0,new BigDecimal(expected).compareTo(new BigDecimal((String)actual)));}
    void ledger(long id,long tenant,String warehouse,String direction,String type,long biz,long item,String qty){jdbc.update("INSERT INTO project_stock_ledger(id,tenant_id,warehouse_code,material_id,project_id,direction,biz_type,biz_id,biz_item_id,change_qty,reverse_flag,creator,create_time) VALUES(?,?,?,71,99,?,?,?,?,?,0,'30','2026-10-02 12:34:56')",id,tenant,warehouse,direction,type,biz,item,qty);}
    void batch(long id,long tenant,long warehouse,String code,long source,long ledger,String type,String qty,String remaining,String price){
        long doc=type.equals("stock_initialization")?source:source+1000;
        jdbc.update("INSERT INTO project_stock_batch(id,tenant_id,source_type,source_id,source_document_id,stock_ledger_id,warehouse_id,warehouse_code,warehouse_name,material_id,material_code,material_name,unit,inbound_time,inbound_qty,remaining_qty,original_unit_price,effective_unit_price,price_version) VALUES(?,?,?,?,?,?,?,?,?,71,'M71','轴承','件','2026-10-01 10:11:12',?,?,?,?,0)",id,tenant,type,source,doc,ledger,warehouse,code,"同名仓",new BigDecimal(qty),new BigDecimal(remaining),new BigDecimal(price),new BigDecimal(price));
        ledger(ledger,tenant,code,"in",type.equals("stock_initialization")?"STOCK_INITIALIZATION":type,doc,source,qty);
        if(!type.equals("stock_initialization")){String table=type.equals("project_purchase_inbound")?"project_purchase_inbound":"project_product_inbound";jdbc.update("INSERT INTO "+table+"(id,inbound_no,inbound_date,confirm_user_id,confirm_time,project_id,tenant_id) VALUES(?,'RK-001','2026-09-30',40,'2026-10-01 10:11:12',99,?)",doc,tenant);}
        else {String json="{\"warehouseId\":\""+warehouse+"\",\"warehouseCode\":\""+code+"\",\"materialId\":\"71\",\"quantity\":\""+qty+"\",\"unitPrice\":\""+price+"\"}";jdbc.update("INSERT INTO project_operation_log(id,object_code,biz_id,action_type,operator_user_id,operate_time,after_snapshot,tenant_id) VALUES(?,'project_stock_initialization',71,'stock_initialization_confirm',30,'2026-10-01 10:11:12',?,?)",source,json,tenant);}
    }
    void consumption(long id,long batch,long ledger,String type,long biz,long item,String qty,String price){jdbc.update("INSERT INTO project_stock_batch_consumption(id,batch_id,stock_ledger_id,biz_type,biz_id,biz_item_id,qty,unit_price,amount,price_version,tenant_id,creator,create_time) VALUES(?,?,?,?,?,?,?,?,?,0,1,'30','2026-10-02 12:34:56')",id,batch,ledger,type,biz,item,new BigDecimal(qty),new BigDecimal(price),new BigDecimal(qty).multiply(new BigDecimal(price)));}
}
