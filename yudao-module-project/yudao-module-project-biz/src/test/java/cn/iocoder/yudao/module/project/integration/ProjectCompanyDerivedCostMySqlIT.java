package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRuleFactoryImpl;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRule;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.project.controller.admin.companycost.vo.*;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.*;
import cn.iocoder.yudao.module.project.dal.mysql.companycost.ProjectCompanyCostMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.finance.*;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.service.companycost.*;
import cn.iocoder.yudao.module.project.service.finance.*;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.*;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.*;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.*;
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
import java.lang.reflect.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.sql.Connection;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 仅精确048专库；真实Mapper/租户/数据权限/事务/查询，人员目录使用明确替身。 */
class ProjectCompanyDerivedCostMySqlIT {
    static final String DB="ph2_048_company_cost";
    static final long REQ=9007199254740993L;
    static final String[] TABLES={"project_company_cost","project_material_requisition","project_monthly_expense_group","project_monthly_expense","project_monthly_expense_allocation","project_operation_log"};
    JdbcTemplate jdbc;DataSourceTransactionManager tx;SqlSessionTemplate sessions;ProjectCompanyCostServiceImpl company;ProjectMonthlyExpenseQueryService monthly;final Trace trace=new Trace();
    @BeforeEach void setup()throws Exception{
        DriverManagerDataSource ds=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13353/"+DB+"?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai","root","");jdbc=new JdbcTemplate(ds);assertEquals(DB,jdbc.queryForObject("SELECT DATABASE()",String.class));
        for(String table:TABLES)jdbc.execute("DROP TABLE IF EXISTS "+table);
        for(String table:TABLES){String file=table.equals("project_company_cost")?"db/project_phase2_company_cost_migration_20260924.sql":table.equals("project_monthly_expense_allocation")?"db/project_monthly_expense_allocation_migration_20261021.sql":table.startsWith("project_monthly_expense")?"db/project_monthly_expense_migration_20261021.sql":"db/schema.sql";String schema=new String(Files.readAllBytes(Paths.get(file)),StandardCharsets.UTF_8);Matcher ddl=Pattern.compile("(?s)CREATE TABLE(?: IF NOT EXISTS)? `?"+table+"`? \\(.*?;").matcher(schema);assertTrue(ddl.find(),table);jdbc.execute(ddl.group());}
        login(1);com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler.setObjectMapper(new ObjectMapper().registerModule(new JavaTimeModule()));
        MybatisConfiguration config=new MybatisConfiguration();config.setMapUnderscoreToCamelCase(true);GlobalConfig global=new GlobalConfig();global.setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO));global.setMetaObjectHandler(new cn.iocoder.yudao.framework.mybatis.core.handler.DefaultDBFieldHandler());com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils.setGlobalConfig(config,global);
        for(Class<?> mapper:Arrays.asList(ProjectCompanyCostMapper.class,ProjectMaterialRequisitionMapper.class,ProjectMonthlyExpenseGroupMapper.class,ProjectMonthlyExpenseMapper.class,ProjectMonthlyExpenseAllocationMapper.class,ProjectOperationLogMapper.class))config.addMapper(mapper);
        MybatisPlusInterceptor plugins=new MybatisPlusInterceptor();plugins.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));plugins.addInnerInterceptor(new PaginationInnerInterceptor(com.baomidou.mybatisplus.annotation.DbType.MYSQL));
        PermissionCommonApi permissions=mock(PermissionCommonApi.class);when(permissions.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(false).setDeptIds(Collections.singleton(999L)));ProjectDataPermissionConfiguration pc=new ProjectDataPermissionConfiguration();DeptDataPermissionRule departments=new DeptDataPermissionRule(permissions);pc.projectDeptDataPermissionRuleCustomizer().customize(departments);new YudaoDataPermissionAutoConfiguration().dataPermissionRuleHandler(plugins,new DataPermissionRuleFactoryImpl(Arrays.asList(pc.projectResourceDataPermissionRule(permissions),departments)));
        MybatisSqlSessionFactoryBean factory=new MybatisSqlSessionFactoryBean();factory.setDataSource(ds);factory.setConfiguration(config);factory.setGlobalConfig(global);factory.setPlugins(plugins,trace);sessions=new SqlSessionTemplate(factory.getObject());tx=new DataSourceTransactionManager(ds);
        AdminUserApi users=mock(AdminUserApi.class);when(users.getUserMap(anyCollection())).thenReturn(Collections.emptyMap());
        ProjectOperationLogServiceImpl audit=new ProjectOperationLogServiceImpl();set(audit,"projectOperationLogMapper",m(ProjectOperationLogMapper.class));
        ProjectCompanyCostServiceImpl cost=new ProjectCompanyCostServiceImpl();set(cost,"mapper",m(ProjectCompanyCostMapper.class));set(cost,"userApi",users);set(cost,"operationLogService",audit);
        ProjectCompanyCostSourceAssembler assembler=new ProjectCompanyCostSourceAssembler();set(assembler,"requisitionMapper",m(ProjectMaterialRequisitionMapper.class));set(assembler,"groupMapper",m(ProjectMonthlyExpenseGroupMapper.class));set(cost,"sourceAssembler",assembler);
        company=proxy(cost);ProjectMonthlyExpenseResultService result=new ProjectMonthlyExpenseResultService();set(result,"allocationMapper",m(ProjectMonthlyExpenseAllocationMapper.class));set(result,"userApi",users);ProjectMonthlyExpenseQueryService query=new ProjectMonthlyExpenseQueryService();set(query,"expenseMapper",m(ProjectMonthlyExpenseMapper.class));set(query,"groupMapper",m(ProjectMonthlyExpenseGroupMapper.class));set(query,"operationLogMapper",m(ProjectOperationLogMapper.class));set(query,"userApi",users);set(query,"resultService",result);monthly=proxy(query);seed();trace.sql.clear();
    }
    void seed(){
        jdbc.update("INSERT INTO project_material_requisition(id,requisition_no,applicant_user_id,applicant_dept_id,approval_status,reason,tenant_id) VALUES(?,'LL-真实长ID',7,8,'confirmed','不可泄露的原单用途',1)",REQ);
        jdbc.update("INSERT INTO project_monthly_expense_group(id,expense_month,expense_type,confirmed_total_amount,version,total_basis,project_amount,company_amount,tenant_id) VALUES(200,'2026-10','manufacturing',600,2,0,0,600,1),(300,'2026-09','social_insurance',12,1,0,0,12,1),(400,'2026-08','manufacturing',0,0,0,0,0,1)");
        jdbc.update("INSERT INTO project_monthly_expense(id,group_id,expense_month,expense_type,total_amount,status,operator_user_id,confirm_user_id,confirm_time,tenant_id) VALUES(201,200,'2026-10','manufacturing',100,'confirmed',8,8,'2026-10-01',1),(202,200,'2026-10','manufacturing',500,'confirmed',8,8,'2026-10-01',1),(200,300,'2026-09','social_insurance',12,'confirmed',8,8,'2026-09-01',1)");
        jdbc.update("INSERT INTO project_company_cost(id,occur_date,cost_type,amount,source_type,source_id,source_document_id,operator_user_id,tenant_id) VALUES(1,'2026-10-29','material',3.70,'MATERIAL_REQUISITION',?,?,8,1),(2,'2026-10-01','制造费用',600,'MONTHLY_EXPENSE',200,200,8,1),(3,'2020-01-01','手工自由类型',7.30,'MANUAL',NULL,NULL,8,1)",REQ,REQ);
        jdbc.update("INSERT INTO project_operation_log(id,object_code,biz_id,action_type,action_name,before_snapshot,after_snapshot,tenant_id) VALUES(1,'project_monthly_expense',200,'monthly_expense_update','修改月度费用','{\"monthly\":{\"companyAmount\":\"500.00\"}}','{\"monthly\":{\"companyAmount\":\"600.00\"}}',1)");
    }
    @AfterEach void clear(){TenantContextHolder.clear();SecurityContextHolder.clearContext();DataPermissionContextHolder.clear();}
    static void set(Object target,String key,Object value){ReflectionTestUtils.setField(target,key,value);}
    <T>T m(Class<T> type){return sessions.getMapper(type);}
    @SuppressWarnings("unchecked") <T>T proxy(T target){ProxyFactory p=new ProxyFactory(target);p.setProxyTargetClass(true);p.addAdvice(new TransactionInterceptor(tx,new AnnotationTransactionAttributeSource()));return(T)p.getProxy();}
    void login(long tenant){TenantContextHolder.setTenantId(tenant);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(8L).setUserType(2).setTenantId(tenant).setVisitTenantId(tenant),null,Collections.emptyList()));DataPermissionContextHolder.clear();}
    JsonNode json(Object value){return new ObjectMapper().registerModule(new JavaTimeModule()).valueToTree(value);}
    ProjectMonthlyExpenseDetailRespVO.MonthlyResult group(Long id){Method method=Arrays.stream(ProjectMonthlyExpenseQueryService.class.getMethods()).filter(m->m.getName().equals("getGroup")).findFirst().orElse(null);assertNotNull(method,"真实月费组查询能力未实现");try{return (ProjectMonthlyExpenseDetailRespVO.MonthlyResult)method.invoke(monthly,id);}catch(InvocationTargetException e){throw(RuntimeException)e.getCause();}catch(ReflectiveOperationException e){throw new AssertionError(e);}}
    Map<String,Object> snapshot(){Map<String,Object> result=new LinkedHashMap<>();for(String table:TABLES)result.put(table,jdbc.queryForList("SELECT * FROM "+table+" ORDER BY id"));return result;}
    @Test void sourcesAreRealMinimalReferencesAndReadsDoNotWrite(){Map<String,Object> before=snapshot();JsonNode material=json(company.get(1L));assertEquals("LL-真实长ID",material.path("sourceDocumentNo").textValue());assertEquals("3.70",material.path("amount").textValue());assertTrue(material.path("sourceExpenseMonth").isNull());assertFalse(material.toString().contains("不可泄露"));JsonNode month=json(company.get(2L));assertEquals("2026-10",month.path("sourceExpenseMonth").textValue());assertEquals("manufacturing",month.path("sourceExpenseType").textValue());assertTrue(month.path("sourceDocumentNo").isNull());assertEquals(before,snapshot());assertNull(m(ProjectMaterialRequisitionMapper.class).selectById(REQ),"metadata不扩大原领料Dept查询范围");}
    @Test void pageBatchesEachSourceTypeInsteadOfPerRow(){for(int i=10;i<30;i++)jdbc.update("INSERT INTO project_company_cost(id,occur_date,cost_type,amount,source_type,source_id,source_document_id,operator_user_id,tenant_id) VALUES(?,'2026-10-29','material',1,'MATERIAL_REQUISITION',?,?,8,1)",i,REQ,REQ);ProjectCompanyCostPageReqVO req=new ProjectCompanyCostPageReqVO();req.setPageSize(100);assertEquals(23L,company.page(req).getTotal());assertEquals(1,trace.count("project_material_requisition"));assertEquals(1,trace.count("project_monthly_expense_group"));}
    @Test void monthlyGroupDoesNotTreatGroupIdAsOneOfItsRecords(){Map<String,Object> before=snapshot();ProjectMonthlyExpenseDetailRespVO.MonthlyResult value=group(200L);assertEquals("200",value.getGroupId());assertEquals("600.00",value.getConfirmedTotalAmount());assertEquals("600.00",value.getCompanyAmount());assertEquals("2026-10",value.getExpenseMonth());assertEquals("300",monthly.get(200L).getRecord().getGroupId());assertEquals("12.00",monthly.get(200L).getMonthly().getCompanyAmount());assertEquals(before,snapshot());}
    @Test void existingHistoryAndZeroTransferStayVisible(){jdbc.update("UPDATE project_company_cost SET amount=0 WHERE id=2");assertEquals("0.00",json(company.get(2L)).path("amount").textValue());assertEquals("2026-10",json(company.get(2L)).path("sourceExpenseMonth").textValue());assertEquals(3L,company.summary(new ProjectCompanyCostPageReqVO()).getTotalCount());assertEquals("500.00",((Map<?,?>)monthly.history(200L,new PageParam()).getList().get(0).getBeforeSnapshot().get("monthly")).get("companyAmount"));}
    @Test void tenantAndInvalidGroupFailuresAreExplicit(){login(2);assertThrows(ServiceException.class,()->company.get(1L));assertThrows(ServiceException.class,()->group(200L));login(1);assertThrows(ServiceException.class,()->group(0L));assertThrows(ServiceException.class,()->group(999L));assertTrue(assertThrows(ServiceException.class,()->group(400L)).getMessage().contains("尚无已确认"));}
    @Test void missingCrossTenantAndMismatchedSourcesFail(){jdbc.update("UPDATE project_material_requisition SET tenant_id=2 WHERE id=?",REQ);assertThrows(ServiceException.class,()->company.get(1L));jdbc.update("UPDATE project_material_requisition SET tenant_id=1,project_id=100 WHERE id=?",REQ);assertTrue(assertThrows(ServiceException.class,()->company.get(1L)).getMessage().startsWith("公司成本来源查询失败"));assertNull(m(ProjectMaterialRequisitionMapper.class).selectById(REQ),"metadata异常后仍恢复原Dept限制");jdbc.update("UPDATE project_material_requisition SET project_id=NULL WHERE id=?",REQ);jdbc.update("UPDATE project_company_cost SET source_id=999 WHERE id=1");assertThrows(ServiceException.class,()->company.get(1L));jdbc.update("UPDATE project_monthly_expense_group SET deleted=1 WHERE id=200");assertThrows(ServiceException.class,()->company.get(2L));}
    @Test void unknownSourceFailsAndManualStaysImmutable(){JsonNode manual=json(company.get(3L));assertTrue(manual.has("sourceDocumentNo"));assertTrue(manual.path("sourceDocumentNo").isNull());assertTrue(manual.path("sourceExpenseMonth").isNull());assertEquals("手工自由类型",manual.path("costType").textValue());jdbc.update("UPDATE project_company_cost SET source_type='UNKNOWN' WHERE id=3");assertThrows(ServiceException.class,()->company.get(3L));}
    @Test void longGroupIdRemainsExactString(){long id=9007199254740995L;jdbc.update("UPDATE project_monthly_expense_group SET id=? WHERE id=200",id);jdbc.update("UPDATE project_company_cost SET source_id=?,source_document_id=? WHERE id=2",id,id);assertEquals("2026-10",json(company.get(2L)).path("sourceExpenseMonth").textValue());assertEquals(Long.toString(id),group(id).getGroupId());}
    @Test void manualCreateAndRetryStillUseOriginalWriteContract(){ProjectCompanyCostCreateReqVO req=new ProjectCompanyCostCreateReqVO();req.setRequestId("048-manual");req.setOccurDate(java.time.LocalDate.of(2020,1,1));req.setCostType("自填类型");req.setAmount(new BigDecimal("8.30"));Long id=company.create(req,8L,null);assertEquals(id,company.create(req,8L,null));assertEquals("MANUAL",company.get(id).getSourceType());req.setAmount(new BigDecimal("9.30"));assertThrows(ServiceException.class,()->company.create(req,8L,null));}
    @Intercepts(@Signature(type=StatementHandler.class,method="prepare",args={Connection.class,Integer.class})) static class Trace implements Interceptor{final List<String> sql=new ArrayList<>();public Object intercept(Invocation i)throws Throwable{sql.add(((StatementHandler)i.getTarget()).getBoundSql().getSql().toLowerCase(Locale.ROOT));return i.proceed();}long count(String table){return sql.stream().filter(s->s.contains("from "+table)).count();}}
}