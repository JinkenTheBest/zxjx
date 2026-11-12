package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.*;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.*;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundSourceService;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundCompanySourceService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.*;

/** 入库侧校验来源访问；审批侧只能在真实流程参与权限验证后组装已经授权的申请。 */
@Service
@Slf4j
public class ProjectInboundReversalQueryService {
    @Resource private ProjectInboundReversalMapper reversalMapper;
    @Resource private ProjectPurchaseInboundMapper purchaseMapper;
    @Resource private ProjectPurchaseInboundItemMapper purchaseItemMapper;
    @Resource private ProjectPurchaseInboundSourceService purchaseSourceService;
    @Resource private ProjectPurchaseInboundCompanySourceService companySourceService;
    @Resource private ProjectProductInboundMapper productMapper;
    @Resource private ProjectProductInboundItemMapper productItemMapper;
    @Resource private ProjectPlanApprovalMapper planMapper;
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private ProjectWarehouseMapper warehouseMapper;
    @Resource private AdminUserApi adminUserApi;

    public List<ProjectInboundReversalRespVO> getHistory(String type, Long sourceId, Long warehouseId) {
        return guarded(() -> {
            Long projectId = validateSource(type, sourceId, warehouseId);
            List<ProjectInboundReversalDO> applications = reversalMapper.history(tenant(), type, sourceId);
            for (ProjectInboundReversalDO application : applications) {
                require(Objects.equals(projectId, application.getProjectId())
                        && Objects.equals(warehouseId, application.getWarehouseId()), "申请与原单项目或仓库关联不一致");
            }
            return responses(applications);
        });
    }

    public ProjectInboundReversalDetailRespVO get(Long id, Long warehouseId) {
        return guarded(() -> {
            require(id != null && id > 0, "申请编号无效");
            ProjectInboundReversalDO application = reversalMapper.find(tenant(), id);
            require(application != null && !Boolean.TRUE.equals(application.getDeleted()), "申请不存在或不属于当前租户");
            Long projectId = validateSource(application.getSourceType(), application.getSourceDocumentId(), warehouseId);
            require(Objects.equals(application.getProjectId(), projectId)
                    && Objects.equals(application.getWarehouseId(), warehouseId), "申请与原单项目或仓库关联不一致");
            return assembleAuthorizedDetail(application);
        });
    }

    /** 调用方必须先以原单权限或实际BPM个人任务关系授权，不能作为单独HTTP查询入口。 */
    public ProjectInboundReversalDetailRespVO assembleAuthorizedDetail(ProjectInboundReversalDO application) {
        return guarded(() -> {
            require(application != null && Objects.equals(tenant(), application.getTenantId()), "申请不存在或不属于当前租户");
            List<ProjectInboundReversalRespVO> history = responses(reversalMapper.history(tenant(),
                    application.getSourceType(), application.getSourceDocumentId()));
            ProjectInboundReversalRespVO current = history.stream().filter(value -> Objects.equals(value.getId(), application.getId()))
                    .findFirst().orElseThrow(() -> failure("申请已不存在，请刷新后重试"));
            current.setItems(sourceItems(application));
            return new ProjectInboundReversalDetailRespVO().setApplication(current).setHistory(history);
        });
    }

    private List<ProjectInboundReversalRespVO.Item> sourceItems(ProjectInboundReversalDO application) {
        List<ProjectInboundReversalRespVO.Item> result = new ArrayList<>();
        if (PURCHASE_INBOUND.equals(application.getSourceType())) {
            List<ProjectPurchaseInboundItemDO> items = purchaseItemMapper.selectByInboundId(application.getSourceDocumentId());
            for (ProjectPurchaseInboundItemDO item : items) {
                require(Objects.equals(application.getWarehouseId(), item.getWarehouseId()), "原采购入库明细仓库与申请不一致");
                // 名称、单位、数量沿用入库快照；采购入库未存规格，不冒充历史规格。
                result.add(new ProjectInboundReversalRespVO.Item().setId(item.getId()).setMaterialId(item.getMaterialId())
                        .setMaterialName(item.getMaterialName()).setUnit(item.getUnit()).setQuantity(item.getQty()));
            }
        } else {
            require(PRODUCT_INBOUND.equals(application.getSourceType()), "不支持该原入库类型");
            for (ProjectProductInboundItemDO item : productItemMapper.selectListByInboundId(application.getSourceDocumentId())) {
                require(Objects.equals(application.getWarehouseId(), item.getWarehouseId()), "原验收入库明细仓库与申请不一致");
                result.add(new ProjectInboundReversalRespVO.Item().setId(item.getId()).setMaterialId(item.getMaterialId())
                        .setMaterialName(item.getProductName()).setSpecModel(item.getSpecModel())
                        .setUnit(item.getUnit()).setQuantity(item.getQty()));
            }
        }
        require(!result.isEmpty(), "原入库单物料明细不存在");
        return result;
    }

