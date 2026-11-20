package cn.iocoder.yudao.module.project.service.warehouse;

import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseStockPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseStockRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBalanceDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBalanceMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockFifoMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.*;

/** 按业务明细所选仓库读取库存，不建余额、不锁库、不改变库存。 */
@Service
@Slf4j
public class ProjectWarehouseStockQueryService {
    private static final String NODE = "仓库库存查询";
    @Resource private ProjectWarehouseService warehouseService;
    @Resource private ProjectMaterialMapper materialMapper;
    @Resource private ProjectStockBalanceMapper balanceMapper;
    @Resource private ProjectStockFifoMapper fifoMapper;

    public ProjectWarehouseStockRespVO getStock(Long warehouseId, Long materialId) {
        return getStock(warehouseId, materialId, false);
    }

    public ProjectWarehouseStockRespVO getRequisitionStock(Long warehouseId, Long materialId) {
        return getStock(warehouseId, materialId, true);
    }

    private ProjectWarehouseStockRespVO getStock(Long warehouseId, Long materialId, boolean requisition) {
        ProjectWarehouseDO warehouse = warehouseService.requireAvailable(warehouseId, NODE);
        if (materialId == null || materialId <= 0) {
            log.warn("仓库库存查询失败：物料编号必须大于零");
            throw exception(WAREHOUSE_PARAMETER_INVALID, NODE, "物料编号必须大于零");
        }
        try {
            ProjectMaterialDO material = materialMapper.selectById(materialId);
            if (material == null || !Objects.equals(material.getTenantId(), warehouse.getTenantId())) {
                log.warn("仓库库存查询失败：物料不存在或不属于当前租户，物料编号={}", materialId);
                throw exception0(MATERIAL_NOT_EXISTS.getCode(), NODE + "失败：物料不存在或不属于当前租户");
            }
            // 采购项目归属不隔离领用权，分仓余额固定使用公司共享范围 0。
            ProjectStockBalanceDO balance = balanceMapper.selectOne(new LambdaQueryWrapperX<ProjectStockBalanceDO>()
                    .eq(ProjectStockBalanceDO::getTenantId, warehouse.getTenantId())
                    .eq(ProjectStockBalanceDO::getMaterialId, materialId)
                    .eq(ProjectStockBalanceDO::getProjectId, 0L)
                    .eq(ProjectStockBalanceDO::getWarehouseCode, warehouse.getCode()));
            ProjectWarehouseStockRespVO result = toResponse(warehouse, material, balance);
            if (requisition) capRequisitionStock(warehouse, Collections.singletonList(result));
            return result;
        } catch (DataAccessException error) {
            log.error("仓库库存查询失败：库存数据数据库读取异常，仓库编号={}，物料编号={}", warehouseId, materialId, error);
            throw exception0(WAREHOUSE_QUERY_FAILED.getCode(), NODE + "失败：库存数据读取失败，请联系管理员");
        }
    }

    public PageResult<ProjectWarehouseStockRespVO> getStockPage(ProjectWarehouseStockPageReqVO pageReqVO) {
        ProjectWarehouseDO warehouse = warehouseService.getWarehouse(pageReqVO.getWarehouseId());
        try {
            String keyword = pageReqVO.getKeyword() == null ? null : pageReqVO.getKeyword().trim();
            List<Long> matchedMaterialIds = null;
            if (keyword != null && !keyword.isEmpty()) {
                matchedMaterialIds = materialMapper.selectList(new LambdaQueryWrapperX<ProjectMaterialDO>()
                        .select(ProjectMaterialDO::getId)
                        .eq(ProjectMaterialDO::getTenantId, warehouse.getTenantId())
                        .and(condition -> condition.like(ProjectMaterialDO::getMaterialName, keyword)
                                .or().like(ProjectMaterialDO::getMaterialCode, keyword))).stream()
                        .map(ProjectMaterialDO::getId).collect(Collectors.toList());
                if (matchedMaterialIds.isEmpty()) {
                    return new PageResult<>(Collections.emptyList(), 0L);
                }
            }
            PageResult<ProjectStockBalanceDO> page = matchedMaterialIds == null
                    ? balanceMapper.selectWarehousePage(pageReqVO, warehouse.getTenantId(), warehouse.getCode())
                    : balanceMapper.selectWarehousePage(pageReqVO, warehouse.getTenantId(), warehouse.getCode(), matchedMaterialIds);
            if (page.getList().isEmpty()) {
                return new PageResult<>(Collections.emptyList(), page.getTotal());
            }
            List<Long> materialIds = page.getList().stream().map(ProjectStockBalanceDO::getMaterialId)
                    .collect(Collectors.toList());
            Map<Long, ProjectMaterialDO> materials = materialMapper.selectList(new LambdaQueryWrapperX<ProjectMaterialDO>()
                    .eq(ProjectMaterialDO::getTenantId, warehouse.getTenantId())
                    .in(ProjectMaterialDO::getId, materialIds)).stream()
                    .collect(Collectors.toMap(ProjectMaterialDO::getId, Function.identity()));
            List<ProjectWarehouseStockRespVO> result = new ArrayList<>();
            for (ProjectStockBalanceDO balance : page.getList()) {
                ProjectMaterialDO material = materials.get(balance.getMaterialId());
                if (material == null) {
                    log.error("仓库库存查询失败：库存对应物料不存在，仓库编号={}，物料编号={}",
                            warehouse.getId(), balance.getMaterialId());
                    throw exception0(MATERIAL_NOT_EXISTS.getCode(), NODE + "失败：库存对应物料不存在，请联系管理员");
                }
                result.add(toResponse(warehouse, material, balance));
            }
            if (pageReqVO.isRequisition()) capRequisitionStock(warehouse, result);
            return new PageResult<>(result, page.getTotal());
        } catch (DataAccessException error) {
            log.error("仓库库存查询失败：库存分页数据库读取异常，仓库编号={}", warehouse.getId(), error);
            throw exception0(WAREHOUSE_QUERY_FAILED.getCode(), NODE + "失败：库存数据读取失败，请联系管理员");
        }
    }

