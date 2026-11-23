package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionOutboundRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionOutboundRespVO.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchPriceRevisionDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionOutboundQueryMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBatchFactsMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBatchFactsMapper.SourceFact;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** 仅供原单授权及FIFO事实校验后的查询调用，沿调用方RR快照读取必要来源及历史。 */
@Component
@Slf4j
public class ProjectMaterialRequisitionOutboundTraceAssembler {
    @Resource private ProjectMaterialRequisitionOutboundQueryMapper mapper;
    @Resource private ProjectStockBatchFactsMapper factsMapper;
    @Resource private AdminUserApi userApi;

    void fill(Long tenant, List<ProjectMaterialRequisitionOutboundRespVO> results, Map<Long, ProjectStockBatchDO> batches) {
        Map<Long, List<PriceRevision>> histories = new HashMap<>();
        Set<Long> operators = new HashSet<>();
        for (ProjectStockBatchPriceRevisionDO revision : mapper.readPriceRevisions(tenant, new ArrayList<>(batches.keySet()))) {
            ProjectStockBatchDO batch = batches.get(revision.getBatchId());
            require(batch != null && Objects.equals(tenant, revision.getTenantId()) && !Boolean.TRUE.equals(revision.getDeleted())
                    && positive(revision.getId()) && positive(revision.getCostAdjustmentId()) && revision.getVersion() != null
                    && revision.getVersion() > 0 && revision.getVersion() <= batch.getPriceVersion()
                    && price(revision.getBeforeUnitPrice()) && price(revision.getAfterUnitPrice()) && revision.getCreateTime() != null,
                    "批次当前价格或版本异常");
            PriceRevision row = new PriceRevision();
            row.setRevisionId(revision.getId().toString()); row.setVersion(revision.getVersion());
            row.setCostAdjustmentId(revision.getCostAdjustmentId().toString());
            row.setBeforeUnitPrice(revision.getBeforeUnitPrice().toPlainString()); row.setAfterUnitPrice(revision.getAfterUnitPrice().toPlainString());
            row.setBeforeGrossUnitPrice(text(revision.getBeforeGrossUnitPrice())); row.setBeforeTaxRate(text(revision.getBeforeTaxRate()));
            row.setBeforeNetUnitPrice(text(revision.getBeforeNetUnitPrice()));
            row.setAfterGrossUnitPrice(text(revision.getAfterGrossUnitPrice())); row.setAfterTaxRate(text(revision.getAfterTaxRate()));
            row.setAfterNetUnitPrice(text(revision.getAfterNetUnitPrice()));
            row.setReason(revision.getReason()); row.setOperatorUserId(auditId(revision.getCreator()));
            row.setOperateTime(revision.getCreateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
            if (row.getOperatorUserId() != null) operators.add(Long.valueOf(row.getOperatorUserId()));
            histories.computeIfAbsent(batch.getId(), id -> new ArrayList<>()).add(row);
        }
        fillNames(histories, operators);
        Map<String, String> sourceNumbers = new HashMap<>();
        for (ProjectMaterialRequisitionOutboundRespVO result : results) {
            for (Warehouse warehouse : result.getWarehouses()) {
                for (Item item : warehouse.getItems()) {
                    for (Allocation allocation : item.getAllocations()) {
                        ProjectStockBatchDO batch = batches.get(Long.valueOf(allocation.getBatchId()));
                        if (!ProjectStockBatchDO.SOURCE_STOCK_INITIALIZATION.equals(batch.getSourceType())) {
                            String key = batch.getSourceType() + ":" + batch.getSourceDocumentId();
                            if (!sourceNumbers.containsKey(key)) sourceNumbers.put(key, sourceNumber(tenant, batch));
                            allocation.setSourceDocumentNo(sourceNumbers.get(key));
                        }
                        allocation.setPriceRevisions(histories.getOrDefault(batch.getId(), Collections.emptyList()));
                    }
                }
            }
        }
    }

    private String sourceNumber(Long tenant, ProjectStockBatchDO batch) {
        SourceFact source;
        if (ProjectBizTypeConstants.PURCHASE_INBOUND.equals(batch.getSourceType())) {
            source = factsMapper.selectPurchaseInbound(tenant, batch.getSourceDocumentId());
        } else if (ProjectBizTypeConstants.PRODUCT_INBOUND.equals(batch.getSourceType())) {
            source = factsMapper.selectProductInbound(tenant, batch.getSourceDocumentId());
        } else { throw failure("入库批次来源记录异常"); }
        require(source != null && Objects.equals(source.getId(), batch.getSourceDocumentId())
                && source.getDocumentNo() != null && !source.getDocumentNo().trim().isEmpty(), "入库批次来源记录异常");
        return source.getDocumentNo();
    }

    private void fillNames(Map<Long, List<PriceRevision>> histories, Set<Long> operators) {
        if (operators.isEmpty()) return;
        List<AdminUserRespDTO> users = userApi.getUserList(operators);
        if (users == null) throw new IllegalStateException("领料价格历史人员信息读取未完成");
        Map<String, String> names = new HashMap<>();
        for (AdminUserRespDTO user : users) {
            if (user != null && operators.contains(user.getId())) names.put(user.getId().toString(), user.getNickname());
        }
        histories.values().forEach(rows -> rows.forEach(row -> row.setOperatorName(names.get(row.getOperatorUserId()))));
    }

    private static String auditId(String value) {
        if (value == null || !value.matches("[1-9][0-9]{0,18}")) return null;
        try { return Long.valueOf(value).toString(); } catch (NumberFormatException error) { return null; }
    }
    private static boolean positive(Long value) { return value != null && value > 0; }
    private static boolean price(BigDecimal value) { return value != null && value.signum() >= 0 && value.scale() <= 8; }
    private static String text(BigDecimal value) { return value==null?null:value.toPlainString(); }
    private static void require(boolean valid, String reason) { if (!valid) throw failure(reason); }
    private static ServiceException failure(String reason) {
        log.warn("领料出库查询节点失败：{}", reason);
        return new ServiceException(400, "领料出库查询失败：" + reason);
    }
}
