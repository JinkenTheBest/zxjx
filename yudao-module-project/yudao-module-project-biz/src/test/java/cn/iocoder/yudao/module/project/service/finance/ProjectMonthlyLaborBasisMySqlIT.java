package cn.iocoder.yudao.module.project.service.finance;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.datapermission.config.*;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.*;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.cost.*;
import cn.iocoder.yudao.module.project.service.labor.ProjectReworkLaborService;
import cn.iocoder.yudao.module.project.service.material.ProjectFulfillmentProgressService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsServiceImpl;
import cn.iocoder.yudao.module.project.service.quality.*;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.*;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.sql.Date;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** PH2-043：真实MySQL、Mapper、来源服务/成本/修订/审计及租户+项目self/部门范围。
 * 远端权限数据/姓名、索引和履约mock；8/9/10月用隔离SQL模拟，并非真实等待跨月。
 */
@Import({org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration.class,
        cn.iocoder.yudao.framework.jackson.config.YudaoJacksonAutoConfiguration.class,
        org.springframework.boot.autoconfigure.aop.AopAutoConfiguration.class,
        ProjectMonthlyLaborBasisService.class, ProjectReworkLaborService.class, ProjectReworkServiceImpl.class,
        ProjectCostLedgerPostingServiceImpl.class, ProjectCostRevisionServiceImpl.class, ProjectCostLedgerServiceImpl.class,
        ProjectStatsServiceImpl.class, ProjectOperationLogServiceImpl.class,
        ProjectDataPermissionConfiguration.class, YudaoDataPermissionAutoConfiguration.class,
        YudaoDeptDataPermissionAutoConfiguration.class, ProjectMonthlyLaborBasisMySqlIT.Configuration.class})
