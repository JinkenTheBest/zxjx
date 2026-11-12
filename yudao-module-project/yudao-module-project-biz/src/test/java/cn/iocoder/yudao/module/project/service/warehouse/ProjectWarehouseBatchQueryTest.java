package cn.iocoder.yudao.module.project.service.warehouse;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectWarehouseBatchQueryTest extends ProjectWarehouseBatchQuerySupport {
    @Test void reversedProductConsumptionKeepsOriginalAndReportsNetZero()throws Exception{
        reversedProduct();Object d=detail("106");decimal("0",get(d,"consumedQty"));
        Object use=rows(d,"consumptions").get(0);decimal("2",get(use,"qty"));decimal("4",get(use,"amount"));
        Object reverse=get(use,"reversal");assertNotNull(reverse);assertEquals("807",get(reverse,"stockLedgerId"));assertEquals("806",get(reverse,"reverseSourceId"));assertEquals("人员50",get(reverse,"operatorName"));
        Object row=rows(page("11","71",1,20),"list").stream().filter(r->"106".equals(get(r,"batchId"))).findFirst().get();decimal("0",get(row,"consumedQty"));
    }
    @Test void duplicateReverseRelationshipCannotSilentlyHideConsumption()throws Exception{
        reversedProduct();jdbc.update("INSERT INTO project_stock_ledger(id,material_id,project_id,biz_type,biz_id,biz_item_id,direction,warehouse_code,change_qty,unit_price,amount,reverse_flag,reverse_source_id,creator,create_time,tenant_id) SELECT 808,material_id,project_id,biz_type,biz_id,biz_item_id,direction,warehouse_code,change_qty,unit_price,amount,reverse_flag,reverse_source_id,creator,create_time,tenant_id FROM project_stock_ledger WHERE id=807");failure("事实",()->detail("106"));
    }
    private void reversedProduct(){
        batch(106,1,11,"WA",506,906,"product_inbound","8","8","2");ledger(806,1,"WA","out","product_outbound",706,716,"-2");
        jdbc.update("UPDATE project_stock_ledger SET unit_price=2,amount=4 WHERE id=806");consumption(206,106,806,"product_outbound",706,716,"2","2");
        jdbc.update("INSERT INTO project_product_outbound(id,outbound_no,outbound_date,confirm_user_id,confirm_time,project_id,tenant_id) VALUES(706,'CK-706','2026-10-04',50,'2026-10-05 13:14:15',99,1)");
        jdbc.update("UPDATE project_product_outbound SET status='reversed' WHERE id=706");
        ledger(807,1,"WA","in","product_outbound",706,716,"2");jdbc.update("UPDATE project_stock_ledger SET unit_price=2,amount=4,reverse_flag=1,reverse_source_id=806,creator='50' WHERE id=807");
    }
    @Test void restrictedAdminReadsExactDatesSnapshotsAndRealConsumption() throws Exception {
        assertNull(((ProjectStockLedgerMapper)mapper("material.ProjectStockLedgerMapper")).selectById(901L));
        Object page=page("11","71",1,1); assertEquals(2L,get(page,"total"));assertEquals(1,rows(page,"list").size());
        Object row=rows(page,"list").get(0);assertTrue(get(row,"batchId") instanceof String);
        assertEquals("2026-09-30",get(row,"sourceBusinessDate"));assertEquals("2026-10-01 10:11:12",get(row,"inboundTime"));
        Object detail=detail("101");decimal("20",get(detail,"consumedQty"));decimal("0",get(detail,"remainingQty"));
        decimal("99",get(detail,"currentStock"));decimal("88",get(detail,"availableStock"));
        assertEquals("人员40",get(detail,"operatorName"));assertEquals("RK-001",get(detail,"sourceDocumentNo"));
        Object use=rows(detail,"consumptions").get(0);assertEquals("LL-701",get(use,"sourceDocumentNo"));
        assertNull(get(use,"outboundDate"));assertEquals("2026-10-02 12:34:56",get(use,"outboundTime"));
        assertEquals("30",get(use,"operatorUserId"));decimal("30",get(use,"amount"));
        assertEquals("2026-10-02 12:34:56",get(use,"operateTime"));
        assertTrue(new ObjectMapper().valueToTree(detail).get("batchId").isTextual());
    }
    @Test void consumedQuantityUsesFactsInsteadOfSubtractingBalances()throws Exception{
        jdbc.update("UPDATE project_stock_batch SET remaining_qty=7 WHERE id=101");
        decimal("20",get(detail("101"),"consumedQty"));
    }
    @Test void originalPriceAndConsumptionSurviveEffectivePriceVersion()throws Exception{
        jdbc.update("UPDATE project_stock_batch SET effective_unit_price=2,price_version=1 WHERE id=101");
        jdbc.update("INSERT INTO project_stock_batch_price_revision(id,batch_id,version,cost_adjustment_id,before_unit_price,after_unit_price,reason,creator,create_time,tenant_id) VALUES(301,101,1,991,1.5,2,'正式价','40','2026-10-03 09:00:00',1)");
        Object d=detail("101");decimal("1.5",get(d,"originalUnitPrice"));decimal("2",get(d,"effectiveUnitPrice"));
        Object use=rows(d,"consumptions").get(0);decimal("1.5",get(use,"unitPrice"));decimal("30",get(use,"amount"));
        Object revision=rows(d,"priceRevisions").get(0);assertEquals("991",get(revision,"costAdjustmentId"));assertEquals("人员40",get(revision,"operatorName"));
    }
    @Test void realInitializationTypeAndConfirmationIdsAreRecognized()throws Exception{
        batch(105,1,11,"WA",505,905,"stock_initialization","4","4","1.23456789");
        Object d=detail("105");assertEquals("首次库存初始化",get(d,"sourceTypeName"));assertNull(get(d,"sourceDocumentNo"));assertNull(get(d,"sourceBusinessDate"));
        assertEquals("505",get(d,"sourceDocumentId"));decimal("1.23456789",get(d,"originalUnitPrice"));
        assertEquals("30",get(d,"operatorUserId"));assertEquals("2026-10-01 10:11:12",get(d,"operateTime"));
    }
    @Test void productInboundAndOutboundKeepBusinessDatesSeparateFromAudit()throws Exception{
        batch(106,1,11,"WA",506,906,"product_inbound","8","6","2.12345678");
        ledger(806,1,"WA","out","product_outbound",706,716,"-2");
        consumption(206,106,806,"product_outbound",706,716,"2","2.12345678");
        jdbc.update("INSERT INTO project_product_outbound(id,outbound_no,outbound_date,confirm_user_id,confirm_time,project_id,tenant_id) VALUES(706,'CK-706','2026-10-04',50,'2026-10-05 13:14:15',99,1)");
        Object d=detail("106");assertEquals("验收入库",get(d,"sourceTypeName"));assertEquals("2026-09-30",get(d,"sourceBusinessDate"));
        Object use=rows(d,"consumptions").get(0);assertEquals("CK-706",get(use,"sourceDocumentNo"));assertEquals("2026-10-04",get(use,"outboundDate"));
        assertEquals("2026-10-05 13:14:15",get(use,"outboundTime"));assertEquals("人员50",get(use,"operatorName"));decimal("4.24691356",get(use,"amount"));
    }
    @Test void absentBusinessDatesStayNullInsteadOfUsingCreationTime()throws Exception{
        jdbc.update("UPDATE project_purchase_inbound SET inbound_date=NULL WHERE id=1501");
        Object d=detail("101");assertNull(get(d,"sourceBusinessDate"));assertEquals("2026-10-01 10:11:12",get(d,"operateTime"));
    }
    @Test void nullableFieldsRemainExplicitNullWithProductionJsonSerializer()throws Exception{
        batch(105,1,11,"WA",505,905,"stock_initialization","4","4","1.23456789");
        com.fasterxml.jackson.databind.JsonNode json=JsonUtils.getObjectMapper().valueToTree(detail("105"));
        assertTrue(json.has("sourceDocumentNo"),"初始化无单号仍须显式返回null");assertTrue(json.get("sourceDocumentNo").isNull());
        assertTrue(json.has("sourceBusinessDate"));assertTrue(json.get("sourceBusinessDate").isNull());
        assertTrue(json.has("purchasePlanItemId"));assertTrue(json.get("purchasePlanItemId").isNull());
        json=JsonUtils.getObjectMapper().valueToTree(detail("101"));
        assertTrue(json.get("consumptions").get(0).has("outboundDate"));assertTrue(json.get("consumptions").get(0).get("outboundDate").isNull());
    }
    @Test void initializationRejectsForgedConfirmationKey()throws Exception{
        batch(105,1,11,"WA",505,905,"stock_initialization","4","4","1.23456789");
        jdbc.update("UPDATE project_stock_ledger SET biz_id=999 WHERE id=905");failure("来源",()->detail("105"));
    }
    @Test void initializationRejectsWrongConfirmationMaterial()throws Exception{
        batch(105,1,11,"WA",505,905,"stock_initialization","4","4","1.23456789");
        jdbc.update("UPDATE project_operation_log SET biz_id=72 WHERE id=505");failure("来源",()->detail("105"));
    }
    @Test void inactiveWarehouseStillAllowsHistoricalRead()throws Exception{
        jdbc.update("UPDATE project_warehouse SET status=1 WHERE id=11");assertEquals(2L,get(page("11","71",1,10),"total"));assertNotNull(detail("101"));
    }
    @Test void positiveLegacyBalanceDoesNotInventBatches()throws Exception{
        jdbc.update("UPDATE project_stock_batch SET deleted=1");Object result=page("11","71",1,10);assertEquals(0L,get(result,"total"));assertTrue(rows(result,"list").isEmpty());assertEquals(99,jdbc.queryForObject("SELECT current_qty FROM project_stock_balance WHERE id=1",Integer.class));
    }
    @Test void warehouseAndMaterialFiltersAreMandatoryAndExact()throws Exception{
        assertEquals(0L,get(page("12","71",1,10),"total"));assertEquals(0L,get(page("11","72",1,10),"total"));
        failure("当前仓库",()->call("getBatchDetail","12","101"));failure("物料",()->page("11","999",1,10));
    }
    @Test void tenantPluginAndExplicitPredicatesBothProtectReads()throws Exception{
        login(2L);failure("租户",()->detail("101"));
        Object facts=mapper("material.ProjectStockBatchFactsMapper");assertNull(facts.getClass().getMethod("selectLedger",Long.class,Long.class).invoke(facts,1L,901L));
        TenantContextHolder.setIgnore(true);failure("租户",()->detail("101"));
    }
    @Test void missingSourceDocumentFailsRatherThanReturningPartialList()throws Exception{
        jdbc.update("DELETE FROM project_purchase_inbound WHERE id=1501");failure("来源",()->detail("101"));failure("来源",()->page("11","71",1,10));
    }
    @Test void missingBalanceForExistingBatchFailsInsteadOfZero()throws Exception{
        jdbc.update("DELETE FROM project_stock_balance");failure("余额",()->detail("101"));
    }
    @Test void wrongMaterialLedgerDoesNotReturnMisleadingTrace()throws Exception{
        jdbc.update("UPDATE project_stock_ledger SET material_id=72 WHERE id=901");failure("来源",()->detail("101"));
    }
    @Test void actualTraceMissingLedgerBecomesSourceErrorNotMissingWarehouse()throws Exception{
        jdbc.update("DELETE FROM project_stock_ledger WHERE id=901");
        ServiceException ex=assertThrows(ServiceException.class,()->detail("101"));
        assertEquals("仓库批次查询失败：批次来源记录缺失或关联不一致",ex.getMessage());
    }
    @Test void actualTraceMissingPriceBecomesFiniteFactError()throws Exception{
        jdbc.update("UPDATE project_stock_batch_consumption SET unit_price=NULL WHERE id=201");
        ServiceException ex=assertThrows(ServiceException.class,()->detail("101"));
        assertEquals("仓库批次查询失败：批次事实记录不完整",ex.getMessage());
    }
    @Test void databaseFailureHasChineseNode()throws Exception{
        jdbc.execute("DROP TABLE project_purchase_inbound");failure("读取失败",()->detail("101"));
    }
    @Test void missingNamesRemainNullAndNameLookupIsBatched()throws Exception{
        when(users.getUserList(anyCollection())).thenReturn(Collections.emptyList());
        Object d=detail("101");assertNull(get(d,"operatorName"));verify(users,times(1)).getUserList(anyCollection());
    }
    @Test void userServiceFailureIsNotPretendedMissingName()throws Exception{
        when(users.getUserList(anyCollection())).thenThrow(new IllegalStateException("private backend details"));failure("人员",()->detail("101"));
    }
    @ParameterizedTest @ValueSource(strings={"0","-1","3.9","1e2","9223372036854775808","", " 11"})
    void invalidWarehouseIdRejectedByService(String id){failure("编号",()->call("getBatchDetail",id,"101"));}
    @Test void paginationRejectsInvalidValuesAndBeyondEndPreservesTotal()throws Exception{
        failure("分页",()->page("11","71",0,10));failure("分页",()->page("11","71",1,-1));failure("分页",()->page("11","71",1,201));
        Object result=page("11","71",4,1);assertEquals(2L,get(result,"total"));assertTrue(rows(result,"list").isEmpty());
    }
    @Test void longIdsAndTwelveDecimalAmountsNeverBecomeFloatingPoint()throws Exception{
        jdbc.update("UPDATE project_stock_batch SET id=9007199254740993 WHERE id=102");jdbc.update("UPDATE project_stock_batch_consumption SET batch_id=9007199254740993,qty=3.0001,unit_price=1.23456789,amount=3.703827126789 WHERE id=202");
        Object d=detail("9007199254740993");assertEquals("9007199254740993",get(d,"batchId"));decimal("3.703827126789",get(rows(d,"consumptions").get(0),"amount"));
    }
    private void failure(String reason,org.junit.jupiter.api.function.Executable action){ServiceException ex=assertThrows(ServiceException.class,action);assertTrue(ex.getMessage().startsWith("仓库批次查询失败"),ex.getMessage());assertTrue(ex.getMessage().contains(reason),ex.getMessage());assertFalse(ex.getMessage().contains("private backend"));}
}
