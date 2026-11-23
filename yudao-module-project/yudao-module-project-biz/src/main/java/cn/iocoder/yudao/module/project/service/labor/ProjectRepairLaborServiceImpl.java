package cn.iocoder.yudao.module.project.service.labor;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.labor.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectRepairLaborDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.labor.ProjectRepairLaborMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.enums.ProjectTypeEnum;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostReqDTO;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingService;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService.LockedScope;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 维修普通工费事实；不依赖虚构工序，不承接首次初验的提交编排。 */
@Service
@Slf4j
public class ProjectRepairLaborServiceImpl implements ProjectRepairLaborService {
    private static final String CREATE = "维修普通工费新增";
    private static final String QUERY = "维修普通工费查询";
    private static final String LOCK_REASON = "项目已提交首次初验，全部普通工费已锁定";
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private ProjectRepairLaborMapper laborMapper;
    @Resource private ProjectRepairLaborLockService lockService;
    @Resource private ProjectMonthlyExpenseLockService monthlyExpenseLockService;
    @Resource private ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;

    @Resource private ProjectCostLedgerPostingService postingService;
    @Resource private ProjectOperationLogService operationLogService;
    @Resource private AdminUserApi adminUserApi;
    @Resource private DeptApi deptApi;

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long createLabor(ProjectRepairLaborCreateReqVO req, Long operatorUserId, Long operatorDeptId) {
        LocalDate today = LocalDate.now();
        return atNode(CREATE, () -> {
            validateCreate(req, operatorUserId);
            BigDecimal rate = ProjectTaxMoney.rate(req.getTaxRate(), CREATE + "失败");
            requireRepair(projectMapper.selectById(req.getProjectId()), CREATE);
            LockedScope scope = monthlyExpenseLockService.lockForMonths(
                    Collections.singleton(YearMonth.from(req.getFeeDate())), Collections.singleton(req.getProjectId()));
            requireRepair(projectMapper.selectByIdForUpdate(req.getProjectId()), CREATE);
            // 先获得同一项目行锁，再读重试事实；并发追加与后续首批验收共用该锁。
            ProjectRepairLaborDO existing = laborMapper.selectByRequest(req.getProjectId(), operatorUserId, req.getRequestId());
            if (existing != null) {
                if (existing.getAmount().compareTo(req.getAmount()) != 0
                        || ProjectTaxMoney.rate(existing.getTaxRate(), CREATE + "失败").compareTo(rate) != 0
                        || !Objects.equals(existing.getFeeDate(), req.getFeeDate())
                        || !Objects.equals(existing.getOwnerDeptId(), req.getOwnerDeptId())
                        || !Objects.equals(existing.getOwnerUserId(), req.getOwnerUserId())) {
                    throw invalidParamException(CREATE + "失败：同一提交标识对应的部门、负责人、金额、税率或费用日期不一致");
                }
                log.info("维修普通工费重试成功：项目编号={}，记录编号={}，未重复入账", req.getProjectId(), existing.getId());
                return existing.getId();
            }
            if (req.getFeeDate().isBefore(today)) {
                throw invalidParamException(CREATE + "失败：费用日期只能为今天及以后");
            }
            if (lockService.isLocked(req.getProjectId(), true)) throw invalidParamException(CREATE + "失败：" + LOCK_REASON);
            validateOwner(req);
            ProjectRepairLaborDO record = ProjectRepairLaborDO.builder().projectId(req.getProjectId())
                    .ownerDeptId(req.getOwnerDeptId()).ownerUserId(req.getOwnerUserId())
                    .amount(req.getAmount()).taxRate(rate).netAmount(ProjectTaxMoney.net(req.getAmount(), rate))
                    .feeDate(req.getFeeDate()).operatorUserId(operatorUserId)
                    .requestId(req.getRequestId()).build();
            if (laborMapper.insert(record) != 1 || record.getId() == null) {
                throw invalidParamException(CREATE + "失败：工费记录写入未完成");
            }
            Long ledgerId = postingService.post(ProjectCostLedgerPostReqDTO.builder()
                    .idempotencyKey("repair_labor:" + record.getId()).projectId(record.getProjectId())
                    .sourceType("repair_labor").sourceId(record.getId()).sourceDocumentId(record.getId())
                    .personId(record.getOwnerUserId()).costType("labor")
                    .amount(ProjectTaxMoney.effective(record.getAmount(), record.getNetAmount()))
                    .occurDate(record.getFeeDate()).remark("维修普通工费").build());
            if (ledgerId == null) throw invalidParamException(CREATE + "失败：实际成本入账未完成");
            Map<String, Object> after = new LinkedHashMap<>();
            after.put("amount", record.getAmount().toPlainString());
            after.put("taxRate", record.getTaxRate());
            after.put("netAmount", record.getNetAmount());
            after.put("feeDate", record.getFeeDate().toString());
            after.put("operatorUserId", operatorUserId);
            after.put("ownerDeptId", record.getOwnerDeptId());
            after.put("ownerUserId", record.getOwnerUserId());
            after.put("costLedgerId", ledgerId);
            Long auditId = operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                    .objectCode("project_repair_labor").bizId(record.getId()).projectId(record.getProjectId())
                    .actionType("create_repair_labor").actionName("新增维修普通工费")
                    .operatorUserId(operatorUserId).operatorDeptId(operatorDeptId)
                    .beforeSnapshot(Collections.emptyMap()).afterSnapshot(after).build());
            if (auditId == null) throw invalidParamException(CREATE + "失败：操作记录写入未完成");
            monthlyExpenseAllocationService.recalculateMonths(scope, operatorUserId, operatorDeptId, "新增维修普通工费后重算月度费用");
            log.info("维修普通工费新增成功：项目编号={}，记录编号={}，金额={}，费用日期={}，操作人={}",
                    record.getProjectId(), record.getId(), record.getAmount(), record.getFeeDate(), operatorUserId);
            return record.getId();
        });
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectRepairLaborSummaryRespVO getSummary(Long projectId) {
        return atNode(QUERY, () -> {
            validateProjectId(projectId, QUERY);
            requireRepair(projectMapper.selectById(projectId), QUERY);
            ProjectRepairLaborSummaryRespVO response = new ProjectRepairLaborSummaryRespVO();
            response.setTotalAmount(laborMapper.sumByProjectId(projectId));
            response.setLocked(lockService.isLocked(projectId, false));
            response.setLockReason(response.getLocked() ? LOCK_REASON : null);
            return response;
        });
    }

