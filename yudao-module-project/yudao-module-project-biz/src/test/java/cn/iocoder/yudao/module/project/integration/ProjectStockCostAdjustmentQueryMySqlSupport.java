package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRuleFactoryImpl;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRule;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.project.dal.mysql.stockcost.*;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.cost.*;
import cn.iocoder.yudao.module.project.dal.mysql.companycost.ProjectCompanyCostMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.receipt.ProjectReceiptRecordMapper;
import cn.iocoder.yudao.module.project.service.stockcost.*;
import cn.iocoder.yudao.module.project.service.cost.*;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsServiceImpl;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.material.*;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseServiceImpl;
import cn.iocoder.yudao.module.project.service.companycost.ProjectMaterialRequisitionCompanyCostService;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.*;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.plugin.*;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import java.sql.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentPostingDTO.*;

/** B2专库；复用冻结A2真实装配，仅当前子类setup可创建B2库内表。 */
abstract class ProjectStockCostAdjustmentQueryMySqlSupport extends ProjectStockCostAdjustmentPostingMySqlSupport {
    static final String DATABASE="ph2_034_stock_cost_b2";
    ProjectStockCostAdjustmentQueryService query;
    PermissionApi permissions;
    @BeforeEach void setup() throws Exception {
        // 复用A1只读容器身份核验，绝不调用其A1数据库setup/migration。
        ProjectStockCostAdjustmentMySqlSupport.verifyIdentity();
        DriverManagerDataSource ds=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13352/"+DATABASE+"?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai&sessionVariables=innodb_lock_wait_timeout=5","root","");
        jdbc=new JdbcTemplate(ds);assertEquals(DATABASE,jdbc.queryForObject("SELECT DATABASE()",String.class));
        for(String table:TABLES)jdbc.execute("DROP TABLE IF EXISTS "+table);
        String schema=read("db/schema.sql"),company=read("db/project_phase2_company_cost_migration_20260924.sql"),warehouse=read("db/project_phase2_warehouse_migration_20261022.sql"),revision=read("db/project_phase2_cost_foundation_migration_20260922.sql");
        for(String table:TABLES){String text=table.equals("project_company_cost")?company:table.equals("project_warehouse")?warehouse:table.equals("project_cost_revision")?revision:schema;
            Matcher ddl=Pattern.compile("(?s)CREATE TABLE(?: IF NOT EXISTS)? `?"+table+"`? \\(.*?;").matcher(text);assertTrue(ddl.find(),"真实DDL缺失 "+table);jdbc.execute(ddl.group());}
        // 当前既有迁移的增量字段，均仅作用于本次新隔离库。
        jdbc.execute("ALTER TABLE project_base ADD COLUMN customer_id BIGINT NULL");
        jdbc.execute("ALTER TABLE project_cost_revision ADD COLUMN before_occur_date DATE NULL, ADD COLUMN after_occur_date DATE NULL");
        if(jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_cost_ledger' AND column_name='source_document_id'",Integer.class)==0)jdbc.execute("ALTER TABLE project_cost_ledger ADD COLUMN source_document_id BIGINT NULL, ADD COLUMN person_id BIGINT NULL");
        login(1);ObjectMapper json=new ObjectMapper().registerModule(new JavaTimeModule());com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler.setObjectMapper(json);
        MybatisConfiguration config=new MybatisConfiguration();config.setMapUnderscoreToCamelCase(true);
        GlobalConfig global=new GlobalConfig();global.setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO));global.setMetaObjectHandler(new cn.iocoder.yudao.framework.mybatis.core.handler.DefaultDBFieldHandler());com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils.setGlobalConfig(config,global);
        for(Class<?> m:Arrays.asList(ProjectStockCostAdjustmentQueryMapper.class,ProjectStockCostAdjustmentPostingMapper.class,ProjectStockCostAdjustmentMapper.class,ProjectStockCostVoucherMapper.class,ProjectStockCostImpactMapper.class,
                ProjectStockBatchPriceRevisionMapper.class,ProjectStockFifoMapper.class,ProjectCostLedgerMapper.class,ProjectCostRevisionMapper.class,ProjectCompanyCostMapper.class,ProjectBaseMapper.class,ProjectOperationLogMapper.class,ProjectReceiptRecordMapper.class,ProjectMaterialRequisitionMapper.class,
                ProjectMaterialRequisitionItemMapper.class,ProjectWarehouseMapper.class,ProjectMaterialMapper.class,ProjectStockBalanceMapper.class,ProjectStockLedgerMapper.class,ProjectStockBatchConsumptionMapper.class))config.addMapper(m);
        MybatisPlusInterceptor plugin=new MybatisPlusInterceptor();plugin.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));
        PermissionCommonApi deptPermissions=mock(PermissionCommonApi.class);when(deptPermissions.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(false).setDeptIds(Collections.singleton(999L)));
        ProjectDataPermissionConfiguration permissionConfig=new ProjectDataPermissionConfiguration();DeptDataPermissionRule departments=new DeptDataPermissionRule(deptPermissions);permissionConfig.projectDeptDataPermissionRuleCustomizer().customize(departments);
        new YudaoDataPermissionAutoConfiguration().dataPermissionRuleHandler(plugin,new DataPermissionRuleFactoryImpl(Arrays.asList(permissionConfig.projectResourceDataPermissionRule(deptPermissions),departments)));
        MybatisSqlSessionFactoryBean factory=new MybatisSqlSessionFactoryBean();factory.setDataSource(ds);factory.setConfiguration(config);factory.setGlobalConfig(global);factory.setPlugins(plugin,trace);session=new SqlSessionTemplate(factory.getObject());tx=new DataSourceTransactionManager(ds);
        ProjectStatsServiceImpl stats=new ProjectStatsServiceImpl();set(stats,"projectBaseMapper",m(ProjectBaseMapper.class));set(stats,"projectCostLedgerMapper",m(ProjectCostLedgerMapper.class));set(stats,"projectReceiptRecordMapper",m(ProjectReceiptRecordMapper.class));
        ProjectCostRevisionServiceImpl revisionService=new ProjectCostRevisionServiceImpl();set(revisionService,"ledgerMapper",m(ProjectCostLedgerMapper.class));set(revisionService,"revisionMapper",m(ProjectCostRevisionMapper.class));set(revisionService,"projectMapper",m(ProjectBaseMapper.class));set(revisionService,"projectStatsService",proxy(stats));
        revisions=proxy(revisionService);
        ProjectMaterialRequisitionCostRevisionService costs=new ProjectMaterialRequisitionCostRevisionService();set(costs,"ledgerMapper",m(ProjectCostLedgerMapper.class));set(costs,"revisionMapper",m(ProjectCostRevisionMapper.class));set(costs,"companyMapper",m(ProjectCompanyCostMapper.class));set(costs,"revisionService",revisions);
        ProjectStockCostAdjustmentFacts facts=new ProjectStockCostAdjustmentFacts();set(facts,"mapper",m(ProjectStockCostAdjustmentPostingMapper.class));set(facts,"fifoMapper",m(ProjectStockFifoMapper.class));
        ProjectOperationLogServiceImpl logs=new ProjectOperationLogServiceImpl();set(logs,"projectOperationLogMapper",m(ProjectOperationLogMapper.class));
        ProjectStockCostAdjustmentPostingService target=new ProjectStockCostAdjustmentPostingService();set(target,"postingMapper",m(ProjectStockCostAdjustmentPostingMapper.class));set(target,"adjustmentMapper",m(ProjectStockCostAdjustmentMapper.class));set(target,"voucherMapper",m(ProjectStockCostVoucherMapper.class));set(target,"impactMapper",m(ProjectStockCostImpactMapper.class));set(target,"priceRevisionMapper",m(ProjectStockBatchPriceRevisionMapper.class));set(target,"facts",facts);set(target,"costs",proxy(costs));set(target,"operationLogs",logs);core=proxy(target);
        executor=new ProjectStockCostAdjustmentPostingExecutor();set(executor,"transactionManager",tx);set(executor,"postingService",core);
        ProjectWarehouseServiceImpl warehouses=new ProjectWarehouseServiceImpl();set(warehouses,"warehouseMapper",m(ProjectWarehouseMapper.class));
        ProjectUnifiedStockService unified=new ProjectUnifiedStockService();set(unified,"warehouseService",warehouses);set(unified,"materialMapper",m(ProjectMaterialMapper.class));set(unified,"balanceMapper",m(ProjectStockBalanceMapper.class));
        ProjectStockBalanceServiceImpl balances=new ProjectStockBalanceServiceImpl();set(balances,"warehouseService",warehouses);set(balances,"unifiedStockService",proxy(unified));set(balances,"projectStockBalanceMapper",m(ProjectStockBalanceMapper.class));set(balances,"projectStockLedgerMapper",m(ProjectStockLedgerMapper.class));
        // 唯一外部事件消费者替身；真实余额、流水、耗用及事务均不替换。
        set(balances,"applicationEventPublisher",mock(org.springframework.context.ApplicationEventPublisher.class));
        ProjectStockFifoService fifo=new ProjectStockFifoService();set(fifo,"warehouseService",warehouses);set(fifo,"unifiedStockService",proxy(unified));set(fifo,"stockBalanceService",proxy(balances));set(fifo,"fifoMapper",m(ProjectStockFifoMapper.class));set(fifo,"consumptionMapper",m(ProjectStockBatchConsumptionMapper.class));
        ProjectMaterialRequisitionCompanyCostService companyCosts=new ProjectMaterialRequisitionCompanyCostService();set(companyCosts,"companyCostMapper",m(ProjectCompanyCostMapper.class));
        ProjectMaterialRequisitionPostingService posting=new ProjectMaterialRequisitionPostingService();set(posting,"requisitionMapper",m(ProjectMaterialRequisitionMapper.class));set(posting,"projectMapper",m(ProjectBaseMapper.class));set(posting,"fifoService",proxy(fifo));set(posting,"companyCostService",proxy(companyCosts));set(posting,"statsService",proxy(stats));requisitionPosting=proxy(posting);
        seed(0,true);
        permissions=mock(PermissionApi.class);when(permissions.hasAnyPermissions(anyLong(),anyString())).thenReturn(true);
        AdminUserApi users=mock(AdminUserApi.class);when(users.getUser(anyLong())).thenAnswer(call->new AdminUserRespDTO().setId(call.getArgument(0)).setNickname("实际操作人"));
        ProjectStockCostAdjustmentQueryService value=new ProjectStockCostAdjustmentQueryService();set(value,"mapper",m(ProjectStockCostAdjustmentQueryMapper.class));set(value,"permissionApi",permissions);set(value,"adminUserApi",users);query=proxy(value);
    }
}
