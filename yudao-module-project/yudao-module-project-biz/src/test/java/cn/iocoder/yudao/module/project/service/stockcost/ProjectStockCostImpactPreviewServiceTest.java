package cn.iocoder.yudao.module.project.service.stockcost;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.stockcost.vo.ProjectStockCostAdjustmentRespVO.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.*;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.companycost.ProjectCompanyCostDO;
import cn.iocoder.yudao.module.project.dal.mysql.stockcost.*;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockFifoMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.companycost.ProjectCompanyCostMapper;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectStockCostImpactPreviewServiceTest {
    final ProjectStockCostImpactPreviewMapper mapper=mock(ProjectStockCostImpactPreviewMapper.class);
    final ProjectStockCostAdjustmentQueryMapper query=mock(ProjectStockCostAdjustmentQueryMapper.class);
    final ProjectStockFifoMapper fifo=mock(ProjectStockFifoMapper.class);
    final ProjectCostLedgerMapper costs=mock(ProjectCostLedgerMapper.class);
    final ProjectCompanyCostMapper companies=mock(ProjectCompanyCostMapper.class);
    final ProjectStockCostImpactPreviewService service=new ProjectStockCostImpactPreviewService();
    final ProjectStockCostImpactBatchQuery batchQuery=new ProjectStockCostImpactBatchQuery();
    final cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBatchPriceRevisionMapper revisions=mock(cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBatchPriceRevisionMapper.class);
    final ProjectStockCostAdjustmentDO adjustment=new ProjectStockCostAdjustmentDO();
    final ProjectStockBatchDO target=batch(7L,"39.16549848");
    @BeforeEach void setup(){
        ReflectionTestUtils.setField(service,"batchQuery",batchQuery);ReflectionTestUtils.setField(batchQuery,"queryMapper",query);ReflectionTestUtils.setField(batchQuery,"fifoMapper",fifo);ReflectionTestUtils.setField(batchQuery,"revisionMapper",revisions);
        ReflectionTestUtils.setField(service,"mapper",mapper);ReflectionTestUtils.setField(service,"queryMapper",query);
        ReflectionTestUtils.setField(service,"fifoMapper",fifo);ReflectionTestUtils.setField(service,"costMapper",costs);ReflectionTestUtils.setField(service,"companyMapper",companies);
        adjustment.setId(1L);adjustment.setBatchId(7L);adjustment.setTargetUnitPrice(new BigDecimal("44.15974897"));adjustment.setStatus("warehouse_pending");
        target.setRemainingQty(new BigDecimal("5"));when(mapper.affected(166L,7L)).thenReturn(Collections.emptyList());
    }
    @AfterEach void cleanup(){TenantContextHolder.clear();}
    static ProjectStockBatchDO batch(Long id,String price){ProjectStockBatchDO b=new ProjectStockBatchDO();b.setId(id);b.setEffectiveUnitPrice(new BigDecimal(price));b.setPriceVersion(0);return b;}
    static ProjectStockBatchConsumptionDO allocation(Long id,Long source,Long batch,String qty){
        ProjectStockBatchConsumptionDO a=new ProjectStockBatchConsumptionDO();a.setId(id);a.setBizId(source);a.setBizType("material_requisition");a.setBatchId(batch);a.setQty(new BigDecimal(qty));a.setStockLedgerId(id+1000);a.setBizItemId(id+2000);a.setUnitPrice(BigDecimal.ONE);a.setAmount(a.getQty());return a;
    }
    ProjectMaterialRequisitionDO requisition(Long id,Long project,String amount,ProjectStockBatchConsumptionDO... rows){
        ProjectMaterialRequisitionDO r=new ProjectMaterialRequisitionDO();r.setId(id);r.setProjectId(project);r.setRequisitionNo("领料"+id);r.setApprovalStatus("confirmed");
        when(mapper.requisition(166L,id)).thenReturn(r);when(fifo.readDocumentConsumptions(166L,"material_requisition",id)).thenReturn(Arrays.asList(rows));
        List<ProjectStockLedgerDO> ledgers=new ArrayList<>();for(ProjectStockBatchConsumptionDO row:rows){ProjectStockLedgerDO ledger=new ProjectStockLedgerDO();ledger.setId(row.getStockLedgerId());ledger.setBizId(id);ledger.setBizItemId(row.getBizItemId());ledger.setBizType("material_requisition");ledger.setProjectId(project==null?0L:project);ledger.setDirection("out");ledger.setChangeQty(row.getQty().negate());ledger.setUnitPrice(row.getUnitPrice());ledger.setAmount(row.getAmount());ledgers.add(ledger);}when(fifo.readDocumentLedgers(166L,"material_requisition",id)).thenReturn(ledgers);
        if(project==null){ProjectCompanyCostDO c=new ProjectCompanyCostDO();c.setId(id+100);c.setSourceDocumentId(id);c.setCostType("material");c.setOccurDate(LocalDate.of(2025,1,2));c.setAmount(new BigDecimal(amount));when(companies.readMaterialRequisition(166L,id)).thenReturn(Collections.singletonList(c));}
        else{ProjectCostLedgerDO c=new ProjectCostLedgerDO();c.setId(id+100);c.setSourceDocumentId(id);c.setProjectId(project);c.setCostType("material");c.setOccurDate(LocalDate.of(2024,12,1));c.setAmount(new BigDecimal(amount));when(costs.readMaterialRequisition(166L,id)).thenReturn(Collections.singletonList(c));when(query.projectName(166L,project)).thenReturn("已结束项目");}
        return r;
    }
    @Test void noConsumptionStillPreviewsInventoryWithoutCostWrites(){
        ImpactPreview p=service.preview(166L,adjustment,target);
        assertTrue(p.getImpacts().isEmpty());assertEquals("195.82749240",p.getBeforeInventoryAmount());assertEquals("220.79874485",p.getAfterInventoryAmount());assertEquals("24.97125245",p.getInventoryDifferenceAmount());
        verifyNoInteractions(costs,companies,fifo);assertEquals(new BigDecimal("39.16549848"),target.getEffectiveUnitPrice());
    }
    @Test void allProjectAndCompanyDocumentsIncludeHistoricalDatesAndLeaveOtherBatchesUnchanged(){
        ProjectStockBatchConsumptionDO a=allocation(1L,14L,7L,"3"),b=allocation(2L,14L,7L,"2"),other=allocation(3L,14L,8L,"2"),company=allocation(4L,15L,7L,"1");
        when(mapper.affected(166L,7L)).thenReturn(Arrays.asList(a,b,company));when(query.batch(166L,8L)).thenReturn(batch(8L,"10"));
        requisition(14L,20L,"215.83",a,b,other);requisition(15L,null,"39.17",company);
        ImpactPreview p=service.preview(166L,adjustment,target);assertEquals(2,p.getImpacts().size());Impact project=p.getImpacts().get(0),co=p.getImpacts().get(1);
        assertEquals("5",project.getConsumedQty());assertEquals("215.83",project.getBeforeAmount());assertEquals("240.79874485",project.getAfterAmount());assertEquals("24.96874485",project.getDifferenceAmount());assertEquals("2024-12-01",project.getOccurDate());assertEquals("已结束项目",project.getProjectName());
        assertEquals("company",co.getOwnerType());assertEquals("2025-01-02",co.getOccurDate());assertEquals("44.15974897",co.getAfterAmount());assertNull(project.getId());assertNull(project.getOperateTime());
        verify(costs).readMaterialRequisition(166L,14L);verify(companies).readMaterialRequisition(166L,15L);verifyNoMoreInteractions(costs,companies);
        verify(fifo,times(2)).readDocumentConsumptions(eq(166L),eq("material_requisition"),anyLong());verify(fifo,times(2)).readDocumentLedgers(eq(166L),eq("material_requisition"),anyLong());verifyNoMoreInteractions(fifo);
    }
    @Test void roundsOnlyAfterSummingWholeDocumentAndSupportsDecrease(){
        target.setEffectiveUnitPrice(new BigDecimal("0.33333333"));adjustment.setTargetUnitPrice(new BigDecimal("0.11111111"));
        ProjectStockBatchConsumptionDO a=allocation(1L,14L,7L,"1"),b=allocation(2L,14L,7L,"1"),c=allocation(3L,14L,7L,"1");when(mapper.affected(166L,7L)).thenReturn(Arrays.asList(a,b,c));requisition(14L,null,"1.00",a,b,c);
        Impact row=service.preview(166L,adjustment,target).getImpacts().get(0);assertEquals("0.99999999",row.getBeforeCalculationAmount());assertEquals("0.33333333",row.getAfterAmount());assertEquals("-0.66666667",row.getDifferenceAmount());
    }
    @Test void completeThreeBatchBreakdownHighlightsOnlyAdjustedBatchAndMatchesQuantity(){
        target.setEffectiveUnitPrice(new BigDecimal("89.15647982"));adjustment.setTargetUnitPrice(new BigDecimal("30.12345678"));
        ProjectStockBatchConsumptionDO first=allocation(1L,14L,8L,"2"),changed=allocation(2L,14L,7L,"3"),last=allocation(3L,14L,9L,"1");
        when(mapper.affected(166L,7L)).thenReturn(Collections.singletonList(changed));when(query.batch(166L,8L)).thenReturn(batch(8L,"100"));when(query.batch(166L,9L)).thenReturn(batch(9L,"20.8"));
        requisition(14L,20L,"488.27",first,changed,last);
        Impact value=service.preview(166L,adjustment,target).getImpacts().get(0);
        assertEquals("488.27",value.getBeforeAmount());assertEquals("311.17037034",value.getAfterAmount());assertEquals(3,value.getBatches().size());
        ImpactBatch row=value.getBatches().get(1);assertTrue(row.isAdjusted());assertEquals("3",row.getConsumedQty());assertEquals("267.46943946",row.getBeforeAmount());assertEquals("90.37037034",row.getAfterAmount());assertEquals("-177.09906912",row.getDifferenceAmount());
        for(int index:new int[]{0,2}){row=value.getBatches().get(index);assertFalse(row.isAdjusted());assertEquals(row.getBeforeUnitPrice(),row.getAfterUnitPrice());assertEquals(row.getBeforeAmount(),row.getAfterAmount());assertEquals("0.00000000",row.getDifferenceAmount());}
    }
    @Test void repeatedConsumptionOfSameBatchIsGroupedWithoutLosingAmount(){
        allProjectAndCompanyDocumentsIncludeHistoricalDatesAndLeaveOtherBatchesUnchanged();
        Impact value=service.preview(166L,adjustment,target).getImpacts().get(0);
        assertEquals(2,value.getBatches().size());assertEquals("5",value.getBatches().get(0).getConsumedQty());assertEquals("195.82749240",value.getBatches().get(0).getBeforeAmount());
    }
    @Test void postedBreakdownUsesHistoricalPricesNotLaterChangesAndKeepsSavedTotals(){
        ProjectStockBatchConsumptionDO changed=allocation(1L,14L,7L,"5"),other=allocation(2L,14L,8L,"2");
        ProjectStockBatchDO second=batch(8L,"10");when(query.batch(166L,8L)).thenReturn(second);when(mapper.affected(166L,7L)).thenReturn(Collections.singletonList(changed));
        requisition(14L,20L,"215.83",changed,other);Impact value=service.preview(166L,adjustment,target).getImpacts().get(0);
        adjustment.setFinanceTime(java.time.LocalDateTime.of(2026,11,6,13,0));adjustment.setBeforeUnitPrice(target.getEffectiveUnitPrice());
        target.setOriginalUnitPrice(target.getEffectiveUnitPrice());target.setEffectiveUnitPrice(adjustment.getTargetUnitPrice());target.setPriceVersion(1);
        ProjectStockBatchPriceRevisionDO own=ProjectStockBatchPriceRevisionDO.builder().id(2L).batchId(7L).version(1).beforeUnitPrice(adjustment.getBeforeUnitPrice()).afterUnitPrice(adjustment.getTargetUnitPrice()).costAdjustmentId(adjustment.getId()).build();own.setCreateTime(adjustment.getFinanceTime());
        when(revisions.selectByBatchId(166L,7L)).thenReturn(Collections.singletonList(own));
        second.setOriginalUnitPrice(new BigDecimal("5"));second.setEffectiveUnitPrice(new BigDecimal("99"));second.setPriceVersion(2);
        ProjectStockBatchPriceRevisionDO earlier=ProjectStockBatchPriceRevisionDO.builder().id(1L).batchId(8L).version(1).beforeUnitPrice(new BigDecimal("5")).afterUnitPrice(new BigDecimal("10")).build();earlier.setCreateTime(adjustment.getFinanceTime().minusDays(1));
        ProjectStockBatchPriceRevisionDO later=ProjectStockBatchPriceRevisionDO.builder().id(3L).batchId(8L).version(2).beforeUnitPrice(new BigDecimal("10")).afterUnitPrice(new BigDecimal("99")).build();later.setCreateTime(adjustment.getFinanceTime().plusDays(1));
        when(revisions.selectByBatchId(166L,8L)).thenReturn(Arrays.asList(earlier,later));when(query.batch(166L,7L)).thenReturn(target);
        batchQuery.posted(166L,adjustment,value);assertNull(value.getBatchDetailsError());assertEquals("10",value.getBatches().get(1).getBeforeUnitPrice());assertEquals("215.83",value.getBeforeAmount());assertEquals("39.16549848",value.getBatches().get(0).getBeforeUnitPrice());assertEquals("44.15974897",value.getBatches().get(0).getAfterUnitPrice());
        later.setCreateTime(adjustment.getFinanceTime());batchQuery.posted(166L,adjustment,value);assertNull(value.getBatchDetailsError());assertEquals("10",value.getBatches().get(1).getBeforeUnitPrice());assertEquals("215.83",value.getBeforeAmount());
        later.setCreateTime(adjustment.getFinanceTime().plusDays(1));second.setPriceVersion(3);batchQuery.posted(166L,adjustment,value);assertTrue(value.getBatchDetailsError().contains("版本"));
    }
    void single(){ProjectStockBatchConsumptionDO a=allocation(1L,14L,7L,"5");when(mapper.affected(166L,7L)).thenReturn(Collections.singletonList(a));requisition(14L,20L,"195.83",a);}
    @Test void missingCostFailsRatherThanEmptyPreview(){single();when(costs.readMaterialRequisition(166L,14L)).thenReturn(Collections.emptyList());assertThrows(ServiceException.class,()->service.preview(166L,adjustment,target));}
    @Test void costMismatchFailsRatherThanShowingMisleadingAmount(){single();costs.readMaterialRequisition(166L,14L).get(0).setAmount(BigDecimal.ONE);assertThrows(ServiceException.class,()->service.preview(166L,adjustment,target));}
    @Test void invalidRequisitionFails(){single();mapper.requisition(166L,14L).setApprovalStatus("draft");assertThrows(ServiceException.class,()->service.preview(166L,adjustment,target));}
    @Test void missingAllocationFails(){single();when(fifo.readDocumentConsumptions(166L,"material_requisition",14L)).thenReturn(Collections.emptyList());assertThrows(ServiceException.class,()->service.preview(166L,adjustment,target));}
    @Test void duplicateOrDeletedAllocationFails(){single();ProjectStockBatchConsumptionDO a=fifo.readDocumentConsumptions(166L,"material_requisition",14L).get(0);when(fifo.readDocumentConsumptions(166L,"material_requisition",14L)).thenReturn(Arrays.asList(a,a));assertThrows(ServiceException.class,()->service.preview(166L,adjustment,target));a.setDeleted(true);assertThrows(ServiceException.class,()->service.preview(166L,adjustment,target));}
    @Test void unrelatedBatchCannotBecomeAffected(){single();fifo.readDocumentConsumptions(166L,"material_requisition",14L).get(0).setBatchId(8L);when(query.batch(166L,8L)).thenReturn(batch(8L,"1"));assertThrows(ServiceException.class,()->service.preview(166L,adjustment,target));}
    @Test void missingOrUnlinkedOutboundLedgerFails(){single();when(fifo.readDocumentLedgers(166L,"material_requisition",14L)).thenReturn(Collections.emptyList());assertThrows(ServiceException.class,()->service.preview(166L,adjustment,target));single();fifo.readDocumentConsumptions(166L,"material_requisition",14L).get(0).setStockLedgerId(null);assertThrows(ServiceException.class,()->service.preview(166L,adjustment,target));}
    @Test void deletedOrReversedOutboundLedgerFails(){single();ProjectStockLedgerDO ledger=fifo.readDocumentLedgers(166L,"material_requisition",14L).get(0);ledger.setDeleted(true);assertThrows(ServiceException.class,()->service.preview(166L,adjustment,target));ledger.setDeleted(false);ledger.setReverseFlag(true);assertThrows(ServiceException.class,()->service.preview(166L,adjustment,target));ledger.setReverseFlag(false);when(mapper.reversals(eq(166L),anyList())).thenReturn(1);assertThrows(ServiceException.class,()->service.preview(166L,adjustment,target));}
    @Test void queryDeniesBeforeReadingAnyBusinessFacts(){
        ProjectStockCostAdjustmentQueryService entry=new ProjectStockCostAdjustmentQueryService();PermissionApi permission=mock(PermissionApi.class);
        ReflectionTestUtils.setField(entry,"permissionApi",permission);ReflectionTestUtils.setField(entry,"mapper",query);ReflectionTestUtils.setField(entry,"impactPreviewService",service);
        TenantContextHolder.setTenantId(166L);assertThrows(ServiceException.class,()->entry.get(1L,8L));verifyNoInteractions(mapper,query,fifo,costs,companies);
    }
    @Test void activeQueryIncludesPreviewButRejectedDoesNotRecompute(){
        ProjectStockCostAdjustmentQueryService entry=new ProjectStockCostAdjustmentQueryService();PermissionApi permission=mock(PermissionApi.class);when(permission.hasAnyPermissions(eq(8L),anyString())).thenReturn(true);
        ReflectionTestUtils.setField(entry,"permissionApi",permission);ReflectionTestUtils.setField(entry,"mapper",query);ReflectionTestUtils.setField(entry,"impactPreviewService",service);ReflectionTestUtils.setField(entry,"adminUserApi",mock(AdminUserApi.class));
        when(query.find(166L,1L)).thenReturn(adjustment);when(query.batch(166L,7L)).thenReturn(target);when(query.vouchers(166L,1L)).thenReturn(Collections.emptyList());when(query.impacts(166L,1L)).thenReturn(Collections.emptyList());when(query.logs(166L,1L)).thenReturn(Collections.emptyList());
        TenantContextHolder.setTenantId(166L);assertNotNull(entry.get(1L,8L).getImpactPreview());adjustment.setStatus("rejected");assertNull(entry.get(1L,8L).getImpactPreview());verify(mapper,times(1)).affected(166L,7L);
    }
    @Test void postedQueryKeepsSavedResultsInsteadOfRecomputingWithTodaysConsumptions(){
        ProjectStockCostAdjustmentQueryService entry=new ProjectStockCostAdjustmentQueryService();PermissionApi permission=mock(PermissionApi.class);when(permission.hasAnyPermissions(eq(8L),anyString())).thenReturn(true);
        ReflectionTestUtils.setField(entry,"permissionApi",permission);ReflectionTestUtils.setField(entry,"mapper",query);ReflectionTestUtils.setField(entry,"impactPreviewService",service);ReflectionTestUtils.setField(entry,"adminUserApi",mock(AdminUserApi.class));
        adjustment.setStatus("posted");adjustment.setInboundQty(BigDecimal.TEN);adjustment.setFinanceUserId(8L);adjustment.setFinanceTime(java.time.LocalDateTime.of(2026,1,1,10,0));
        ProjectStockCostVoucherDO red=new ProjectStockCostVoucherDO(),blue=new ProjectStockCostVoucherDO();
        red.setVoucherType("RED");red.setQuantity(BigDecimal.TEN.negate());red.setUnitPrice(BigDecimal.ONE);red.setAmount(BigDecimal.TEN.negate());red.setBatchId(7L);
        blue.setVoucherType("BLUE");blue.setQuantity(BigDecimal.TEN);blue.setUnitPrice(BigDecimal.TEN);blue.setAmount(new BigDecimal("100"));blue.setBatchId(7L);
        ProjectStockCostAdjustmentQueryMapper.LogRow log=new ProjectStockCostAdjustmentQueryMapper.LogRow();log.setActionType("stock_cost_post");log.setBeforeJson("{}");log.setAfterJson("{\"affectedRequisitionIds\":[]}");
        when(query.find(166L,1L)).thenReturn(adjustment);when(query.batch(166L,7L)).thenReturn(target);when(query.vouchers(166L,1L)).thenReturn(Arrays.asList(red,blue));when(query.impacts(166L,1L)).thenReturn(Collections.emptyList());when(query.logs(166L,1L)).thenReturn(Collections.singletonList(log));
        TenantContextHolder.setTenantId(166L);Detail result=entry.get(1L,8L);assertNull(result.getImpactPreview());assertTrue(result.getImpacts().isEmpty());assertEquals(2,result.getVouchers().size());verifyNoInteractions(mapper,fifo,costs,companies);
    }
    @Test void discoverySqlRestrictsTenantAndBatchAndKeepsInvalidRowsForExplicitFailure() throws Exception {
        Class.forName("org.h2.Driver");
        try(java.sql.Connection connection=java.sql.DriverManager.getConnection("jdbc:h2:mem:impactPreview;MODE=MySQL","sa","");java.sql.Statement statement=connection.createStatement()){
            statement.execute("CREATE TABLE project_stock_batch_consumption(id BIGINT, tenant_id BIGINT,batch_id BIGINT,deleted BOOLEAN)");
            statement.execute("INSERT INTO project_stock_batch_consumption VALUES(1,166,7,false),(2,166,7,true),(3,167,7,false),(4,166,8,false)");
            String sql=ProjectStockCostImpactPreviewMapper.class.getMethod("affected",Long.class,Long.class).getAnnotation(org.apache.ibatis.annotations.Select.class).value()[0].replace("#{tenant}","?").replace("#{batchId}","?");
            try(java.sql.PreparedStatement query=connection.prepareStatement(sql)){query.setLong(1,166);query.setLong(2,7);try(java.sql.ResultSet rows=query.executeQuery()){assertTrue(rows.next());assertEquals(1,rows.getLong("id"));assertTrue(rows.next());assertEquals(2,rows.getLong("id"));assertFalse(rows.next());}}
            statement.execute("CREATE TABLE project_stock_ledger(id BIGINT,tenant_id BIGINT,reverse_source_id BIGINT,deleted BOOLEAN)");
            statement.execute("INSERT INTO project_stock_ledger VALUES(1,166,1001,true),(2,167,1001,false),(3,166,1002,false)");
            String reversalSql=String.join(" ",ProjectStockCostImpactPreviewMapper.class.getMethod("reversals",Long.class,List.class).getAnnotation(org.apache.ibatis.annotations.Select.class).value());
            Map<String,Object> params=new HashMap<>();params.put("tenant",166L);params.put("ids",Collections.singletonList(1001L));
            String bound=new org.apache.ibatis.scripting.xmltags.XMLLanguageDriver().createSqlSource(new org.apache.ibatis.session.Configuration(),reversalSql,Map.class).getBoundSql(params).getSql();
            try(java.sql.PreparedStatement query=connection.prepareStatement(bound)){query.setLong(1,166);query.setLong(2,1001);try(java.sql.ResultSet rows=query.executeQuery()){assertTrue(rows.next());assertEquals(1,rows.getInt(1));}}
        }
    }
}