    @Override
    public PageResult<ProjectRepairLaborRespVO> getPage(ProjectRepairLaborPageReqVO req) {
        return atNode(QUERY, () -> {
            if (req == null) throw invalidParamException(QUERY + "失败：分页参数不能为空");
            validateProjectId(req.getProjectId(), QUERY);
            requireRepair(projectMapper.selectById(req.getProjectId()), QUERY);
            PageResult<ProjectRepairLaborRespVO> page = BeanUtils.toBean(laborMapper.selectPage(req), ProjectRepairLaborRespVO.class);
            if (!page.getList().isEmpty()) {
                Set<Long> ids = page.getList().stream().map(ProjectRepairLaborRespVO::getOperatorUserId).collect(Collectors.toSet());
                ids.addAll(page.getList().stream().map(ProjectRepairLaborRespVO::getOwnerUserId)
                        .filter(Objects::nonNull).collect(Collectors.toSet()));
                Map<Long, AdminUserRespDTO> users = adminUserApi.getUserMap(ids);
                Set<Long> deptIds = page.getList().stream().map(ProjectRepairLaborRespVO::getOwnerDeptId)
                        .filter(Objects::nonNull).collect(Collectors.toSet());
                Map<Long, DeptRespDTO> depts = deptIds.isEmpty() ? Collections.emptyMap() : deptApi.getDeptMap(deptIds);
                for (ProjectRepairLaborRespVO row : page.getList()) {
                    AdminUserRespDTO user = users.get(row.getOperatorUserId());
                    if (user != null) row.setOperatorName(user.getNickname());
                    AdminUserRespDTO owner = users.get(row.getOwnerUserId());
                    if (owner != null) row.setOwnerUserName(owner.getNickname());
                    DeptRespDTO dept = depts.get(row.getOwnerDeptId());
                    if (dept != null) row.setOwnerDeptName(dept.getName());
                }
            }
            return page;
        });
    }

