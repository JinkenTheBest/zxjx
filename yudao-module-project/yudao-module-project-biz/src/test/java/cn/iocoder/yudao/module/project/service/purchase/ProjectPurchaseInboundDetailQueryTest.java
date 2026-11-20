package cn.iocoder.yudao.module.project.service.purchase;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.purchase.ProjectPurchaseInboundController;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.ProjectPurchaseInboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanPurchaseItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundDetailQueryMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.PURCHASE_INBOUND;

class ProjectPurchaseInboundDetailQueryTest {
    final ProjectPurchaseInboundService source=mock(ProjectPurchaseInboundService.class);
    final ProjectPurchaseInboundDetailQueryMapper mapper=mock(ProjectPurchaseInboundDetailQueryMapper.class);
    final AdminUserApi users=mock(AdminUserApi.class);
    final ProjectPurchaseInboundDetailQueryService query=new ProjectPurchaseInboundDetailQueryService();
    @BeforeEach void setup(){
        ReflectionTestUtils.setField(query,"inboundService",source);
        ReflectionTestUtils.setField(query,"mapper",mapper);
        ReflectionTestUtils.setField(query,"adminUserApi",users);
        TenantContextHolder.setTenantId(1L);
    }
    @AfterEach void clear(){TenantContextHolder.clear();}
    @Test void originalDenialPrecedesEveryAdditionalRead(){
        ServiceException denied=new ServiceException(400,"采购入库单不存在");when(source.get(1L)).thenThrow(denied);
        assertSame(denied,assertThrows(ServiceException.class,()->query.get(1L)));verifyNoInteractions(mapper,users);
    }
    @Test void databaseFailureHasChineseDetailNode(){
        when(source.get(1L)).thenThrow(new DataRetrievalFailureException("driver-secret"));
        assertEquals("采购入库详情查询失败：数据库读取失败，请联系管理员",assertThrows(ServiceException.class,()->query.get(1L)).getMessage());verifyNoInteractions(mapper);
    }
    @Test void onlyHttpGetDelegatesAndTransactionStartsInQuery()throws Exception {
        Transactional tx=ProjectPurchaseInboundDetailQueryService.class.getMethod("get",Long.class).getAnnotation(Transactional.class);
        assertNotNull(tx);assertTrue(tx.readOnly());assertEquals(Isolation.REPEATABLE_READ,tx.isolation());
        ProjectPurchaseInboundController controller=new ProjectPurchaseInboundController();ProjectPurchaseInboundDetailQueryService detail=mock(ProjectPurchaseInboundDetailQueryService.class);
        ReflectionTestUtils.setField(controller,"service",source);ReflectionTestUtils.setField(controller,"detailQueryService",detail);
        ProjectPurchaseInboundRespVO response=new ProjectPurchaseInboundRespVO();when(detail.get(1L)).thenReturn(response);assertSame(response,controller.get(1L).getData());
        ProjectPurchaseInboundPageReqVO request=new ProjectPurchaseInboundPageReqVO();PageResult<ProjectPurchaseInboundRespVO> page=new PageResult<>(Collections.emptyList(),0L);
        when(source.page(request)).thenReturn(page);assertSame(page,controller.page(request).getData());verify(detail).get(1L);verifyNoMoreInteractions(detail);verify(source).page(request);
    }
    @ParameterizedTest @ValueSource(strings={"original","effective","version"})
    void missingBatchPricesOrVersionFailExplicitly(String missing){
        BigDecimal qty=new BigDecimal("2"),price=new BigDecimal("1.23"),amount=new BigDecimal("2.46");
        ProjectPurchaseInboundItemDO item=ProjectPurchaseInboundItemDO.builder().id(10L).inboundId(1L).planItemId(30L).materialId(20L).warehouseId(11L).warehouseCode("A").qty(qty).unitPrice(price).amount(amount).build();item.setTenantId(1L);
        ProjectPurchaseInboundRespVO response=new ProjectPurchaseInboundRespVO();response.setId(1L);response.setPlanApprovalId(100L);response.setOwnerType("PROJECT");response.setProjectId(200L);response.setStatus("confirmed");response.setInboundDate(LocalDate.of(2026,10,27));response.setInboundNo("RK");response.setTotalQty(qty);response.setItems(Collections.singletonList(BeanUtils.toBean(item,ProjectPurchaseInboundRespVO.Item.class)));
        ProjectPlanPurchaseItemDO plan=ProjectPlanPurchaseItemDO.builder().id(30L).planApprovalId(100L).materialId(20L).ownerType("PROJECT").projectId(200L).build();plan.setTenantId(1L);
        ProjectMaterialDO material=ProjectMaterialDO.builder().id(20L).build();material.setTenantId(1L);
        ProjectStockBatchDO batch=ProjectStockBatchDO.builder().id(50L).sourceId(10L).sourceDocumentId(1L).sourceType(PURCHASE_INBOUND).purchasePlanItemId(30L).stockLedgerId(60L).warehouseId(11L).warehouseCode("A").materialId(20L).inboundTime(response.getInboundDate().atStartOfDay()).inboundQty(qty).originalUnitPrice(price).effectiveUnitPrice(price).priceVersion(0).build();batch.setTenantId(1L);
        ProjectStockLedgerDO ledger=ProjectStockLedgerDO.builder().id(60L).projectId(200L).bizType(PURCHASE_INBOUND).bizId(1L).bizItemId(10L).bizNo("RK").materialId(20L).warehouseCode("A").direction("in").reverseFlag(false).changeQty(qty).unitPrice(price).amount(amount).build();ledger.setTenantId(1L);
        if("original".equals(missing))batch.setOriginalUnitPrice(null);else if("effective".equals(missing))batch.setEffectiveUnitPrice(null);else batch.setPriceVersion(null);
        when(source.get(1L)).thenReturn(response);when(mapper.selectItems(1L,1L)).thenReturn(Collections.singletonList(item));when(mapper.selectSources(1L,1L)).thenReturn(Collections.singletonList(plan));when(mapper.selectMaterials(1L,1L)).thenReturn(Collections.singletonList(material));when(mapper.selectBatches(1L,1L)).thenReturn(Collections.singletonList(batch));when(mapper.selectLedgers(1L,1L)).thenReturn(Collections.singletonList(ledger));
        assertTrue(assertThrows(ServiceException.class,()->query.get(1L)).getMessage().startsWith("采购入库详情查询失败："));
    }

