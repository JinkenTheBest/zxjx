package cn.iocoder.yudao.module.project.controller.admin.ledger;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectStockLedgerPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectStockLedgerRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockLedgerService;
import cn.iocoder.yudao.module.project.service.material.ProjectStockLedgerResponseAssembler;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingIssueMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class ProjectStockLedgerControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectStockLedgerController projectStockLedgerController;

    @Mock
    private ProjectStockLedgerService projectStockLedgerService;

    @Mock private ProjectBaseMapper projectBaseMapper;
    @Mock private ProjectMaterialMapper materialMapper;
    @Mock private ProjectMaterialRequisitionMapper requisitionMapper;
    @Mock private ProjectProductInboundMapper inboundMapper;
    @Mock private ProjectProductOutboundMapper outboundMapper;
    @Mock private ProjectOutsourcingIssueMapper issueMapper;
    @Mock private ProjectOutsourcingReceiptMapper receiptMapper;
    @Mock private ProjectOutsourcingReconciliationMapper reconciliationMapper;

    @BeforeEach
    void setUpNames() {
        TenantContextHolder.setTenantId(1L);
        for (Class<?> type : Arrays.asList(ProjectMaterialDO.class, ProjectMaterialRequisitionDO.class,
                ProjectProductInboundDO.class, ProjectProductOutboundDO.class, ProjectOutsourcingIssueDO.class,
                ProjectOutsourcingReceiptDO.class, ProjectOutsourcingReconciliationDO.class)) {
            TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), type);
        }
        ProjectStockLedgerResponseAssembler assembler = new ProjectStockLedgerResponseAssembler();
        ReflectionTestUtils.setField(assembler, "materialMapper", materialMapper);
        ReflectionTestUtils.setField(assembler, "requisitionMapper", requisitionMapper);
        ReflectionTestUtils.setField(assembler, "inboundMapper", inboundMapper);
        ReflectionTestUtils.setField(assembler, "outboundMapper", outboundMapper);
        ReflectionTestUtils.setField(assembler, "issueMapper", issueMapper);
        ReflectionTestUtils.setField(assembler, "receiptMapper", receiptMapper);
        ReflectionTestUtils.setField(assembler, "reconciliationMapper", reconciliationMapper);
        ReflectionTestUtils.setField(projectStockLedgerController, "responseAssembler", assembler);
        ProjectResponseNameAssembler projectNames = new ProjectResponseNameAssembler();
        ReflectionTestUtils.setField(projectNames, "projectBaseMapper", projectBaseMapper);
        ReflectionTestUtils.setField(projectStockLedgerController, "projectNameAssembler", projectNames);
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void testGetStockLedgerPage() {
        ProjectStockLedgerPageReqVO pageReqVO = new ProjectStockLedgerPageReqVO();
        pageReqVO.setLedgerId(100L);
        pageReqVO.setMaterialId(10L);
        pageReqVO.setProjectId(20L);
        pageReqVO.setBizType("material_requisition");
        pageReqVO.setBizId(30L);
        pageReqVO.setCreateTime(new LocalDateTime[] {
                LocalDateTime.of(2026, 7, 1, 0, 0), LocalDateTime.of(2026, 7, 31, 23, 59)});
        PageResult<ProjectStockLedgerDO> pageResult = new PageResult<>(
                Collections.singletonList(stockLedgerDO()), 1L);
        when(projectStockLedgerService.getStockLedgerPage(eq(pageReqVO))).thenReturn(pageResult);
        when(materialMapper.selectList(any(LambdaQueryWrapperX.class))).thenReturn(Collections.singletonList(
                ProjectMaterialDO.builder().id(10L).materialName("钢板").build()));
        when(requisitionMapper.selectList(any(LambdaQueryWrapperX.class))).thenReturn(Collections.singletonList(
                ProjectMaterialRequisitionDO.builder().id(30L).requisitionNo("LL01").reason("车间领料").build()));
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(20L))).thenReturn(
                Collections.singletonList(ProjectBaseDO.builder().id(20L).projectName("检修项目").build()));

        CommonResult<PageResult<ProjectStockLedgerRespVO>> result =
                projectStockLedgerController.getStockLedgerPage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        ProjectStockLedgerRespVO respVO = result.getData().getList().get(0);
        assertEquals(100L, respVO.getId());
        assertEquals(10L, respVO.getMaterialId());
        assertEquals(20L, respVO.getProjectId());
        assertEquals("material_requisition", respVO.getBizType());
        assertEquals(30L, respVO.getBizId());
        assertEquals("钢板", respVO.getMaterialName());
        assertEquals("检修项目", respVO.getProjectName());
        assertEquals("LL01", respVO.getBizNo());
        assertEquals("车间领料", respVO.getBizDescription());
        assertEquals(new BigDecimal("-2.0000"), respVO.getChangeQty());
        assertEquals(new BigDecimal("8.0000"), respVO.getBeforeQty());
        assertEquals(new BigDecimal("6.0000"), respVO.getAfterQty());
        assertEquals(new BigDecimal("5.00"), respVO.getUnitPrice());
        assertEquals(new BigDecimal("10.00"), respVO.getAmount());
        assertTrue(respVO.getReverseFlag());
        assertEquals(90L, respVO.getReverseSourceId());
        assertEquals(LocalDateTime.of(2026, 7, 2, 9, 30), respVO.getCreateTime());
        verify(projectStockLedgerService).getStockLedgerPage(eq(pageReqVO));
    }

    @Test
    void testBusinessNamesAreBatchedAndTypesDoNotCollide() {
        List<ProjectStockLedgerDO> ledgers = Arrays.asList(source("product_inbound"), source("product_outbound"),
                source("OUTSOURCING_ISSUE"), source("OUTSOURCING_RECEIPT"), source("OUTSOURCING_RECONCILIATION"),
                source("OUTSOURCING_ISSUE"));
        when(inboundMapper.selectList(any(LambdaQueryWrapperX.class))).thenReturn(Collections.singletonList(
                ProjectProductInboundDO.builder().id(30L).inboundNo("RK01").remark("完工入库").build()));
        when(outboundMapper.selectList(any(LambdaQueryWrapperX.class))).thenReturn(Collections.singletonList(
                ProjectProductOutboundDO.builder().id(30L).outboundNo("CK01").remark("客户提货").build()));
        when(issueMapper.selectList(any(LambdaQueryWrapperX.class))).thenReturn(Collections.singletonList(
                ProjectOutsourcingIssueDO.builder().id(30L).issueNo("FL01").remark("外发加工").build()));
        when(receiptMapper.selectList(any(LambdaQueryWrapperX.class))).thenReturn(Collections.singletonList(
                ProjectOutsourcingReceiptDO.builder().id(30L).receiptNo("SH01").remark("加工收回").build()));
        when(reconciliationMapper.selectList(any(LambdaQueryWrapperX.class))).thenReturn(Collections.singletonList(
                ProjectOutsourcingReconciliationDO.builder().id(30L).reconciliationNo("DZ01").remark("结算").build()));
        ProjectStockLedgerPageReqVO request = new ProjectStockLedgerPageReqVO();
        when(projectStockLedgerService.getStockLedgerPage(request)).thenReturn(new PageResult<>(ledgers, 66L));

        PageResult<ProjectStockLedgerRespVO> page = projectStockLedgerController.getStockLedgerPage(request).getData();

        assertEquals(66L, page.getTotal());
        assertEquals(Arrays.asList("RK01", "CK01", "FL01", "SH01", "DZ01", "FL01"), page.getList().stream()
                .map(ProjectStockLedgerRespVO::getBizNo).collect(java.util.stream.Collectors.toList()));
        assertEquals(Arrays.asList("完工入库", "客户提货", "外发加工", "加工收回", "结算", "外发加工"), page.getList().stream()
                .map(ProjectStockLedgerRespVO::getBizDescription).collect(java.util.stream.Collectors.toList()));
        for (int i = 0; i < ledgers.size(); i++) {
            assertEquals(ledgers.get(i).getBizType(), page.getList().get(i).getBizType());
            assertEquals(ledgers.get(i).getChangeQty(), page.getList().get(i).getChangeQty());
        }
        verify(materialMapper).selectList(any(LambdaQueryWrapperX.class));
        verify(inboundMapper).selectList(any(LambdaQueryWrapperX.class));
        verify(outboundMapper).selectList(any(LambdaQueryWrapperX.class));
        verify(issueMapper).selectList(argThat((LambdaQueryWrapperX<ProjectOutsourcingIssueDO> query) -> {
            assertTrue(query.getSqlSegment().contains("tenant_id ="));
            assertTrue(query.getSqlSegment().contains("id IN"));
            assertEquals(2, query.getParamNameValuePairs().size());
            assertTrue(query.getParamNameValuePairs().containsValue(1L));
            assertTrue(query.getParamNameValuePairs().containsValue(30L));
            return true;
        }));
        verify(receiptMapper).selectList(any(LambdaQueryWrapperX.class));
        verify(reconciliationMapper).selectList(any(LambdaQueryWrapperX.class));
        verifyNoMoreInteractions(materialMapper, inboundMapper, outboundMapper, issueMapper, receiptMapper, reconciliationMapper);
        verifyNoInteractions(requisitionMapper);
    }

    @Test
    void testMissingOrUnknownNamesStayEmptyWithoutSnapshot() {
        ProjectStockLedgerDO missing = source("material_requisition");
        ProjectStockLedgerDO noId = source("product_inbound");
        noId.setBizId(null);
        ProjectStockLedgerPageReqVO request = new ProjectStockLedgerPageReqVO();
        when(projectStockLedgerService.getStockLedgerPage(request)).thenReturn(new PageResult<>(Arrays.asList(
                missing, source("unknown"), source(null), noId), 4L));

        for (ProjectStockLedgerRespVO row : projectStockLedgerController.getStockLedgerPage(request).getData().getList()) {
            assertNull(row.getMaterialName());
            assertNull(row.getBizNo());
            assertNull(row.getBizDescription());
        }
        verify(requisitionMapper).selectList(any(LambdaQueryWrapperX.class));
        verifyNoMoreInteractions(requisitionMapper);
        verifyNoInteractions(inboundMapper, outboundMapper, issueMapper, receiptMapper, reconciliationMapper);
    }

    @Test
    void testExistingSnapshotIsPreservedWhenReferenceIsMissingOrUnknown() {
        ProjectStockLedgerDO missing = source("material_requisition");
        missing.setBizNo("LL-HISTORY");
        ProjectStockLedgerDO unknown = source("unknown");
        unknown.setBizNo("HISTORY-OTHER");
        ProjectStockLedgerDO noId = source("product_inbound");
        noId.setBizId(null);
        noId.setBizNo("RK-HISTORY");
        ProjectStockLedgerPageReqVO request = new ProjectStockLedgerPageReqVO();
        when(projectStockLedgerService.getStockLedgerPage(request)).thenReturn(new PageResult<>(
                Arrays.asList(missing, unknown, noId), 3L));

        List<ProjectStockLedgerRespVO> rows = projectStockLedgerController.getStockLedgerPage(request).getData().getList();

        assertEquals(Arrays.asList("LL-HISTORY", "HISTORY-OTHER", "RK-HISTORY"), rows.stream()
                .map(ProjectStockLedgerRespVO::getBizNo).collect(java.util.stream.Collectors.toList()));
        rows.forEach(row -> assertNull(row.getBizDescription()));
        assertEquals("LL-HISTORY", missing.getBizNo());
        verifyNoInteractions(inboundMapper, outboundMapper, issueMapper, receiptMapper, reconciliationMapper);
    }

    @Test
    void testSnapshotWinsAndOnlyBlankNumbersAreFilledFromVisibleReference() {
        ProjectStockLedgerDO snapshot = source("material_requisition");
        snapshot.setBizNo("LL-HISTORY");
        ProjectStockLedgerDO empty = source("material_requisition");
        empty.setBizNo("");
        ProjectStockLedgerDO whitespace = source("material_requisition");
        whitespace.setBizNo("   ");
        ProjectStockLedgerPageReqVO request = new ProjectStockLedgerPageReqVO();
        when(projectStockLedgerService.getStockLedgerPage(request)).thenReturn(new PageResult<>(
                Arrays.asList(snapshot, empty, whitespace), 3L));
        when(requisitionMapper.selectList(any(LambdaQueryWrapperX.class))).thenReturn(Collections.singletonList(
                ProjectMaterialRequisitionDO.builder().id(30L).requisitionNo("LL-CURRENT").reason("车间领料").build()));

        List<ProjectStockLedgerRespVO> rows = projectStockLedgerController.getStockLedgerPage(request).getData().getList();

        assertEquals(Arrays.asList("LL-HISTORY", "LL-CURRENT", "LL-CURRENT"), rows.stream()
                .map(ProjectStockLedgerRespVO::getBizNo).collect(java.util.stream.Collectors.toList()));
        rows.forEach(row -> assertEquals("车间领料", row.getBizDescription()));
        assertEquals("LL-HISTORY", snapshot.getBizNo());
        assertEquals("", empty.getBizNo());
        assertEquals("   ", whitespace.getBizNo());
        verify(requisitionMapper).selectList(any(LambdaQueryWrapperX.class));
        verifyNoMoreInteractions(requisitionMapper);
    }

    @Test
    void testEmptyPageDoesNotQueryNames() {
        ProjectStockLedgerPageReqVO request = new ProjectStockLedgerPageReqVO();
        when(projectStockLedgerService.getStockLedgerPage(request)).thenReturn(new PageResult<>(Collections.emptyList(), 0L));
        assertTrue(projectStockLedgerController.getStockLedgerPage(request).getData().getList().isEmpty());
        verifyNoInteractions(projectBaseMapper, materialMapper, requisitionMapper, inboundMapper, outboundMapper,
                issueMapper, receiptMapper, reconciliationMapper);
    }

    @Test
    void testNameQueryFailureIsNotHidden() {
        ProjectStockLedgerPageReqVO request = new ProjectStockLedgerPageReqVO();
        when(projectStockLedgerService.getStockLedgerPage(request)).thenReturn(new PageResult<>(
                Collections.singletonList(source("material_requisition")), 1L));
        IllegalStateException failure = new IllegalStateException("material query failed");
        when(materialMapper.selectList(any(LambdaQueryWrapperX.class))).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> projectStockLedgerController.getStockLedgerPage(request)));
    }

    private ProjectStockLedgerDO source(String type) {
        return ProjectStockLedgerDO.builder().id(100L).materialId(10L).bizType(type).bizId(30L)
                .changeQty(new BigDecimal("-2.0000")).build();
    }

    private ProjectStockLedgerDO stockLedgerDO() {
        ProjectStockLedgerDO ledger = ProjectStockLedgerDO.builder()
                .id(100L)
                .materialId(10L)
                .projectId(20L)
                .bizType("material_requisition")
                .bizId(30L)
                .changeQty(new BigDecimal("-2.0000"))
                .beforeQty(new BigDecimal("8.0000"))
                .afterQty(new BigDecimal("6.0000"))
                .unitPrice(new BigDecimal("5.00"))
                .amount(new BigDecimal("10.00"))
                .reverseFlag(true)
                .reverseSourceId(90L)
                .build();
        ledger.setCreateTime(LocalDateTime.of(2026, 7, 2, 9, 30));
        return ledger;
    }

}
