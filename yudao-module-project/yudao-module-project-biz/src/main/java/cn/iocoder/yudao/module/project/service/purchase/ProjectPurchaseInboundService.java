package cn.iocoder.yudao.module.project.service.purchase;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.*;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.*;
import cn.iocoder.yudao.module.project.dal.mysql.plan.*;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBalanceService;
import cn.iocoder.yudao.module.project.service.material.ProjectStockAdjustReqDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectSingleWarehouse;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanPurchaseItemService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.module.project.enums.ProjectInboundStatusEnum.*;
import static cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum.APPROVED;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.PURCHASE_INBOUND;

/** 采购入库只改变物料库存，不推进成品验收或履约数量。 */
@Service
public class ProjectPurchaseInboundService {
    @Resource private ProjectPurchaseInboundMapper inboundMapper;
    @Resource private ProjectPurchaseInboundItemMapper itemMapper;
    @Resource private ProjectPlanApprovalMapper planMapper;
    @Resource private ProjectPlanPurchaseItemMapper planItemMapper;
    @Resource private ProjectMaterialMapper materialMapper;
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private ProjectStockBalanceService stockService;
    @Resource private ProjectOperationLogService operationLogService;

    @Transactional(rollbackFor = Exception.class)
    public Long create(ProjectPurchaseInboundSaveReqVO req, Long operator) {
        requireOperator(operator);
        ProjectPlanApprovalDO plan = lockApprovedPlan(req.getPlanApprovalId());
        validateNo(null, req.getInboundNo());
        List<ProjectPurchaseInboundItemDO> items = buildItems(req, plan);
        ProjectPurchaseInboundDO doc = BeanUtils.toBean(req, ProjectPurchaseInboundDO.class);
        doc.setId(null);
        doc.setPlanNo(plan.getPlanNo());
        doc.setStatus(DRAFT.getStatus());
        doc.setTotalQty(total(items));
        requireRows(inboundMapper.insert(doc), 1);
        insertItems(doc.getId(), items);
        log(doc, operator, "create", "创建采购入库草稿", null, Collections.emptyMap(), snapshot(doc, items));
        return doc.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(ProjectPurchaseInboundSaveReqVO req, Long operator) {
        requireOperator(operator);
        ProjectPurchaseInboundDO doc = lockInbound(req.getId());
        requireStatus(doc, DRAFT.getStatus());
        ProjectPlanApprovalDO plan = lockApprovedPlan(req.getPlanApprovalId());
        validateDocumentProjects(doc, itemMapper.selectByInboundId(doc.getId()));
        validateNo(doc.getId(), req.getInboundNo());
        List<ProjectPurchaseInboundItemDO> items = buildItems(req, plan);
        List<ProjectPurchaseInboundItemDO> old = itemMapper.selectByInboundId(doc.getId());
        Map<String, Object> before = snapshot(doc, old);
        ProjectPurchaseInboundDO updated = BeanUtils.toBean(req, ProjectPurchaseInboundDO.class);
        updated.setPlanNo(plan.getPlanNo());
        updated.setTotalQty(total(items));
        updated.setStatus(doc.getStatus());
        requireRows(inboundMapper.updateById(updated), 1);
        requireRows(itemMapper.deleteByInboundId(doc.getId()), old.size());
        insertItems(doc.getId(), items);
        log(updated, operator, "update", "修改采购入库草稿", null, before, snapshot(updated, items));
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id, Long operator) {
        requireOperator(operator);
        ProjectPurchaseInboundDO doc = lockInbound(id);
        requireStatus(doc, DRAFT.getStatus());
        validateDocumentProjects(doc, itemMapper.selectByInboundId(doc.getId()));
        List<ProjectPurchaseInboundItemDO> items = itemMapper.selectByInboundId(id);
        requireRows(itemMapper.deleteByInboundId(id), items.size());
        requireRows(inboundMapper.deleteById(id), 1);
        log(doc, operator, "delete", "删除采购入库草稿", null, snapshot(doc, items), Collections.singletonMap("deleted", true));
    }

    @Transactional(rollbackFor = Exception.class)
    public void confirm(Long id, Long operator) {
        requireOperator(operator);
        // 所有单据写操作先锁单据，再锁计划；计划锁串行化额度检查与状态落库。
        ProjectPurchaseInboundDO doc = lockInbound(id);
        if (CONFIRMED.getStatus().equals(doc.getStatus())) { validateDocumentProjects(doc, itemMapper.selectByInboundId(doc.getId())); return; }
        requireStatus(doc, DRAFT.getStatus());
        ProjectPlanApprovalDO plan = lockApprovedPlan(doc.getPlanApprovalId());
        if (projectMapper.selectByIdForUpdate(doc.getProjectId()) == null) throw invalid("项目不存在或无权访问");
        List<ProjectPurchaseInboundItemDO> items = itemMapper.selectByInboundId(id);
        if (items.isEmpty()) throw invalid("采购入库明细不能为空");
        Map<Long, ProjectPlanPurchaseItemDO> approved = approvedItems(plan, doc.getProjectId());
        validateNotReceived(plan.getId(), doc.getProjectId());
        Set<Long> seen = new HashSet<>();
        for (ProjectPurchaseInboundItemDO item : items) {
            ProjectPlanPurchaseItemDO source = approved.get(item.getPlanItemId());
            validateLine(item.getPlanItemId(), item.getQty(), source, seen);
            if (!Objects.equals(source.getMaterialId(), item.getMaterialId())
                    || source.getUnitPrice().compareTo(item.getUnitPrice()) != 0)
                throw invalid("采购明细与批准内容不一致，请重新编辑草稿");
            validateMaterial(item.getMaterialId());
        }
        if (seen.size() != approved.size()) throw invalid("必须按所选项目全部明细一次入库，不支持分批入库");
        Map<String, Object> before = snapshot(doc, items);
        // 固定物料锁顺序，避免不同采购单多物料入库时交叉锁。
        items.sort(Comparator.comparing(ProjectPurchaseInboundItemDO::getMaterialId).thenComparing(ProjectPurchaseInboundItemDO::getId));
        for (ProjectPurchaseInboundItemDO item : items) stockService.increaseStock(stockRequest(doc, item, false));
        doc.setStatus(CONFIRMED.getStatus());
        doc.setConfirmTime(LocalDateTime.now());
        doc.setConfirmUserId(operator);
        requireRows(inboundMapper.updateById(doc), 1);
        log(doc, operator, "confirm", "确认采购入库", null, before, snapshot(doc, items));
    }

    @Transactional(rollbackFor = Exception.class)
    public void reverse(Long id, Long operator, String reason) {
        requireOperator(operator);
        if (reason == null || reason.trim().isEmpty() || reason.length() > 500) throw invalid("请填写500字以内的冲销原因");
        ProjectPurchaseInboundDO doc = lockInbound(id);
        if (REVERSED.getStatus().equals(doc.getStatus())) { validateDocumentProjects(doc, itemMapper.selectByInboundId(doc.getId())); return; }
        requireStatus(doc, CONFIRMED.getStatus());
        // 反冲不要求当前审批状态，但必须锁住原计划，与其它收货额度检查串行。
        if (planMapper.selectByIdForUpdate(doc.getPlanApprovalId()) == null) throw invalid("关联采购审批不存在，无法冲销");
        if (projectMapper.selectByIdForUpdate(doc.getProjectId()) == null) throw invalid("项目不存在或无权访问");
        validateDocumentProjects(doc, itemMapper.selectByInboundId(doc.getId()));
        List<ProjectPurchaseInboundItemDO> items = itemMapper.selectByInboundId(id);
        if (items.isEmpty()) throw invalid("采购入库明细不能为空");
        Map<String, Object> before = snapshot(doc, items);
        items.sort(Comparator.comparing(ProjectPurchaseInboundItemDO::getMaterialId).thenComparing(ProjectPurchaseInboundItemDO::getId));
        for (ProjectPurchaseInboundItemDO item : items) stockService.decreaseStock(stockRequest(doc, item, true));
        doc.setStatus(REVERSED.getStatus());
        doc.setReverseTime(LocalDateTime.now());
        doc.setReverseUserId(operator);
        doc.setReverseReason(reason.trim());
        requireRows(inboundMapper.updateById(doc), 1);
        log(doc, operator, "reverse", "冲销采购入库", reason, before, snapshot(doc, items));
    }

    public ProjectPurchaseInboundRespVO get(Long id) {
        ProjectPurchaseInboundDO doc = inboundMapper.selectById(id);
        if (doc == null) throw invalid("采购入库单不存在");
        List<ProjectPurchaseInboundItemDO> items = itemMapper.selectByInboundId(id);
        validateDocumentProjects(doc, items);
        ProjectPurchaseInboundRespVO result = BeanUtils.toBean(doc, ProjectPurchaseInboundRespVO.class);
        result.setItems(BeanUtils.toBean(items, ProjectPurchaseInboundRespVO.Item.class));
        result.setProjectName(requireProject(doc.getProjectId()).getProjectName());
        return result;
    }

    public PageResult<ProjectPurchaseInboundRespVO> page(ProjectPurchaseInboundPageReqVO req) {
        PageResult<ProjectPurchaseInboundDO> page = inboundMapper.selectPage(req);
        List<ProjectPurchaseInboundRespVO> rows = BeanUtils.toBean(page.getList(), ProjectPurchaseInboundRespVO.class);
        for (ProjectPurchaseInboundRespVO row : rows) row.setProjectName(requireProject(row.getProjectId()).getProjectName());
        return new PageResult<>(rows, page.getTotal());
    }

    @Transactional(rollbackFor = Exception.class)
    public List<ProjectPurchasePlanItemRespVO> planItems(Long planId, Long projectId) {
        ProjectPlanApprovalDO plan = lockApprovedPlan(planId);
        Map<Long, BigDecimal> received = received(planId, projectId);
        List<ProjectPurchasePlanItemRespVO> result = new ArrayList<>();
        for (ProjectPlanPurchaseItemDO item : approvedItems(plan, projectId).values()) {
            ProjectPurchasePlanItemRespVO row = BeanUtils.toBean(item, ProjectPurchasePlanItemRespVO.class);
            row.setPlanItemId(item.getId());
            row.setProjectName(requireProject(item.getProjectId()).getProjectName());
            row.setReceivedQty(received.getOrDefault(item.getId(), BigDecimal.ZERO));
            row.setRemainingQty(item.getQty().subtract(row.getReceivedQty()));
            if (row.getRemainingQty().signum() < 0) throw invalid("累计入库数量超过采购审批数量，请核对历史记录");
            result.add(row);
        }
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public List<ProjectPurchasePlanProjectRespVO> planProjects(Long planId) {
        ProjectPlanApprovalDO plan = lockApprovedPlan(planId);
        Set<Long> ids = new LinkedHashSet<>();
        for (ProjectPlanPurchaseItemDO item : planItemMapper.selectListByPlanApprovalId(planId)) {
            Long projectId = item.getProjectId() == null ? plan.getProjectId() : item.getProjectId();
            if (projectId == null) throw invalid("采购审批明细缺少项目，请核对审批内容");
            ids.add(projectId);
        }
        if (ids.isEmpty()) throw invalid("采购审批没有物料明细");
        List<ProjectPurchasePlanProjectRespVO> result = new ArrayList<>();
        for (ProjectBaseDO project : projectMapper.selectBatchIds(ids)) {
            ProjectPurchasePlanProjectRespVO row = new ProjectPurchasePlanProjectRespVO();
            row.setId(project.getId());
            row.setProjectName(project.getProjectName());
            result.add(row);
        }
        return result;
    }

    private ProjectPurchaseInboundDO lockInbound(Long id) {
        if (id == null) throw invalid("采购入库单不能为空");
        ProjectPurchaseInboundDO doc = inboundMapper.selectByIdForUpdate(id);
        if (doc == null) throw invalid("采购入库单不存在");
        return doc;
    }

    private ProjectPlanApprovalDO lockApprovedPlan(Long id) {
        ProjectPlanApprovalDO plan = id == null ? null : planMapper.selectByIdForUpdate(id);
        if (plan == null || !APPROVED.getStatus().equals(plan.getStatus())
                || !ProjectPlanPurchaseItemService.isPurchase(plan.getPlanType()))
            throw invalid("请选择已审批通过的采购计划");
        return plan;
    }

    private ProjectBaseDO requireProject(Long id) {
        ProjectBaseDO project = id == null ? null : projectMapper.selectById(id);
        if (project == null) throw invalid("项目不存在或无权访问");
        return project;
    }

    private Map<Long, ProjectPlanPurchaseItemDO> approvedItems(ProjectPlanApprovalDO plan, Long selectedProjectId) {
        requireProject(selectedProjectId);
        Map<Long, ProjectPlanPurchaseItemDO> result = new LinkedHashMap<>();
        for (ProjectPlanPurchaseItemDO item : planItemMapper.selectListByPlanApprovalId(plan.getId())) {
            Long projectId = item.getProjectId() == null ? plan.getProjectId() : item.getProjectId();
            if (!Objects.equals(projectId, selectedProjectId)) continue;
            item.setProjectId(projectId);
            result.put(item.getId(), item);
        }
        if (result.isEmpty()) throw invalid("采购审批没有物料明细，不能办理采购入库");
        return result;
    }

    private Map<Long, BigDecimal> received(Long planId, Long projectId) {
        List<Long> ids = inboundMapper.selectConfirmedByPlanProject(planId, projectId).stream().map(ProjectPurchaseInboundDO::getId).collect(Collectors.toList());
        Map<Long, BigDecimal> result = new HashMap<>();
        for (ProjectPurchaseInboundItemDO item : itemMapper.selectByInboundIds(ids)) result.merge(item.getPlanItemId(), item.getQty(), BigDecimal::add);
        return result;
    }

    private List<ProjectPurchaseInboundItemDO> buildItems(ProjectPurchaseInboundSaveReqVO req, ProjectPlanApprovalDO plan) {
        if (req.getItems() == null || req.getItems().isEmpty() || req.getItems().size() > 500) throw invalid("请填写1至500条采购入库明细");
        Map<Long, ProjectPlanPurchaseItemDO> approved = approvedItems(plan, req.getProjectId());
        validateNotReceived(plan.getId(), req.getProjectId());
        Set<Long> seen = new HashSet<>();
        List<ProjectPurchaseInboundItemDO> result = new ArrayList<>();
        for (ProjectPurchaseInboundSaveReqVO.Item item : req.getItems()) {
            if (item == null) throw invalid("采购入库明细不能为空");
            ProjectPlanPurchaseItemDO source = approved.get(item.getPlanItemId());
            validateLine(item.getPlanItemId(), item.getQty(), source, seen);
            validateMaterial(source.getMaterialId());
            BigDecimal amount = item.getQty().multiply(source.getUnitPrice()).setScale(2, RoundingMode.HALF_UP);
            if (amount.precision() - amount.scale() > 16) throw invalid("采购入库金额超过允许范围");
            result.add(ProjectPurchaseInboundItemDO.builder().planItemId(source.getId()).materialId(source.getMaterialId())
                    .materialName(source.getMaterialName()).unit(source.getUnit()).qty(item.getQty())
                    .unitPrice(source.getUnitPrice()).amount(amount).build());
        }
        if (seen.size() != approved.size()) throw invalid("必须按所选项目全部明细一次入库，不支持分批入库");
        return result;
    }

    private void validateLine(Long id, BigDecimal qty, ProjectPlanPurchaseItemDO source, Set<Long> seen) {
        if (source == null) throw invalid("所选明细不属于关联采购审批");
        if (!seen.add(id)) throw invalid("同一采购审批明细不可重复添加");
        if (qty == null || qty.signum() <= 0 || qty.stripTrailingZeros().scale() > 4 || qty.precision() - qty.scale() > 14)
            throw invalid("入库数量必须大于0，最多14位整数和4位小数");
        if (qty.compareTo(source.getQty()) != 0) throw invalid("必须按所选项目批准数量一次入库，不支持修改数量或分批入库");
    }

    private void validateNotReceived(Long planId, Long projectId) {
        if (!inboundMapper.selectConfirmedByPlanProject(planId, projectId).isEmpty()) throw invalid("该采购审批的所选项目已完成入库，不能重复入库");
    }

    private void validateDocumentProjects(ProjectPurchaseInboundDO doc, List<ProjectPurchaseInboundItemDO> items) {
        requireProject(doc.getProjectId());
        if (items.isEmpty()) throw invalid("采购入库明细不能为空");
    }

    private void validateMaterial(Long id) {
        ProjectMaterialDO material = materialMapper.selectById(id);
        if (material == null || !CommonStatusEnum.ENABLE.getStatus().equals(material.getStatus())) throw invalid("采购物料不存在或已停用");
    }

    private void validateNo(Long id, String number) {
        if (number == null || number.trim().isEmpty() || number.length() > 100) throw invalid("请填写100字以内的采购入库单号");
        ProjectPurchaseInboundDO existing = inboundMapper.selectOne(ProjectPurchaseInboundDO::getInboundNo, number);
        if (existing != null && !Objects.equals(existing.getId(), id)) throw invalid("采购入库单号已存在");
    }

    private BigDecimal total(List<ProjectPurchaseInboundItemDO> items) {
        BigDecimal total = items.stream().map(ProjectPurchaseInboundItemDO::getQty).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.precision() - total.scale() > 14) throw invalid("入库总数量超过允许范围");
        return total;
    }

    private void insertItems(Long id, List<ProjectPurchaseInboundItemDO> items) {
        for (ProjectPurchaseInboundItemDO item : items) {
            item.setInboundId(id);
            requireRows(itemMapper.insert(item), 1);
        }
    }

    private ProjectStockAdjustReqDTO stockRequest(ProjectPurchaseInboundDO doc, ProjectPurchaseInboundItemDO item, boolean reverse) {
        String key = PURCHASE_INBOUND + ":" + doc.getId() + ":" + item.getId();
        return ProjectStockAdjustReqDTO.builder().materialId(item.getMaterialId()).projectId(doc.getProjectId())
                .bizType(PURCHASE_INBOUND).bizNo(doc.getInboundNo()).bizId(doc.getId()).bizItemId(item.getId())
                .warehouseCode(ProjectSingleWarehouse.CODE).warehouseName(ProjectSingleWarehouse.NAME)
                .unit(item.getUnit()).qty(item.getQty()).unitPrice(item.getUnitPrice()).amount(item.getAmount())
                .idempotencyKey(reverse ? "reverse:" + key : key).reverseFlag(reverse)
                .reverseSourceIdempotencyKey(reverse ? key : null).build();
    }

    private void requireStatus(ProjectPurchaseInboundDO doc, String status) {
        if (!status.equals(doc.getStatus())) throw invalid("采购入库单当前状态不允许此操作，请刷新后重试");
    }
    private void requireOperator(Long operator) {
        if (operator == null) throw invalid("当前登录用户不存在");
    }
    private void requireRows(int actual, int expected) {
        if (actual != expected) throw new IllegalStateException("采购入库写入失败，已取消操作：" + actual + "/" + expected);
    }
    private RuntimeException invalid(String message) { return exception0(BAD_REQUEST.getCode(), message); }
    private Map<String, Object> snapshot(ProjectPurchaseInboundDO doc, List<ProjectPurchaseInboundItemDO> items) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("document", BeanUtils.toBean(doc, ProjectPurchaseInboundRespVO.class));
        result.put("items", BeanUtils.toBean(items, ProjectPurchaseInboundRespVO.Item.class));
        return result;
    }
    private void log(ProjectPurchaseInboundDO doc, Long operator, String action, String name, String reason, Map<String, Object> before, Map<String, Object> after) {
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder().objectCode(PURCHASE_INBOUND)
                .bizId(doc.getId()).projectId(doc.getProjectId()).operatorUserId(operator)
                .actionType("purchase_inbound_" + action).actionName(name).reason(reason)
                .beforeSnapshot(before).afterSnapshot(after).build());
    }
}
