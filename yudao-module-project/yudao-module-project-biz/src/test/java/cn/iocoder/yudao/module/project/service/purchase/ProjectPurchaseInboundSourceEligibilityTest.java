package cn.iocoder.yudao.module.project.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundCompanySourcePageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.ProjectPurchaseInboundDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundCompanySourceMapper;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundMapper;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalServiceImpl;
import cn.iocoder.yudao.module.project.service.plan.dto.ProjectPlanApprovalPageDTO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

public class ProjectPurchaseInboundSourceEligibilityTest {
    private JdbcTemplate jdbc;
    private ProjectPlanApprovalMapper projects;
    private ProjectPurchaseInboundCompanySourceMapper companies;
    private ProjectPurchaseInboundMapper inboundHeaders;

    @BeforeEach
    void setUp() throws Exception {
        JdbcDataSource source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:purchase_source_" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(source);
        jdbc.execute("CREATE ALIAS IF NOT EXISTS HEX FOR \"" + getClass().getName() + ".hex\"");
        jdbc.execute("CREATE TABLE project_plan_approval (id BIGINT PRIMARY KEY, plan_no VARCHAR(100), project_id BIGINT, source_id BIGINT, plan_type VARCHAR(30), manual_material_purchase BIT, supplier VARCHAR(100), amount DECIMAL(18,2), budget DECIMAL(18,2), status VARCHAR(30), process_instance_id VARCHAR(100), applicant_user_id BIGINT, applicant_dept_id BIGINT, submit_time TIMESTAMP, approve_time TIMESTAMP, content VARCHAR(1000), reason VARCHAR(1000), attachment_urls VARCHAR(1000), custom_data VARCHAR(1000), remark VARCHAR(1000), first_node_completed_at TIMESTAMP, first_node_task_id VARCHAR(100), first_node_definition_key VARCHAR(100), creator VARCHAR(64), updater VARCHAR(64), create_time TIMESTAMP, update_time TIMESTAMP, deleted INT DEFAULT 0, tenant_id BIGINT)");
        jdbc.execute("CREATE TABLE project_plan_purchase_item (id BIGINT PRIMARY KEY, plan_approval_id BIGINT, owner_type VARCHAR(20), project_id BIGINT, manual_material BIT, spec_model VARCHAR(200), qty DECIMAL(18,4), deleted INT DEFAULT 0, tenant_id BIGINT)");
        jdbc.execute("CREATE TABLE project_purchase_inbound (id BIGINT PRIMARY KEY, plan_approval_id BIGINT, project_id BIGINT, status VARCHAR(20), deleted INT DEFAULT 0, tenant_id BIGINT)");
        jdbc.execute("CREATE TABLE project_purchase_inbound_item (id BIGINT PRIMARY KEY, inbound_id BIGINT, plan_item_id BIGINT, warehouse_id BIGINT, spec_model VARCHAR(200), qty DECIMAL(18,4), deleted INT DEFAULT 0, tenant_id BIGINT)");
        MybatisConfiguration config = new MybatisConfiguration();
        config.addMapper(ProjectPlanApprovalMapper.class); config.addMapper(ProjectPurchaseInboundCompanySourceMapper.class);
        config.addMapper(ProjectPurchaseInboundMapper.class);
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantLineHandler() {
            public Expression getTenantId() { return new LongValue(1L); }
        }));
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor());
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(source); factory.setConfiguration(config); factory.setPlugins(interceptor);
        SqlSessionTemplate session = new SqlSessionTemplate(factory.getObject());
        projects = session.getMapper(ProjectPlanApprovalMapper.class); companies = session.getMapper(ProjectPurchaseInboundCompanySourceMapper.class);
        inboundHeaders = session.getMapper(ProjectPurchaseInboundMapper.class);
    }

    @Test
    void receiptStatusQueryUsesOnlyConfirmedHeadersFromRequestedPlanProjectsAndTenant() {
        jdbc.update("INSERT INTO project_purchase_inbound VALUES "
                + "(101,1,10,'confirmed',0,1),(102,1,20,'confirmed',0,1),"
                + "(103,1,30,'confirmed',0,1),(104,1,10,'reversed',0,1),"
                + "(105,1,10,'draft',0,1),(106,1,10,'confirmed',1,1),"
                + "(107,1,10,'confirmed',0,2),(108,2,10,'confirmed',0,1),"
                + "(109,1,NULL,'confirmed',0,1)");

        List<Long> ids = inboundHeaders.selectConfirmedByPlanProjects(1L, Arrays.asList(10L, 20L)).stream()
                .map(ProjectPurchaseInboundDO::getId).sorted().collect(Collectors.toList());

        assertEquals(Arrays.asList(101L, 102L), ids);
        assertTrue(inboundHeaders.selectConfirmedByPlanProjects(1L, Collections.emptyList()).isEmpty());
    }

    @Test
    void allItemsReceivedIsExcludedFromBothSourcePaths() {
        plan(1, 1); item(11, 1, 1); received(101, 11, "confirmed", 10, 1, 0, 0);
        assertTotals(0);
    }

    @Test
    void partiallyReceivedPlanStaysAvailable() {
        plan(1, 1); item(11, 1, 1); item(12, 1, 1); received(101, 11, "confirmed", 10, 1, 0, 0);
        assertTotals(1);
    }

    @Test
    void partiallyReceivedQuantityStaysAvailable() {
        plan(1, 1); item(11, 1, 1); received(101, 11, "confirmed", 5, 1, 0, 0);
        assertTotals(1);
    }

    @Test
    void projectOwnedSourceUsesMatchingProjectReceipt() {
        plan(1, 1); item(11, 1, 1);
        jdbc.update("UPDATE project_plan_purchase_item SET owner_type='PROJECT',project_id=200 WHERE id=11");
        assertEquals(1L, projects.selectPage(query(true)).getTotal());
        assertEquals(0L, companies.selectPage(new Page<>(1, 10), companyQuery(), 1L).getTotal());
        received(101, 11, "confirmed", 10, 1, 0, 0);
        jdbc.update("UPDATE project_purchase_inbound SET project_id=200 WHERE id=101");
        assertEquals(0L, projects.selectPage(query(true)).getTotal());
    }

    @Test
    void mixedOwnershipApprovalIsExcludedOnlyAfterEveryLineCompletes() {
        plan(1, 1); item(11, 1, 1); item(12, 1, 1);
        jdbc.update("UPDATE project_plan_purchase_item SET owner_type='PROJECT',project_id=200 WHERE id=12");
        received(101, 11, "confirmed", 10, 1, 0, 0); assertTotals(1);
        received(102, 12, "confirmed", 10, 1, 0, 0);
        jdbc.update("UPDATE project_purchase_inbound SET project_id=200 WHERE id=102"); assertTotals(0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"draft", "reversed", "voided"})
    void unconfirmedDocumentsDoNotCompleteSource(String status) {
        plan(1, 1); item(11, 1, 1); received(101, 11, status, 10, 1, 0, 0);
        assertTotals(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"header", "line"})
    void deletedReceiptDoesNotCompleteSource(String deleted) {
        plan(1, 1); item(11, 1, 1); received(101, 11, "confirmed", 10, 1, "header".equals(deleted) ? 1 : 0, "line".equals(deleted) ? 1 : 0);
        assertTotals(1);
    }

    @Test
    void receivedQuantityIsSummedAcrossWarehouses() {
        plan(1, 1); item(11, 1, 1); received(101, 11, "confirmed", 4, 1, 0, 0); received(102, 11, "confirmed", 6, 1, 0, 0);
        assertTotals(0);
    }

    @Test
    void otherTenantReceiptsCannotCompleteThisTenantSource() {
        plan(1, 1); item(11, 1, 1); received(101, 11, "confirmed", 10, 2, 0, 0);
        assertTotals(1);
    }

    @Test
    void otherProjectReceiptsCannotCompleteSourceLine() {
        plan(1, 1); item(11, 1, 1); received(101, 11, "confirmed", 10, 1, 0, 0);
        jdbc.update("UPDATE project_purchase_inbound SET project_id=999 WHERE id=101");
        assertTotals(1);
    }

    @Test
    void deletedSourceLinesDoNotKeepCompletedPlanAvailable() {
        plan(1, 1); item(11, 1, 1); item(12, 1, 1); jdbc.update("UPDATE project_plan_purchase_item SET deleted=1 WHERE id=12");
        received(101, 11, "confirmed", 10, 1, 0, 0); assertTotals(0);
    }

    @Test
    void filteringHappensBeforePaginationAndCount() {
        for (int id = 1; id <= 3; id++) { plan(id, 1); item(id * 10 + 1, id, 1); }
        received(301, 31, "confirmed", 10, 1, 0, 0);
        ProjectPlanApprovalPageDTO query = query(true); query.setPageSize(1);
        PageResult<ProjectPlanApprovalDO> page = projects.selectPage(query);
        assertEquals(2L, page.getTotal()); assertEquals(2L, page.getList().get(0).getId());
        Page<cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundCompanySourceRespVO> target = new Page<>(1, 1);
        assertEquals(2L, companies.selectPage(target, companyQuery(), 1L).getTotal());
        assertEquals(2L, target.getRecords().get(0).getId());
    }

    @Test
    void ordinaryApprovalPageDoesNotLoseCompletedPurchases() {
        plan(1, 1); item(11, 1, 1); received(101, 11, "confirmed", 10, 1, 0, 0);
        assertEquals(1L, projects.selectPage(query(false)).getTotal());
    }

    @Test
    void sourceTenantAndApprovalStatusAreRetained() {
        plan(1, 1); item(11, 1, 1); plan(2, 2); item(21, 2, 2); plan(3, 1); item(31, 3, 1);
        jdbc.update("UPDATE project_plan_approval SET status='draft' WHERE id=3");
        assertTotals(1);
    }

    @Test
    void queryFlagIsForwardedToMapperWithoutChangingDefault() {
        ProjectPlanApprovalMapper mapper = mock(ProjectPlanApprovalMapper.class);
        when(mapper.selectPage(any(ProjectPlanApprovalPageDTO.class))).thenReturn(new PageResult<>());
        ProjectPlanApprovalServiceImpl service = new ProjectPlanApprovalServiceImpl();
        ReflectionTestUtils.setField(service, "projectPlanApprovalMapper", mapper);
        ProjectPlanApprovalPageReqVO request = new ProjectPlanApprovalPageReqVO(); setFlag(request, true);
        service.getPlanApprovalPage(request);
        ArgumentCaptor<ProjectPlanApprovalPageDTO> captor = ArgumentCaptor.forClass(ProjectPlanApprovalPageDTO.class);
        verify(mapper).selectPage(captor.capture());
        BeanWrapperImpl wrapped = new BeanWrapperImpl(captor.getValue());
        assertEquals(Boolean.TRUE, wrapped.isReadableProperty("excludeFullyInbound") ? wrapped.getPropertyValue("excludeFullyInbound") : null);
    }

    private void assertTotals(long total) {
        assertEquals(total, projects.selectPage(query(true)).getTotal(), "项目来源");
        assertEquals(total, companies.selectPage(new Page<>(1, 10), companyQuery(), 1L).getTotal(), "公司来源");
    }
    private ProjectPlanApprovalPageDTO query(boolean filter) {
        ProjectPlanApprovalPageDTO query = new ProjectPlanApprovalPageDTO(); query.setPageNo(1); query.setPageSize(10); query.setStatus("approved"); query.setPlanType("purchase");
        if (filter) setFlag(query, true); return query;
    }
    private static void setFlag(Object target, boolean value) {
        BeanWrapperImpl wrapped = new BeanWrapperImpl(target);
        if (wrapped.isWritableProperty("excludeFullyInbound")) wrapped.setPropertyValue("excludeFullyInbound", value);
    }
    private ProjectPurchaseInboundCompanySourcePageReqVO companyQuery() { return new ProjectPurchaseInboundCompanySourcePageReqVO(); }
    private void plan(long id, long tenant) { jdbc.update("INSERT INTO project_plan_approval(id,plan_no,plan_type,status,tenant_id) VALUES(?,?,'purchase','approved',?)", id, "采购" + id, tenant); }
    private void item(long id, long plan, long tenant) { jdbc.update("INSERT INTO project_plan_purchase_item(id,plan_approval_id,owner_type,qty,tenant_id) VALUES(?,?,'COMPANY',10,?)", id, plan, tenant); }
    private void received(long id, long line, String status, int qty, long tenant, int deletedHeader, int deletedLine) {
        Long plan = jdbc.queryForObject("SELECT plan_approval_id FROM project_plan_purchase_item WHERE id=?", Long.class, line);
        jdbc.update("INSERT INTO project_purchase_inbound(id,plan_approval_id,status,deleted,tenant_id) VALUES(?,?,?,?,?)", id, plan, status, deletedHeader, tenant);
        jdbc.update("INSERT INTO project_purchase_inbound_item(id,inbound_id,plan_item_id,warehouse_id,qty,deleted,tenant_id) VALUES(?,?,?,?,?,?,?)", id, id, line, id, qty, deletedLine, tenant);
    }
    public static String hex(String text) {
        StringBuilder result = new StringBuilder(); for (byte value : text.getBytes(StandardCharsets.UTF_8)) result.append(String.format("%02X", value & 255)); return result.toString();
    }
}
