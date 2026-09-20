package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptConsumptionMappingDO;
import com.baomidou.mybatisplus.core.plugins.IgnoreStrategy;
import com.baomidou.mybatisplus.core.plugins.InterceptorIgnoreHelper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Project outsourcing receipt draft consumption mapping mapper.
 */
@Mapper
public interface ProjectOutsourcingReceiptConsumptionMappingMapper
        extends BaseMapperX<ProjectOutsourcingReceiptConsumptionMappingDO> {

    String MAPPING_COLUMNS = "id, receipt_id, output_receipt_item_id, sort_no, source_issue_item_id, source_order_item_id, "
            + "quantity, creator, create_time, updater, update_time, deleted, tenant_id";

    default List<ProjectOutsourcingReceiptConsumptionMappingDO> selectListByReceiptId(Long receiptId) {
        List<ProjectOutsourcingReceiptConsumptionMappingDO> rows = new ArrayList<>(
                selectListByReceiptIdAndTenantId(receiptId, TenantContextHolder.getRequiredTenantId()));
        rows.sort(Comparator.comparing(ProjectOutsourcingReceiptConsumptionMappingDO::getOutputReceiptItemId)
                .thenComparing(ProjectOutsourcingReceiptConsumptionMappingDO::getSortNo)
                .thenComparing(ProjectOutsourcingReceiptConsumptionMappingDO::getId));
        return rows;
    }

    @Select("SELECT " + MAPPING_COLUMNS + " FROM project_outsourcing_receipt_consumption_mapping "
            + "WHERE receipt_id = #{receiptId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "ORDER BY output_receipt_item_id ASC, sort_no ASC, id ASC")
    List<ProjectOutsourcingReceiptConsumptionMappingDO> selectListByReceiptIdAndTenantId(
            @Param("receiptId") Long receiptId, @Param("tenantId") Long tenantId);

    default List<ProjectOutsourcingReceiptConsumptionMappingDO> selectListByReceiptIdForUpdate(Long receiptId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectListByReceiptIdAndTenantIdForUpdate(receiptId, tenantId));
    }

    @Select("SELECT " + MAPPING_COLUMNS + " FROM project_outsourcing_receipt_consumption_mapping "
            + "WHERE receipt_id = #{receiptId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "ORDER BY output_receipt_item_id ASC, sort_no ASC, id ASC FOR UPDATE")
    List<ProjectOutsourcingReceiptConsumptionMappingDO> selectListByReceiptIdAndTenantIdForUpdate(
            @Param("receiptId") Long receiptId, @Param("tenantId") Long tenantId);

    default int deleteByReceiptId(Long receiptId) {
        return physicalDeleteByReceiptIdAndTenantId(
                receiptId, TenantContextHolder.getRequiredTenantId());
    }

    @Delete("DELETE FROM project_outsourcing_receipt_consumption_mapping "
            + "WHERE receipt_id = #{receiptId} AND tenant_id = #{tenantId}")
    int physicalDeleteByReceiptIdAndTenantId(
            @Param("receiptId") Long receiptId, @Param("tenantId") Long tenantId);

}
