package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.api.event.BpmProcessInstanceStatusEvent;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;
import cn.iocoder.yudao.module.bpm.enums.task.BpmProcessInstanceStatusEnum;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectInboundReversalMapper;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigService;
import cn.iocoder.yudao.module.project.service.operationlog.*;
import cn.iocoder.yudao.module.project.service.material.ProjectInboundReversalSourceService.Source;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Supplier;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectInboundReversalDO.*;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.*;

/** 数量冲销申请和审批结果编排。C1不提供外部入口，终态与原库存冲销共同提交。 */
@Service @Slf4j
public class ProjectInboundReversalService {
    @Resource private ProjectInboundReversalMapper reversalMapper;
    @Resource private ProjectInboundReversalSourceService sourceService;
    @Resource private ProjectApplicationProcessConfigService processConfigService;
    @Resource private BpmProcessInstanceApi processInstanceApi;
    @Resource private ProjectOperationLogService operationLogService;
    /** 仅接纳本线程正在启动的真实同步回调；其他未绑定实例不允许抢占申请。 */
    private final ThreadLocal<Long> starting = new ThreadLocal<>();

    @Transactional(rollbackFor = Exception.class)
    public Long submit(ProjectInboundReversalSubmitReqDTO request, Long operatorUserId) {
        return guarded("提交", () -> {
            Long tenant = tenant();
            require(request != null && positive(operatorUserId), "申请或操作人无效");
            require(PURCHASE_INBOUND.equals(request.getSourceType()) || PRODUCT_INBOUND.equals(request.getSourceType()), "原入库类型无效");
            require(positive(request.getSourceDocumentId()) && positive(request.getWarehouseId()), "原单或仓库编号无效");
            require(request.getRequestKey() != null && request.getRequestKey().matches("[A-Za-z0-9:_-]{1,100}"), "请求幂等键无效");
            require(text(request.getReason()) && request.getReason().codePointCount(0, request.getReason().length()) <= 500, "请填写500字以内的冲销原因");
            String reason = request.getReason().trim();
            Source source = sourceService.lockSource(request.getSourceType(), request.getSourceDocumentId());
            ProjectInboundReversalDO existing = reversalMapper.lockByKey(tenant, request.getRequestKey());
            if (existing != null) {
                require(!Boolean.TRUE.equals(existing.getDeleted()) && Objects.equals(existing.getSourceType(), request.getSourceType())
                        && Objects.equals(existing.getSourceDocumentId(), request.getSourceDocumentId())
                        && Objects.equals(existing.getWarehouseId(), request.getWarehouseId())
                        && Objects.equals(existing.getProjectId(), source.getProjectId())
                        && Objects.equals(existing.getApplicantUserId(), operatorUserId) && reason.equals(existing.getReason())
                        && text(existing.getProcessInstanceId()), "同一请求键的原单、仓库、申请人或原因不一致，不能重复提交");
                return existing.getId();
            }
            for (ProjectInboundReversalDO old : reversalMapper.lockSource(tenant, source.getType(), source.getId())) {
                require(!"processing".equals(old.getApprovalStatus()), "原单已有待审批冲销申请，不能重复申请");
                require(!"approved".equals(old.getApprovalStatus()), "原单已经冲销，不能再次申请");
            }
            String key = processConfigService.getInboundReversalProcessKey();
            sourceService.requireUnused(source, request.getWarehouseId());
            ProjectInboundReversalDO application = ProjectInboundReversalDO.builder().sourceType(source.getType())
                    .sourceDocumentId(source.getId()).sourceNo(source.getNumber()).projectId(source.getProjectId())
                    .warehouseId(request.getWarehouseId()).requestKey(request.getRequestKey()).reason(reason)
                    .applicantUserId(operatorUserId).submitTime(LocalDateTime.now()).approvalStatus("processing")
                    .processDefinitionKey(key).build();
            application.setTenantId(tenant);
            require(reversalMapper.insert(application) == 1, "申请写入失败，已取消操作");
            Map<String, Object> variables = snapshot(application);
            variables.put("applicantUserId", operatorUserId);
            BpmProcessInstanceCreateReqDTO processRequest = new BpmProcessInstanceCreateReqDTO();
            processRequest.setProcessDefinitionKey(key);
            processRequest.setBusinessKey(BUSINESS_PREFIX + application.getId());
            processRequest.setVariables(variables);
            Long previous = starting.get();
            String instance;
            try {
                starting.set(application.getId());
                instance = processInstanceApi.createProcessInstance(operatorUserId, processRequest);
            } finally {
                if (previous == null) starting.remove(); else starting.set(previous);
            }
            require(text(instance), "审批流程未返回真实实例，已取消申请");
            // 同步完成可先写入终态；重新读取并只补实例号，不能以最初对象覆盖终态。
            ProjectInboundReversalDO current = reversalMapper.lock(tenant, application.getId());
            require(current != null && (current.getProcessInstanceId() == null || instance.equals(current.getProcessInstanceId())), "流程实例绑定不一致");
            if (current.getProcessInstanceId() == null) {
                current.setProcessInstanceId(instance);
                require(reversalMapper.updateById(current) == 1, "审批实例绑定失败，已取消申请");
            }
            operation(current, operatorUserId, "submit", "提交入库数量冲销审批", reason);
            log.info("入库数量冲销申请已提交：申请={}，原类型={}，原单={}，流程={}", current.getId(), source.getType(), source.getId(), instance);
            return current.getId();
        });
    }

