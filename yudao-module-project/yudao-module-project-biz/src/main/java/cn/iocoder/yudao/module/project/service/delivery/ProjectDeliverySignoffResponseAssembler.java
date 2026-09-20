package cn.iocoder.yudao.module.project.service.delivery;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.delivery.vo.ProjectDeliverySignoffRespVO;
import cn.iocoder.yudao.module.project.controller.admin.delivery.vo.ProjectDeliverySignoffRespVO.ReviewRecord;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.enums.ProjectDeliverySignoffStatusEnum;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 只为已授权签收响应补单号和真实日志，不改变原单据、租户及数据权限范围。 */
@Component
public class ProjectDeliverySignoffResponseAssembler {

    private static final String OBJECT_CODE = "project_delivery_signoff";

    @Resource
    private ProjectProductOutboundMapper productOutboundMapper;
    @Resource
    private ProjectOperationLogMapper operationLogMapper;
    @Resource
    private AdminUserApi adminUserApi;

    public ProjectDeliverySignoffRespVO fill(ProjectDeliverySignoffRespVO response) {
        if (response != null) fill(Collections.singletonList(response));
        return response;
    }

    public PageResult<ProjectDeliverySignoffRespVO> fill(PageResult<ProjectDeliverySignoffRespVO> page) {
        if (page != null) fill(page.getList());
        return page;
    }

    public List<ProjectDeliverySignoffRespVO> fill(List<ProjectDeliverySignoffRespVO> responses) {
        if (responses == null || responses.isEmpty()) return responses;
        List<Long> outboundIds = ids(responses, ProjectDeliverySignoffRespVO::getOutboundId);
        Map<Long, ProjectProductOutboundDO> outbounds = outboundIds.isEmpty() ? Collections.emptyMap()
                : productOutboundMapper.selectBatchIds(outboundIds).stream()
                .collect(Collectors.toMap(ProjectProductOutboundDO::getId, Function.identity()));
        List<ProjectOperationLogDO> logs = reviewLogs(responses);
        List<Long> operatorIds = logs.stream().map(ProjectOperationLogDO::getOperatorUserId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, AdminUserRespDTO> users = operatorIds.isEmpty() ? Collections.emptyMap()
                : adminUserApi.getUserMap(operatorIds);
        Map<Long, List<ProjectOperationLogDO>> logsBySignoff = logs.stream()
                .collect(Collectors.groupingBy(ProjectOperationLogDO::getBizId));
        for (ProjectDeliverySignoffRespVO response : responses) {
            if (response == null) continue;
            ProjectProductOutboundDO outbound = outbounds.get(response.getOutboundId());
            response.setOutboundNo(outbound != null && response.getProjectId() != null
                    && Objects.equals(response.getProjectId(), outbound.getProjectId())
                    ? outbound.getOutboundNo() : null);
            List<ReviewRecord> records = new ArrayList<>();
            for (ProjectOperationLogDO log : logsBySignoff.getOrDefault(response.getId(), Collections.emptyList())) {
                ReviewRecord record = new ReviewRecord();
                record.setActionName(log.getActionName());
                Object status = log.getAfterSnapshot() == null ? null : log.getAfterSnapshot().get("signoffStatus");
                record.setStatus(status instanceof String ? (String) status : null);
                AdminUserRespDTO user = users.get(log.getOperatorUserId());
                record.setOperatorUserName(user == null ? null : user.getNickname());
                record.setOperateTime(log.getOperateTime());
                record.setReason(log.getReason());
                records.add(record);
            }
            response.setReviewRecords(records);
            response.setReviewRecordMessage(reviewRecordMessage(response.getStatus(), records));
        }
        return responses;
    }

    private List<ProjectOperationLogDO> reviewLogs(List<ProjectDeliverySignoffRespVO> responses) {
        List<Long> signoffIds = ids(responses, ProjectDeliverySignoffRespVO::getId);
        if (signoffIds.isEmpty()) return Collections.emptyList();
        Map<Long, ProjectDeliverySignoffRespVO> signoffs = responses.stream()
                .filter(response -> response != null && response.getId() != null)
                .collect(Collectors.toMap(ProjectDeliverySignoffRespVO::getId, Function.identity(), (first, next) -> first));
        List<String> actionTypes = Arrays.stream(ReviewAction.values()).map(action -> action.type)
                .collect(Collectors.toList());
        // Existing tenant/data-permission interceptors remain active. No project-wide or client-supplied log scope.
        return operationLogMapper.selectList(new QueryWrapper<ProjectOperationLogDO>()
                        .eq("object_code", OBJECT_CODE).in("biz_id", signoffIds).in("action_type", actionTypes)
                        .orderByAsc("operate_time", "id")).stream()
                .filter(log -> {
                    ProjectDeliverySignoffRespVO signoff = signoffs.get(log.getBizId());
                    return OBJECT_CODE.equals(log.getObjectCode()) && actionTypes.contains(log.getActionType())
                            && signoff != null && signoff.getProjectId() != null
                            && Objects.equals(signoff.getProjectId(), log.getProjectId());
                }).collect(Collectors.toList());
    }

    private String reviewRecordMessage(String currentStatus, List<ReviewRecord> records) {
        if (records.isEmpty()) return "暂无可见的签收操作日志，无法核实历史确认人和时间";
        if (records.stream().anyMatch(record -> StrUtil.isBlank(record.getActionName())
                || StrUtil.isBlank(record.getStatus()) || StrUtil.isBlank(record.getOperatorUserName())
                || record.getOperateTime() == null)) {
            return "部分历史记录缺少动作结果、操作人或操作时间，未补造缺失信息";
        }
        boolean terminal = ProjectDeliverySignoffStatusEnum.SIGNED.getStatus().equals(currentStatus)
                || ProjectDeliverySignoffStatusEnum.VOIDED.getStatus().equals(currentStatus);
        if (terminal && records.stream().noneMatch(record -> currentStatus.equals(record.getStatus()))) {
            return "缺少与当前签收状态对应的操作日志，无法核实确认或取消记录";
        }
        return null;
    }

    private List<Long> ids(List<ProjectDeliverySignoffRespVO> responses,
            Function<ProjectDeliverySignoffRespVO, Long> field) {
        return responses.stream().filter(Objects::nonNull).map(field).filter(Objects::nonNull)
                .distinct().collect(Collectors.toList());
    }

    private enum ReviewAction {
        LEGACY("delivery_signoff"), CONFIRM("delivery_signoff_confirm"), CANCEL("delivery_signoff_cancel");

        private final String type;

        ReviewAction(String type) {
            this.type = type;
        }
    }
}