    private void validateCreate(ProjectRepairLaborCreateReqVO req, Long operatorUserId) {
        if (req == null) throw invalidParamException(CREATE + "失败：工费参数不能为空");
        validateProjectId(req.getProjectId(), CREATE);
        if (operatorUserId == null || operatorUserId <= 0) throw invalidParamException(CREATE + "失败：当前操作人无效");
        if (req.getOwnerDeptId() == null || req.getOwnerDeptId() <= 0
                || req.getOwnerUserId() == null || req.getOwnerUserId() <= 0) {
            throw invalidParamException(CREATE + "失败：请选择有效部门和负责人");
        }
        BigDecimal amount = req.getAmount();
        if (amount == null || amount.signum() < 0 || amount.scale() > 2
                || amount.compareTo(new BigDecimal("9999999999999999.99")) > 0) {
            throw invalidParamException(CREATE + "失败：金额必须非负且最多16位整数和2位小数");
        }
        if (req.getFeeDate() == null) throw invalidParamException(CREATE + "失败：费用日期不能为空");
        if (req.getRequestId() == null || req.getRequestId().trim().isEmpty() || req.getRequestId().length() > 64) {
            throw invalidParamException(CREATE + "失败：提交标识不能为空且不能超过64个字符");
        }
    }

    private void validateProjectId(Long projectId, String node) {
        if (projectId == null || projectId <= 0) throw invalidParamException(node + "失败：项目编号必须大于零");
    }

    private void validateOwner(ProjectRepairLaborCreateReqVO req) {
        DeptRespDTO dept = deptApi.getDept(req.getOwnerDeptId());
        if (dept == null || !Integer.valueOf(0).equals(dept.getStatus())) {
            throw invalidParamException(CREATE + "失败：所选部门不存在或已停用");
        }
        AdminUserRespDTO owner = adminUserApi.getUser(req.getOwnerUserId());
        if (owner == null || !Integer.valueOf(0).equals(owner.getStatus())) {
            throw invalidParamException(CREATE + "失败：所选负责人不存在或已停用");
        }
        if (!Objects.equals(req.getOwnerDeptId(), owner.getDeptId())) {
            throw invalidParamException(CREATE + "失败：负责人不属于所选部门，请重新选择");
        }
    }

    private void requireRepair(ProjectBaseDO project, String node) {
        if (project == null || Boolean.TRUE.equals(project.getDeleted())) {
            throw invalidParamException(node + "失败：项目不存在或无权访问");
        }
        if (!ProjectTypeEnum.REPAIR.getType().equals(project.getProjectType())) {
            throw invalidParamException(node + "失败：只允许维修项目录入或查询普通工费");
        }
    }

    private <T> T atNode(String node, Supplier<T> action) {
        try {
            return action.get();
        } catch (ServiceException failure) {
            log.warn("{}失败：{}", node, failure.getMessage());
            if (failure.getMessage() != null && failure.getMessage().startsWith(node)) throw failure;
            throw invalidParamException(node + "失败：业务校验或成本入账未完成，请核对后重试");
        } catch (RuntimeException failure) {
            log.error("{}失败：数据读取、保存或关联操作异常", node, failure);
            throw invalidParamException(node + "失败：数据处理未完成，请稍后重试");
        }
    }
}
