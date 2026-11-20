package cn.iocoder.yudao.module.project.service.purchase;

import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPurchasePricingReqVO;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import cn.iocoder.yudao.module.bpm.service.task.BpmTaskService;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceService;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanPurchaseItemMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.flowable.engine.RuntimeService;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanPurchaseItemDO;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalServiceImpl;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanPurchaseItemService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import lombok.extern.slf4j.Slf4j;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.bpm.enums.ErrorCodeConstants.TASK_NOT_EXISTS;
import static cn.iocoder.yudao.module.bpm.enums.ErrorCodeConstants.TASK_OPERATE_FAIL_ASSIGN_NOT_SELF;

@Service
@Slf4j
public class ProjectPurchasePricingService {
    @Resource private BpmTaskService bpmTaskService;
    @Resource private BpmProcessInstanceService processInstanceService;
    @Resource private ProjectPlanApprovalMapper planApprovalMapper;
    @Resource private ProjectPlanPurchaseItemMapper itemMapper;
    @Resource private ProjectPurchaseProcessGate purchaseGate;
    @Resource private RuntimeService runtimeService;
    @Resource private ProjectOperationLogService operationLogService;
    // Flowable 锁后重新查询任务必须看到已提交的审批结果，不能沿用锁前 RR 快照。
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    @DataPermission(enable = false) // 与 BPM 一致，任务办理权授权业务访问；不关闭租户隔离。
    public void savePricing(Long userId, Long deptId, ProjectPurchasePricingReqVO request) {
        try {
            if (request == null || StrUtil.isBlank(request.getTaskId())) throw invalid("当前任务不能为空");
            Task task = bpmTaskService.getTask(request.getTaskId());
            if (!activeTask(task)) throw invalid("当前任务不存在、已结束或不属于本租户");
            String instanceId = task.getProcessInstanceId();
            ProjectPlanApprovalDO plan = planApprovalMapper.selectByProcessInstanceId(instanceId);
            if (plan == null) throw invalid("当前任务没有关联采购申请");
            // 所有定价串行写入；与采购审批门禁保持 plan -> engine 的锁顺序。
            plan = planApprovalMapper.selectByIdForUpdate(plan.getId());
            task = bpmTaskService.getTask(request.getTaskId());
            if (!allowed(userId, task, instanceId, plan)) throw invalid("仅当前采购节点具有办理权的启用采购人员可以定价");
            List<ProjectPlanPurchaseItemDO> rows = itemMapper.selectListByPlanApprovalIdForUpdate(plan.getId());
            List<ProjectPurchasePricingReqVO.Item> submitted = request.getItems();
            if (rows == null || rows.isEmpty() || submitted == null || submitted.size() != rows.size() || submitted.size() > 500)
                throw invalid("必须提交当前申请的全部采购明细");
            Map<Long, ProjectPurchasePricingReqVO.Item> submittedById = new HashMap<>();
            for (ProjectPurchasePricingReqVO.Item item : submitted) {
                if (item == null || item.getId() == null || submittedById.putIfAbsent(item.getId(), item) != null)
                    throw invalid("采购明细ID不能为空或重复");
            }
            BigDecimal total = BigDecimal.ZERO;
            List<ProjectPlanPurchaseItemDO> updates = new ArrayList<>();
            Set<Long> manualItemIds = new HashSet<>();
            for (int index = 0; index < rows.size(); index++) {
                ProjectPlanPurchaseItemDO row = rows.get(index);
                String node = "采购定价第" + (index + 1) + "行";
                ProjectPurchasePricingReqVO.Item requested = submittedById.remove(row.getId());
                if (requested == null || !Objects.equals(row.getPlanApprovalId(), plan.getId())
                        || !Objects.equals(row.getTenantId(), TenantContextHolder.getTenantId()))
                    throw invalid("采购明细与当前申请不一致，请刷新后重试");
                BigDecimal price = requested.getUnitPrice();
                ProjectPlanPurchaseItemService.validateQuantity(row.getQty(), node);
                ProjectPlanPurchaseItemService.validatePrice(price, node);
                BigDecimal line = ProjectPlanPurchaseItemService.lineAmount(row.getQty(), price);
                ProjectPlanPurchaseItemService.validateMoney(line, node);
                total = total.add(line);
                ProjectPlanPurchaseItemService.validateMoney(total, node);
                ProjectPlanPurchaseItemDO update = ProjectPlanPurchaseItemDO.builder().id(row.getId()).unitPrice(price).build();
                if (Boolean.TRUE.equals(row.getManualMaterial())) {
                    manualItemIds.add(row.getId());
                    update.setMaterialName(ProjectPlanPurchaseItemService.normalizeMaterialField(requested.getMaterialName(), "物料名称", 200, node));
                    update.setSpecModel(ProjectPlanPurchaseItemService.normalizeMaterialField(requested.getSpecModel(), "规格型号", 200, node));
                    update.setUnit(ProjectPlanPurchaseItemService.normalizeMaterialField(requested.getUnit(), "单位", 32, node));
                } else if (requested.getMaterialName() != null || requested.getSpecModel() != null || requested.getUnit() != null) {
                    throw invalid("第" + (index + 1) + "行沿用原物料档案，只能填写单价");
                }
                updates.add(update);
            }
            if (!submittedById.isEmpty()) throw invalid("不能提交其它申请的采购明细");
            // 明细保留原始八位单价；流程、单据与审计统一使用汇总后舍入的金额。
            total = total.setScale(2, RoundingMode.HALF_UP);
            Map<String, Object> before = snapshot(plan.getAmount(), rows, manualItemIds);
            for (ProjectPlanPurchaseItemDO update : updates) {
                if (itemMapper.updateById(update) != 1) throw invalid("采购明细保存数量不一致，请刷新后重试");
            }
            if (planApprovalMapper.updateById(ProjectPlanApprovalDO.builder().id(plan.getId()).amount(total).build()) != 1)
                throw invalid("采购总额保存失败，请刷新后重试");
            runtimeService.setVariable(instanceId, "amount", total);
            operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                    .objectCode(ProjectPlanApprovalServiceImpl.PROCESS_KEY).bizId(plan.getId()).projectId(plan.getProjectId())
                    .actionType("purchase_pricing").actionName("采购节点定价").operatorUserId(userId).operatorDeptId(deptId)
                    .beforeSnapshot(before).afterSnapshot(snapshot(total, updates, manualItemIds)).build());
            log.info("采购定价成功：申请ID={}，任务ID={}，明细数={}，总金额={}", plan.getId(), task.getId(), rows.size(), total);
        } catch (ServiceException ex) {
            log.warn("采购定价失败：{}", ex.getMessage());
            throw ex;
        } catch (RuntimeException ex) {
            log.error("采购定价失败：保存价格、流程金额或操作记录异常，事务回滚", ex);
            throw invalid("保存价格、流程金额或操作记录异常，请稍后重试");
        }
    }

    @DataPermission(enable = false)
    public boolean canPricePurchase(Long userId, String taskId, String processInstanceId) {
        if (StrUtil.isBlank(taskId) || StrUtil.isBlank(processInstanceId)) return false;
        Task task = bpmTaskService.getTask(taskId);
        if (!activeTask(task) || !Objects.equals(processInstanceId, task.getProcessInstanceId())) return false;
        return allowed(userId, task, processInstanceId, planApprovalMapper.selectByProcessInstanceId(processInstanceId));
    }

    private boolean allowed(Long userId, Task task, String instanceId, ProjectPlanApprovalDO plan) {
        if (userId == null || !activeTask(task) || !Objects.equals(instanceId, task.getProcessInstanceId())
                || plan == null || !Objects.equals(plan.getProcessInstanceId(), instanceId)
                || !Objects.equals(plan.getTenantId(), TenantContextHolder.getTenantId())
                || !ProjectPlanPurchaseItemService.isPurchase(plan.getPlanType())
                || !ProjectApprovalStatusEnum.PROCESSING.getStatus().equals(plan.getStatus())) return false;
        try {
            bpmTaskService.validateTask(userId, task.getId());
        } catch (ServiceException ex) {
            if (Objects.equals(ex.getCode(), TASK_NOT_EXISTS.getCode())
                    || Objects.equals(ex.getCode(), TASK_OPERATE_FAIL_ASSIGN_NOT_SELF.getCode())) return false;
            throw ex;
        }
        if (!purchaseGate.isPurchaseUser(userId)) return false;
        ProcessInstance instance = processInstanceService.getProcessInstance(instanceId);
        return instance != null && !instance.isSuspended()
                && Objects.equals(instance.getTenantId(), String.valueOf(TenantContextHolder.getRequiredTenantId()))
                && purchaseGate.isPurchaseTask(task, instance);
    }

    private boolean activeTask(Task task) {
        return task != null && !task.isSuspended() && TenantContextHolder.getTenantId() != null
                && Objects.equals(task.getTenantId(), String.valueOf(TenantContextHolder.getTenantId()));
    }

    private Map<String, Object> snapshot(BigDecimal amount, List<ProjectPlanPurchaseItemDO> rows, Set<Long> manualItemIds) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("amount", amount);
        Map<Long, BigDecimal> prices = new LinkedHashMap<>();
        Map<Long, Map<String, String>> materialDetails = new LinkedHashMap<>();
        for (ProjectPlanPurchaseItemDO row : rows) {
            prices.put(row.getId(), row.getUnitPrice());
            if (manualItemIds.contains(row.getId())) {
                Map<String, String> fields = new LinkedHashMap<>();
                fields.put("materialName", row.getMaterialName());
                fields.put("specModel", row.getSpecModel());
                fields.put("unit", row.getUnit());
                materialDetails.put(row.getId(), fields);
            }
        }
        result.put("unitPrices", prices);
        if (!materialDetails.isEmpty()) result.put("materialDetails", materialDetails);
        return result;
    }

    private RuntimeException invalid(String reason) {
        return exception0(BAD_REQUEST.getCode(), "采购定价失败：" + reason);
    }
}