    @ParameterizedTest
    @ValueSource(strings = {"confirmed", "reversed", "draft", "recorded", "mismatch", "company"})
    void onlyCompletedDocumentsWithoutBatchCanReadOriginalRowsWhenPurchaseSourceIsMissing(String scenario) {
        BigDecimal qty = new BigDecimal("50");
        BigDecimal unitPrice = new BigDecimal("50.00");
        BigDecimal amount = new BigDecimal("2500.00");
        ProjectPurchaseInboundItemDO item = ProjectPurchaseInboundItemDO.builder().id(10L).inboundId(1L)
                .planItemId(30L).materialId(20L).warehouseId(11L).warehouseCode("A").materialName("原物料名称")
                .qty(qty).unitPrice(unitPrice).amount(amount).build();
        item.setTenantId(1L);
        ProjectPurchaseInboundRespVO response = new ProjectPurchaseInboundRespVO();
        response.setId(1L);
        response.setPlanApprovalId(100L);
        response.setPlanNo("原采购单号");
        response.setOwnerType("company".equals(scenario) ? "COMPANY" : "PROJECT");
        response.setProjectId("company".equals(scenario) ? null : 200L);
        response.setStatus("draft".equals(scenario) || "reversed".equals(scenario) ? scenario : "confirmed");
        response.setTotalQty(qty);
        response.setItems(Collections.singletonList(BeanUtils.toBean(item, ProjectPurchaseInboundRespVO.Item.class)));
        ProjectMaterialDO material = ProjectMaterialDO.builder().id(20L).specModel("现物料规格").build();
        material.setTenantId(1L);
        when(source.get(1L)).thenReturn(response);
        when(mapper.selectItems(1L, 1L)).thenReturn(Collections.singletonList(item));
        ProjectPlanPurchaseItemDO mismatchedSource = ProjectPlanPurchaseItemDO.builder().id(30L)
                .planApprovalId(100L).ownerType("PROJECT").projectId(999L).materialId(20L).build();
        mismatchedSource.setTenantId(1L);
        when(mapper.selectSources(1L, 1L)).thenReturn("mismatch".equals(scenario)
                ? Collections.singletonList(mismatchedSource) : Collections.emptyList());
        when(mapper.selectMaterials(1L, 1L)).thenReturn(Collections.singletonList(material));
        when(mapper.selectBatches(1L, 1L)).thenReturn("recorded".equals(scenario)
                ? Collections.singletonList(ProjectStockBatchDO.builder().id(50L).build()) : Collections.emptyList());

        if ("draft".equals(scenario) || "recorded".equals(scenario) || "company".equals(scenario)) {
            assertTrue(assertThrows(ServiceException.class, () -> query.get(1L)).getMessage().contains("采购来源行缺失"));
            return;
        }

        ProjectPurchaseInboundRespVO result = query.get(1L);
        assertEquals("NO_BATCH_RECORD", result.getBatchStatus());
        assertEquals(Boolean.FALSE, result.getPurchaseSourceVerified());
        assertEquals("原采购单号", result.getPlanNo());
        assertEquals("原物料名称", result.getItems().get(0).getMaterialName());
        assertEquals(qty, result.getItems().get(0).getQty());
        assertEquals(unitPrice, result.getItems().get(0).getUnitPrice());
        assertEquals(amount, result.getItems().get(0).getAmount());
        assertNull(result.getItems().get(0).getBatchId());
        assertNull(result.getItems().get(0).getEffectiveUnitPrice());
        verify(mapper, never()).selectLedgers(anyLong(), anyLong());
    }

