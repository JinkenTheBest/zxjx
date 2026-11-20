package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.datapermission.config.*;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.*;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.*;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.project.service.operationlog.*;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.*;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.*;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingServiceImpl;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsService;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBatchPostingService;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.*;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Import({ProjectOutsourcingProjectProductService.class, ProjectOutsourcingOrderServiceImpl.class, ProjectOutsourcingOrderPolicy.class,
    ProjectOutsourcingIssueServiceImpl.class, ProjectOutsourcingIssueCommandValidator.class,
    ProjectOutsourcingIssueSnapshotAssembler.class, ProjectOutsourcingIssueDedupCoordinator.class,
    ProjectOutsourcingReceiptServiceImpl.class, ProjectOutsourcingReceiptCommandValidator.class,
    ProjectOutsourcingReceiptDraftPersistence.class, ProjectOutsourcingReceiptDedupCoordinator.class,
    ProjectOutsourcingReceiptSnapshotAssembler.class, ProjectOutsourcingRepairQuantityService.class,
    ProjectOutsourcingQuantityPolicy.class, ProjectOutsourcingStatePolicy.class, ProjectOutsourcingRequestHasher.class,
    ProjectOperationLogServiceImpl.class, ProjectDataPermissionConfiguration.class,
    ProjectOutsourcingReconciliationServiceImpl.class, ProjectOutsourcingReconciliationDedupCoordinator.class,
    ProjectOutsourcingReconciliationPolicy.class, ProjectOutsourcingReconciliationSnapshotAssembler.class,
    ProjectOutsourcingReconciliationReceiptSnapshotService.class,
    ProjectOutsourcingRepairSettlementPlanner.class, ProjectOutsourcingSettlementCalculator.class,
    ProjectOutsourcingReconciliationLedgerCoordinator.class, ProjectOutsourcingAllocationServiceImpl.class,
    ProjectCostLedgerPostingServiceImpl.class,
    YudaoDeptDataPermissionAutoConfiguration.class, YudaoDataPermissionAutoConfiguration.class,
    ProjectOutsourcingVirtualMySqlIT.Configuration.class})
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:mysql://127.0.0.1:13321/ph2_039_outsourcing?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
    "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = "SELECT 1")
