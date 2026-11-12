package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingIssueRespVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingOrderRespVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReceiptRespVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogActionNameResolver;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 仅补齐已授权外协响应的关联名称；沿用租户和数据权限，不覆盖历史物料/供应商快照。 */
@Component
public class ProjectOutsourcingResponseAssembler {

    @Resource
    private ProjectOutsourcingOrderMapper orderMapper;
    @Resource
    private ProjectPlanApprovalMapper planApprovalMapper;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private ProjectOperationLogMapper operationLogMapper;

    public void fillOrders(List<ProjectOutsourcingOrderRespVO> responses) {
        if (responses == null || responses.isEmpty()) return;
        Map<Long, ProjectPlanApprovalDO> plans = plans(ids(responses, ProjectOutsourcingOrderRespVO::getPlanApprovalId));
        Map<Long, AdminUserRespDTO> users = users(ids(responses, ProjectOutsourcingOrderRespVO::getReleasedBy));
        for (ProjectOutsourcingOrderRespVO response : responses) {
            if (response == null) continue;
            ProjectPlanApprovalDO plan = plans.get(response.getPlanApprovalId());
            response.setPlanApprovalNo(plan == null ? null : plan.getPlanNo());
            response.setReleasedByName(userName(users, response.getReleasedBy()));
        }
    }

    public void fillIssues(List<ProjectOutsourcingIssueRespVO> responses) {
        if (responses == null || responses.isEmpty()) return;
        Map<Long, ProjectOperationLogDO> confirmations = confirmations(ids(responses, ProjectOutsourcingIssueRespVO::getId),
                "project_outsourcing_issue", "outsourcing_issue_confirm");
        Map<Long, ProjectOutsourcingOrderDO> orders = orders(ids(responses, ProjectOutsourcingIssueRespVO::getOrderId));
        Set<Long> userIds = ids(responses, ProjectOutsourcingIssueRespVO::getConfirmedBy);
        userIds.addAll(ids(responses, ProjectOutsourcingIssueRespVO::getReversedBy));
        Map<Long, AdminUserRespDTO> users = users(userIds);
        for (ProjectOutsourcingIssueRespVO response : responses) {
            if (response == null) continue;
            ProjectOutsourcingOrderDO order = orders.get(response.getOrderId());
            response.setOrderNo(order == null ? null : order.getOrderNo());
            response.setVirtualFlow(order != null && Boolean.TRUE.equals(order.getVirtualFlow()));
            response.setProductNameSnapshot(order == null ? null : order.getProductNameSnapshot());
            response.setProductQtySnapshot(order == null ? null : order.getProductQtySnapshot());
            response.setProductUnitSnapshot(order == null ? null : order.getProductUnitSnapshot());
            response.setConfirmedByName(userName(users, response.getConfirmedBy()));
            response.setReversedByName(userName(users, response.getReversedBy()));
            response.setConfirmReason(confirmationReason(confirmations.get(response.getId()), response.getProjectId()));
        }
    }

    public void fillReceipts(List<ProjectOutsourcingReceiptRespVO> responses) {
        if (responses == null || responses.isEmpty()) return;
        Map<Long, ProjectOperationLogDO> confirmations = confirmations(ids(responses, ProjectOutsourcingReceiptRespVO::getId),
                "project_outsourcing_receipt", "outsourcing_receipt_confirm");
        Map<Long, ProjectOutsourcingOrderDO> orders = orders(ids(responses, ProjectOutsourcingReceiptRespVO::getOrderId));
        Map<Long, ProjectPlanApprovalDO> plans = plans(ids(orders.values(), ProjectOutsourcingOrderDO::getPlanApprovalId));
        Set<Long> userIds = ids(responses, ProjectOutsourcingReceiptRespVO::getConfirmedBy);
        userIds.addAll(ids(responses, ProjectOutsourcingReceiptRespVO::getReversedBy));
        Map<Long, AdminUserRespDTO> users = users(userIds);
        for (ProjectOutsourcingReceiptRespVO response : responses) {
            if (response == null) continue;
            ProjectOutsourcingOrderDO order = orders.get(response.getOrderId());
            response.setOrderNo(order == null ? null : order.getOrderNo());
            response.setVirtualFlow(order != null && Boolean.TRUE.equals(order.getVirtualFlow()));
            response.setProductNameSnapshot(order == null ? null : order.getProductNameSnapshot());
            response.setProductQtySnapshot(order == null ? null : order.getProductQtySnapshot());
            response.setProductUnitSnapshot(order == null ? null : order.getProductUnitSnapshot());
            if (order != null) {
                // 收货原详情展示的订单快照，列表和详情使用同一来源，不查询实时供应商。
                response.setPlanApprovalId(order.getPlanApprovalId());
                response.setVendorId(order.getVendorId());
                response.setVendorCodeSnapshot(order.getVendorCodeSnapshot());
                response.setVendorNameSnapshot(order.getVendorNameSnapshot());
                response.setOrderType(order.getOrderType());
                response.setCurrency(order.getCurrency());
            }
            ProjectPlanApprovalDO plan = order == null ? null : plans.get(order.getPlanApprovalId());
            response.setPlanApprovalNo(plan == null ? null : plan.getPlanNo());
            response.setConfirmedByName(userName(users, response.getConfirmedBy()));
            response.setReversedByName(userName(users, response.getReversedBy()));
            response.setConfirmReason(confirmationReason(confirmations.get(response.getId()), response.getProjectId()));
        }
    }

