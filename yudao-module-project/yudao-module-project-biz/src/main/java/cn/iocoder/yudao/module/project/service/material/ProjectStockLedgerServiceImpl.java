package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectStockLedgerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WAREHOUSE_QUERY_FAILED;

@Service
@Validated
@Slf4j
public class ProjectStockLedgerServiceImpl implements ProjectStockLedgerService {

    @Resource
    private ProjectStockLedgerMapper projectStockLedgerMapper;
    @Resource
    private ProjectWarehouseService warehouseService;

    @Override
    public PageResult<ProjectStockLedgerDO> getStockLedgerPage(ProjectStockLedgerPageReqVO pageReqVO) {
        if (pageReqVO.getWarehouseId() == null) {
            return projectStockLedgerMapper.selectPage(pageReqVO);
        }
        ProjectWarehouseDO warehouse = warehouseService.getWarehouse(pageReqVO.getWarehouseId());
        try {
            return projectStockLedgerMapper.selectPageByWarehouse(pageReqVO, warehouse.getTenantId(), warehouse.getCode());
        } catch (DataAccessException error) {
            log.error("库存流水查询失败：本仓流水数据库读取异常，仓库编号={}", warehouse.getId(), error);
            throw exception0(WAREHOUSE_QUERY_FAILED.getCode(), "库存流水查询失败：库存流水读取失败，请联系管理员");
        }
    }

}
