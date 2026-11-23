package cn.iocoder.yudao.module.project.service.freight;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.freight.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.freight.*;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.freight.*;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.service.cost.*;
import cn.iocoder.yudao.module.project.service.operationlog.*;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 运费一次提交编排；主单、分配、成本及审计共用事务，无审批或修改入口。 */
@Service
@Slf4j
public class ProjectFreightServiceImpl implements ProjectFreightService {
    @Resource private ProjectFreightMapper freightMapper;
    @Resource private ProjectFreightAllocationMapper allocationMapper;
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private ProjectCostLedgerPostingService postingService;
    @Resource private ProjectOperationLogService operationLogService;
    @Resource private AdminUserApi adminUserApi;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(ProjectFreightCreateReqVO req, Long userId, Long deptId) {
        return atNode("运费提交", () -> {
            ProjectFreightPolicy.validate(req);
            if (req.getAttachmentUrls() == null) req.setAttachmentUrls(Collections.emptyList());
            if (userId == null || userId <= 0) throw invalidParamException("运费提交失败：当前操作人无效");
            List<ProjectFreightCreateReqVO.Allocation> ordered = new ArrayList<>(req.getAllocations());
            ordered.sort(Comparator.comparing(ProjectFreightCreateReqVO.Allocation::getProjectId));
            // 与成本刷新保持一致锁序；项目完结不阻止补记运费。
            for (ProjectFreightCreateReqVO.Allocation item : ordered)
                requireProject(projectMapper.selectByIdForUpdate(item.getProjectId()), "运费提交");
            ProjectFreightDO existing = freightMapper.selectByRequest(userId, req.getRequestId());
            if (existing != null) {
                requireSame(existing, req);
                log.info("运费提交重试成功：单据编号={}，项目数量={}，未重复记账", existing.getId(), ordered.size());
                return existing.getId();
            }
            ProjectFreightDO record = BeanUtils.toBean(req, ProjectFreightDO.class);
            record.setOperatorUserId(userId);
            List<ProjectFreightAllocationDO> allocations = ordered.stream().map(item -> {
                BigDecimal rate = ProjectFreightPolicy.taxRate(item.getTaxRate());
                return ProjectFreightAllocationDO.builder().projectId(item.getProjectId())
                        .allocatedAmount(item.getAllocatedAmount()).taxRate(rate)
                        .netAllocatedAmount(ProjectTaxMoney.net(item.getAllocatedAmount(), rate)).build();
            }).collect(Collectors.toList());
            record.setEffectiveTotalAmount(effectiveTotal(allocations));
            if (freightMapper.insert(record) != 1 || record.getId() == null)
                throw invalidParamException("运费提交失败：主单保存未完成");
            for (ProjectFreightAllocationDO allocation : allocations) {
                allocation.setFreightId(record.getId());
                if (allocationMapper.insert(allocation) != 1 || allocation.getId() == null)
                    throw invalidParamException("运费提交失败：项目分配保存未完成");
                BigDecimal amount = effectiveAmount(allocation);
                Long ledgerId = postingService.post(ProjectCostLedgerPostReqDTO.builder()
                        .idempotencyKey("freight_allocation:" + allocation.getId())
                        .sourceType("freight_allocation").sourceId(allocation.getId()).sourceDocumentId(record.getId())
                        .projectId(allocation.getProjectId()).costType("freight").amount(amount)
                        .occurDate(req.getOccurDate()).personId(userId)
                        .remark(("INBOUND".equals(req.getDirection()) ? "回厂" : "出厂") + "运费，来源单据 " + record.getId()).build());
                if (ledgerId == null) throw invalidParamException("运费提交失败：项目成本入账未完成");
                Map<String, Object> after = new LinkedHashMap<>();
                after.put("freightId", record.getId()); after.put("allocationId", allocation.getId());
                after.put("occurDate", req.getOccurDate().toString()); after.put("direction", req.getDirection());
                after.put("allocatedAmount", allocation.getAllocatedAmount().toPlainString());
                after.put("taxRate", allocation.getTaxRate().toPlainString());
                after.put("netAllocatedAmount", allocation.getNetAllocatedAmount() == null
                        ? null : allocation.getNetAllocatedAmount().toPlainString());
                after.put("effectiveAllocatedAmount", amount.toPlainString()); after.put("costLedgerId", ledgerId);
                Long auditId = operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                        .objectCode("project_freight").bizId(record.getId()).projectId(allocation.getProjectId())
                        .actionType("create_freight").actionName("提交项目运费")
                        .operatorUserId(userId).operatorDeptId(deptId)
                        .beforeSnapshot(Collections.emptyMap()).afterSnapshot(after).build());
                if (auditId == null) throw invalidParamException("运费提交失败：操作记录保存未完成");
            }
            log.info("运费提交完成：单据编号={}，处理项目数量={}，成功数量={}，失败数量=0，含税总额={}，有效总额={}",
                    record.getId(), ordered.size(), ordered.size(), req.getTotalAmount(), record.getEffectiveTotalAmount());
            return record.getId();
        });
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectFreightRespVO get(Long id) {
        return atNode("运费详情查询", () -> {
            if (id == null || id <= 0) throw invalidParamException("运费详情查询失败：单据编号无效");
            ProjectFreightDO record = freightMapper.selectById(id);
            if (record == null) throw invalidParamException("运费详情查询失败：单据不存在或无权访问");
            List<ProjectFreightAllocationDO> items = allocationMapper.selectByFreights(Collections.singleton(id));
            Map<Long, ProjectBaseDO> projects = new HashMap<>();
            for (ProjectFreightAllocationDO item : items) {
                ProjectBaseDO project = projectMapper.selectById(item.getProjectId());
                requireProject(project, "运费详情查询"); projects.put(project.getId(), project);
            }
            return assemble(Collections.singletonList(record), items, projects).get(0);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<ProjectFreightRespVO> page(ProjectFreightPageReqVO req) {
        return atNode("运费列表查询", () -> {
            if (req == null || req.getProjectId() != null && req.getProjectId() <= 0)
                throw invalidParamException("运费列表查询失败：查询参数无效");
            if (req.getDirection() != null && !req.getDirection().isEmpty()
                    && !"INBOUND".equals(req.getDirection()) && !"OUTBOUND".equals(req.getDirection()))
                throw invalidParamException("运费列表查询失败：方向只能选择回厂或出厂");
            if (req.getStartDate() != null && req.getEndDate() != null && req.getStartDate().isAfter(req.getEndDate()))
                throw invalidParamException("运费列表查询失败：开始日期不能晚于结束日期");
            Map<Long, ProjectBaseDO> projects = projectMapper.selectList().stream()
                    .collect(Collectors.toMap(ProjectBaseDO::getId, value -> value));
            PageResult<ProjectFreightDO> page = freightMapper.selectVisiblePage(req, projects.keySet());
            if (page.getList().isEmpty()) return PageResult.empty(page.getTotal());
            List<ProjectFreightAllocationDO> items = allocationMapper.selectByFreights(
                    page.getList().stream().map(ProjectFreightDO::getId).collect(Collectors.toList()));
            return new PageResult<>(assemble(page.getList(), items, projects), page.getTotal());
        });
    }

    private void requireSame(ProjectFreightDO existing, ProjectFreightCreateReqVO req) {
        List<ProjectFreightAllocationDO> items = allocationMapper.selectByFreights(Collections.singleton(existing.getId()));
        Map<Long, ProjectFreightAllocationDO> allocations = items.stream().collect(Collectors.toMap(
                ProjectFreightAllocationDO::getProjectId, item -> item));
        boolean same = Objects.equals(existing.getOccurDate(), req.getOccurDate())
                && Objects.equals(existing.getDirection(), req.getDirection())
                && existing.getTotalAmount().compareTo(req.getTotalAmount()) == 0
                && Objects.equals(existing.getAttachmentUrls(), req.getAttachmentUrls())
                && allocations.size() == req.getAllocations().size()
                && req.getAllocations().stream().allMatch(item -> {
                    ProjectFreightAllocationDO original = allocations.get(item.getProjectId());
                    return original != null && original.getAllocatedAmount().compareTo(item.getAllocatedAmount()) == 0
                            && ProjectFreightPolicy.taxRate(original.getTaxRate())
                                .compareTo(ProjectFreightPolicy.taxRate(item.getTaxRate())) == 0;
                });
        if (!same) throw invalidParamException("运费提交失败：同一提交标识的内容与原单不一致，已提交运费不可修改");
    }

    private List<ProjectFreightRespVO> assemble(List<ProjectFreightDO> records,
            List<ProjectFreightAllocationDO> items, Map<Long, ProjectBaseDO> projects) {
        Map<Long, List<ProjectFreightAllocationDO>> grouped = items.stream()
                .collect(Collectors.groupingBy(ProjectFreightAllocationDO::getFreightId));
        Map<Long, AdminUserRespDTO> users = adminUserApi.getUserMap(
                records.stream().map(ProjectFreightDO::getOperatorUserId).collect(Collectors.toSet()));
        List<ProjectFreightRespVO> result = new ArrayList<>();
        for (ProjectFreightDO record : records) {
            ProjectFreightRespVO response = BeanUtils.toBean(record, ProjectFreightRespVO.class);
            AdminUserRespDTO user = users.get(record.getOperatorUserId());
            if (user != null) response.setOperatorName(user.getNickname());
            List<ProjectFreightAllocationDO> allocations = grouped.get(record.getId());
            if (allocations == null || allocations.isEmpty()) throw invalidParamException("运费查询失败：项目分配记录缺失");
            response.setEffectiveTotalAmount((record.getEffectiveTotalAmount() != null
                    ? record.getEffectiveTotalAmount() : effectiveTotal(allocations)).toPlainString());
            List<ProjectFreightRespVO.Allocation> rows = new ArrayList<>();
            for (ProjectFreightAllocationDO item : allocations) {
                ProjectBaseDO project = projects.get(item.getProjectId());
                requireProject(project, "运费查询");
                ProjectFreightRespVO.Allocation row = BeanUtils.toBean(item, ProjectFreightRespVO.Allocation.class);
                row.setTaxRate(ProjectFreightPolicy.taxRate(item.getTaxRate()).toPlainString());
                row.setNetAllocatedAmount(item.getNetAllocatedAmount() == null
                        ? null : item.getNetAllocatedAmount().toPlainString());
                row.setEffectiveAllocatedAmount(effectiveAmount(item).toPlainString());
                row.setProjectName(project.getProjectName()); row.setProjectCode(project.getProjectCode()); rows.add(row);
            }
            response.setAllocations(rows); result.add(response);
        }
        return result;
    }

    private static BigDecimal effectiveTotal(List<ProjectFreightAllocationDO> allocations) {
        return allocations.stream().map(ProjectFreightServiceImpl::effectiveAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal effectiveAmount(ProjectFreightAllocationDO allocation) {
        return ProjectTaxMoney.effective(allocation.getAllocatedAmount(), allocation.getNetAllocatedAmount());
    }

    private void requireProject(ProjectBaseDO project, String node) {
        if (project == null || Boolean.TRUE.equals(project.getDeleted()))
            throw invalidParamException(node + "失败：关联项目不存在或无权访问");
    }
    private <T> T atNode(String node, Supplier<T> action) {
        try { return action.get(); }
        catch (ServiceException failure) {
            log.warn("{}失败：{}；本次事务全部回滚，不保留部分成功结果", node, failure.getMessage());
            if (failure.getMessage() != null && failure.getMessage().startsWith("运费")) throw failure;
            throw invalidParamException(node + "失败：项目成本或关联记录处理未完成，请核对后重试");
        } catch (RuntimeException failure) {
            log.error("{}失败：数据处理异常，本次事务全部回滚", node, failure);
            throw invalidParamException(node + "失败：数据处理未完成，请稍后重试");
        }
    }
}
