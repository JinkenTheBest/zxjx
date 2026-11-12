package cn.iocoder.yudao.module.project.integration;

import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ProjectStockCostAdjustmentMigrationMySqlIT extends ProjectStockCostAdjustmentMySqlSupport {
    @Test void freshAndRepeatedMigrationPreserveEveryExistingTableAndRow() throws Exception {
        jdbc.update("INSERT INTO project_stock_batch(id,source_type,source_id,source_document_id,purchase_plan_item_id,stock_ledger_id,warehouse_id,warehouse_code,warehouse_name,material_id,material_name,inbound_time,inbound_qty,remaining_qty,original_unit_price,effective_unit_price,price_version,tenant_id) SELECT 34001,'project_purchase_inbound',34002,34003,34004,34005,34006,'HIST-W34006','历史仓',34007,'历史材料','2025-12-01 10:00:00',100,40,10,12,1,1 WHERE NOT EXISTS(SELECT 1 FROM project_stock_batch WHERE id=34001)");
        jdbc.update("INSERT INTO project_stock_batch_consumption(id,batch_id,stock_ledger_id,biz_type,biz_id,biz_item_id,qty,unit_price,amount,price_version,tenant_id) SELECT 34008,34001,34009,'material_requisition',34010,34011,60,10,600,0,1 WHERE NOT EXISTS(SELECT 1 FROM project_stock_batch_consumption WHERE id=34008)");
        jdbc.update("INSERT INTO project_stock_batch_price_revision(id,batch_id,version,cost_adjustment_id,before_unit_price,after_unit_price,reason,tenant_id) SELECT 34012,34001,1,34013,10,12,'已存历史快照',1 WHERE NOT EXISTS(SELECT 1 FROM project_stock_batch_price_revision WHERE id=34012)");
        Map<String,Object> before=oldSnapshot();migrate();assertEquals(3,tableCount());assertEquals(before,oldSnapshot());migrate();assertEquals(before,oldSnapshot());
        byte[] base=Files.readAllBytes(Paths.get(".planning/ph2-034-stock-cost-20261029/a1/baseline/schema.sql")),now=Files.readAllBytes(Paths.get("db/schema.sql"));assertTrue(now.length>base.length);assertArrayEquals(base,Arrays.copyOf(now,base.length),"原schema必须逐字节保留");
        String appended=new String(Arrays.copyOfRange(now,base.length,now.length),StandardCharsets.UTF_8);assertTrue(appended.contains("project_stock_cost_adjustment"));assertFalse(appended.toUpperCase(Locale.ROOT).contains("ALTER TABLE"));
    }
    @Test void missingDependencyStopsBeforeCreatingAnything() throws Exception {
        jdbc.execute("RENAME TABLE project_stock_batch TO ph2034_batch_backup");try{Result f=migration();assertNotEquals(0,f.exit);assertTrue(f.text.contains("迁移失败"));assertEquals(0,tableCount());}finally{jdbc.execute("RENAME TABLE ph2034_batch_backup TO project_stock_batch");}
    }
    @Test void wrongDependencyColumnStopsBeforeCreatingAnything() throws Exception {
        jdbc.execute("ALTER TABLE project_stock_batch MODIFY inbound_qty DECIMAL(18,2) NOT NULL");try{Result f=migration();assertNotEquals(0,f.exit);assertTrue(f.text.contains("迁移失败"));assertEquals(0,tableCount());}finally{jdbc.execute("ALTER TABLE project_stock_batch MODIFY inbound_qty DECIMAL(18,4) NOT NULL COMMENT '原入库数量'");}
    }
    @Test void incompatibleExistingTablesFailWithoutCreatingMissingTables() throws Exception {
        String[] mutations={"ALTER TABLE project_stock_cost_adjustment MODIFY target_unit_price DECIMAL(24,2) NOT NULL","ALTER TABLE project_stock_cost_adjustment MODIFY applicant_user_id BIGINT NULL","ALTER TABLE project_stock_cost_adjustment DROP INDEX uk_stock_cost_request","ALTER TABLE project_stock_cost_adjustment DROP INDEX uk_stock_cost_request, ADD UNIQUE KEY uk_stock_cost_request(request_key)","ALTER TABLE project_stock_cost_adjustment ADD UNIQUE KEY bad_global_batch(batch_id)","ALTER TABLE project_stock_cost_adjustment DROP CHECK ck_stock_cost_target","ALTER TABLE project_stock_cost_adjustment DROP CHECK ck_stock_cost_target, ADD CONSTRAINT ck_stock_cost_target CHECK(target_unit_price>0 AND original_unit_price>=0 OR inbound_qty>0)"};
        for(String mutation:mutations){dropNew();migrate();jdbc.execute("DROP TABLE project_stock_cost_voucher");jdbc.execute("DROP TABLE project_stock_cost_impact");jdbc.execute(mutation);Result f=migration();assertNotEquals(0,f.exit,mutation);assertTrue(f.text.contains("迁移失败"),f.text);assertEquals(1,tableCount(),mutation);}
    }
    @Test void validPartialInstallMayCreateOnlyMissingNewTables() throws Exception {
        migrate();jdbc.execute("DROP TABLE project_stock_cost_voucher");jdbc.execute("DROP TABLE project_stock_cost_impact");Map<String,Object> before=oldSnapshot();migrate();assertEquals(3,tableCount());assertEquals(before,oldSnapshot());
    }
}
