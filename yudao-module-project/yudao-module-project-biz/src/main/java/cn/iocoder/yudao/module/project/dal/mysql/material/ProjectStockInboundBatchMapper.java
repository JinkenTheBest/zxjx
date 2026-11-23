package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import lombok.Data;
import org.apache.ibatis.annotations.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** 来源事实只绕过项目可见范围；显式租户条件与租户插件同时生效，锁定读不依赖外层快照。 */
@Mapper
@InterceptorIgnore(dataPermission = "true")
public interface ProjectStockInboundBatchMapper {
    @Select("SELECT d.tenant_id,d.id source_document_id,d.inbound_no source_no,d.project_id,d.inbound_date,d.total_qty,"
            + "d.status,d.confirm_user_id,d.confirm_time,0 reversed,NULL reverse_source_id,"
            + "i.id source_id,i.plan_item_id purchase_plan_item_id,i.material_id,i.warehouse_id,i.warehouse_code,"
            + "i.warehouse_name,i.material_name,i.spec_model,i.unit,i.qty,i.unit_price,i.amount "
            + "FROM project_purchase_inbound d JOIN project_purchase_inbound_item i ON i.inbound_id=d.id AND i.tenant_id=d.tenant_id "
            + "WHERE d.id=#{documentId} AND d.tenant_id=#{tenantId} AND i.tenant_id=#{tenantId} AND d.deleted=0 AND i.deleted=0 FOR UPDATE")
    List<Source> lockPurchaseSources(@Param("tenantId") Long tenantId, @Param("documentId") Long documentId);

    @Select("SELECT d.tenant_id,d.id source_document_id,d.inbound_no source_no,d.project_id,d.inbound_date,d.total_qty,"
            + "d.status,d.confirm_user_id,d.confirm_time,d.reversed,d.reverse_source_id,"
            + "i.id source_id,NULL purchase_plan_item_id,i.material_id,i.warehouse_id,i.warehouse_code,"
            + "i.warehouse_name,i.product_name material_name,i.spec_model,i.unit,i.qty,i.unit_price,i.amount,i.tax_rate,i.net_unit_price,i.net_amount "
            + "FROM project_product_inbound d JOIN project_product_inbound_item i ON i.inbound_id=d.id AND i.tenant_id=d.tenant_id "
            + "WHERE d.id=#{documentId} AND d.tenant_id=#{tenantId} AND i.tenant_id=#{tenantId} AND d.deleted=0 AND i.deleted=0 FOR UPDATE")
    List<Source> lockProductSources(@Param("tenantId") Long tenantId, @Param("documentId") Long documentId);

    @Select("SELECT * FROM project_stock_ledger WHERE tenant_id=#{tenantId} AND biz_type=#{sourceType} AND biz_id=#{documentId} FOR UPDATE")
    List<ProjectStockLedgerDO> lockLedgers(@Param("tenantId") Long tenantId, @Param("sourceType") String sourceType,
            @Param("documentId") Long documentId);

    @Select("SELECT * FROM project_stock_batch WHERE tenant_id=#{tenantId} AND source_type=#{sourceType} AND source_document_id=#{documentId} FOR UPDATE")
    List<ProjectStockBatchDO> lockBatches(@Param("tenantId") Long tenantId, @Param("sourceType") String sourceType,
            @Param("documentId") Long documentId);

    /** 只供持源单锁的本事务首次确认核对完整集合；不可用于已有单据重放。 */
    @Select("SELECT * FROM project_stock_batch WHERE tenant_id=#{tenantId} AND source_type=#{sourceType} AND source_document_id=#{documentId}")
    List<ProjectStockBatchDO> selectBatchesForDocument(@Param("tenantId") Long tenantId, @Param("sourceType") String sourceType,
            @Param("documentId") Long documentId);

    /** 仅映射两类原单据中实际存在的批次来源字段，不承接审批或履约业务决策。 */
    @Data
    class Source {
        private Long tenantId;
        private Long sourceDocumentId;
        private String sourceNo;
        private Long projectId;
        private LocalDate inboundDate;
        private BigDecimal totalQty;
        private String status;
        private Long confirmUserId;
        private LocalDateTime confirmTime;
        private Boolean reversed;
        private Long reverseSourceId;
        private Long sourceId;
        private Long purchasePlanItemId;
        private Long materialId;
        private Long warehouseId;
        private String warehouseCode;
        private String warehouseName;
        private String materialName;
        private String specModel;
        private String unit;
        private BigDecimal qty;
        private BigDecimal unitPrice;
        private BigDecimal amount;
        private BigDecimal taxRate;
        private BigDecimal netUnitPrice;
        private BigDecimal netAmount;
    }
}
