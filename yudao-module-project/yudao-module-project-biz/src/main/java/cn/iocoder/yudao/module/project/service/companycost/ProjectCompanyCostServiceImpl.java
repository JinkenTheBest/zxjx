package cn.iocoder.yudao.module.project.service.companycost;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.companycost.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.companycost.ProjectCompanyCostDO;
import cn.iocoder.yudao.module.project.dal.mysql.companycost.ProjectCompanyCostMapper;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 公司成本提交与审计共用事务；不调用项目成本过账或项目/客户汇总。 */
@Service
@Slf4j
public class ProjectCompanyCostServiceImpl implements ProjectCompanyCostService {
    @Resource private ProjectCompanyCostMapper mapper;
    @Resource private ProjectOperationLogService operationLogService;
    @Resource private AdminUserApi userApi;
    @Resource private ProjectCompanyCostSourceAssembler sourceAssembler;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(ProjectCompanyCostCreateReqVO req, Long userId, Long deptId) {
        return atNode("公司成本提交", () -> {
            ProjectCompanyCostPolicy.validate(req);
            if (userId == null || userId <= 0) throw invalidParamException("公司成本提交失败：当前操作人无效");
            ProjectCompanyCostDO record = BeanUtils.toBean(req, ProjectCompanyCostDO.class);
            BigDecimal taxRate = ProjectTaxMoney.rate(req.getTaxRate(), "公司成本提交失败");
            BigDecimal netAmount = ProjectTaxMoney.net(record.getAmount(), taxRate);
            record.setTaxRate(taxRate);
            record.setNetAmount(netAmount);
            record.setSourceType("MANUAL"); record.setOperatorUserId(userId);
            try {
                if (mapper.insert(record) != 1 || record.getId() == null)
                    throw invalidParamException("公司成本提交失败：保存未完成");
            } catch (DuplicateKeyException duplicate) {
                ProjectCompanyCostDO existing = mapper.selectRequestCurrent(userId, req.getRequestId());
                if (existing == null) throw duplicate;
                requireSame(existing, req, taxRate);
                log.info("公司成本提交重试成功：记录编号={}，未重复入账", existing.getId());
                return existing.getId();
            }
            Map<String, Object> after = new LinkedHashMap<>();
            after.put("occurDate", req.getOccurDate().toString()); after.put("costType", req.getCostType());
            after.put("amount", req.getAmount().toPlainString()); after.put("purpose", req.getPurpose());
            after.put("taxRate", taxRate.toPlainString());
            after.put("netAmount", netAmount == null ? null : netAmount.toPlainString());
            after.put("remark", req.getRemark()); after.put("sourceType", "MANUAL");
            Long auditId = operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                    .objectCode("project_company_cost").bizId(record.getId())
                    .actionType("create_company_cost").actionName("登记公司运营费用")
                    .operatorUserId(userId).operatorDeptId(deptId)
                    .beforeSnapshot(Collections.emptyMap()).afterSnapshot(after).build());
            if (auditId == null) throw invalidParamException("公司成本提交失败：操作记录保存未完成");
            log.info("公司成本提交完成：记录编号={}，来源=手工登记，有效金额={}，未计入项目成本",
                    record.getId(), ProjectTaxMoney.effective(record.getAmount(), netAmount));
            return record.getId();
        });
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectCompanyCostRespVO get(Long id) {
        return atNode("公司成本详情查询", () -> {
            if (id == null || id <= 0) throw invalidParamException("公司成本详情查询失败：记录编号无效");
            ProjectCompanyCostDO record = mapper.selectById(id);
            if (record == null) throw invalidParamException("公司成本详情查询失败：记录不存在或无权访问");
            return assemble(Collections.singletonList(record)).get(0);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<ProjectCompanyCostRespVO> page(ProjectCompanyCostPageReqVO req) {
        return atNode("公司成本列表查询", () -> {
            validateQuery(req);
            PageResult<ProjectCompanyCostDO> page = mapper.selectCostPage(req);
            if (page.getList().isEmpty()) return PageResult.empty(page.getTotal());
            return new PageResult<>(assemble(page.getList()), page.getTotal());
        });
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectCompanyCostSummaryRespVO summary(ProjectCompanyCostPageReqVO req) {
        return atNode("公司成本合计查询", () -> {
            validateQuery(req);
            // 分类和总额取同一次授权查询，避免分页汇总或并发读取产生不一致。
            List<Map<String, Object>> categories = mapper.selectSummaryByType(req);
            ProjectCompanyCostSummaryRespVO result = new ProjectCompanyCostSummaryRespVO();
            BigDecimal totalAmount = BigDecimal.ZERO;
            result.setTotalCount(0L);
            List<ProjectCompanyCostSummaryRespVO.Category> values = new ArrayList<>();
            for (Map<String, Object> row : categories) {
                if (!(row.get("costType") instanceof String) || !(row.get("totalAmount") instanceof BigDecimal)
                        || !(row.get("totalCount") instanceof Number))
                    throw invalidParamException("公司成本合计查询失败：费用分类数据不完整");
                BigDecimal categoryAmount = (BigDecimal) row.get("totalAmount");
                ProjectCompanyCostSummaryRespVO.Category value = new ProjectCompanyCostSummaryRespVO.Category();
                value.setCostType((String) row.get("costType"));
                value.setTotalAmount(categoryAmount.setScale(2, RoundingMode.HALF_UP));
                value.setTotalCount(((Number) row.get("totalCount")).longValue());values.add(value);
                totalAmount = totalAmount.add(categoryAmount);
                result.setTotalCount(Math.addExact(result.getTotalCount(), value.getTotalCount()));
            }
            result.setTotalAmount(totalAmount.setScale(2, RoundingMode.HALF_UP));
            result.setCategories(values);
            return result;
        });
    }

    private void requireSame(ProjectCompanyCostDO existing, ProjectCompanyCostCreateReqVO req, BigDecimal taxRate) {
        BigDecimal storedRate = existing.getTaxRate() == null ? BigDecimal.ZERO : existing.getTaxRate();
        if (!"MANUAL".equals(existing.getSourceType()) || !Objects.equals(existing.getOccurDate(), req.getOccurDate())
                || !Objects.equals(existing.getCostType(), req.getCostType())
                || existing.getAmount().compareTo(req.getAmount()) != 0
                || storedRate.compareTo(taxRate) != 0
                || !Objects.equals(existing.getPurpose(), req.getPurpose()) || !Objects.equals(existing.getRemark(), req.getRemark()))
            throw invalidParamException("公司成本提交失败：同一提交标识的内容与原记录不一致，手工记录不可修改");
    }

    private void validateQuery(ProjectCompanyCostPageReqVO req) {
        if (req == null) throw invalidParamException("公司成本查询失败：查询参数不能为空");
        if (req.getStartDate() != null && req.getEndDate() != null && req.getStartDate().isAfter(req.getEndDate()))
            throw invalidParamException("公司成本查询失败：开始日期不能晚于结束日期");
        if (req.getSourceType() != null && !req.getSourceType().isEmpty()
                && !Arrays.asList("MANUAL", "MATERIAL_REQUISITION", "MONTHLY_EXPENSE").contains(req.getSourceType()))
            throw invalidParamException("公司成本查询失败：来源类型无效");
    }

    private List<ProjectCompanyCostRespVO> assemble(List<ProjectCompanyCostDO> records) {
        Map<Long, AdminUserRespDTO> users = userApi.getUserMap(records.stream()
                .map(ProjectCompanyCostDO::getOperatorUserId).collect(Collectors.toSet()));
        List<ProjectCompanyCostRespVO> rows = records.stream().map(record -> {
            ProjectCompanyCostRespVO result = BeanUtils.toBean(record, ProjectCompanyCostRespVO.class);
            result.setEffectiveAmount(ProjectTaxMoney.effective(record.getAmount(), record.getNetAmount()));
            AdminUserRespDTO user = users.get(record.getOperatorUserId());
            if (user != null) result.setOperatorName(user.getNickname());
            return result;
        }).collect(Collectors.toList());
        sourceAssembler.fill(rows);
        return rows;
    }

    private <T> T atNode(String node, Supplier<T> action) {
        try { return action.get(); }
        catch (ServiceException failure) {
            log.warn("{}失败：{}", node, failure.getMessage());
            if (failure.getMessage() != null && failure.getMessage().startsWith("公司成本")) throw failure;
            throw invalidParamException(node + "失败：关联记录处理未完成，请核对后重试");
        } catch (RuntimeException failure) {
            log.error("{}失败：数据处理异常，提交事务将整体回滚", node, failure);
            throw invalidParamException(node + "失败：数据处理未完成，请稍后重试");
        }
    }
}
