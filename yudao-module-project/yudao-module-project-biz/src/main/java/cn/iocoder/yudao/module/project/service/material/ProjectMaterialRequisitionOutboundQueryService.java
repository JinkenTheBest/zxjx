package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.companycost.ProjectCompanyCostDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionOutboundQueryMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentCalculator;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import org.springframework.dao.DataAccessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import javax.annotation.Resource;
import java.math.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionOutboundRespVO.*;

/** 原单授权后读取同一快照内的完整出库事实；不调用记账、锁定或价格生效服务。 */
@Service
@Slf4j
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, rollbackFor = Exception.class)
public class ProjectMaterialRequisitionOutboundQueryService {
    private static final String BIZ = ProjectBizTypeConstants.MATERIAL_REQUISITION;
    private static final String PREFIX = "领料出库查询失败：";
    @Resource private ProjectMaterialRequisitionService requisitionService;
    @Resource private ProjectMaterialRequisitionOutboundQueryMapper mapper;
    @Resource private ProjectResponseNameAssembler projectNames;
    @Resource private ProjectMaterialRequisitionOutboundTraceAssembler traceAssembler;

    public ProjectMaterialRequisitionOutboundRespVO getOutbound(Long id, Long warehouseId) {
        require(id != null && id > 0 && (warehouseId == null || warehouseId > 0), "来源或仓库参数无效");
        ProjectMaterialRequisitionDO header = requisitionService.validateMaterialRequisition(id);
        return filter(load(Collections.singletonList(header)).get(0), warehouseId);
    }

    public ProjectMaterialRequisitionOutboundRespVO getMyOutbound(Long userId, Long id) {
        require(id != null && id > 0, "来源参数无效");
        ProjectMaterialRequisitionDO header = requisitionService.getMyMaterialRequisition(userId, id);
        return load(Collections.singletonList(header)).get(0);
    }

    public PageResult<ProjectMaterialRequisitionOutboundRespVO> getOutboundPage(ProjectMaterialRequisitionOutboundPageReqVO request) {
        require(request != null && request.getWarehouseId() != null && request.getWarehouseId() > 0, "仓库参数无效");
        PageResult<ProjectMaterialRequisitionDO> page;
        try { page = mapper.selectOutboundPage(request); }
        catch (DataAccessException error) { throw headerFailure(error); }
        List<ProjectMaterialRequisitionOutboundRespVO> results = load(page.getList());
        results.forEach(result -> filter(result, request.getWarehouseId()));
        return new PageResult<>(results, page.getTotal());
    }

    public void fillSummaries(List<ProjectMaterialRequisitionRespVO> responses) {
        if (responses == null || responses.isEmpty()) return;
        List<Long> ids = responses.stream().map(ProjectMaterialRequisitionRespVO::getId).distinct().collect(Collectors.toList());
        List<ProjectMaterialRequisitionDO> headers;
        try { headers = mapper.selectAuthorizedHeaders(ids); }
        catch (DataAccessException error) { throw headerFailure(error); }
        Map<Long, ProjectMaterialRequisitionDO> authorized = index(headers, ProjectMaterialRequisitionDO::getId);
        if (!authorized.keySet().equals(new HashSet<>(ids))) throw exception(MATERIAL_REQUISITION_NOT_EXISTS);
        for (ProjectMaterialRequisitionRespVO response : responses) {
            ProjectMaterialRequisitionDO header = authorized.get(response.getId());
            require(Objects.equals(header.getApprovalStatus(), response.getApprovalStatus())
                    && Objects.equals(header.getProjectId(), response.getProjectId()), "原单状态与查询快照不一致");
        }
        Map<String, ProjectMaterialRequisitionOutboundRespVO> results = index(load(headers), ProjectMaterialRequisitionOutboundRespVO::getRequisitionId);
        responses.forEach(response -> response.setOutboundSummary(results.get(String.valueOf(response.getId())).getSummary()));
    }