    public void fillReconciliations(List<ProjectOutsourcingReconciliationRespVO> responses) {
        if (responses == null || responses.isEmpty()) return;
        Map<Long, ProjectOutsourcingOrderDO> orders = orders(ids(responses,
                ProjectOutsourcingReconciliationRespVO::getOrderId));
        Set<Long> userIds = ids(responses, ProjectOutsourcingReconciliationRespVO::getConfirmedBy);
        userIds.addAll(ids(responses, ProjectOutsourcingReconciliationRespVO::getReversedBy));
        for (ProjectOutsourcingReconciliationRespVO response : responses) {
            if (response != null && response.getOperationLogs() != null) {
                userIds.addAll(ids(response.getOperationLogs(),
                        ProjectOutsourcingReconciliationRespVO.OperationLog::getOperatorUserId));
            }
        }
        Map<Long, AdminUserRespDTO> users = users(userIds);
        for (ProjectOutsourcingReconciliationRespVO response : responses) {
            if (response == null) continue;
            ProjectOutsourcingOrderDO order = orders.get(response.getOrderId());
            response.setOrderNo(order == null ? null : order.getOrderNo());
            response.setVendorNameSnapshot(order == null ? null : order.getVendorNameSnapshot());
            response.setVirtualFlow(order != null && Boolean.TRUE.equals(order.getVirtualFlow()));
            response.setProductNameSnapshot(order == null ? null : order.getProductNameSnapshot());
            response.setProductQtySnapshot(order == null ? null : order.getProductQtySnapshot());
            response.setProductUnitSnapshot(order == null ? null : order.getProductUnitSnapshot());
            response.setConfirmedByName(userName(users, response.getConfirmedBy()));
            response.setReversedByName(userName(users, response.getReversedBy()));
            if (response.getOperationLogs() != null) {
                for (ProjectOutsourcingReconciliationRespVO.OperationLog log : response.getOperationLogs()) {
                    if (log == null) continue;
                    log.setOperatorUserName(userName(users, log.getOperatorUserId()));
                    log.setActionName(ProjectOperationLogActionNameResolver.resolve(log.getActionType(), log.getActionName()));
                }
            }
        }
    }

    private Map<Long, ProjectOperationLogDO> confirmations(Set<Long> ids, String objectCode, String actionType) {
        if (ids.isEmpty()) return Collections.emptyMap();
        // 仅当前已授权单据的精确确认动作；保留租户和数据权限拦截，不查询整个项目日志。
        return operationLogMapper.selectList(new QueryWrapper<ProjectOperationLogDO>()
                        .select("id", "object_code", "biz_id", "project_id", "action_type", "reason")
                        .eq("object_code", objectCode).in("biz_id", ids).eq("action_type", actionType)
                        .orderByDesc("operate_time", "id")).stream()
                .filter(log -> objectCode.equals(log.getObjectCode()) && actionType.equals(log.getActionType())
                        && ids.contains(log.getBizId()))
                // 正常状态机只确认一次；历史重复记录按确定的时间/ID顺序保留最新可见记录。
                .collect(Collectors.toMap(ProjectOperationLogDO::getBizId, Function.identity(), (latest, older) -> latest));
    }

    private String confirmationReason(ProjectOperationLogDO log, Long projectId) {
        return log != null && projectId != null && Objects.equals(projectId, log.getProjectId()) ? log.getReason() : null;
    }

    private Map<Long, ProjectOutsourcingOrderDO> orders(Set<Long> ids) {
        if (ids.isEmpty()) return Collections.emptyMap();
        return orderMapper.selectList(ProjectOutsourcingOrderDO::getId, ids).stream()
                .collect(Collectors.toMap(ProjectOutsourcingOrderDO::getId, Function.identity()));
    }

    private Map<Long, ProjectPlanApprovalDO> plans(Set<Long> ids) {
        if (ids.isEmpty()) return Collections.emptyMap();
        return planApprovalMapper.selectList(ProjectPlanApprovalDO::getId, ids).stream()
                .collect(Collectors.toMap(ProjectPlanApprovalDO::getId, Function.identity()));
    }

    private Map<Long, AdminUserRespDTO> users(Set<Long> ids) {
        return ids.isEmpty() ? Collections.emptyMap() : adminUserApi.getUserMap(ids);
    }

    private String userName(Map<Long, AdminUserRespDTO> users, Long id) {
        AdminUserRespDTO user = users.get(id);
        return user == null ? null : user.getNickname();
    }

    private <T> Set<Long> ids(Collection<T> values, Function<T, Long> getter) {
        return values.stream().filter(Objects::nonNull).map(getter).filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }
}