    @ParameterizedTest
    @ValueSource(strings = {"resolved", "unavailable", "unrecorded", "draft"})
    void detailUsesStoredConfirmationFacts(String scenario) {
        ProjectPurchaseInboundItemDO item = ProjectPurchaseInboundItemDO.builder().id(10L).inboundId(1L)
                .planItemId(30L).materialId(20L).qty(BigDecimal.ONE).unitPrice(BigDecimal.TEN)
                .amount(BigDecimal.TEN).build();
        item.setTenantId(1L);
        ProjectPurchaseInboundRespVO response = new ProjectPurchaseInboundRespVO();
        response.setId(1L);
        response.setPlanApprovalId(100L);
        response.setOwnerType("PROJECT");
        response.setProjectId(200L);
        response.setStatus("draft".equals(scenario) ? "draft" : "confirmed");
        response.setInboundDate(LocalDate.of(2026, 11, 19));
        response.setTotalQty(BigDecimal.ONE);
        response.setItems(Collections.singletonList(BeanUtils.toBean(item, ProjectPurchaseInboundRespVO.Item.class)));
        boolean hasConfirmation = "resolved".equals(scenario) || "unavailable".equals(scenario);
        LocalDateTime confirmTime = hasConfirmation ? LocalDateTime.of(2026, 11, 20, 14, 23, 51) : null;
        response.setConfirmTime(confirmTime);
        if (hasConfirmation) response.setConfirmUserId(17L);
        if ("resolved".equals(scenario)) {
            AdminUserRespDTO user = new AdminUserRespDTO();
            user.setId(17L);
            user.setNickname("入库确认员");
            when(users.getUser(17L)).thenReturn(user);
        }

        ProjectPlanPurchaseItemDO plan = ProjectPlanPurchaseItemDO.builder().id(30L)
                .planApprovalId(100L).ownerType("PROJECT").projectId(200L).materialId(20L).build();
        plan.setTenantId(1L);
        ProjectMaterialDO material = ProjectMaterialDO.builder().id(20L).build();
        material.setTenantId(1L);
        when(source.get(1L)).thenReturn(response);
        when(mapper.selectItems(1L, 1L)).thenReturn(Collections.singletonList(item));
        when(mapper.selectSources(1L, 1L)).thenReturn(Collections.singletonList(plan));
        when(mapper.selectMaterials(1L, 1L)).thenReturn(Collections.singletonList(material));
        when(mapper.selectBatches(1L, 1L)).thenReturn(Collections.emptyList());

        ProjectPurchaseInboundRespVO result = query.get(1L);

        assertEquals(confirmTime, result.getConfirmTime());
        assertEquals("resolved".equals(scenario) ? "入库确认员" : null, result.getConfirmUserName());
        if (hasConfirmation) {
            verify(users).getUser(17L);
        } else {
            verifyNoInteractions(users);
        }
    }
}
