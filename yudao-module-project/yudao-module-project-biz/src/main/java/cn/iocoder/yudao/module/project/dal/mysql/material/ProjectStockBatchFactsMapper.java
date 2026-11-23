package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import lombok.Data;
import org.apache.ibatis.annotations.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** 库存只读内部事实。仅忽略项目可见范围，显式租户条件和租户插件同时保留。 */
@Mapper
@InterceptorIgnore(dataPermission = "true")
public interface ProjectStockBatchFactsMapper {
    /** 包含归档反向事实，调用方必须显性拒绝，不能遗漏后当作未冲销。 */
    @Select({"<script>SELECT * FROM project_stock_ledger WHERE tenant_id=#{tenantId} AND reverse_source_id IN",
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>"})
    List<ProjectStockLedgerDO> selectReversals(@Param("tenantId") Long tenantId, @Param("ids") List<Long> ids);
    @Select("SELECT COUNT(*) FROM project_stock_batch WHERE tenant_id=#{tenantId} AND warehouse_id=#{warehouseId} AND material_id=#{materialId} AND deleted=0")
    long countBatches(@Param("tenantId") Long tenantId, @Param("warehouseId") Long warehouseId, @Param("materialId") Long materialId);

    @Select("SELECT id FROM project_stock_batch WHERE tenant_id=#{tenantId} AND warehouse_id=#{warehouseId} AND material_id=#{materialId} AND deleted=0 ORDER BY inbound_time DESC,id DESC LIMIT #{size} OFFSET #{offset}")
    List<Long> selectBatchIds(@Param("tenantId") Long tenantId, @Param("warehouseId") Long warehouseId,
                             @Param("materialId") Long materialId, @Param("offset") long offset, @Param("size") int size);

    @Select("SELECT id,tenant_id,deleted,material_id,project_id,warehouse_code,biz_type,biz_no,biz_id,biz_item_id,"
            + "direction,reverse_flag,reverse_source_id,change_qty,unit_price,amount,tax_rate,net_unit_price,net_amount,creator,create_time "
            + "FROM project_stock_ledger WHERE tenant_id=#{tenantId} AND id=#{id} AND deleted=0")
    ProjectStockLedgerDO selectLedger(@Param("tenantId") Long tenantId, @Param("id") Long id);

    @Select("SELECT id,tenant_id FROM project_material WHERE tenant_id=#{tenantId} AND id=#{id} AND deleted=0")
    ProjectMaterialDO selectMaterial(@Param("tenantId") Long tenantId, @Param("id") Long id);

    @Select("SELECT current_qty,available_qty FROM project_stock_balance WHERE tenant_id=#{tenantId} AND material_id=#{materialId} AND warehouse_code=#{warehouseCode} AND project_id=0 AND deleted=0")
    ProjectStockBalanceDO selectBalance(@Param("tenantId") Long tenantId, @Param("warehouseCode") String warehouseCode, @Param("materialId") Long materialId);

    @Select("SELECT id,inbound_no document_no,inbound_date business_date,confirm_user_id operator_user_id,confirm_time operate_time FROM project_purchase_inbound WHERE tenant_id=#{tenantId} AND id=#{id} AND deleted=0")
    SourceFact selectPurchaseInbound(@Param("tenantId") Long tenantId, @Param("id") Long id);

    @Select("SELECT id,inbound_no document_no,inbound_date business_date,confirm_user_id operator_user_id,confirm_time operate_time FROM project_product_inbound WHERE tenant_id=#{tenantId} AND id=#{id} AND deleted=0")
    SourceFact selectProductInbound(@Param("tenantId") Long tenantId, @Param("id") Long id);

    @Select("SELECT id,status,outbound_no document_no,outbound_date business_date,confirm_user_id operator_user_id,confirm_time operate_time FROM project_product_outbound WHERE tenant_id=#{tenantId} AND id=#{id} AND deleted=0")
    SourceFact selectProductOutbound(@Param("tenantId") Long tenantId, @Param("id") Long id);

    @Select("SELECT id,requisition_no document_no FROM project_material_requisition WHERE tenant_id=#{tenantId} AND id=#{id} AND deleted=0")
    SourceFact selectRequisition(@Param("tenantId") Long tenantId, @Param("id") Long id);

    @Select("SELECT id,tenant_id,object_code,biz_id,action_type,operator_user_id,operate_time,after_snapshot FROM project_operation_log WHERE tenant_id=#{tenantId} AND id=#{id} AND deleted=0")
    @Results(@Result(column = "after_snapshot", property = "afterSnapshot", javaType = Map.class,
            typeHandler = ProjectOperationLogDO.SnapshotTypeHandler.class))
    ProjectOperationLogDO selectInitialization(@Param("tenantId") Long tenantId, @Param("id") Long id);

    /** 仅含库存追溯展示需要的来源字段，不返回项目业务单全部内容。 */
    @Data
    class SourceFact {
        private Long id;
        private String status;
        private String documentNo;
        private LocalDate businessDate;
        private Long operatorUserId;
        private LocalDateTime operateTime;
    }
}
