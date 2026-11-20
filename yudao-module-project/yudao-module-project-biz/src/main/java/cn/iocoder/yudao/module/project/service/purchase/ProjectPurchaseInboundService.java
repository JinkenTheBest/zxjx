package cn.iocoder.yudao.module.project.service.purchase;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.*;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.*;
import cn.iocoder.yudao.module.project.dal.mysql.plan.*;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBalanceService;
import cn.iocoder.yudao.module.project.service.material.ProjectInitializationMaterialService;
import cn.iocoder.yudao.module.project.service.material.ProjectStockInboundBatchService;
import cn.iocoder.yudao.module.project.service.material.ProjectStockAdjustReqDTO;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanPurchaseItemService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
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
@lombok.extern.slf4j.Slf4j
public class ProjectPurchaseInboundService {
    @Resource private ProjectPurchaseInboundMapper inboundMapper;
    @Resource private ProjectPurchaseInboundItemMapper itemMapper;
    @Resource private ProjectPlanApprovalMapper planMapper;
    @Resource private ProjectPlanPurchaseItemMapper planItemMapper;
    @Resource private ProjectPurchaseInboundSourceService sourceService;
    @Resource private ProjectPurchaseInboundCompanySourceService companySourceService;
    @Resource private ProjectMaterialMapper materialMapper;
    @Resource private ProjectInitializationMaterialService materialIdentityService;
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private ProjectStockBalanceService stockService;
    @Resource private ProjectStockInboundBatchService inboundBatchService;
    @Resource private ProjectWarehouseService warehouseService;
    @Resource private ProjectOperationLogService operationLogService;