    private Long validateSource(String type, Long id, Long warehouseId) {
        require(id != null && id > 0 && warehouseId != null && warehouseId > 0, "原单或仓库编号无效");
        Long tenant = tenant();
        ProjectWarehouseDO warehouse = warehouseMapper.selectById(warehouseId);
        require(warehouse != null && Objects.equals(tenant, warehouse.getTenantId()), "仓库不存在或不属于当前租户");
        Long projectId;
        boolean companyPurchase = false;
        if (PURCHASE_INBOUND.equals(type)) {
            ProjectPurchaseInboundDO source = purchaseMapper.selectById(id);
            require(source != null && Objects.equals(tenant, source.getTenantId()), "原采购入库单不存在或无权访问");
            companyPurchase = source.getProjectId() == null;
            if (companyPurchase) companySourceService.getOriginalPlan(source.getPlanApprovalId());
            else require(planMapper.selectById(source.getPlanApprovalId()) != null, "原采购计划不存在或无权访问");
            List<ProjectPurchaseInboundItemDO> items = purchaseItemMapper.selectByInboundId(id);
            if (companyPurchase) purchaseSourceService.validateDocumentOwnership(source, items);
            require(!items.isEmpty() && items.stream().allMatch(item -> Objects.equals(warehouseId, item.getWarehouseId())), "原采购入库单不属于所选仓库");
            projectId = source.getProjectId();
        } else {
            require(PRODUCT_INBOUND.equals(type), "不支持该原入库类型");
            ProjectProductInboundDO source = productMapper.selectById(id);
            require(source != null && Objects.equals(tenant, source.getTenantId()), "原验收入库单不存在或无权访问");
            List<ProjectProductInboundItemDO> items = productItemMapper.selectListByInboundId(id);
            require(!items.isEmpty() && items.stream().allMatch(item -> Objects.equals(warehouseId, item.getWarehouseId())), "原验收入库单不属于所选仓库");
            projectId = source.getProjectId();
        }
        if (!companyPurchase) require(projectMapper.selectById(projectId) != null, "原项目不存在或无权访问");
        // 历史读取不依赖确认状态、剩余批次或仓库启用状态。
        return projectId;
    }

    private List<ProjectInboundReversalRespVO> responses(List<ProjectInboundReversalDO> applications) {
        Set<Long> ids = new LinkedHashSet<>();
        for (ProjectInboundReversalDO application : applications) {
            if (application.getApplicantUserId() != null) ids.add(application.getApplicantUserId());
            if (application.getDecisionUserId() != null) ids.add(application.getDecisionUserId());
        }
        Map<Long, AdminUserRespDTO> users = ids.isEmpty() ? Collections.emptyMap() : adminUserApi.getUserMap(ids);
        Map<Long, String> warehouses = new HashMap<>();
        for (Long id : applications.stream().map(ProjectInboundReversalDO::getWarehouseId).distinct().collect(Collectors.toList())) {
            ProjectWarehouseDO warehouse = warehouseMapper.selectById(id);
            require(warehouse != null && Objects.equals(tenant(), warehouse.getTenantId()), "申请关联仓库不存在或不属于当前租户");
            warehouses.put(id, warehouse.getName());
        }
        List<ProjectInboundReversalRespVO> result = new ArrayList<>();
        for (ProjectInboundReversalDO application : applications) {
            ProjectInboundReversalRespVO value = BeanUtils.toBean(application, ProjectInboundReversalRespVO.class);
            value.setWarehouseName(warehouses.get(application.getWarehouseId()));
            AdminUserRespDTO applicant = users.get(application.getApplicantUserId()), decision = users.get(application.getDecisionUserId());
            if (applicant != null) value.setApplicantUserName(applicant.getNickname());
            if (decision != null) value.setDecisionUserName(decision.getNickname());
            result.add(value);
        }
        return result;
    }

    private Long tenant() { Long tenant = TenantContextHolder.getTenantId(); require(tenant != null && tenant >= 0, "当前租户信息缺失"); return tenant; }
    private void require(boolean valid, String reason) { if (!valid) throw failure(reason); }
    private ServiceException failure(String reason) { return new ServiceException(400, "入库数量冲销查询失败：" + reason); }
    private <T> T guarded(Supplier<T> action) {
        try { return action.get(); }
        catch (ServiceException ex) { log.warn("入库数量冲销查询失败：{}", ex.getMessage()); throw ex; }
        catch (Exception ex) { log.error("入库数量冲销查询失败：读取申请或关联资料异常", ex); throw failure("读取申请或关联资料异常，请联系管理员核对"); }
    }
}
