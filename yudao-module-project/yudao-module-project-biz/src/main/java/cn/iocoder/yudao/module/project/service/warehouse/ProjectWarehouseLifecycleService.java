package cn.iocoder.yudao.module.project.service.warehouse;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseLifecycleMapper;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.*;

@Service
@Slf4j
public class ProjectWarehouseLifecycleService {
    private static final String NODE = "仓库启停";
    private static final Set<String> INBOUND_PENDING = new HashSet<>(Arrays.asList("draft", "partial_inbound"));
    private static final Set<String> INBOUND_FINISHED = new HashSet<>(Arrays.asList("confirmed", "reversed", "voided"));
    private static final Set<String> REQUISITION_PENDING = new HashSet<>(Arrays.asList("draft", "submitted", "processing", "approved"));
    private static final Set<String> REQUISITION_FINISHED = new HashSet<>(Arrays.asList("confirmed", "rejected", "withdrawn", "canceled", "superseded", "voided"));
    @Resource private ProjectWarehouseMapper warehouseMapper;
    @Resource private ProjectWarehouseLifecycleMapper lifecycleMapper;

    /** 等待业务共享锁结束后，在READ_COMMITTED下读取最新已提交事实，避免旧快照漏过保存。 */
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void updateStatus(Long id, Integer status) {
        if (id == null || id <= 0) invalid(NODE, "请选择具体仓库");
        if (!Objects.equals(status, CommonStatusEnum.ENABLE.getStatus())
                && !Objects.equals(status, CommonStatusEnum.DISABLE.getStatus())) {
            invalid(NODE, "目标状态必须为可用或停用");
        }
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null) invalid(NODE, "当前租户信息缺失");
        ProjectWarehouseDO warehouse;
        try {
            warehouse = warehouseMapper.selectByIdForUpdate(id, tenantId);
            if (warehouse == null || !Objects.equals(tenantId, warehouse.getTenantId())) {
                log.warn("仓库启停失败：仓库不存在或不属于当前租户，仓库编号={}", id);
                throw exception(WAREHOUSE_NOT_EXISTS, NODE);
            }
            if (!Objects.equals(warehouse.getStatus(), CommonStatusEnum.ENABLE.getStatus())
                    && !Objects.equals(warehouse.getStatus(), CommonStatusEnum.DISABLE.getStatus())) {
                invalid(NODE, "仓库当前状态未知");
            }
            if (Objects.equals(warehouse.getStatus(), status)) {
                log.info("仓库启停成功：状态未变化，仓库编号={}，状态={}", id, status);
                return;
            }
            if (Objects.equals(status, CommonStatusEnum.DISABLE.getStatus())) validateDisable(warehouse, tenantId);
        } catch (DataAccessException ex) {
            log.error("仓库启停失败：库存或单据事实读取异常，仓库编号={}", id, ex);
            throw exception(WAREHOUSE_QUERY_FAILED, NODE);
        }
        try {
            if (warehouseMapper.updateStatus(id, status, tenantId) != 1) {
                log.error("仓库启停失败：状态更新行数异常，仓库编号={}", id);
                throw exception(WAREHOUSE_SAVE_FAILED, NODE);
            }
        } catch (DataAccessException ex) {
            log.error("仓库启停失败：仓库状态写入异常，仓库编号={}", id, ex);
            throw exception(WAREHOUSE_SAVE_FAILED, NODE);
        }
        log.info("仓库启停成功：仓库编号={}，原状态={}，目标状态={}", id, warehouse.getStatus(), status);
    }

    private void validateDisable(ProjectWarehouseDO warehouse, Long tenantId) {
        if (lifecycleMapper.countMissingBalances(tenantId, warehouse.getCode()) > 0) {
            invalid("仓库停用", "库存余额字段缺失，不能确认库存已清零");
        }
        if (lifecycleMapper.countNonzeroBalances(tenantId, warehouse.getCode()) > 0) invalid("仓库停用", "库存尚未清零");
        validateStates(lifecycleMapper.selectPurchaseInboundStates(tenantId, warehouse.getId()),
                INBOUND_PENDING, INBOUND_FINISHED, "采购入库单");
        validateStates(lifecycleMapper.selectProductInboundStates(tenantId, warehouse.getId()),
                INBOUND_PENDING, INBOUND_FINISHED, "验收入库单");
        validateStates(lifecycleMapper.selectRequisitionStates(tenantId, warehouse.getId()),
                REQUISITION_PENDING, REQUISITION_FINISHED, "领料单");
    }

    private void validateStates(List<String> states, Set<String> pending, Set<String> finished, String document) {
        for (String state : states) {
            if (!pending.contains(state) && !finished.contains(state)) invalid("仓库停用", document + "状态未知");
        }
        for (String state : states) {
            if (pending.contains(state)) invalid("仓库停用", document + "尚未处理完");
        }
    }

    private void invalid(String node, String reason) {
        log.warn("{}失败：{}", node, reason);
        throw exception(WAREHOUSE_PARAMETER_INVALID, node, reason);
    }
}
