package cn.iocoder.yudao.module.project.service.purchase;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanPurchaseItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.ProjectPurchaseInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.ProjectPurchaseInboundItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanPurchaseItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundMapper;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanPurchaseItemService;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;

/** 在采购入库应用服务的计划锁内，校验归属、批准来源及逐来源行收货容量。 */
@Service
@lombok.extern.slf4j.Slf4j
public class ProjectPurchaseInboundSourceService {
    @Resource private ProjectPlanPurchaseItemMapper planItemMapper;
    @Resource private ProjectPurchaseInboundMapper inboundMapper;
    @Resource private ProjectPurchaseInboundItemMapper itemMapper;
    @Resource private ProjectBaseMapper projectMapper;

    public ProjectBaseDO requireProject(Long id) {
        ProjectBaseDO project = id == null ? null : projectMapper.selectById(id);
        if (project == null) throw invalid("项目不存在或无权访问");
        return project;
    }

    /** 旧表项目必填；新公司单仅在显式请求归属和来源校验通过后持久化空projectId。 */
    public String ownerType(Long projectId) { return projectId == null ? "COMPANY" : "PROJECT"; }

    public Map<Long, ProjectPlanPurchaseItemDO> approvedItems(ProjectPlanApprovalDO plan, String ownerType, Long projectId) {
        ProjectPlanPurchaseItemService.validateOwnership(ownerType, projectId);
        if ("PROJECT".equals(ownerType)) requireProject(projectId);
        Map<Long, ProjectPlanPurchaseItemDO> result = new LinkedHashMap<>();
        for (ProjectPlanPurchaseItemDO item : planItemMapper.selectListByPlanApprovalId(plan.getId())) {
            ProjectPlanPurchaseItemService.validateOwnership(item.getOwnerType(), item.getProjectId());
            if (!ownerType.equals(item.getOwnerType()) || !Objects.equals(projectId, item.getProjectId())) continue;
            validateApprovedItem(item);
            result.put(item.getId(), item);
        }
        if (result.isEmpty()) throw invalid("采购审批没有所选归属的物料明细，不能办理采购入库");
        return result;
    }

    public Map<Long, BigDecimal> received(Long planId, Long projectId) {
        List<Long> ids = inboundMapper.selectConfirmedByPlanProject(planId, projectId).stream()
                .map(ProjectPurchaseInboundDO::getId).collect(Collectors.toList());
        return sumReceivedQuantities(itemMapper.selectByInboundIds(ids));
    }

    /** 同一审批锁内读可见项目的有效入库事实；缺值表示数据不足以判断。 */
    public Map<Long, Boolean> projectReceiptStatus(Long planId, Map<Long, List<ProjectPlanPurchaseItemDO>> sources) {
        if (sources.isEmpty()) return Collections.emptyMap();
        Map<Long, Long> projectBySourceId = new HashMap<>();
        sources.forEach((projectId, items) ->
                items.forEach(item -> projectBySourceId.put(item.getId(), projectId)));
        Map<Long, Long> projectByInboundId = new LinkedHashMap<>();
        for (ProjectPurchaseInboundDO doc : inboundMapper.selectConfirmedByPlanProjects(planId, sources.keySet())) {
            projectByInboundId.put(doc.getId(), doc.getProjectId());
        }
        List<ProjectPurchaseInboundItemDO> receiptItems = projectByInboundId.isEmpty() ? Collections.emptyList()
                : itemMapper.selectByInboundIds(new ArrayList<>(projectByInboundId.keySet()));
        Set<Long> unknownProjects = new HashSet<>();
        Set<Long> inboundsWithItems = new HashSet<>();
        List<ProjectPurchaseInboundItemDO> matchingItems = new ArrayList<>();
        for (ProjectPurchaseInboundItemDO item : receiptItems) {
            Long projectId = projectByInboundId.get(item.getInboundId());
            Long sourceProjectId = projectBySourceId.get(item.getPlanItemId());
            inboundsWithItems.add(item.getInboundId());
            if (projectId == null || !projectId.equals(sourceProjectId)
                    || item.getQty() == null || item.getQty().signum() <= 0) {
                unknownProjects.add(projectId);
                unknownProjects.add(sourceProjectId);
                continue;
            }
            matchingItems.add(item);
        }
        projectByInboundId.forEach((id, projectId) -> {
            if (!inboundsWithItems.contains(id)) unknownProjects.add(projectId);
        });
        Map<Long, BigDecimal> received = sumReceivedQuantities(matchingItems);
        Map<Long, Boolean> result = new HashMap<>();
        sources.forEach((projectId, items) -> {
            if (unknownProjects.contains(projectId)) {
                log.warn("采购入库完成状态查询：审批{}项目{}存在无效入库明细或来源不一致", planId, projectId);
                return;
            }
            Boolean complete = fullyReceived(planId, projectId, items, received);
            if (complete != null) result.put(projectId, complete);
        });
        return result;
    }

