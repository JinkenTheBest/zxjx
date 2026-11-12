package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.approval.*;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalGateService;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsService;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/** PH2-030既有场景在PH2-032专库回归；成本/汇总/BPM仍为边界mock；领料、FIFO、批次、档案、余额、流水和事务真实，不作为完整成本链证据。 */
abstract class ProjectRequisitionWarehouseTestSupport extends BaseDbUnitTest {
    protected static final long TENANT = 993030L;
    protected static final long OTHER = 993031L;
    protected static final long MATERIAL = 99303001L;
    protected static final long A = 9007199254740993L;
    protected static final long B = 9007199254740994L;
    protected static final long FOREIGN = 9007199254740995L;
    @Resource protected ProjectMaterialRequisitionService service;
    @Resource protected ProjectMaterialRequisitionApprovalEventListener listener;
    @Resource private SqlSessionFactory sqlSessionFactory;
    @MockBean protected ProjectBaseMapper projects;
    @MockBean protected BpmProcessInstanceApi bpm;
    @MockBean protected ProjectApplicationProcessConfigService configs;
    @MockBean protected ProjectCustomIndexService customIndex;
    @MockBean protected ProjectPlanApprovalGateService planGate;
    @MockBean protected ProjectOperationLogService operationLog;
    @MockBean protected ProjectApplicationActionPolicy policy;
    @MockBean protected ProjectApplicationApprovalProgressService approvalProgress;
    @MockBean protected ProjectCostApplyMapper costApplyMapper;
    @MockBean protected ProjectCostLedgerService costs;
    @MockBean protected ProjectStatsService stats;
    @MockBean protected cn.iocoder.yudao.module.project.service.companycost.ProjectMaterialRequisitionCompanyCostService companyCosts;
    @Resource protected cn.iocoder.yudao.module.project.integration.ProjectMaterialRequisitionPostingMySqlSupport.Trace trace;
    protected JdbcTemplate jdbc;
    private boolean verified;