    /** 报表先限定原单权限，再批量读取同一快照内的出库和有效成本事实。 */
    public List<ProjectMaterialRequisitionOutboundRespVO> getOutbounds(List<Long> ids) {
        if (ids.isEmpty()) return Collections.emptyList();
        List<ProjectMaterialRequisitionDO> headers;
        try { headers = mapper.selectAuthorizedHeaders(ids); }
        catch (DataAccessException error) { throw headerFailure(error); }
        require(headers.size()==ids.size() && headers.stream().map(ProjectMaterialRequisitionDO::getId).collect(Collectors.toSet()).equals(new HashSet<>(ids)), "原单不存在或无权访问");
        return load(headers);
    }

    private List<ProjectMaterialRequisitionOutboundRespVO> load(List<ProjectMaterialRequisitionDO> headers) {
        if (headers.isEmpty()) return Collections.emptyList();
        try {
            Long tenant = TenantContextHolder.getRequiredTenantId();
            List<Long> ids = headers.stream().map(ProjectMaterialRequisitionDO::getId).collect(Collectors.toList());
            List<ProjectMaterialRequisitionItemDO> items = mapper.readItems(tenant, ids);
            List<ProjectStockLedgerDO> ledgers = mapper.readLedgers(tenant, ids);
            List<ProjectStockBatchConsumptionDO> consumptions = mapper.readConsumptions(tenant, ids,
                    ledgers.stream().map(ProjectStockLedgerDO::getId).collect(Collectors.toList()));
            List<Long> batchIds = consumptions.stream().map(ProjectStockBatchConsumptionDO::getBatchId).distinct().collect(Collectors.toList());
            List<Long> warehouseIds = items.stream().map(ProjectMaterialRequisitionItemDO::getWarehouseId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
            List<Long> materialIds = items.stream().map(ProjectMaterialRequisitionItemDO::getMaterialId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
            Map<Long, ProjectStockBatchDO> batches = index(batchIds.isEmpty() ? Collections.emptyList() : mapper.readBatches(tenant, batchIds), ProjectStockBatchDO::getId);
            Map<Long, ProjectWarehouseDO> warehouses = index(warehouseIds.isEmpty() ? Collections.emptyList() : mapper.readWarehouses(tenant, warehouseIds), ProjectWarehouseDO::getId);
            Map<Long, ProjectMaterialDO> materials = index(materialIds.isEmpty() ? Collections.emptyList() : mapper.readMaterials(tenant, materialIds), ProjectMaterialDO::getId);
            List<ProjectCostLedgerDO> projectCosts = mapper.readProjectCosts(tenant, ids);
            List<ProjectCompanyCostDO> companyCosts = mapper.readCompanyCosts(tenant, ids);
            List<ProjectMaterialRequisitionOutboundRespVO> results = new ArrayList<>();
            for (ProjectMaterialRequisitionDO header : headers) {
                List<ProjectStockLedgerDO> documentLedgers = ledgers.stream().filter(row -> Objects.equals(header.getId(), row.getBizId())
                        || (row.getIdempotencyKey() != null && row.getIdempotencyKey().startsWith("fifo:" + BIZ + ":" + header.getId() + ":"))).collect(Collectors.toList());
                Set<Long> ledgerIds = documentLedgers.stream().map(ProjectStockLedgerDO::getId).collect(Collectors.toSet());
                List<ProjectStockBatchConsumptionDO> documentConsumptions = consumptions.stream().filter(row -> Objects.equals(header.getId(), row.getBizId()) || ledgerIds.contains(row.getStockLedgerId())).collect(Collectors.toList());
                results.add(assemble(tenant, header, items.stream().filter(row -> Objects.equals(header.getId(), row.getRequisitionId())).collect(Collectors.toList()),
                        documentLedgers, documentConsumptions, batches, warehouses, materials,
                        projectCosts.stream().filter(row -> source(header.getId(), row.getSourceId(), row.getSourceDocumentId())).collect(Collectors.toList()),
                        companyCosts.stream().filter(row -> source(header.getId(), row.getSourceId(), row.getSourceDocumentId())).collect(Collectors.toList())));
            }
            if (!batches.isEmpty()) traceAssembler.fill(tenant, results, batches);
            List<ProjectMaterialRequisitionRespVO> names = headers.stream().map(header -> {
                ProjectMaterialRequisitionRespVO name = new ProjectMaterialRequisitionRespVO(); name.setId(header.getId()); name.setProjectId(header.getProjectId()); return name;
            }).collect(Collectors.toList());
            projectNames.fill(names);
            Map<Long, ProjectMaterialRequisitionRespVO> byId = index(names, ProjectMaterialRequisitionRespVO::getId);
            results.forEach(result -> result.setProjectName(byId.get(Long.valueOf(result.getRequisitionId())).getProjectName()));
            return results;
        } catch (ServiceException failure) {
            if (failure.getMessage().startsWith(PREFIX)) throw failure;
            throw failure(failure.getMessage().replace("批次FIFO出库失败：", ""));
        } catch (RuntimeException failure) {
            log.error("领料出库查询节点读取事实失败", failure);
            throw failure("出库事实读取未完成，请重试或联系管理员核对");
        }
    }

    private ProjectMaterialRequisitionOutboundRespVO assemble(Long tenant, ProjectMaterialRequisitionDO header,
            List<ProjectMaterialRequisitionItemDO> items, List<ProjectStockLedgerDO> ledgers,
            List<ProjectStockBatchConsumptionDO> consumptions, Map<Long, ProjectStockBatchDO> batches,
            Map<Long, ProjectWarehouseDO> warehouses, Map<Long, ProjectMaterialDO> materials,
            List<ProjectCostLedgerDO> projectCosts, List<ProjectCompanyCostDO> companyCosts) {
        ProjectMaterialRequisitionOutboundRespVO result = new ProjectMaterialRequisitionOutboundRespVO();
        result.setRequisitionId(String.valueOf(header.getId())); result.setRequisitionNo(header.getRequisitionNo());
        result.setOwnerType(header.getProjectId() == null ? "COMPANY" : "PROJECT");
        result.setProjectId(header.getProjectId() == null ? null : String.valueOf(header.getProjectId()));
        Summary summary = new Summary(); result.setSummary(summary);
        boolean hasFacts = !consumptions.isEmpty() || ledgers.stream().anyMatch(row -> row.getIdempotencyKey() != null && row.getIdempotencyKey().startsWith("fifo:"));
        boolean confirmed = "confirmed".equals(header.getApprovalStatus());
        require(confirmed || !hasFacts, "未生效原单存在出库事实");
        if (!hasFacts) { summary.setResultStatus(confirmed ? "LEGACY_NO_FIFO" : "NOT_POSTED"); return result; }
        require(!items.isEmpty() && items.stream().noneMatch(row -> Boolean.TRUE.equals(row.getDeleted()))
                && ledgers.stream().noneMatch(row -> Boolean.TRUE.equals(row.getDeleted()))
                && consumptions.stream().noneMatch(row -> Boolean.TRUE.equals(row.getDeleted())), "原单明细或出库事实已缺失或删除");
        Set<Long> itemIds = items.stream().map(ProjectMaterialRequisitionItemDO::getId).collect(Collectors.toSet());
        require(itemIds.size() == items.size() && itemIds.equals(ledgers.stream().map(ProjectStockLedgerDO::getBizItemId).collect(Collectors.toSet()))
                && itemIds.equals(consumptions.stream().map(ProjectStockBatchConsumptionDO::getBizItemId).collect(Collectors.toSet())), "原单明细与出库事实集合不一致");
        ProjectStockFifoReqDTO request = ProjectStockFifoReqDTO.builder().bizType(BIZ).bizId(header.getId()).projectId(header.getProjectId() == null ? 0L : header.getProjectId()).build();
        Map<Long, Warehouse> groups = new LinkedHashMap<>();
        BigDecimal total = BigDecimal.ZERO;
        items.sort(Comparator.comparing(ProjectMaterialRequisitionItemDO::getId));
        for (ProjectMaterialRequisitionItemDO item : items) {
            ProjectWarehouseDO warehouse = warehouses.get(item.getWarehouseId());
            ProjectMaterialDO material = materials.get(item.getMaterialId());
            require(warehouse != null && !Boolean.TRUE.equals(warehouse.getDeleted()) && material != null && !Boolean.TRUE.equals(material.getDeleted())
                    && Objects.equals(warehouse.getCode(), item.getWarehouseCode()) && item.getQty() != null && item.getQty().signum() > 0, "原单物料或仓库关联异常");
            ProjectStockFifoReqDTO.Line line = ProjectStockFifoReqDTO.Line.builder().bizItemId(item.getId()).warehouseId(item.getWarehouseId()).materialId(item.getMaterialId()).qty(item.getQty()).build();
            ProjectStockFifoResultDTO.Line verified = ProjectStockFifoFacts.verify(tenant, request, line, warehouse,
                    consumptions.stream().filter(row -> Objects.equals(item.getId(), row.getBizItemId())).collect(Collectors.toList()),
                    ledgers.stream().filter(row -> Objects.equals(item.getId(), row.getBizItemId())).collect(Collectors.toList()), batches::get);
            Warehouse group = groups.computeIfAbsent(item.getWarehouseId(), id -> {
                Warehouse value = new Warehouse(); value.setWarehouseId(String.valueOf(id)); value.setWarehouseCode(item.getWarehouseCode()); value.setWarehouseName(item.getWarehouseName());
                value.setOriginalAmount("0"); value.setEffectiveAmount("0"); return value;
            });
            Item view = new Item(); view.setRequisitionItemId(String.valueOf(item.getId())); view.setMaterialId(String.valueOf(item.getMaterialId()));
            view.setMaterialCode(material.getMaterialCode()); view.setMaterialName(material.getMaterialName()); view.setSpecModel(material.getSpecModel()); view.setUnit(material.getUnit()); view.setQty(decimal(item.getQty()));
            BigDecimal effective = BigDecimal.ZERO;
            for (ProjectStockFifoResultDTO.Allocation allocation : verified.getAllocations()) {
                ProjectStockBatchDO batch = batches.get(allocation.getBatchId());
                require(!Boolean.TRUE.equals(batch.getDeleted()) && Arrays.asList(ProjectBizTypeConstants.PURCHASE_INBOUND, ProjectBizTypeConstants.PRODUCT_INBOUND, ProjectStockBatchDO.SOURCE_STOCK_INITIALIZATION).contains(batch.getSourceType())
                        && positive(batch.getSourceId()) && positive(batch.getSourceDocumentId()) && positive(batch.getStockLedgerId()) && batch.getInboundTime() != null, "入库批次来源记录异常");
                require(batch.getEffectiveUnitPrice() != null && batch.getEffectiveUnitPrice().signum() >= 0 && batch.getEffectiveUnitPrice().scale() <= 8
                        && batch.getPriceVersion() != null && batch.getPriceVersion() >= allocation.getPriceVersion(), "批次当前价格或版本异常");
                Allocation value = new Allocation(); value.setBatchId(String.valueOf(allocation.getBatchId())); value.setStockLedgerId(String.valueOf(allocation.getStockLedgerId()));
                value.setQty(decimal(allocation.getQty())); value.setConsumedUnitPrice(decimal(allocation.getUnitPrice())); value.setConsumedAmount(decimal(allocation.getAmount())); value.setConsumedPriceVersion(allocation.getPriceVersion());
                value.setTaxRate(allocation.getTaxRate()==null?null:decimal(allocation.getTaxRate()));
                value.setNetUnitPrice(allocation.getNetUnitPrice()==null?null:decimal(allocation.getNetUnitPrice()));
                value.setNetAmount(allocation.getNetAmount()==null?null:decimal(allocation.getNetAmount()));
                value.setEffectiveUnitPrice(decimal(batch.getEffectiveUnitPrice())); value.setEffectivePriceVersion(batch.getPriceVersion());
                BigDecimal current = allocation.getQty().multiply(batch.getEffectiveUnitPrice()); value.setEffectiveAmount(decimal(current)); effective = effective.add(current);
                value.setInboundTime(time(batch.getInboundTime())); value.setSourceType(batch.getSourceType()); view.getAllocations().add(value);
            }
            group.getItems().add(view); group.setOriginalAmount(decimal(new BigDecimal(group.getOriginalAmount()).add(verified.getAmount())));
            group.setEffectiveAmount(decimal(new BigDecimal(group.getEffectiveAmount()).add(effective))); total = total.add(verified.getAmount());
        }
        require(ledgers.stream().allMatch(row -> row.getCreateTime() != null), "实际出库时间缺失");
        LocalDateTime outbound = ledgers.stream().map(ProjectStockLedgerDO::getCreateTime).max(Comparator.naturalOrder()).get();
        BigDecimal cost = currentCost(header, outbound, projectCosts, companyCosts);
        summary.setResultStatus("POSTED"); summary.setOutboundTime(time(outbound)); summary.setCostDate(outbound.toLocalDate().toString());
        boolean legacy=consumptions.stream().allMatch(row->row.getTaxRate()==null);
        summary.setOriginalBookingAmount(total.setScale(legacy?2:8,RoundingMode.HALF_UP).toPlainString()); summary.setEffectiveAmount(cost.toPlainString());
        result.setWarehouses(new ArrayList<>(groups.values())); return result;
    }

    private BigDecimal currentCost(ProjectMaterialRequisitionDO header, LocalDateTime outbound,
            List<ProjectCostLedgerDO> projectCosts, List<ProjectCompanyCostDO> companyCosts) {
        BigDecimal amount;
        if (header.getProjectId() == null) {
            require(projectCosts.isEmpty() && companyCosts.size() == 1, "公司成本事实缺失或重复");
            ProjectCompanyCostDO cost = companyCosts.get(0);
            require(!Boolean.TRUE.equals(cost.getDeleted()) && Objects.equals(header.getId(), cost.getSourceId()) && Objects.equals(header.getId(), cost.getSourceDocumentId())
                    && "material".equals(cost.getCostType()) && "MATERIAL_REQUISITION".equals(cost.getSourceType()) && outbound.toLocalDate().equals(cost.getOccurDate()), "公司成本来源或实际日期异常");
            amount = cost.getAmount();
        } else {
            require(companyCosts.isEmpty() && projectCosts.size() == 1, "项目成本事实缺失或重复");
            ProjectCostLedgerDO cost = projectCosts.get(0);
            require(!Boolean.TRUE.equals(cost.getDeleted()) && !Boolean.TRUE.equals(cost.getReverseFlag()) && cost.getReverseSourceId() == null
                    && Objects.equals(header.getProjectId(), cost.getProjectId()) && Objects.equals(header.getId(), cost.getSourceId()) && Objects.equals(header.getId(), cost.getSourceDocumentId())
                    && "material".equals(cost.getCostType()) && BIZ.equals(cost.getSourceType()) && outbound.toLocalDate().equals(cost.getOccurDate()), "项目成本来源或实际日期异常");
            amount = cost.getAmount();
        }
        require(ProjectStockCostAdjustmentCalculator.fits(amount,24,8) && amount.signum() >= 0, "当前有效成本金额异常");
        return amount;
    }

    private static ProjectMaterialRequisitionOutboundRespVO filter(ProjectMaterialRequisitionOutboundRespVO result, Long warehouseId) {
        if (warehouseId != null) result.setWarehouses(result.getWarehouses().stream().filter(row -> String.valueOf(warehouseId).equals(row.getWarehouseId())).collect(Collectors.toList()));
        require(warehouseId == null || !"POSTED".equals(result.getSummary().getResultStatus()) || result.getWarehouses().size() == 1, "原单在指定仓库无出库记录");
        return result;
    }
    private static boolean source(Long id, Long sourceId, Long documentId) { return Objects.equals(id, sourceId) || Objects.equals(id, documentId); }
    private static boolean positive(Long value) { return value != null && value > 0; }
    private static String decimal(BigDecimal value) { return value.toPlainString(); }
    private static String time(LocalDateTime value) { return value.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME); }
    private static <K, T> Map<K, T> index(List<T> values, Function<T, K> key) { return values.stream().collect(Collectors.toMap(key, Function.identity())); }
    private static void require(boolean valid, String reason) { if (!valid) throw failure(reason); }
    private static ServiceException failure(String reason) { log.warn("领料出库查询节点失败：{}", reason); return new ServiceException(400, PREFIX + reason); }
    private static ServiceException headerFailure(DataAccessException error) {
        log.error("领料出库查询节点读取原单失败", error);
        return failure("原单读取未完成，请重试或联系管理员核对");
    }
}
