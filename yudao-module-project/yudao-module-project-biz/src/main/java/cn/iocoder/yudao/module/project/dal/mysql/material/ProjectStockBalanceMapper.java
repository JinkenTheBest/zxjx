package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBalanceDO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;

/**
 * Project stock balance mapper.
 */
@Mapper
public interface ProjectStockBalanceMapper extends BaseMapperX<ProjectStockBalanceDO> {

    @Insert("INSERT INTO project_stock_balance "
            + "(material_id, project_id, warehouse_code, warehouse_name, current_qty, available_qty, "
            + "locked_qty, unit, version, tenant_id) VALUES "
            + "(#{materialId}, #{projectId}, #{warehouseCode}, #{warehouseName}, #{currentQty}, "
            + "#{availableQty}, #{lockedQty}, #{unit}, #{version}, #{tenantId}) "
            + "ON DUPLICATE KEY UPDATE id = id")
    int ensureScopeExists(ProjectStockBalanceDO balance);

    default ProjectStockBalanceDO selectAnyByProjectAndWarehouse(Long projectId, String warehouseCode) {
        return selectOne(new LambdaQueryWrapperX<ProjectStockBalanceDO>()
                .eq(ProjectStockBalanceDO::getProjectId, projectId)
                .eq(ProjectStockBalanceDO::getWarehouseCode, warehouseCode)
                .last("LIMIT 1"));
    }

    default ProjectStockBalanceDO selectByScopeForUpdate(Long materialId, Long projectId, String warehouseCode) {
        return selectOne(new LambdaQueryWrapperX<ProjectStockBalanceDO>()
                .eq(ProjectStockBalanceDO::getMaterialId, materialId)
                .eq(ProjectStockBalanceDO::getProjectId, projectId)
                .eq(ProjectStockBalanceDO::getWarehouseCode, warehouseCode)
                .last("FOR UPDATE"));
    }

}