    @BeforeEach void prepare() throws Exception {
        cn.iocoder.yudao.module.project.integration.ProjectMaterialRequisitionPostingMySqlSupport.verifyIdentity();
        jdbc = new JdbcTemplate(sqlSessionFactory.getConfiguration().getEnvironment().getDataSource());
        assertEquals("ph2_032_requisition_posting", jdbc.queryForObject("SELECT DATABASE()", String.class));
        try (java.sql.Connection connection = jdbc.getDataSource().getConnection()) {
            assertTrue(connection.getMetaData().getURL().startsWith("jdbc:mysql://127.0.0.1:13345/ph2_032_requisition_posting?"));
        }
        verified = true;
        clean();
        trace.sql.clear(); trace.errors.clear();
        TenantContextHolder.setTenantId(TENANT);
        LoginUser user = new LoginUser(); user.setId(30L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        jdbc.update("INSERT INTO project_warehouse(id,code,name,status,tenant_id) VALUES (?,'WH_A','甲仓',0,?),(?,'WH_B','乙仓',0,?),(?,'WH_X','他租户仓',0,?)", A,TENANT,B,TENANT,FOREIGN,OTHER);
        jdbc.update("INSERT INTO project_material(id,material_code,material_name,unit,current_stock,available_stock,reference_price,tenant_id) VALUES (?,'M030','材料','件',30,30,2,?)", MATERIAL,TENANT);
        jdbc.update("INSERT INTO project_stock_balance(material_id,project_id,warehouse_code,warehouse_name,current_qty,available_qty,locked_qty,unit,version,tenant_id) VALUES (?,0,'WH_A','甲仓',10,10,0,'件',1,?),(?,0,'WH_B','乙仓',20,20,0,'件',1,?)", MATERIAL,TENANT,MATERIAL,TENANT);
        for (long warehouse : new long[]{A,B}) {
            String code=warehouse==A?"WH_A":"WH_B", name=warehouse==A?"甲仓":"乙仓";
            int qty=warehouse==A?10:20;
            jdbc.update("INSERT INTO project_stock_batch(source_type,source_id,source_document_id,stock_ledger_id,warehouse_id,warehouse_code,warehouse_name,material_id,material_name,inbound_time,inbound_qty,remaining_qty,original_unit_price,effective_unit_price,price_version,tenant_id) VALUES('product_inbound',?,?,?,?,?,?,?,'材料','2026-10-01',?,?,2,2,0,?)",warehouse,warehouse,warehouse,warehouse,code,name,MATERIAL,qty,qty,TENANT);
        }
        when(projects.selectByIdForUpdate(anyLong())).thenReturn(ProjectBaseDO.builder().id(100L).build());
        when(projects.selectByIdForApplicationForUpdate(anyLong())).thenReturn(ProjectBaseDO.builder().id(100L).build());
        when(configs.getMaterialRequisitionProcessKey()).thenReturn(ProjectMaterialRequisitionServiceImpl.PROCESS_KEY);
        when(bpm.createProcessInstance(anyLong(), any())).thenReturn("process-030");
    }
    @AfterEach void finish() {
        try { if (verified) clean(); }
        finally { TenantContextHolder.clear(); SecurityContextHolder.clearContext(); }
    }
    private void clean() {
        jdbc.execute("DROP TRIGGER IF EXISTS ph2030_requisition_tail_failure");
        for (String table : Arrays.asList("project_stock_batch_consumption", "project_stock_batch", "project_stock_ledger", "project_material_requisition_item", "project_material_requisition", "project_stock_balance", "project_material", "project_warehouse")) {
            jdbc.update("DELETE FROM " + table + " WHERE tenant_id IN (?,?)", TENANT, OTHER);
        }
    }
    protected ProjectMaterialRequisitionSaveReqVO request(Long... warehouses) {
        ProjectMaterialRequisitionSaveReqVO request = new ProjectMaterialRequisitionSaveReqVO();
        request.setOwnerType("PROJECT");
        request.setRequisitionNo("LL-" + UUID.randomUUID()); request.setProjectId(100L);
        request.setApplicantUserId(30L); request.setApplicantDeptId(40L); request.setReason("逐行选仓验证");
        List<ProjectMaterialRequisitionSaveReqVO.Item> items = new ArrayList<>();
        for (Long warehouse : warehouses) {
            ProjectMaterialRequisitionSaveReqVO.Item item = new ProjectMaterialRequisitionSaveReqVO.Item();
            item.setMaterialId(MATERIAL); item.setWarehouseId(warehouse); item.setQty(new BigDecimal("3"));
            items.add(item);
        }
        request.setItems(items); return request;
    }
    protected Long create(Long... warehouses) { return service.createMaterialRequisition(30L,40L,request(warehouses)); }
    protected void processing(Long id) { jdbc.update("UPDATE project_material_requisition SET approval_status='processing',process_instance_id='process-030' WHERE id=?",id); }
    protected int count(String table) { return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE tenant_id=?", Integer.class,TENANT); }
    protected void decimal(String expected, BigDecimal actual) { assertEquals(0,new BigDecimal(expected).compareTo(actual)); }
    protected void balances(String a, String b) {
        decimal(a,jdbc.queryForObject("SELECT current_qty FROM project_stock_balance WHERE warehouse_code='WH_A' AND tenant_id=?",BigDecimal.class,TENANT));
        decimal(b,jdbc.queryForObject("SELECT current_qty FROM project_stock_balance WHERE warehouse_code='WH_B' AND tenant_id=?",BigDecimal.class,TENANT));
        BigDecimal sum = new BigDecimal(a).add(new BigDecimal(b));
        assertEquals(0,sum.compareTo(jdbc.queryForObject("SELECT current_stock FROM project_material WHERE id=?",BigDecimal.class,MATERIAL)));
        assertEquals(0,sum.compareTo(jdbc.queryForObject("SELECT SUM(available_qty) FROM project_stock_balance WHERE tenant_id=?",BigDecimal.class,TENANT)));
    }
    @TestConfiguration(proxyBeanMethods=false)
    @EnableTransactionManagement(proxyTargetClass=true)
    static class Configuration {
        @Bean cn.iocoder.yudao.module.project.integration.ProjectMaterialRequisitionPostingMySqlSupport.Trace trace() { return new cn.iocoder.yudao.module.project.integration.ProjectMaterialRequisitionPostingMySqlSupport.Trace(); }
        @Bean static BeanFactoryPostProcessor tenantBeforeSession() { return factory -> factory.getBeanDefinition("sqlSessionFactory").setDependsOn("requisitionTenantInterceptor"); }
        @Bean TenantLineInnerInterceptor requisitionTenantInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor,tenant,0); return tenant;
        }
    }
}