    @Transactional(rollbackFor = Exception.class)
    public void onResult(BpmProcessInstanceStatusEvent event) {
        guarded("审批执行", () -> {
            Long tenant = tenant();
            require(event != null && text(event.getBusinessKey()) && event.getBusinessKey().matches("inbound_reversal:[1-9][0-9]{0,18}"), "审批业务主键无效");
            Long id;
            try { id = Long.valueOf(event.getBusinessKey().substring(BUSINESS_PREFIX.length())); }
            catch (NumberFormatException ex) { throw failure("审批业务主键超出范围"); }
            require(text(event.getId()) && text(event.getProcessDefinitionKey()) && positive(event.getOperatorUserId()), "审批实例、流程或实际操作人缺失");
            boolean approved = Objects.equals(event.getStatus(), BpmProcessInstanceStatusEnum.APPROVE.getStatus());
            require(approved || Objects.equals(event.getStatus(), BpmProcessInstanceStatusEnum.REJECT.getStatus()), "不支持该审批结果");
            ProjectInboundReversalDO hint = reversalMapper.find(tenant, id);
            require(hint != null && !Boolean.TRUE.equals(hint.getDeleted()), "冲销申请不存在或不属于当前租户");
            Source source = sourceService.lockSource(hint.getSourceType(), hint.getSourceDocumentId());
            ProjectInboundReversalDO application = reversalMapper.lock(tenant, id);
            require(application != null && !Boolean.TRUE.equals(application.getDeleted())
                    && Objects.equals(hint.getSourceType(), application.getSourceType())
                    && Objects.equals(hint.getSourceDocumentId(), application.getSourceDocumentId())
                    && Objects.equals(source.getProjectId(), application.getProjectId()), "申请原单关联已变化");
            require(event.getProcessDefinitionKey().equals(application.getProcessDefinitionKey()), "审批流程与申请绑定不一致");
            require(application.getProcessInstanceId() == null ? Objects.equals(starting.get(), id)
                    : event.getId().equals(application.getProcessInstanceId()), "审批实例与申请绑定不一致");
            String target = approved ? "approved" : "rejected";
            if (target.equals(application.getApprovalStatus())) return null;
            require("processing".equals(application.getApprovalStatus()), "申请已处理，不能覆盖原审批结果");
            String opinion = event.getOriginalReason();
            require((approved || text(opinion)) && (opinion == null || opinion.codePointCount(0, opinion.length()) <= 500), "审批意见无效或超过500字");
            if (approved) {
                List<ProjectStockBatchDO> batches = sourceService.requireUnused(source, application.getWarehouseId());
                sourceService.execute(source, batches, event.getOperatorUserId(), application.getReason());
            }
            application.setProcessInstanceId(event.getId());
            application.setApprovalStatus(target);
            application.setDecisionUserId(event.getOperatorUserId());
            application.setDecisionReason(opinion);
            application.setDecisionTime(LocalDateTime.now());
            require(reversalMapper.updateById(application) == 1, "审批结果写入失败，已取消操作");
            operation(application, event.getOperatorUserId(), target, approved ? "入库数量冲销审批通过并执行" : "入库数量冲销审批拒绝", opinion);
            log.info("入库数量冲销审批处理完成：申请={}，结果={}，流程={}", id, target, event.getId());
            return null;
        });
    }

    private void operation(ProjectInboundReversalDO application, Long operator, String action, String name, String reason) {
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder().objectCode(OBJECT_CODE)
                .bizId(application.getId()).projectId(application.getProjectId()).operatorUserId(operator)
                .actionType("inbound_reversal_" + action).actionName(name).reason(reason)
                .beforeSnapshot(Collections.emptyMap()).afterSnapshot(snapshot(application)).build());
    }

    private Map<String, Object> snapshot(ProjectInboundReversalDO value) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("reversalId", value.getId()); result.put("sourceType", value.getSourceType());
        result.put("sourceDocumentId", value.getSourceDocumentId()); result.put("sourceNo", value.getSourceNo());
        result.put("warehouseId", value.getWarehouseId()); result.put("projectId", value.getProjectId());
        result.put("approvalStatus", value.getApprovalStatus()); result.put("processInstanceId", value.getProcessInstanceId());
        result.put("reason", value.getReason());
        return result;
    }

    private <T> T guarded(String node, Supplier<T> action) {
        try { return action.get(); }
        catch (ServiceException ex) {
            log.warn("入库数量冲销{}失败：{}", node, ex.getMessage());
            if (ex.getMessage() != null && ex.getMessage().startsWith("入库数量冲销失败：")) throw ex;
            throw failure(ex.getMessage());
        } catch (Exception ex) {
            log.error("入库数量冲销{}失败：数据库或审批流程操作异常，已取消操作", node, ex);
            throw failure("数据库或审批流程操作异常，已取消操作，请联系管理员核对");
        }
    }
    private Long tenant() { Long id = TenantContextHolder.getTenantId(); require(id != null && id >= 0, "当前租户信息缺失"); return id; }
    private boolean positive(Long value) { return value != null && value > 0; }
    private boolean text(String value) { return value != null && !value.trim().isEmpty(); }
    private void require(boolean valid, String reason) { if (!valid) throw failure(reason); }
    private ServiceException failure(String reason) { return new ServiceException(BAD_REQUEST.getCode(), "入库数量冲销失败：" + reason); }
}