    private void capRequisitionStock(ProjectWarehouseDO warehouse, List<ProjectWarehouseStockRespVO> stocks) {
        List<Long> materialIds = stocks.stream().map(ProjectWarehouseStockRespVO::getMaterialId)
                .collect(Collectors.toList());
        Map<Long, List<ProjectStockBatchDO>> batches = fifoMapper
                .readRequisitionBatches(warehouse.getTenantId(), warehouse.getId(), materialIds).stream()
                .collect(Collectors.groupingBy(ProjectStockBatchDO::getMaterialId));
        for (ProjectWarehouseStockRespVO stock : stocks) {
            BigDecimal usable = requisitionBatchQty(warehouse, batches.getOrDefault(
                    stock.getMaterialId(), Collections.emptyList()));
            stock.setAvailableStock(stock.getAvailableStock().min(usable));
        }
    }

    private BigDecimal requisitionBatchQty(ProjectWarehouseDO warehouse, List<ProjectStockBatchDO> batches) {
        if (batches.stream().anyMatch(batch -> batch.getInboundTime() == null
                || batch.getRemainingQty() == null || batch.getRemainingQty().signum() < 0)) {
            log.warn("领料库存查询：仓库批次时间或剩余数量异常，仓库编号={}", warehouse.getId());
            return BigDecimal.ZERO;
        }
        BigDecimal usable = BigDecimal.ZERO;
        for (ProjectStockBatchDO batch : batches) {
            if (batch.getRemainingQty().signum() == 0) continue;
            // 终审按 FIFO 扣减，无法越过未定价或关联异常的有余量批次。
            if (!Objects.equals(warehouse.getCode(), batch.getWarehouseCode())
                    || batch.getEffectiveUnitPrice() == null || batch.getEffectiveUnitPrice().signum() < 0
                    || batch.getPriceVersion() == null || batch.getPriceVersion() < 0) break;
            usable = usable.add(batch.getRemainingQty());
        }
        return usable;
    }

    private ProjectWarehouseStockRespVO toResponse(ProjectWarehouseDO warehouse, ProjectMaterialDO material,
                                                   ProjectStockBalanceDO balance) {
        if (balance != null && (balance.getCurrentQty() == null || balance.getAvailableQty() == null)) {
            log.error("仓库库存查询失败：库存余额数据不完整，仓库编号={}，物料编号={}", warehouse.getId(), material.getId());
            throw exception0(WAREHOUSE_QUERY_FAILED.getCode(), NODE + "失败：库存余额数据不完整，请联系管理员");
        }
        ProjectWarehouseStockRespVO result = new ProjectWarehouseStockRespVO();
        result.setWarehouseId(warehouse.getId());
        result.setWarehouseCode(warehouse.getCode());
        result.setWarehouseName(warehouse.getName());
        result.setMaterialId(material.getId());
        result.setMaterialCode(material.getMaterialCode());
        result.setMaterialName(material.getMaterialName());
        result.setSpecModel(material.getSpecModel());
        result.setUnit(material.getUnit());
        result.setCurrentStock(balance == null ? BigDecimal.ZERO : balance.getCurrentQty());
        result.setAvailableStock(balance == null ? BigDecimal.ZERO : balance.getAvailableQty());
        result.setSafeStock(material.getSafeStock());
        return result;
    }
}
