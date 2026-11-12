package cn.iocoder.yudao.module.project.service.warehouse;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.validation.annotation.Validated;
import javax.annotation.Resource;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.*;

@Service
@Validated
@Slf4j
public class ProjectWarehouseServiceImpl implements ProjectWarehouseService {
    @Resource
    private ProjectWarehouseMapper warehouseMapper;

    @Override
    public Long createWarehouse(ProjectWarehouseSaveReqVO reqVO) {
        validateName(reqVO, "仓库新增");
        ProjectWarehouseDO warehouse = ProjectWarehouseDO.builder().name(reqVO.getName())
                .code("WH" + UUID.randomUUID().toString().replace("-", ""))
                .status(CommonStatusEnum.ENABLE.getStatus()).initialPriceRequired(!Boolean.FALSE.equals(reqVO.getInitialPriceRequired())).build();
        warehouse.setTenantId(requireTenant("仓库新增"));
        try {
            if (warehouseMapper.insert(warehouse) != 1 || warehouse.getId() == null) {
                log.error("仓库新增失败：仓库档案写入结果异常");
                throw exception(WAREHOUSE_SAVE_FAILED, "仓库新增");
            }
        } catch (DataAccessException ex) {
            log.error("仓库新增失败：仓库档案数据库写入异常", ex);
            throw exception(WAREHOUSE_SAVE_FAILED, "仓库新增");
        }
        log.info("仓库新增成功：仓库编号={}，仓库标识={}", warehouse.getId(), warehouse.getCode());
        return warehouse.getId();
    }

    @Override
    public void updateWarehouse(ProjectWarehouseSaveReqVO reqVO) {
        validateName(reqVO, "仓库编辑");
        requireWarehouse(reqVO.getId(), "仓库编辑");
        try {
            if (warehouseMapper.updateSettings(reqVO.getId(), reqVO.getName(), reqVO.getInitialPriceRequired(), requireTenant("仓库编辑")) != 1) {
                log.error("仓库编辑失败：仓库档案写入结果异常，仓库编号={}", reqVO.getId());
                throw exception(WAREHOUSE_SAVE_FAILED, "仓库编辑");
            }
        } catch (DataAccessException ex) {
            log.error("仓库编辑失败：仓库档案数据库写入异常，仓库编号={}", reqVO.getId(), ex);
            throw exception(WAREHOUSE_SAVE_FAILED, "仓库编辑");
        }
        log.info("仓库编辑成功：仓库编号={}", reqVO.getId());
    }

    @Override
    public ProjectWarehouseDO getWarehouse(Long id) {
        return requireWarehouse(id, "仓库查询");
    }

    @Override
    public ProjectWarehouseDO getWarehouseByCode(String code) {
        return requireWarehouseByCode(code, "仓库查询");
    }

    @Override
    public PageResult<ProjectWarehouseDO> getWarehousePage(ProjectWarehousePageReqVO reqVO) {
        Long tenantId = requireTenant("仓库分页查询");
        return query("仓库分页查询", () -> warehouseMapper.selectPage(reqVO, tenantId));
    }

    @Override
    public List<ProjectWarehouseDO> getWarehouseSimpleList() {
        Long tenantId = requireTenant("仓库选项查询");
        return query("仓库选项查询", () -> warehouseMapper.selectAvailableList(tenantId));
    }

    @Override
    public List<ProjectWarehouseDO> getWarehouseNavigationList() {
        Long tenantId = requireTenant("仓库导航查询");
        return query("仓库导航查询", () -> warehouseMapper.selectNavigationList(tenantId));
    }

    @Override
    public ProjectWarehouseDO requireAvailable(Long warehouseId, String node) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            return requireEnabled(requireWarehouse(warehouseId, node), node);
        }
        if (warehouseId == null || warehouseId <= 0) invalid(node, "请选择具体仓库");
        Long tenantId = requireTenant(node);
        return requireEnabled(requireCurrentTenant(query(node,
                () -> warehouseMapper.selectByIdForShare(warehouseId, tenantId)), tenantId, node), node);
    }

    @Override
    public ProjectWarehouseDO requireAvailableByCode(String warehouseCode, String node) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            return requireEnabled(requireWarehouseByCode(warehouseCode, node), node);
        }
        if (warehouseCode == null || warehouseCode.trim().isEmpty()) invalid(node, "请选择具体仓库");
        Long tenantId = requireTenant(node);
        return requireEnabled(requireCurrentTenant(query(node,
                () -> warehouseMapper.selectByCodeForShare(warehouseCode, tenantId)), tenantId, node), node);
    }

    private ProjectWarehouseDO requireWarehouse(Long id, String node) {
        if (id == null || id <= 0) {
            invalid(node, "请选择具体仓库");
        }
        Long tenantId = requireTenant(node);
        return requireCurrentTenant(query(node, () -> warehouseMapper.selectById(id)), tenantId, node);
    }

    private ProjectWarehouseDO requireWarehouseByCode(String code, String node) {
        if (code == null || code.trim().isEmpty()) {
            invalid(node, "请选择具体仓库");
        }
        Long tenantId = requireTenant(node);
        return requireCurrentTenant(query(node, () -> warehouseMapper.selectByCode(code, tenantId)), tenantId, node);
    }

    private ProjectWarehouseDO requireCurrentTenant(ProjectWarehouseDO warehouse, Long tenantId, String node) {
        if (warehouse == null || !Objects.equals(warehouse.getTenantId(), tenantId)) {
            log.warn("{}失败：仓库不存在或不属于当前租户", node);
            throw exception(WAREHOUSE_NOT_EXISTS, node);
        }
        return warehouse;
    }

    private ProjectWarehouseDO requireEnabled(ProjectWarehouseDO warehouse, String node) {
        if (!CommonStatusEnum.isEnable(warehouse.getStatus())) {
            log.warn("{}失败：仓库已停用，仓库编号={}", node, warehouse.getId());
            throw exception(WAREHOUSE_DISABLED, node);
        }
        return warehouse;
    }

    private Long requireTenant(String node) {
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null) {
            invalid(node, "当前租户信息缺失");
        }
        return tenantId;
    }

    private void validateName(ProjectWarehouseSaveReqVO reqVO, String node) {
        if (reqVO == null || reqVO.getName() == null || reqVO.getName().trim().isEmpty()) {
            invalid(node, "仓库名称不能为空");
        }
        if (reqVO.getName().length() > 200) {
            invalid(node, "仓库名称不能超过200个字符");
        }
    }

    private void invalid(String node, String reason) {
        log.warn("{}失败：{}", node, reason);
        throw exception(WAREHOUSE_PARAMETER_INVALID, node, reason);
    }

    private <T> T query(String node, Supplier<T> action) {
        try {
            return action.get();
        } catch (DataAccessException ex) {
            log.error("{}失败：仓库档案数据库读取异常", node, ex);
            throw exception(WAREHOUSE_QUERY_FAILED, node);
        }
    }
}