class ProjectOutsourcingVirtualMySqlIT extends BaseDbUnitTest {
    @Resource private ProjectOutsourcingProjectProductService productService;
    @Resource private ProjectOutsourcingOrderService orderService;
    @Resource private ProjectOutsourcingVendorMapper vendors;
    @MockBean private cn.iocoder.yudao.module.project.service.plan.ProjectOutsourcingPlanGateService planGate;
    @Resource private ProjectOutsourcingIssueService issues;
    @Resource private ProjectOutsourcingReceiptService receipts;
    @Resource private ProjectOutsourcingReconciliationService reconciliations;
    @MockBean private ProjectStatsService stats;
    @MockBean private ProjectStockBatchPostingService stockPosting;
    @Resource private ProjectOutsourcingOrderMapper orders;
    @Resource private ProjectOutsourcingIssueMapper issueMapper;
    @Resource private ProjectOutsourcingReceiptMapper receiptMapper;
    @Resource private ProjectOutsourcingOrderItemMapper orderItems;
    @Resource private ProjectBaseMapper projects;
    @SpyBean private ProjectMaterialMapper materials;
    @Resource private ProjectStockBalanceMapper balances;
    @Resource private SqlSessionFactory sessions;
    @SpyBean private ProjectOperationLogServiceImpl logs;
    @MockBean private PermissionCommonApi permissions;
    private JdbcTemplate jdbc;
    private boolean verified;
    private Long orderId, inputId, outputId, materialId;
    private ProjectOutsourcingOrderSaveDTO orderRequest;
    private static final long TENANT = 993901L;
    @BeforeEach void setup() {
        jdbc = new JdbcTemplate(sessions.getConfiguration().getEnvironment().getDataSource());
        assertEquals("ph2_039_outsourcing", jdbc.queryForObject("SELECT DATABASE()", String.class)); verified = true;
        TenantContextHolder.setTenantId(TENANT);
        LoginUser user = new LoginUser().setId(39L).setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        when(permissions.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(true).setDeptIds(Collections.emptySet()));
        ProjectBaseDO project = ProjectBaseDO.builder().projectCode("V-"+UUID.randomUUID()).projectName("外协维修")
            .projectType("REPAIR").productQty(new BigDecimal("4")).productUnit("件").status("producing").ownerUserId(39L).build();
        projects.insert(project);
        ProjectMaterialDO material = ProjectMaterialDO.builder().materialCode("V-"+UUID.randomUUID()).materialName("维修件")
            .unit("件").currentStock(new BigDecimal("10")).availableStock(new BigDecimal("10")).referencePrice(new BigDecimal("999")).status(0).build();
        materials.insert(material); materialId = material.getId();
        balances.insert(ProjectStockBalanceDO.builder().materialId(materialId).projectId(project.getId()).warehouseCode("default")
            .warehouseName("默认仓库").unit("件").currentQty(new BigDecimal("10")).availableQty(new BigDecimal("10"))
            .lockedQty(BigDecimal.ZERO).version(0).build());
        ProjectOutsourcingVendorDO vendor = ProjectOutsourcingVendorDO.builder().vendorCode("V-"+UUID.randomUUID())
            .vendorName("维修商").status("ACTIVE").defaultTaxRate(BigDecimal.ZERO).build();
        vendors.insert(vendor);
        clearInvocations(materials);
        ProjectOutsourcingOrderSaveDTO request = ProjectOutsourcingOrderSaveDTO.builder().orderNo("V-"+UUID.randomUUID())
            .projectId(project.getId()).planApprovalId(1L).vendorId(vendor.getId()).orderType("REPAIR")
            .items(Arrays.asList(requestItem("INPUT", null), requestItem("OUTPUT", 1L))).build();
        orderRequest = request;
        orderId = orderService.createOrder(request, 39L);
        ProjectOutsourcingActionDTO release = action();
        orderService.releaseOrder(orderId, release, 39L);
        orderService.releaseOrder(orderId, release, 39L);
        List<ProjectOutsourcingOrderItemDO> persisted = orderService.getOrderItems(orderId);
        inputId = persisted.stream().filter(row -> "INPUT".equals(row.getItemRole())).findFirst().get().getId();
        outputId = persisted.stream().filter(row -> "OUTPUT".equals(row.getItemRole())).findFirst().get().getId();
        assertTrue(persisted.stream().allMatch(row -> row.getMaterialId() == null));
        verifyNoInteractions(materials);
        ProjectOutsourcingOrderDO saved = orders.selectById(orderId);
        assertNull(saved.getProductNameSnapshot());
        assertEquals(new BigDecimal("4.0000"), saved.getProductQtySnapshot());
        assertEquals("件", saved.getProductUnitSnapshot());
        assertTrue(persisted.stream().allMatch(row -> row.getMaterialCodeSnapshot() == null && row.getMaterialNameSnapshot() == null));
    }
    @AfterEach void cleanup() {
        if (verified) {
            for (String table : Arrays.asList("project_outsourcing_reconciliation_charge", "project_outsourcing_reconciliation_loss",
                    "project_outsourcing_reconciliation_cancel_snapshot", "project_outsourcing_reconciliation", "project_cost_ledger",
                    "project_outsourcing_command_dedup", "project_outsourcing_receipt_item",
                    "project_outsourcing_receipt", "project_outsourcing_issue_item", "project_outsourcing_issue",
                    "project_outsourcing_order_item", "project_outsourcing_order", "project_operation_log",
                    "project_stock_balance", "project_material", "project_outsourcing_vendor", "project_base")) jdbc.update("DELETE FROM " + table + " WHERE tenant_id=?", TENANT);
        }
        TenantContextHolder.clear(); SecurityContextHolder.clearContext();
    }
    @Test void fiveIssuedThreeRepairedTwoUnrepairedAndReversalNeverTouchStock() {
        Long issueId = issue("5"); ProjectOutsourcingActionDTO confirmIssue = action();
        issues.confirmIssue(issueId, confirmIssue, 39L); issues.confirmIssue(issueId, confirmIssue, 39L);
        assertEquals(1, count("project_outsourcing_issue", "status='CONFIRMED'"));
        assertStockUnchanged();
        Long receiptId = receipt("3", "2"); ProjectOutsourcingActionDTO confirmReceipt = action();
        receipts.confirmReceipt(receiptId, confirmReceipt, 39L); receipts.confirmReceipt(receiptId, confirmReceipt, 39L);
        assertEquals("PENDING_RECONCILIATION", orders.selectById(orderId).getStatus());
        assertEquals(2, count("project_outsourcing_receipt_item", "quantity>0"));
        assertEquals(0, count("project_outsourcing_receipt_item", "target_warehouse_code IS NOT NULL OR target_stock_ledger_id IS NOT NULL"));
        assertStockUnchanged();
        receipts.reverseReceipt(receiptId, action(), 39L);
        issues.reverseIssue(issueId, action(), 39L);
        assertEquals("RELEASED", orders.selectById(orderId).getStatus()); assertStockUnchanged();
    }
    @Test void returnOverIssueRejectsWithoutStateOrDedupSideEffects() {
        Long issueId = issue("5"); issues.confirmIssue(issueId, action(), 39L);
        Long receiptId = receipt("3", "3"); int commands = count("project_outsourcing_command_dedup", "1=1");
        assertThrows(ServiceException.class, () -> receipts.confirmReceipt(receiptId, action(), 39L));
        assertEquals("DRAFT", receipts.getReceipt(receiptId).getStatus());
        assertEquals(commands, count("project_outsourcing_command_dedup", "1=1")); assertStockUnchanged();
    }
    @Test void repairReconciliationCostsThreeHundredOnceAndReversesWithoutStock() {
        issues.confirmIssue(issue("5"), action(), 39L);
        receipts.confirmReceipt(receipt("3","2"), action(), 39L);
        Long id = reconciliation(); ProjectOutsourcingActionDTO confirm = action();
        reconciliations.confirmReconciliation(id, confirm, 39L);
        reconciliations.confirmReconciliation(id, confirm, 39L);
        assertEquals(new BigDecimal("300.00"), reconciliations.getReconciliation(id).getServiceNetAmount());
        assertEquals(1, count("project_cost_ledger", "cost_type='outsourcing_service' AND amount=300"));
        assertEquals(0, count("project_cost_ledger", "cost_type='outsourcing_loss'"));
        assertEquals(0, count("project_outsourcing_reconciliation_loss", "1=1"));
        assertEquals(0, count("project_stock_ledger", "1=1"));
        assertEquals("RECONCILED", orders.selectById(orderId).getStatus());
        verify(stats, atLeastOnce()).recalculateProjectCost(anyLong());
        ProjectOutsourcingActionDTO reverse = action();
        reconciliations.reverseReconciliation(id, reverse, 39L); reconciliations.reverseReconciliation(id, reverse, 39L);
        assertEquals("PENDING_RECONCILIATION", orders.selectById(orderId).getStatus());
        assertEquals(0, jdbc.queryForObject("SELECT SUM(amount) FROM project_cost_ledger WHERE tenant_id=?", BigDecimal.class, TENANT).signum());
        assertEquals(0, count("project_stock_ledger", "1=1")); verifyNoInteractions(stockPosting);
    }
    @Test void reconciliationRejectsMissingReturnAndAuditFailureRollsBackCosts() {
        issues.confirmIssue(issue("5"), action(), 39L);
        Long incomplete = receipt("2", "2"); receipts.confirmReceipt(incomplete, action(), 39L);
        Long id = reconciliation();
        assertThrows(ServiceException.class, () -> reconciliations.confirmReconciliation(id, action(), 39L));
        assertEquals("DRAFT", reconciliations.getReconciliation(id).getStatus()); assertStockUnchanged();
        receipts.reverseReceipt(incomplete, action(), 39L); receipts.confirmReceipt(receipt("3","2"), action(), 39L);
        doThrow(new IllegalStateException("测试对账审计失败")).when(logs).createOperationLog(any());
        assertThrows(IllegalStateException.class, () -> reconciliations.confirmReconciliation(id, action(), 39L));
        assertEquals("DRAFT", reconciliations.getReconciliation(id).getStatus());
        assertEquals("PENDING_RECONCILIATION", orders.selectById(orderId).getStatus()); assertStockUnchanged();
    }
    private Long reconciliation() {
        return reconciliations.createReconciliation(ProjectOutsourcingReconciliationCreateDTO.builder()
                .orderId(orderId).reconciliationNo("C-"+UUID.randomUUID()).requestId(UUID.randomUUID().toString())
                .remark("维修对账").losses(Collections.emptyList())
                .finalPayableAmount(new BigDecimal("300.00")).build(),39L);
    }
    @Test void virtualReversalUsesConfirmationOrderRatherThanCreationOrStockLedgerOrder() {
        Long first = issue("2"); Long second = issue("2");
        issues.confirmIssue(second, action(), 39L); issues.confirmIssue(first, action(), 39L);
        jdbc.update("UPDATE project_outsourcing_issue SET confirmed_at='2026-09-23 10:00:00' WHERE id=?", second);
        jdbc.update("UPDATE project_outsourcing_issue SET confirmed_at='2026-09-23 10:01:00' WHERE id=?", first);
        assertTrue(issueMapper.isLatestConfirmedIssueForUpdate(orderId, first));
        Long firstReturn = receipt("1", "1"); Long secondReturn = receipt("1", "1");
        receipts.confirmReceipt(secondReturn, action(), 39L); receipts.confirmReceipt(firstReturn, action(), 39L);
        jdbc.update("UPDATE project_outsourcing_receipt SET confirmed_at='2026-09-23 10:00:00' WHERE id=?", secondReturn);
        jdbc.update("UPDATE project_outsourcing_receipt SET confirmed_at='2026-09-23 10:01:00' WHERE id=?", firstReturn);
        assertTrue(receiptMapper.isLatestConfirmedReceiptForUpdate(orderId, firstReturn));
        assertStockUnchanged();
    }
    @Test void auditFailureRollsBackConfirmationAndQuantity() {
        Long issueId = issue("5");
        doThrow(new IllegalStateException("测试审计失败")).when(logs).createOperationLog(any());
        assertThrows(IllegalStateException.class, () -> issues.confirmIssue(issueId, action(), 39L));
        assertEquals("DRAFT", issues.getIssue(issueId).getStatus());
        assertEquals("RELEASED", orders.selectById(orderId).getStatus()); assertStockUnchanged();
    }
    @Test void historicalOrderRejectsWritesButItsRecordsRemainReadable() {
        Long issueId = issue("5"); jdbc.update("UPDATE project_outsourcing_order SET virtual_flow=0 WHERE id=?", orderId);
        assertNotNull(issues.getIssue(issueId));
        orderRequest.setId(orderId);
        assertThrows(ServiceException.class, () -> orderService.updateOrder(orderRequest, 39L));
        assertThrows(ServiceException.class, () -> orderService.releaseOrder(orderId, action(), 39L));
        assertThrows(ServiceException.class, () -> orderService.cancelOrder(orderId, action(), 39L));
        assertThrows(ServiceException.class, () -> orderService.deleteOrder(orderId, action(), 39L));
        assertTrue(assertThrows(ServiceException.class, () -> issues.confirmIssue(issueId, action(), 39L)).getMessage().contains("历史外协单据只读"));
        assertThrows(ServiceException.class, () -> receipt("3","2")); assertStockUnchanged();
    }
    @Test void hiddenProjectAndOtherTenantCannotReadOrConfirm() {
        Long issueId = issue("5");
        Long projectId = orders.selectById(orderId).getProjectId();
        jdbc.update("UPDATE project_base SET owner_user_id=888 WHERE id=(SELECT project_id FROM project_outsourcing_order WHERE id=?)", orderId);
        assertThrows(ServiceException.class, () -> productService.getProjectProduct(projectId));
        assertNull(issues.getIssue(issueId)); assertThrows(ServiceException.class, () -> issues.confirmIssue(issueId, action(), 39L));
        orderRequest.setOrderNo("H-"+UUID.randomUUID());
        assertThrows(ServiceException.class, () -> orderService.createOrder(orderRequest, 39L));
        assertEquals(1, count("project_outsourcing_order", "1=1"));
        TenantContextHolder.setTenantId(TENANT+1);
        assertThrows(ServiceException.class, () -> productService.getProjectProduct(projectId));
        assertNull(issues.getIssue(issueId)); assertThrows(ServiceException.class, () -> issues.confirmIssue(issueId, action(), 39L));
    }
    @Test void draftProductSnapshotCanBecomeUnnamedAndReleaseFreezesCurrentProjectProduct() {
        orderRequest.setOrderNo("D-"+UUID.randomUUID());
        Long projectId = orderRequest.getProjectId();
        jdbc.update("UPDATE project_base SET product_name='项目产品', product_unit='台' WHERE id=?", projectId);
        Long draftId = orderService.createOrder(orderRequest, 39L);
        assertEquals("项目产品", orders.selectById(draftId).getProductNameSnapshot());
        jdbc.update("UPDATE project_base SET product_name=NULL, product_unit=NULL WHERE id=?", projectId);
        orderRequest.setId(draftId);
        orderService.updateOrder(orderRequest, 39L);
        assertNull(orders.selectById(draftId).getProductNameSnapshot());
        assertNull(orders.selectById(draftId).getProductUnitSnapshot());
        orderService.releaseOrder(draftId, action(), 39L);
        assertTrue(orderService.getOrderItems(draftId).stream().allMatch(row -> row.getUnitSnapshot() == null));
        verifyNoInteractions(materials);
    }

