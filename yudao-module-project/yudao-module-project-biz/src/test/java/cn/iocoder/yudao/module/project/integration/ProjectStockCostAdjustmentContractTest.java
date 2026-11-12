package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ProjectStockCostAdjustmentContractTest extends ProjectStockCostAdjustmentMySqlSupport {
    @Test void exactSnapshotsRoundTripThroughProductionMappers() throws Exception {
        migrate();mappers();Object header=adjustment("R1");assertEquals(1,mapper("Adjustment").insert(header));Long id=(Long)get(header,"id");Object read=mapper("Adjustment").selectById(id);
        assertEquals("原料名",get(read,"materialName"));assertEquals("原规格",get(read,"specModel"));decimal("100.1234",get(read,"inboundQty"));decimal("12.12345678",get(read,"targetUnitPrice"));decimal("0",get(read,"originalUnitPrice"));
        for(String f:Arrays.asList("checkedUnitPrice","checkedPriceVersion","checkerUserId","checkTime","financeUserId","financeTime","beforeAmount","afterAmount","remainingQty","processInstanceId"))assertNull(get(read,f),f);
        mapper("Voucher").insert(voucher(id,"RED","-100.1234","10.12345678","-1013.594912566652"));mapper("Voucher").insert(voucher(id,"BLUE","100.1234","12.12345678","1213.841712566652"));
        List<?> pair=facts("Voucher",id);assertEquals(2,pair.size());BigDecimal qty=BigDecimal.ZERO,amount=BigDecimal.ZERO;
        for(Object fact:pair){BigDecimal q=(BigDecimal)get(fact,"quantity"),p=(BigDecimal)get(fact,"unitPrice"),a=(BigDecimal)get(fact,"amount");assertEquals(0,q.multiply(p).compareTo(a));qty=qty.add(q);amount=amount.add(a);assertEquals(11L,get(fact,"sourceDocumentId"));}
        decimal("0",qty);decimal("200.2468",amount);Object effect=impact(id,"company",null);mapper("Impact").insert(effect);Object saved=mapper("Impact").selectById((Long)get(effect,"id"));
        assertNull(get(saved,"projectId"));assertEquals(LocalDate.of(2025,12,31),get(saved,"occurDate"));decimal("720.987654321098",get(saved,"afterCalculationAmount"));decimal("720.99",get(saved,"afterAmount"));assertEquals(1,facts("Impact",id).size());
    }
    @Test void tenantKeysConflictWithinTenantAndRemainIndependentAcrossTenants() throws Exception {
        migrate();mappers();Object first=adjustment("same");mapper("Adjustment").insert(first);Long id=(Long)get(first,"id");Object duplicate=adjustment("same");set(duplicate,"adjustmentNo","CA-other");assertTrue(assertThrows(Exception.class,()->mapper("Adjustment").insert(duplicate)).getMessage().contains("uk_stock_cost_request"));
        assertEquals("真实批次正式调价",get(mapper("Adjustment").selectById(id),"reason"));Object red=voucher(id,"RED","-100","0","0");mapper("Voucher").insert(red);assertTrue(assertThrows(Exception.class,()->mapper("Voucher").insert(voucher(id,"RED","-100","1","-100"))).getMessage().contains("uk_stock_cost_voucher_kind"));decimal("0",get(mapper("Voucher").selectById((Long)get(red,"id")),"unitPrice"));
        Object effect=impact(id,"project",100L);mapper("Impact").insert(effect);assertTrue(assertThrows(Exception.class,()->mapper("Impact").insert(impact(id,"project",100L))).getMessage().contains("uk_stock_cost_impact_source"));
        TenantContextHolder.setTenantId(2L);assertNull(mapper("Adjustment").selectById(id));assertNull(mapper("Voucher").selectById((Long)get(red,"id")));assertNull(mapper("Impact").selectById((Long)get(effect,"id")));assertTrue(facts("Voucher",id).isEmpty());assertTrue(facts("Impact",id).isEmpty());
        assertEquals(1,mapper("Adjustment").insert(adjustment("same")));assertEquals(1,mapper("Voucher").insert(voucher(id,"RED","-100","0","0")));assertEquals(1,mapper("Impact").insert(impact(id,"project",100L)));assertEquals(1,facts("Voucher",id).size());
    }
    @Test void invalidValuationFactsCannotBecomePersistedTruth() throws Exception {
        migrate();mappers();Object h=adjustment("invalid");set(h,"targetUnitPrice",d("0"));assertTrue(assertThrows(Exception.class,()->mapper("Adjustment").insert(h)).getMessage().contains("ck_stock_cost_target"));set(h,"targetUnitPrice",d("1"));mapper("Adjustment").insert(h);Long id=(Long)get(h,"id");
        assertTrue(assertThrows(Exception.class,()->mapper("Voucher").insert(voucher(id,"RED","100","1","100"))).getMessage().contains("ck_stock_cost_voucher_value"));assertTrue(assertThrows(Exception.class,()->mapper("Voucher").insert(voucher(id,"BLUE","100","1","99"))).getMessage().contains("ck_stock_cost_voucher_value"));assertTrue(assertThrows(Exception.class,()->mapper("Voucher").insert(voucher(id,"BLUE","100","0","0"))).getMessage().contains("ck_stock_cost_voucher_value"));
        Object e=impact(id,"company",123L);assertTrue(assertThrows(Exception.class,()->mapper("Impact").insert(e)).getMessage().contains("ck_stock_cost_impact_owner"));set(e,"projectId",null);set(e,"differenceAmount",d("1"));assertTrue(assertThrows(Exception.class,()->mapper("Impact").insert(e)).getMessage().contains("ck_stock_cost_impact_amount"));assertEquals(0,facts("Voucher",id).size());assertEquals(0,facts("Impact",id).size());
    }
    @Test void explicitStatesDoNotAddUnapprovedWorkflowStates() throws Exception {
        Class<?> state=Class.forName(PREFIX+"enums.ProjectStockCostAdjustmentStatusEnum");Set<String> values=new HashSet<>();for(Object value:state.getEnumConstants())values.add((String)state.getMethod("getStatus").invoke(value));
        assertEquals(new HashSet<>(Arrays.asList("draft","warehouse_pending","finance_pending","posted","rejected")),values);
    }

    @Test void completeHeaderSnapshotPersistsWithoutInventingAWorkflow() throws Exception {
        migrate();mappers();Object value=adjustment("snapshot");
        set(value,"status","posted");set(value,"checkRound",2);set(value,"checkedPriceVersion",3);set(value,"checkedUnitPrice",d("10.12345678"));
        set(value,"checkerUserId",191L);set(value,"checkTime",java.time.LocalDateTime.of(2026,10,28,10,0));set(value,"financeUserId",188L);set(value,"financeTime",java.time.LocalDateTime.of(2026,10,29,14,0));
        set(value,"beforeUnitPrice",d("10.12345678"));set(value,"beforeAmount",d("1013.594912566652"));set(value,"afterAmount",d("1213.841712566652"));set(value,"differenceAmount",d("200.246800000000"));
        set(value,"remainingQty",d("40.0000"));set(value,"beforeRemainingAmount",d("404.938271200000"));set(value,"afterRemainingAmount",d("484.938271200000"));
        set(value,"processDefinitionKey","stock_cost_adjustment");set(value,"processInstanceId","fixture-process");mapper("Adjustment").insert(value);
        Object saved=mapper("Adjustment").selectById((Long)get(value,"id"));
        for(String field:Arrays.asList("status","checkRound","checkedPriceVersion","checkedUnitPrice","checkerUserId","checkTime","financeUserId","financeTime","beforeUnitPrice","beforeAmount","afterAmount","differenceAmount","remainingQty","beforeRemainingAmount","afterRemainingAmount","processDefinitionKey","processInstanceId")) {
            if(get(value,field) instanceof BigDecimal)assertEquals(0,((BigDecimal)get(value,field)).compareTo((BigDecimal)get(saved,field)),field);else assertEquals(get(value,field),get(saved,field),field);
        }
        Object mapper=mapper("Adjustment");assertNotNull(mapper.getClass().getMethod("selectByRequestKey",Long.class,String.class).invoke(mapper,1L,"snapshot"));
        TenantContextHolder.setTenantId(2L);assertNull(mapper.getClass().getMethod("selectByRequestKey",Long.class,String.class).invoke(mapper,1L,"snapshot"));
    }

    @Test void fullWidthSourceBatchLabelsRoundTripWithoutTruncation() throws Exception {
        migrate();mappers();Object value=adjustment("full-width");
        String[] fields={"warehouseName","materialName","specModel","unit"};
        String[] columns={"warehouse_name","material_name","spec_model","unit"};
        String[] labels={"仓","料","规","件"};int[] widths={200,255,200,64};
        for(int i=0;i<fields.length;i++) {
            assertEquals(Integer.valueOf(widths[i]),jdbc.queryForObject("SELECT CHARACTER_MAXIMUM_LENGTH FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_stock_batch' AND COLUMN_NAME=?",Integer.class,columns[i]),columns[i]);
            set(value,fields[i],String.join("",Collections.nCopies(widths[i]-1,labels[i]))+"末");
        }
        assertEquals(1,mapper("Adjustment").insert(value));Object saved=mapper("Adjustment").selectById((Long)get(value,"id"));
        for(int i=0;i<fields.length;i++) {
            assertEquals(get(value,fields[i]),get(saved,fields[i]),fields[i]);
            assertEquals(widths[i],((String)get(saved,fields[i])).length(),fields[i]);
        }
    }
}