    private Boolean fullyReceived(Long planId, Long projectId, List<ProjectPlanPurchaseItemDO> items,
                                  Map<Long, BigDecimal> received) {
        boolean complete = true;
        for (ProjectPlanPurchaseItemDO item : items) {
            try {
                validateApprovedItem(item);
            } catch (ServiceException error) {
                log.warn("采购入库完成状态查询：审批{}项目{}的采购来源无效，{}", planId, projectId, error.getMessage());
                return null;
            }
            int remaining = item.getQty().compareTo(received.getOrDefault(item.getId(), BigDecimal.ZERO));
            if (remaining < 0) {
                log.warn("采购入库完成状态查询：审批{}项目{}累计入库数量超过采购审批数量", planId, projectId);
                return null;
            }
            complete &= remaining == 0;
        }
        return complete;
    }

    private void validateApprovedItem(ProjectPlanPurchaseItemDO item) {
        ProjectPlanPurchaseItemService.validateQuantity(item.getQty(), "采购入库来源");
        ProjectPlanPurchaseItemService.validatePrice(item.getUnitPrice(), "采购入库来源");
        if (Boolean.TRUE.equals(item.getManualMaterial())) {
            ProjectPlanPurchaseItemService.validateManualMaterial(item.getMaterialName(), item.getSpecModel(),
                    item.getUnit(), "采购入库来源");
        }
    }

    private Map<Long, BigDecimal> sumReceivedQuantities(List<ProjectPurchaseInboundItemDO> items) {
        Map<Long, BigDecimal> result = new HashMap<>();
        for (ProjectPurchaseInboundItemDO item : items)
            result.merge(item.getPlanItemId(), item.getQty(), BigDecimal::add);
        return result;
    }

    public void validateLine(Long id, BigDecimal qty, ProjectPlanPurchaseItemDO source, Set<Long> seen) {
        if (source == null) throw invalid("所选明细不属于关联采购审批及所选归属");
        if (!seen.add(id)) throw invalid("同一采购审批明细不可重复添加");
        ProjectPlanPurchaseItemService.validateQuantity(qty, "采购入库");
        if (qty.compareTo(source.getQty()) != 0)
            throw invalid("必须按来源采购明细批准数量一次入库，不支持修改数量或分批入库");
    }

    public void validateNotReceived(Long planItemId, Map<Long, BigDecimal> received) {
        if (received.getOrDefault(planItemId, BigDecimal.ZERO).signum() != 0)
            throw invalid("来源采购明细已入库，不能重复入库");
    }

    public void validateDocumentOwnership(ProjectPurchaseInboundDO doc, List<ProjectPurchaseInboundItemDO> items) {
        if (items.isEmpty()) throw invalid("采购入库明细不能为空");
        if (doc.getProjectId() != null) { requireProject(doc.getProjectId()); return; }
        // 空项目只能来自公司来源；不将任意空项目旧数据视为合法公司单。
        Map<Long, ProjectPlanPurchaseItemDO> sources = planItemMapper.selectListByPlanApprovalId(doc.getPlanApprovalId())
                .stream().collect(Collectors.toMap(ProjectPlanPurchaseItemDO::getId, item -> item));
        for (ProjectPurchaseInboundItemDO item : items) {
            ProjectPlanPurchaseItemDO source = sources.get(item.getPlanItemId());
            if (source == null || !"COMPANY".equals(source.getOwnerType()) || source.getProjectId() != null)
                throw invalid("公司入库单与采购来源归属不一致，请核对原单");
        }
    }

    private RuntimeException invalid(String reason) {
        log.warn("采购入库校验失败：{}", reason);
        return exception0(BAD_REQUEST.getCode(), "采购入库校验失败：" + reason);
    }
}