    private ProjectOutsourcingOrderItemDTO requestItem(String role, Long source) {
        return ProjectOutsourcingOrderItemDTO.builder().id(source == null ? 1L : null).itemRole(role).returnOfItemId(source)
            .plannedQuantity(new BigDecimal("5")).settlementBasis(source == null ? "REPAIRED_RETURN" : "FIXED")
            .taxIncludedUnitPrice(source == null ? new BigDecimal("100") : BigDecimal.ZERO).taxRate(BigDecimal.ZERO).build();
    }
    private Long issue(String qty) {
        return issues.createIssue(ProjectOutsourcingIssueCreateDTO.builder().orderId(orderId).issueNo("I-"+UUID.randomUUID())
            .requestId(UUID.randomUUID().toString()).remark("虚拟发出").items(Collections.singletonList(
                ProjectOutsourcingIssueItemDTO.builder().orderItemId(inputId).quantity(new BigDecimal(qty)).build())).build(), 39L);
    }
    private Long receipt(String good, String bad) {
        return receipts.createReceipt(ProjectOutsourcingReceiptCreateDTO.builder().orderId(orderId).receiptNo("R-"+UUID.randomUUID())
            .requestId(UUID.randomUUID().toString()).remark("虚拟返回").items(Arrays.asList(
                ProjectOutsourcingReceiptItemDTO.builder().orderItemId(outputId).itemType("REPAIRED_RETURN").quantity(new BigDecimal(good)).build(),
                ProjectOutsourcingReceiptItemDTO.builder().orderItemId(inputId).itemType("UNUSED_INPUT_RETURN").quantity(new BigDecimal(bad)).build())).build(),39L);
    }
    private ProjectOutsourcingActionDTO action() { return ProjectOutsourcingActionDTO.builder().requestId(UUID.randomUUID().toString()).reason("测试确认").build(); }
    private int count(String table, String predicate) { return jdbc.queryForObject("SELECT COUNT(*) FROM "+table+" WHERE tenant_id=? AND "+predicate, Integer.class, TENANT); }
    private void assertStockUnchanged() {
        assertEquals(new BigDecimal("10.0000"), jdbc.queryForObject("SELECT current_qty FROM project_stock_balance WHERE material_id=?",BigDecimal.class, materialId));
        assertEquals(new BigDecimal("10.0000"), jdbc.queryForObject("SELECT current_stock FROM project_material WHERE id=?",BigDecimal.class, materialId));
        assertEquals(0,count("project_stock_ledger","1=1"));
        assertEquals(0,count("project_cost_ledger","1=1"));
    }
    @TestConfiguration(proxyBeanMethods = false)
    static class Configuration {
        @Bean static BeanFactoryPostProcessor beforeSession() { return factory -> factory.getBeanDefinition("sqlSessionFactory").setDependsOn("tenantLineInnerInterceptor", "dataPermissionRuleHandler"); }
        @Bean TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor inner = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, inner, 0); return inner;
        }
    }
}