@TestPropertySource(properties={
        "spring.datasource.url=jdbc:mysql://127.0.0.1:13331/ph2_043_monthly_basis?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements={"DELETE FROM project_cost_revision WHERE tenant_id IN (994301,994302)",
        "DELETE FROM project_rework_labor WHERE tenant_id IN (994301,994302)",
        "DELETE FROM project_repair_labor WHERE tenant_id IN (994301,994302)",
        "DELETE FROM project_process_labor WHERE tenant_id IN (994301,994302)",
        "DELETE FROM project_operation_log WHERE tenant_id IN (994301,994302)",
        "DELETE FROM project_cost_ledger WHERE tenant_id IN (994301,994302)",
        "DELETE FROM project_rework_record WHERE tenant_id IN (994301,994302)",
        "DELETE FROM project_base WHERE tenant_id IN (994301,994302)"}, executionPhase=Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectMonthlyLaborBasisMySqlIT extends BaseDbUnitTest {
    private static final long TENANT=994301L, PROJECT=99430101L, REWORK=99430102L, USER=4309L, DEPT=431L;
    @Resource private ProjectMonthlyLaborBasisService service;
    @Resource private ProjectReworkLaborService labor;
    @Resource private ProjectReworkService reworks;
    @Resource private javax.sql.DataSource dataSource;
    @Resource private com.fasterxml.jackson.databind.ObjectMapper objectMapper;
    @Resource private ProjectCostLedgerMapper ledgers;
    @MockBean private ProjectMonthlyExpenseLockService monthlyExpenseLockService;
    @MockBean private ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;
    @MockBean private PermissionCommonApi permissionApi;
    @MockBean private AdminUserApi userApi;
    @MockBean private ProjectCustomIndexService customIndex;
    @MockBean private ProjectFulfillmentProgressService fulfillment;
    private JdbcTemplate jdbc;

    @BeforeEach void setup() {
        assertEquals("ph2-043-monthly-basis-mysql",System.getenv("PH2_043_CONTAINER"));
        jdbc=new JdbcTemplate(dataSource);
        assertEquals("ph2_043_monthly_basis",jdbc.queryForObject("SELECT DATABASE()",String.class));
        com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler.setObjectMapper(objectMapper);
        when(permissionApi.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(true));
        lenient().when(userApi.getUserMap(anyCollection())).thenReturn(Collections.emptyMap());
        context(TENANT,USER);
        project(PROJECT,"PH2-043-A",USER,DEPT,TENANT);
        jdbc.update("INSERT INTO project_rework_record(id,project_id,rework_no,round_no,status,cost_amount,start_time,tenant_id) VALUES(?,?,?,1,'rectifying',0,NOW(),?)",REWORK,PROJECT,"RW-PH2-043",TENANT);
    }
    @AfterEach void clear() { TenantContextHolder.clear(); SecurityContextHolder.clearContext(); }

    @Test void historicalManufacturingFixtureKeeps300Then100ThenZeroAndNeverUsesFutureFeeDate() {
        manufacturing(1,"initial","250",LocalDate.of(2026,8,31),null);
        // 开始前追加50与初始250在同一实际开始日消费；开始后的追加100发生在9月。
        manufacturing(2,"additional","50",LocalDate.of(2026,8,31),LocalDate.of(2026,12,1));
        manufacturing(3,"additional","100",LocalDate.of(2026,9,1),LocalDate.of(2026,12,31));
        List<List<Map<String,Object>>> before=state();
        basis(YearMonth.of(2026,8),PROJECT,"300");
        basis(YearMonth.of(2026,9),PROJECT,"100");
        assertTrue(service.getMonthlyLaborBasis(YearMonth.of(2026,10)).isEmpty());
        assertTrue(service.getMonthlyLaborBasis(YearMonth.of(2026,12)).isEmpty());
        basis(YearMonth.of(2026,8),PROJECT,"300");
        assertEquals(before,state(),"月度基数查询不可生成、重算或修改实际成本");
    }
    @Test void repairAndBothProjectKindsOfReworkUseSavedFeeMonthNotCreateOrFinishMonth() {
        LocalDate date=LocalDate.of(2026,9,30);
        jdbc.update("INSERT INTO project_repair_labor(id,project_id,amount,fee_date,operator_user_id,request_id,tenant_id) VALUES(10,?,50,?,?,'repair-month',?)",PROJECT,Date.valueOf(date),USER,TENANT);
        ledger(10,PROJECT,"repair_labor",10,10L,"labor","50",date,false,TENANT);
        project(PROJECT+1,"PH2-043-B",USER,DEPT,TENANT);
        jdbc.update("UPDATE project_base SET project_type='PROCESS' WHERE id=?",PROJECT+1);
        monthlyRework(11,PROJECT,REWORK,"100",date,TENANT);
        monthlyRework(12,PROJECT+1,REWORK+1,"250",date,TENANT);
        basis(YearMonth.of(2026,9),PROJECT,"150");
        basis(YearMonth.of(2026,9),PROJECT+1,"250");
        assertTrue(service.getMonthlyLaborBasis(YearMonth.of(2026,10)).isEmpty());
    }
    @Test void realMonthlyCreateRevisionAndFinishMoveOnlyOneEffectiveEntryWithoutRepeatingCost() {
        LocalDate first=LocalDate.now(),second=YearMonth.from(first).plusMonths(1).atDay(1),third=second.plusMonths(1);
        Long a=create("actual-first","100",first), b=create("actual-second","250",second);
        basis(YearMonth.from(first),PROJECT,"100"); basis(YearMonth.from(second),PROJECT,"250");
        assertMoney("350",jdbc.queryForObject("SELECT total_cost_amount FROM project_base WHERE id=?",BigDecimal.class,PROJECT));
        ProjectReworkCostRevisionReqVO request=new ProjectReworkCostRevisionReqVO();
        request.setRequestId("actual-revision");request.setReason("核对单笔金额及月份");
        request.setExpectedAmount(new BigDecimal("100"));request.setCostAmount(new BigDecimal("120"));
        request.setExpectedFeeDate(first);request.setFeeDate(third);
        labor.reviseLabor(a,USER,request);
        assertTrue(service.getMonthlyLaborBasis(YearMonth.from(first)).isEmpty());
        basis(YearMonth.from(second),PROJECT,"250");basis(YearMonth.from(third),PROJECT,"120");
        assertMoney("100",jdbc.queryForObject("SELECT amount FROM project_rework_labor WHERE id=?",BigDecimal.class,a));
        assertEquals(Date.valueOf(first),jdbc.queryForObject("SELECT fee_date FROM project_rework_labor WHERE id=?",Date.class,a));
        assertEquals(1,count("project_cost_revision"));assertEquals(2,count("project_cost_ledger"));
        reworks.finishRework(REWORK,USER,new ProjectReworkFinishReqVO());
        assertEquals(b,create("actual-second","250",second));
        basis(YearMonth.from(third),PROJECT,"120");
        assertMoney("370",jdbc.queryForObject("SELECT total_cost_amount FROM project_base WHERE id=?",BigDecimal.class,PROJECT));
        assertEquals(2,count("project_cost_ledger"));
        jdbc.update("UPDATE project_rework_record SET status='voided' WHERE id=?",REWORK);
        List<List<Map<String,Object>>> before=state();
        basis(YearMonth.from(second),PROJECT,"250");basis(YearMonth.from(third),PROJECT,"120");
        assertEquals(before,state(),"作废只读不等于授权清除既有人工费用");
    }
    @Test void validLegacySingleAndZeroUnstartedAndUnrelatedSourcesAreHandledSeparately() {
        LocalDate date=LocalDate.of(2026,8,15);
        jdbc.update("UPDATE project_rework_record SET status='pending_recheck',cost_amount=70,fee_date=? WHERE id=?",Date.valueOf(date),REWORK);
        ledger(21,PROJECT,"rework_record",REWORK,null,"labor","70",date,false,TENANT);
        manufacturing(22,"initial","0",date,null);
        jdbc.update("INSERT INTO project_process_labor(id,project_id,process_task_id,kind,action_type,amount,operator_user_id,request_id,tenant_id) VALUES(23,?,1,'additional','append',999,?,'unstarted',?)",PROJECT,USER,TENANT);
        for(String[] source:new String[][]{{"work_report","labor"},{"material_requisition","material"},{"outsourcing_reconciliation","outsourcing"},{"monthly_manufacturing_allocation","manufacturing"},{"freight_allocation","freight"}})
            ledger(30+Arrays.asList("work_report","material_requisition","outsourcing_reconciliation","monthly_manufacturing_allocation","freight_allocation").indexOf(source[0]),PROJECT,source[0],90,null,source[1],"500",date,false,TENANT);
        ledger(40,PROJECT,"repair_labor",99,99L,"labor","-10",date,true,TENANT);
        basis(YearMonth.of(2026,8),PROJECT,"70");
        assertEquals(1,service.getMonthlyLaborBasis(YearMonth.of(2026,8)).size());
        assertTrue(service.getMonthlyLaborBasis(YearMonth.of(2026,7)).isEmpty());
        assertEquals(8,count("project_cost_ledger"));
    }
    @Test void trueTenantAndProjectSelfDepartmentScopesFilterActualMapperResults() {
        LocalDate date=LocalDate.of(2026,8,1);
        monthlyRework(51,PROJECT,REWORK,"100",date,TENANT);
        project(PROJECT+1,"PH2-043-B",USER+1,DEPT+1,TENANT);
        monthlyRework(52,PROJECT+1,REWORK+1,"200",date,TENANT);
        project(PROJECT+2,"PH2-043-C",USER+1,DEPT,TENANT);
        monthlyRework(53,PROJECT+2,REWORK+2,"300",date,TENANT);
        project(PROJECT+3,"PH2-043-D",USER,DEPT,TENANT+1);
        monthlyRework(54,PROJECT+3,REWORK+3,"400",date,TENANT+1);
        assertEquals(Collections.singleton(PROJECT),ids(YearMonth.of(2026,8)));
        assertEquals(1,ledgers.selectMonthlyDirectLabor(date,date.plusMonths(1)).size());
        when(permissionApi.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(false).setDeptIds(Collections.singleton(DEPT)));
        context(TENANT,USER+10);
        assertEquals(new HashSet<>(Arrays.asList(PROJECT,PROJECT+2)),ids(YearMonth.of(2026,8)));
        assertEquals(2,ledgers.selectMonthlyDirectLabor(date,date.plusMonths(1)).size());
        when(permissionApi.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(true));
        context(TENANT+1,USER);
        assertEquals(Collections.singleton(PROJECT+3),ids(YearMonth.of(2026,8)));
        context(TENANT,USER+99);
        assertTrue(service.getMonthlyLaborBasis(YearMonth.of(2026,8)).isEmpty());
    }
    @Test void trueMapperRejectsMissingOrCrossProjectFactInsteadOfSilentSkipping() {
        LocalDate date=LocalDate.of(2026,8,1);
        monthlyRework(61,PROJECT,REWORK,"100",date,TENANT);
        jdbc.update("UPDATE project_rework_labor SET project_id=? WHERE id=61",PROJECT+1);
        ServiceException failed=assertThrows(ServiceException.class,()->service.getMonthlyLaborBasis(YearMonth.of(2026,8)));
        assertTrue(failed.getMessage().startsWith("月度直接人工基数查询失败："));
        assertTrue(failed.getMessage().contains("归属"));
        jdbc.update("DELETE FROM project_rework_labor WHERE id=61");
        assertThrows(ServiceException.class,()->service.getMonthlyLaborBasis(YearMonth.of(2026,8)));
        assertEquals(1,count("project_cost_ledger"));
    }

    private void project(long id,String code,long owner,long dept,long tenant) {
        jdbc.update("INSERT INTO project_base(id,project_code,project_name,project_type,status,owner_user_id,owner_dept_id,received_amount,total_cost_amount,tenant_id) VALUES(?,?,'月度人工基数','REPAIR','producing',?,?,1000,0,?)",id,code,owner,dept,tenant);
    }
    private void manufacturing(long id,String kind,String amount,LocalDate actual,LocalDate selected) {
        long ledgerId=1000+id;
        jdbc.update("INSERT INTO project_process_labor(id,project_id,process_task_id,kind,action_type,amount,owner_user_id,operator_user_id,request_id,fee_date,occur_date,ledger_id,tenant_id) VALUES(?,?,1,?,'dispatch',?,?,? ,?,?,?, ?,?)",id,PROJECT,kind,new BigDecimal(amount),USER+55,USER,"manufacturing-"+id,selected==null?null:Date.valueOf(selected),Date.valueOf(actual),ledgerId,TENANT);
        ledger(ledgerId,PROJECT,"initial".equals(kind)?"process_initial_labor":"process_dispatch_labor",id,1L,"labor",amount,actual,false,TENANT);
    }
    private void monthlyRework(long id,long project,long rework,String amount,LocalDate date,long tenant) {
        jdbc.update("INSERT INTO project_rework_labor(id,project_id,rework_id,amount,fee_date,operator_user_id,request_id,tenant_id) VALUES(?,?,?,?,?,?,?,?)",id,project,rework,new BigDecimal(amount),Date.valueOf(date),USER,"fixture-"+id,tenant);
        ledger(1000+id,project,"rework_labor",id,rework,"labor",amount,date,false,tenant);
    }
    private void ledger(long id,long project,String source,long sourceId,Long document,String type,String amount,LocalDate date,boolean reverse,long tenant) {
        jdbc.update("INSERT INTO project_cost_ledger(id,project_id,source_type,source_id,source_document_id,cost_type,amount,occur_date,reverse_flag,tenant_id) VALUES(?,?,?,?,?,?,?,?,?,?)",id,project,source,sourceId,document,type,new BigDecimal(amount),Date.valueOf(date),reverse,tenant);
    }
    private Long create(String key,String amount,LocalDate date) {
        ProjectReworkLaborCreateReqVO req=new ProjectReworkLaborCreateReqVO();req.setRequestId(key);req.setCostAmount(new BigDecimal(amount));req.setFeeDate(date);
        return labor.createLabor(REWORK,USER,req);
    }
    private void basis(YearMonth month,long project,String expected) {
        List<ProjectMonthlyExpenseAllocationCalculator.ProjectBasis> rows=service.getMonthlyLaborBasis(month);
        assertMoney(expected,rows.stream().filter(r->r.getProjectId()==project).findFirst().orElseThrow(()->new AssertionError("未找到预期项目基数")).getBasis());
    }
    private Set<Long> ids(YearMonth month) { return service.getMonthlyLaborBasis(month).stream().map(ProjectMonthlyExpenseAllocationCalculator.ProjectBasis::getProjectId).collect(Collectors.toSet()); }
    private int count(String table) { return jdbc.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE tenant_id=?",Integer.class,TENANT); }
    private List<List<Map<String,Object>>> state() {
        List<List<Map<String,Object>>> rows=new ArrayList<>();
        for(String table:Arrays.asList("project_process_labor","project_repair_labor","project_rework_labor","project_cost_ledger","project_cost_revision","project_rework_record","project_operation_log","project_base"))
            rows.add(jdbc.queryForList("SELECT * FROM "+table+" WHERE tenant_id=? ORDER BY id",TENANT));
        return rows;
    }
    private void assertMoney(String expected,BigDecimal actual) { assertEquals(0,new BigDecimal(expected).compareTo(actual)); }
    private void context(long tenant,long user) {
        TenantContextHolder.setTenantId(tenant);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(user).setUserType(UserTypeEnum.ADMIN.getValue()),null,Collections.emptyList()));
    }
    @TestConfiguration(proxyBeanMethods=false) static class Configuration {
        @Bean static BeanFactoryPostProcessor beforeSession(){return factory->factory.getBeanDefinition("sqlSessionFactory").setDependsOn("basisInterceptors");}
        @Bean TenantLineInnerInterceptor basisInterceptors(MybatisPlusInterceptor interceptors,DataPermissionRuleHandler handler){
            TenantLineInnerInterceptor tenant=new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptors,tenant,0);return tenant;
        }
    }
}
