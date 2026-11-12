package cn.iocoder.yudao.module.project.dal.mysql.warehouse;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import java.util.List;

/** 仓库启停只读取业务事实；仓库独占锁由应用服务持有，不反向锁单据和物料。 */
@Mapper
@InterceptorIgnore(dataPermission = "true") // 内部门禁必须看全租户事实；租户拦截与SQL租户条件继续生效。
public interface ProjectWarehouseLifecycleMapper {
    @Select("SELECT COUNT(*) FROM project_stock_balance WHERE tenant_id=#{tenantId} AND warehouse_code=#{code} "
            + "AND deleted=0 AND (current_qty IS NULL OR available_qty IS NULL OR locked_qty IS NULL)")
    long countMissingBalances(@Param("tenantId") Long tenantId, @Param("code") String code);

    @Select("SELECT COUNT(*) FROM project_stock_balance WHERE tenant_id=#{tenantId} AND warehouse_code=#{code} "
            + "AND deleted=0 AND (current_qty != 0 OR available_qty != 0 OR locked_qty != 0)")
    long countNonzeroBalances(@Param("tenantId") Long tenantId, @Param("code") String code);

    @Select("SELECT DISTINCT h.status FROM project_purchase_inbound h JOIN project_purchase_inbound_item i "
            + "ON i.inbound_id=h.id AND i.tenant_id=h.tenant_id WHERE h.tenant_id=#{tenantId} "
            + "AND i.tenant_id=#{tenantId} AND i.warehouse_id=#{warehouseId} AND h.deleted=0 AND i.deleted=0")
    List<String> selectPurchaseInboundStates(@Param("tenantId") Long tenantId, @Param("warehouseId") Long warehouseId);

    @Select("SELECT DISTINCT h.status FROM project_product_inbound h JOIN project_product_inbound_item i "
            + "ON i.inbound_id=h.id AND i.tenant_id=h.tenant_id WHERE h.tenant_id=#{tenantId} "
            + "AND i.tenant_id=#{tenantId} AND i.warehouse_id=#{warehouseId} AND h.deleted=0 AND i.deleted=0")
    List<String> selectProductInboundStates(@Param("tenantId") Long tenantId, @Param("warehouseId") Long warehouseId);

    @Select("SELECT DISTINCT h.approval_status FROM project_material_requisition h JOIN project_material_requisition_item i "
            + "ON i.requisition_id=h.id AND i.tenant_id=h.tenant_id WHERE h.tenant_id=#{tenantId} "
            + "AND i.tenant_id=#{tenantId} AND i.warehouse_id=#{warehouseId} AND h.deleted=0 AND i.deleted=0")
    List<String> selectRequisitionStates(@Param("tenantId") Long tenantId, @Param("warehouseId") Long warehouseId);
}
