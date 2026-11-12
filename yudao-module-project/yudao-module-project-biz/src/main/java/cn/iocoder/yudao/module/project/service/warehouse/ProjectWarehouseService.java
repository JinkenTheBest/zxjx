package cn.iocoder.yudao.module.project.service.warehouse;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehousePageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import java.util.List;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;

public interface ProjectWarehouseService {
    Long createWarehouse(ProjectWarehouseSaveReqVO reqVO);
    void updateWarehouse(ProjectWarehouseSaveReqVO reqVO);
    /** 读取当前租户的历史档案，包括已停用仓库。 */
    ProjectWarehouseDO getWarehouse(Long id);
    ProjectWarehouseDO getWarehouseByCode(String code);
    PageResult<ProjectWarehouseDO> getWarehousePage(ProjectWarehousePageReqVO reqVO);
    List<ProjectWarehouseDO> getWarehouseSimpleList();
    /** 当前租户的只读仓库导航，包含历史停用仓库。 */
    List<ProjectWarehouseDO> getWarehouseNavigationList();
    ProjectWarehouseDO requireAvailable(Long warehouseId, String node);
    ProjectWarehouseDO requireAvailableByCode(String warehouseCode, String node);

    /** 多仓事务统一先按仓ID持有全部共享锁，避免与排队中的停用独占锁形成等待环。 */
    default Map<Long, ProjectWarehouseDO> requireAvailableInOrder(Collection<Long> warehouseIds, String node) {
        TreeSet<Long> orderedIds = new TreeSet<>(Comparator.nullsFirst(Comparator.naturalOrder()));
        orderedIds.addAll(warehouseIds);
        Map<Long, ProjectWarehouseDO> warehouses = new LinkedHashMap<>();
        for (Long id : orderedIds) {
            warehouses.put(id, requireAvailable(id, node));
        }
        return warehouses;
    }
}