    @Transactional(rollbackFor = Exception.class)
    public Long create(ProjectPurchaseInboundSaveReqVO req, Long operator) {
        requireOperator(operator);
        ProjectPlanPurchaseItemService.validateOwnership(req.getOwnerType(), req.getProjectId());
        ProjectPlanApprovalDO plan = lockApprovedPlan(req.getPlanApprovalId(), req.getOwnerType());
        validateNo(null, req.getInboundNo());
        List<ProjectPurchaseInboundItemDO> items = buildItems(req, plan, requireCurrentWarehouse(req.getWarehouseId()));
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
        ProjectPlanPurchaseItemService.validateOwnership(req.getOwnerType(), req.getProjectId());
        ProjectPurchaseInboundDO doc = lockInbound(req.getId());
        requireStatus(doc, DRAFT.getStatus());
        ProjectPlanApprovalDO plan = lockApprovedPlan(req.getPlanApprovalId(), req.getOwnerType());
        List<ProjectPurchaseInboundItemDO> old = itemMapper.selectByInboundId(doc.getId());
        validateDocumentProjects(doc, old);
        validateNo(doc.getId(), req.getInboundNo());
        ProjectWarehouseDO warehouse = requireCurrentWarehouse(req.getWarehouseId());
        validateWarehouses(old, "采购入库草稿编辑", warehouse.getId());
        List<ProjectPurchaseInboundItemDO> items = buildItems(req, plan, warehouse);
        Map<String, Object> before = snapshot(doc, old);
        ProjectPurchaseInboundDO updated = BeanUtils.toBean(req, ProjectPurchaseInboundDO.class);
        updated.setPlanNo(plan.getPlanNo());
        updated.setTotalQty(total(items));
        updated.setStatus(doc.getStatus());
        requireRows(inboundMapper.updateDraft(updated), 1);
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

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void confirm(Long id, Long operator) {
        requireOperator(operator);
        // 所有单据写操作先锁单据，再锁计划；计划锁串行化额度检查与状态落库。
        ProjectPurchaseInboundDO doc = lockInbound(id);
        if (CONFIRMED.getStatus().equals(doc.getStatus())) {
            List<ProjectPurchaseInboundItemDO> items = itemMapper.selectByInboundId(doc.getId());
            validateDocumentProjects(doc, items);
            inboundBatchService.requireExistingForInbound(PURCHASE_INBOUND, id, items.get(0).getWarehouseId());
            return;
        }
        requireStatus(doc, DRAFT.getStatus());
        ProjectPlanApprovalDO plan = lockApprovedPlan(doc.getPlanApprovalId(), sourceService.ownerType(doc.getProjectId()));
        if (doc.getProjectId() != null && projectMapper.selectByIdForUpdate(doc.getProjectId()) == null)
            throw invalid("项目不存在或无权访问");
        List<ProjectPurchaseInboundItemDO> items = itemMapper.selectByInboundId(id);
        if (items.isEmpty()) throw invalid("采购入库明细不能为空");
        Map<Long, ProjectPlanPurchaseItemDO> approved = sourceService.approvedItems(plan, sourceService.ownerType(doc.getProjectId()), doc.getProjectId());
        Map<Long, BigDecimal> received = sourceService.received(plan.getId(), doc.getProjectId());
        Set<Long> seen = new HashSet<>();
        for (ProjectPurchaseInboundItemDO item : items) {
            ProjectPlanPurchaseItemDO source = approved.get(item.getPlanItemId());
            sourceService.validateLine(item.getPlanItemId(), item.getQty(), source, seen);
            sourceService.validateNotReceived(item.getPlanItemId(), received);
            boolean manual = Boolean.TRUE.equals(source.getManualMaterial());
            boolean sourceMatches = manual
                    ? item.getMaterialId() == null && Objects.equals(source.getMaterialName(), item.getMaterialName())
                            && Objects.equals(source.getSpecModel(), item.getSpecModel())
                            && Objects.equals(source.getUnit(), item.getUnit())
                    : Objects.equals(source.getMaterialId(), item.getMaterialId());
            if (!sourceMatches
                    || item.getUnitPrice() == null || source.getUnitPrice().compareTo(item.getUnitPrice()) != 0
                    || item.getAmount() == null || ProjectPlanPurchaseItemService.lineAmount(item.getQty(), source.getUnitPrice()).compareTo(item.getAmount()) != 0)
                throw invalid("采购明细与批准内容不一致，请重新编辑草稿");
            if (!manual) validateMaterial(source.getMaterialId());
        }
        validateWarehouses(items, "确认采购入库", items.get(0).getWarehouseId());
        Map<String, Object> before = snapshot(doc, items);
        Set<Long> newlyResolvedItems = bindManualMaterials(items, approved, operator);
        // 固定物料锁顺序，避免不同采购单多物料入库时交叉锁。
        items.sort(Comparator.comparing(ProjectPurchaseInboundItemDO::getMaterialId).thenComparing(ProjectPurchaseInboundItemDO::getId));
        for (ProjectPurchaseInboundItemDO item : items) {
            if (newlyResolvedItems.contains(item.getId())) {
                requireMatchedMaterialForUpdate(item);
            }
            stockService.increaseStock(stockRequest(doc, item, false, operator));
        }
        doc.setStatus(CONFIRMED.getStatus());
        doc.setConfirmTime(LocalDateTime.now());
        doc.setConfirmUserId(operator);
        requireRows(inboundMapper.updateById(doc), 1);
        inboundBatchService.createForNewlyConfirmedInbound(PURCHASE_INBOUND, id, items.get(0).getWarehouseId());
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
        if (doc.getProjectId() == null) companySourceService.lockOriginalPlan(doc.getPlanApprovalId());
        else if (planMapper.selectByIdForUpdate(doc.getPlanApprovalId()) == null) throw invalid("关联采购审批不存在，无法冲销");
        if (doc.getProjectId() != null && projectMapper.selectByIdForUpdate(doc.getProjectId()) == null)
            throw invalid("项目不存在或无权访问");
        validateDocumentProjects(doc, itemMapper.selectByInboundId(doc.getId()));
        List<ProjectPurchaseInboundItemDO> items = itemMapper.selectByInboundId(id);
        if (items.isEmpty()) throw invalid("采购入库明细不能为空");
        validateWarehouses(items, "冲销采购入库", null);
        Map<String, Object> before = snapshot(doc, items);
        items.sort(Comparator.comparing(ProjectPurchaseInboundItemDO::getMaterialId).thenComparing(ProjectPurchaseInboundItemDO::getId));
        for (ProjectPurchaseInboundItemDO item : items) {
            ProjectStockAdjustReqDTO request = stockRequest(doc, item, true, operator);
            stockService.decreaseStock(request);
        }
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
        fillOwnership(result);
        return result;
    }

    public PageResult<ProjectPurchaseInboundRespVO> page(ProjectPurchaseInboundPageReqVO req) {
        PageResult<ProjectPurchaseInboundDO> page = inboundMapper.selectPage(req);
        List<ProjectPurchaseInboundRespVO> rows = BeanUtils.toBean(page.getList(), ProjectPurchaseInboundRespVO.class);
        for (int index = 0; index < rows.size(); index++) {
            ProjectPurchaseInboundRespVO row = rows.get(index);
            if (row.getProjectId() == null) validateDocumentProjects(page.getList().get(index), itemMapper.selectByInboundId(row.getId()));
            fillOwnership(row);
        }
        return new PageResult<>(rows, page.getTotal());
    }

    private void fillOwnership(ProjectPurchaseInboundRespVO row) {
        row.setOwnerType(sourceService.ownerType(row.getProjectId()));
        row.setProjectName(row.getProjectId() == null ? "公司采购" : sourceService.requireProject(row.getProjectId()).getProjectName());
    }

    @Transactional(rollbackFor = Exception.class)
    public List<ProjectPurchasePlanItemRespVO> planItems(Long planId, Long projectId, String ownerType) {
        ProjectPlanPurchaseItemService.validateOwnership(ownerType, projectId);
        ProjectPlanApprovalDO plan = lockApprovedPlan(planId, ownerType);
        Map<Long, BigDecimal> received = sourceService.received(planId, projectId);
        List<ProjectPurchasePlanItemRespVO> result = new ArrayList<>();
        for (ProjectPlanPurchaseItemDO item : sourceService.approvedItems(plan, ownerType, projectId).values()) {
            ProjectPurchasePlanItemRespVO row = BeanUtils.toBean(item, ProjectPurchasePlanItemRespVO.class);
            row.setPlanItemId(item.getId());
            row.setProjectName(projectId == null ? "公司采购" : sourceService.requireProject(projectId).getProjectName());
            row.setReceivedQty(received.getOrDefault(item.getId(), BigDecimal.ZERO));
            row.setRemainingQty(item.getQty().subtract(row.getReceivedQty()));
            if (row.getRemainingQty().signum() < 0) throw invalid("累计入库数量超过采购审批数量，请核对历史记录");
            result.add(row);
        }
        fillPlanItemSpecifications(result);
        return result;
    }

    private void fillPlanItemSpecifications(List<ProjectPurchasePlanItemRespVO> items) {
        List<Long> ids = items.stream().filter(item -> item.getSpecModel() == null)
                .map(ProjectPurchasePlanItemRespVO::getMaterialId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (ids.isEmpty()) return;
        Map<Long, ProjectMaterialDO> materials = materialMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(ProjectMaterialDO::getId, material -> material));
        for (ProjectPurchasePlanItemRespVO item : items) {
            ProjectMaterialDO material = materials.get(item.getMaterialId());
            if (item.getSpecModel() == null && material != null) item.setSpecModel(material.getSpecModel());
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public List<ProjectPurchasePlanProjectRespVO> planProjects(Long planId) {
        return planProjects(planId, "PROJECT");
    }

    @Transactional(rollbackFor = Exception.class)
    public List<ProjectPurchasePlanProjectRespVO> planProjects(Long planId, String ownerType) {
        return planProjects(planId, ownerType, false);
    }

    @Transactional(rollbackFor = Exception.class)
    public List<ProjectPurchasePlanProjectRespVO> planProjects(Long planId, String ownerType, boolean includeReceiptStatus) {
        if ("COMPANY".equals(ownerType)) {
            companySourceService.lockApprovedPlan(planId);
            ProjectPurchasePlanProjectRespVO row = new ProjectPurchasePlanProjectRespVO();
            row.setOwnerType("COMPANY");
            row.setProjectName("公司采购");
            return Collections.singletonList(row);
        }
        if (!"PROJECT".equals(ownerType)) throw invalid("采购入库来源查询失败：请选择明确的采购归属类型：项目或公司");
        lockApprovedPlan(planId);
        Map<Long, List<ProjectPlanPurchaseItemDO>> sources = new LinkedHashMap<>();
        boolean company = false;
        for (ProjectPlanPurchaseItemDO item : planItemMapper.selectListByPlanApprovalId(planId)) {
            ProjectPlanPurchaseItemService.validateOwnership(item.getOwnerType(), item.getProjectId());
            if ("COMPANY".equals(item.getOwnerType())) company = true;
            else sources.computeIfAbsent(item.getProjectId(), ignored -> new ArrayList<>()).add(item);
        }
        if (sources.isEmpty() && !company) throw invalid("采购审批没有物料明细");
        List<ProjectPurchasePlanProjectRespVO> result = new ArrayList<>();
        // 沿用项目范围过滤：不可见项目不泄露，也不阻塞同计划内可见归属。
        List<ProjectBaseDO> visibleProjects = sources.isEmpty() ? Collections.emptyList()
                : projectMapper.selectBatchIds(sources.keySet());
        Map<Long, Boolean> receiptStatus = Collections.emptyMap();
        if (includeReceiptStatus) {
            Map<Long, List<ProjectPlanPurchaseItemDO>> visibleSources = new LinkedHashMap<>();
            for (ProjectBaseDO project : visibleProjects) {
                visibleSources.put(project.getId(), sources.get(project.getId()));
            }
            receiptStatus = sourceService.projectReceiptStatus(planId, visibleSources);
        }
        for (ProjectBaseDO project : visibleProjects) {
            ProjectPurchasePlanProjectRespVO row = new ProjectPurchasePlanProjectRespVO();
            row.setOwnerType("PROJECT");
            row.setId(project.getId());
            row.setProjectName(project.getProjectName());
            row.setFullyReceived(receiptStatus.get(project.getId()));
            result.add(row);
        }
        if (company) {
            ProjectPurchasePlanProjectRespVO row = new ProjectPurchasePlanProjectRespVO();
            row.setOwnerType("COMPANY");
            row.setProjectName("公司采购");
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

    private ProjectPlanApprovalDO lockApprovedPlan(Long id, String ownerType) {
        return "COMPANY".equals(ownerType) ? companySourceService.lockApprovedPlan(id) : lockApprovedPlan(id);
    }

    private List<ProjectPurchaseInboundItemDO> buildItems(ProjectPurchaseInboundSaveReqVO req, ProjectPlanApprovalDO plan, ProjectWarehouseDO warehouse) {
        if (req.getItems() == null || req.getItems().isEmpty() || req.getItems().size() > 500) throw invalid("请填写1至500条采购入库明细");
        Map<Long, ProjectPlanPurchaseItemDO> approved = sourceService.approvedItems(plan, req.getOwnerType(), req.getProjectId());
        Map<Long, BigDecimal> received = sourceService.received(plan.getId(), req.getProjectId());
        Set<Long> seen = new HashSet<>();
        List<ProjectPurchaseInboundItemDO> result = new ArrayList<>();
        for (ProjectPurchaseInboundSaveReqVO.Item item : req.getItems()) {
            if (item == null) throw invalid("采购入库明细不能为空");
            ProjectPlanPurchaseItemDO source = approved.get(item.getPlanItemId());
            sourceService.validateLine(item.getPlanItemId(), item.getQty(), source, seen);
            sourceService.validateNotReceived(item.getPlanItemId(), received);
            boolean manual = Boolean.TRUE.equals(source.getManualMaterial());
            if (!manual) {
                validateMaterial(source.getMaterialId());
            }
            if (!Objects.equals(item.getWarehouseId(), warehouse.getId())) {
                log.warn("采购入库草稿保存失败：明细仓库与当前仓库不一致，来源明细编号={}", item.getPlanItemId());
                throw invalid("采购入库草稿保存失败：所有明细必须属于当前仓库");
            }
            BigDecimal amount = ProjectPlanPurchaseItemService.lineAmount(item.getQty(), source.getUnitPrice());
            ProjectPlanPurchaseItemService.validateMoney(amount, "采购入库");
            result.add(ProjectPurchaseInboundItemDO.builder().planItemId(source.getId()).materialId(manual ? null : source.getMaterialId())
                    .warehouseId(warehouse.getId()).warehouseCode(warehouse.getCode()).warehouseName(warehouse.getName())
                    .materialName(source.getMaterialName()).specModel(source.getSpecModel()).unit(source.getUnit()).qty(item.getQty())
                    .unitPrice(source.getUnitPrice()).amount(amount).build());
        }
        return result;
    }

    private Set<Long> bindManualMaterials(List<ProjectPurchaseInboundItemDO> items,
            Map<Long, ProjectPlanPurchaseItemDO> approved, Long operator) {
        Comparator<String> textOrder = Comparator.nullsFirst(Comparator.naturalOrder());
        // 先按身份固定建档锁顺序，再按物料 ID 过账。
        List<ProjectPurchaseInboundItemDO> unbound = items.stream().filter(item -> item.getMaterialId() == null)
                .sorted(Comparator.comparing(ProjectPurchaseInboundItemDO::getMaterialName, textOrder)
                        .thenComparing(ProjectPurchaseInboundItemDO::getSpecModel, textOrder)
                        .thenComparing(ProjectPurchaseInboundItemDO::getUnit, textOrder))
                .collect(Collectors.toList());
        Set<Long> newlyResolvedItems = new HashSet<>();
        for (ProjectPurchaseInboundItemDO item : unbound) {
            ProjectPlanPurchaseItemDO source = approved.get(item.getPlanItemId());
            ProjectMaterialDO material = materialIdentityService.resolveForPurchase(source.getMaterialName(),
                    source.getSpecModel(), source.getUnit(), TenantContextHolder.getRequiredTenantId(), operator);
            if (!CommonStatusEnum.ENABLE.getStatus().equals(material.getStatus())) throw invalid("采购物料已停用");
            Long materialId = material.getId();
            // 档案绑定属于本次入库行。冲销后重办会重新按批准快照匹配，原入库仍能追溯。
            requireRows(itemMapper.updateById(ProjectPurchaseInboundItemDO.builder()
                    .id(item.getId()).materialId(materialId).build()), 1);
            item.setMaterialId(materialId);
            newlyResolvedItems.add(item.getId());
        }
        return newlyResolvedItems;
    }

    private void requireMatchedMaterialForUpdate(ProjectPurchaseInboundItemDO item) {
        ProjectMaterialDO material = materialMapper.selectByIdForUpdate(item.getMaterialId());
        if (material == null || !CommonStatusEnum.ENABLE.getStatus().equals(material.getStatus())
                || !Objects.equals(item.getMaterialName(), material.getMaterialName())
                || !Objects.equals(item.getSpecModel(), material.getSpecModel())
                || !Objects.equals(item.getUnit(), material.getUnit())) {
            throw invalid("物料档案名称、规格或单位已变化，或档案已停用，请核对后重试");
        }
    }

    private void validateDocumentProjects(ProjectPurchaseInboundDO doc, List<ProjectPurchaseInboundItemDO> items) {
        sourceService.validateDocumentOwnership(doc, items);
    }

    private void validateMaterial(Long id) {
        ProjectMaterialDO material = id == null ? null : materialMapper.selectById(id);
        if (material == null || !CommonStatusEnum.ENABLE.getStatus().equals(material.getStatus())) throw invalid("采购物料不存在或已停用");
    }

    private ProjectWarehouseDO requireCurrentWarehouse(String warehouseId) {
        Long id;
        try {
            id = Long.valueOf(warehouseId);
        } catch (NumberFormatException ex) {
            log.warn("采购入库草稿保存失败：当前仓库编号无效");
            throw invalid("采购入库草稿保存失败：请选择有效的当前仓库");
        }
        return warehouseService.requireAvailable(id, "采购入库草稿保存");
    }

    private void validateWarehouses(List<ProjectPurchaseInboundItemDO> items, String node, Long expectedWarehouseId) {
        for (ProjectPurchaseInboundItemDO item : items) {
            if (expectedWarehouseId != null && !Objects.equals(expectedWarehouseId, item.getWarehouseId())) {
                log.warn("{}失败：原单明细仓库与当前仓库不一致，明细编号={}", node, item.getId());
                throw invalid(node + "失败：单据所有明细必须属于当前同一仓库，不能跨仓编辑或确认");
            }
        }
        Map<Long, ProjectWarehouseDO> warehouses = warehouseService.requireAvailableInOrder(
                items.stream().map(ProjectPurchaseInboundItemDO::getWarehouseId).collect(Collectors.toList()), node);
        for (ProjectPurchaseInboundItemDO item : items) {
            ProjectWarehouseDO warehouse = warehouses.get(item.getWarehouseId());
            if (!Objects.equals(warehouse.getCode(), item.getWarehouseCode())) {
                log.warn("{}失败：明细仓库标识与仓库档案不一致，明细编号={}，仓库编号={}", node, item.getId(), item.getWarehouseId());
                throw invalid(node + "失败：明细仓库标识与仓库档案不一致，请核对原单仓库");
            }
        }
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

    private ProjectStockAdjustReqDTO stockRequest(ProjectPurchaseInboundDO doc, ProjectPurchaseInboundItemDO item, boolean reverse, Long operator) {
        String key = PURCHASE_INBOUND + ":" + doc.getId() + ":" + item.getId();
        return ProjectStockAdjustReqDTO.builder().materialId(item.getMaterialId()).projectId(doc.getProjectId())
                .bizType(PURCHASE_INBOUND).bizNo(doc.getInboundNo()).bizId(doc.getId()).bizItemId(item.getId())
                .warehouseCode(item.getWarehouseCode()).warehouseName(item.getWarehouseName())
                .unit(item.getUnit()).qty(item.getQty()).unitPrice(item.getUnitPrice()).amount(item.getAmount())
                .idempotencyKey(reverse ? "reverse:" + key : key).reverseFlag(reverse)
                .reverseSourceIdempotencyKey(reverse ? key : null).operatorUserId(operator).build();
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
        ProjectPurchaseInboundRespVO document = BeanUtils.toBean(doc, ProjectPurchaseInboundRespVO.class);
        document.setOwnerType(sourceService.ownerType(doc.getProjectId()));
        result.put("document", document);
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
