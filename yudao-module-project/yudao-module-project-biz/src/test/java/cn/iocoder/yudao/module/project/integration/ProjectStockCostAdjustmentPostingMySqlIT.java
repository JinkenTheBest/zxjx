package cn.iocoder.yudao.module.project.integration;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentPostingDTO.*;

class ProjectStockCostAdjustmentPostingMySqlIT extends ProjectStockCostAdjustmentPostingMySqlSupport {
    @Test void completeProjectAndCompanyHistoricalCostsRepriceWithoutPhysicalMovement(){
        Map<String,Object> before=snapshot();assertEquals(Result.POSTED,post(1,0));
        amount("270","SELECT amount FROM project_cost_ledger WHERE id=2000");amount("480","SELECT amount FROM project_company_cost WHERE id=3000");
        amount("270","SELECT total_cost_amount FROM project_base WHERE id=100");amount("730","SELECT profit_amount FROM project_base WHERE id=100");
        amount("400","SELECT before_remaining_amount FROM project_stock_cost_adjustment WHERE id=1");amount("480","SELECT after_remaining_amount FROM project_stock_cost_adjustment WHERE id=1");
        assertEquals("2025-12-31",jdbc.queryForObject("SELECT CAST(occur_date AS CHAR) FROM project_cost_ledger WHERE id=2000",String.class));
        assertEquals("2025-12-31",jdbc.queryForObject("SELECT CAST(occur_date AS CHAR) FROM project_company_cost WHERE id=3000",String.class));
        Map<String,Object> after=snapshot();for(String table:Arrays.asList("project_stock_ledger","project_stock_batch_consumption","project_stock_balance","project_material","project_purchase_inbound","project_purchase_inbound_item"))assertEquals(before.get(table),after.get(table),table);
        amount("40","SELECT remaining_qty FROM project_stock_batch WHERE id=10");amount("10","SELECT original_unit_price FROM project_stock_batch WHERE id=10");
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_voucher",Integer.class));assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_impact",Integer.class));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM project_operation_log",Integer.class));
        Map<String,Object> companyBefore=((List<Map<String,Object>>)before.get("project_company_cost")).get(0),companyAfter=((List<Map<String,Object>>)after.get("project_company_cost")).get(0);companyBefore.remove("amount");companyAfter.remove("amount");assertEquals(companyBefore,companyAfter);
    }
    @Test void replaySurvivesLaterLegalPriceChangeAndKeepsOriginalAudit(){
        assertEquals(Result.POSTED,post(1,0));adjustment(2,10,"14",1,"12");assertEquals(Result.POSTED,post(2,1));Map<String,Object> before=snapshot();
        assertEquals(Result.REPLAYED,post(1,0));assertEquals(before,snapshot());amount("310","SELECT amount FROM project_cost_ledger WHERE id=2000");amount("560","SELECT amount FROM project_company_cost WHERE id=3000");
    }
    @Test void staleCheckReturnsWarehouseAndRetainsFullAuditNotFinancialFacts(){
        adjustment(2,10,"11",0,"10");post(1,0);assertEquals(Result.RECHECK_REQUIRED,post(2,0));
        assertEquals("warehouse_pending",jdbc.queryForObject("SELECT status FROM project_stock_cost_adjustment WHERE id=2",String.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_voucher WHERE adjustment_id=2",Integer.class));
        assertTrue(jdbc.queryForObject("SELECT after_snapshot FROM project_operation_log WHERE biz_id=2",String.class).contains("latestUnitPrice"));
        amount("10","SELECT checked_unit_price FROM project_stock_cost_adjustment WHERE id=2");amount("11","SELECT target_unit_price FROM project_stock_cost_adjustment WHERE id=2");
    }
    @Test void everyWriteNodeFailureRollsBackWholeTransaction(){
        for(String pair:Arrays.asList("INSERT project_stock_cost_voucher","UPDATE project_cost_ledger","UPDATE project_company_cost","UPDATE project_base","INSERT project_stock_cost_impact","INSERT project_stock_batch_price_revision","UPDATE project_stock_batch","UPDATE project_stock_cost_adjustment","INSERT project_operation_log")){
            String[] parts=pair.split(" ");Map<String,Object> before=snapshot();jdbc.execute("CREATE TRIGGER ph2034_a2_fail BEFORE "+parts[0]+" ON "+parts[1]+" FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='A2真实写入故障'");
            try{assertThrows(RuntimeException.class,()->post(1,0),pair);assertEquals(before,snapshot(),pair);}finally{jdbc.execute("DROP TRIGGER ph2034_a2_fail");}
        }
    }
    @Test void tenantAndOriginalDepartmentQueryRemainRestricted(){
        assertNull(m(cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper.class).selectById(21L));
        Map<String,Object> before=snapshot();login(2);assertThrows(RuntimeException.class,()->post(1,0));assertEquals(before,snapshot());login(1);assertEquals(Result.POSTED,post(1,0));
        assertNull(m(cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper.class).selectById(21L));
    }
    @Test void outerTransactionCannotUseExecutorAndCoreRequiresTransaction(){
        assertThrows(RuntimeException.class,()->core.postInTransaction(command(1,0)));
        new TransactionTemplate(tx).execute(s->{assertThrows(RuntimeException.class,()->post(1,0));return null;});
        assertEquals("finance_pending",jdbc.queryForObject("SELECT status FROM project_stock_cost_adjustment WHERE id=1",String.class));
    }
    @Test void rejectedReasonAndStaleRoundDoNotWrite(){
        Map<String,Object> before=snapshot();Command c=command(1,0);c.setCheckRound(2);assertThrows(RuntimeException.class,()->executor.execute(c));assertEquals(before,snapshot());
    }
    @Test void firstRevisionUniqueConflictRollsBackInsteadOfReusingExistingAudit(){
        jdbc.update("INSERT INTO project_cost_revision(ledger_id,revision_key,before_amount,after_amount,reason,tenant_id) VALUES(2000,'stock-cost:1:requisition:21',230,270,'正式价格核定',1)");
        Map<String,Object> before=snapshot();rejected(()->post(1,0),"成本修订失败");assertEquals(before,snapshot());
    }
    @Test void zeroOriginalPriceAndEightDigitNewPricePersistFullAmounts(){
        jdbc.update("UPDATE project_purchase_inbound_item SET unit_price=0,amount=0 WHERE id=10");
        jdbc.update("UPDATE project_stock_batch SET original_unit_price=0,effective_unit_price=0 WHERE id=10");
        jdbc.update("UPDATE project_stock_ledger SET unit_price=0,amount=0 WHERE id IN(10,1000,1002)");
        jdbc.update("UPDATE project_stock_batch_consumption SET unit_price=0,amount=0 WHERE batch_id=10");
        jdbc.update("UPDATE project_cost_ledger SET amount=30 WHERE id=2000");jdbc.update("UPDATE project_company_cost SET amount=0 WHERE id=3000");
        jdbc.update("UPDATE project_stock_cost_adjustment SET original_unit_price=0,checked_unit_price=0,target_unit_price=1.23456789 WHERE id=1");
        Map<String,Object> before=snapshot();assertEquals(Result.POSTED,post(1,0));
        amount("54.69","SELECT amount FROM project_cost_ledger WHERE id=2000");amount("49.38","SELECT amount FROM project_company_cost WHERE id=3000");
        amount("123.456789","SELECT amount FROM project_stock_cost_voucher WHERE voucher_type='BLUE'");amount("0","SELECT amount FROM project_stock_cost_voucher WHERE voucher_type='RED'");
        amount("49.3827156","SELECT after_remaining_amount FROM project_stock_cost_adjustment WHERE id=1");
        assertEquals(before.get("project_stock_ledger"),snapshot().get("project_stock_ledger"));assertEquals(before.get("project_stock_batch_consumption"),snapshot().get("project_stock_batch_consumption"));
    }
    @Test void reason500PersistsWithoutTruncation(){String reason=String.join("",Collections.nCopies(500,"因"));jdbc.update("UPDATE project_stock_cost_adjustment SET reason=? WHERE id=1",reason);assertEquals(Result.POSTED,post(1,0));assertEquals(reason,jdbc.queryForObject("SELECT reason FROM project_cost_revision",String.class));assertEquals(reason,jdbc.queryForObject("SELECT reason FROM project_stock_batch_price_revision",String.class));}
    @Test void reason501RejectsBeforeAnyWrite(){jdbc.update("UPDATE project_stock_cost_adjustment SET reason=? WHERE id=1",String.join("",Collections.nCopies(501,"因")));Map<String,Object> before=snapshot();rejected(()->post(1,0),"调整原因必须为1至500个字符");assertEquals(before,snapshot());}
    @Test void missingEntireImpactMustNotReplaySuccessfully(){
        post(1,0);jdbc.update("DELETE FROM project_stock_cost_impact WHERE requisition_id=22");Map<String,Object> before=snapshot();
        rejected(()->post(1,0),"库存成本调整入账失败");assertEquals(before,snapshot());
    }
    @Test void extraImpactWithoutOriginalConsumptionIsRejected(){
        post(1,0);requisition(23,null);jdbc.update("INSERT INTO project_stock_cost_impact(adjustment_id,requisition_id,requisition_no,owner_type,project_id,cost_ledger_id,source_type,source_id,occur_date,consumed_qty,before_calculation_amount,after_calculation_amount,before_amount,after_amount,difference_amount,operator_user_id,operate_time,tenant_id) SELECT adjustment_id,23,'REQ23',owner_type,project_id,cost_ledger_id,source_type,23,occur_date,consumed_qty,before_calculation_amount,after_calculation_amount,before_amount,after_amount,difference_amount,operator_user_id,operate_time,tenant_id FROM project_stock_cost_impact WHERE requisition_id=22");
        Map<String,Object> before=snapshot();rejected(()->post(1,0),"原领料影响集合缺失或存在额外记录");assertEquals(before,snapshot());
    }
    @Test void deletedImpactIsRejected(){post(1,0);jdbc.update("UPDATE project_stock_cost_impact SET deleted=1 WHERE requisition_id=22");Map<String,Object> before=snapshot();rejected(()->post(1,0),"原领料影响快照不一致");assertEquals(before,snapshot());}
    @Test void missingPriceHistoryIsRejected(){post(1,0);jdbc.update("DELETE FROM project_stock_batch_price_revision");Map<String,Object> before=snapshot();rejected(()->post(1,0),"原价格修订不完整");assertEquals(before,snapshot());}
    @Test void missingVoucherIsRejected(){post(1,0);jdbc.update("DELETE FROM project_stock_cost_voucher WHERE voucher_type='RED'");Map<String,Object> before=snapshot();rejected(()->post(1,0),"原红蓝凭证不完整");assertEquals(before,snapshot());}
    @Test void originalConsumptionAmountConflictIsRejected(){jdbc.update("UPDATE project_stock_batch_consumption SET amount=amount+1 WHERE id=1000");Map<String,Object> before=snapshot();rejected(()->post(1,0),"领料耗用与原流水关联、数量或金额不一致");assertEquals(before,snapshot());}
    @Test void actualOperatorRatherThanLoginUserOwnsAllNewAudit(){Command c=command(1,0);c.setOperatorUserId(777L);assertEquals(Result.POSTED,executor.execute(c));assertEquals("777",jdbc.queryForObject("SELECT creator FROM project_cost_revision",String.class));assertEquals(777L,jdbc.queryForObject("SELECT finance_user_id FROM project_stock_cost_adjustment",Long.class));assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM project_stock_cost_impact WHERE operator_user_id<>777",Integer.class));}
    @Test void actualOperatorAuditWorksWithTenantAndNoLoginUser(){org.springframework.security.core.context.SecurityContextHolder.clearContext();Command c=command(1,0);c.setOperatorUserId(778L);assertEquals(Result.POSTED,executor.execute(c));assertEquals("778",jdbc.queryForObject("SELECT creator FROM project_cost_revision",String.class));assertEquals(778L,jdbc.queryForObject("SELECT finance_user_id FROM project_stock_cost_adjustment",Long.class));}
    @Test void missingPostingAuditIsRejected(){post(1,0);jdbc.update("DELETE FROM project_operation_log");Map<String,Object> before=snapshot();rejected(()->post(1,0),"原入账操作审计缺失或重复");assertEquals(before,snapshot());}
    @Test void duplicatePostingAuditIsRejected(){post(1,0);jdbc.update("INSERT INTO project_operation_log(object_code,biz_id,action_type,action_name,reason,operator_user_id,operate_time,before_snapshot,after_snapshot,tenant_id) SELECT object_code,biz_id,action_type,action_name,reason,operator_user_id,operate_time,before_snapshot,after_snapshot,tenant_id FROM project_operation_log");Map<String,Object> before=snapshot();rejected(()->post(1,0),"原入账操作审计缺失或重复");assertEquals(before,snapshot());}
    @Test void fullPrecisionSnapshotSurvivesJsonMapAndReplay(){
        jdbc.update("UPDATE project_base SET received_amount=10000000000 WHERE id=100");
        jdbc.update("UPDATE project_stock_cost_adjustment SET target_unit_price=12345678.12345678 WHERE id=1");assertEquals(Result.POSTED,post(1,0));
        Map<String,Object> before=snapshot();assertEquals(Result.REPLAYED,post(1,0));assertEquals(before,snapshot());
        assertTrue(jdbc.queryForObject("SELECT after_snapshot FROM project_operation_log",String.class).contains("\"afterAmount\": \"1234567812.345678000000\"")
                || jdbc.queryForObject("SELECT after_snapshot FROM project_operation_log",String.class).contains("\"afterAmount\":\"1234567812.345678000000\""));
    }
    @Test void originalPriceRevisionCreatorAndTimeCannotBeRewritten(){
        post(1,0);jdbc.update("UPDATE project_stock_batch_price_revision SET creator='99'");Map<String,Object> changed=snapshot();rejected(()->post(1,0),"原价格修订与入账快照不一致");assertEquals(changed,snapshot());
        jdbc.update("UPDATE project_stock_batch_price_revision SET creator='8',create_time=DATE_ADD(create_time,INTERVAL 1 SECOND)");changed=snapshot();rejected(()->post(1,0),"原价格修订与入账快照不一致");assertEquals(changed,snapshot());
    }
}
