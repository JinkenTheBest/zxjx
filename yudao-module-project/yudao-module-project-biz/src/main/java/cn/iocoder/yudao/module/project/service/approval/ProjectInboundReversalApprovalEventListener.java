package cn.iocoder.yudao.module.project.service.approval;

import cn.iocoder.yudao.module.bpm.api.event.BpmProcessInstanceStatusEvent;
import cn.iocoder.yudao.module.bpm.enums.task.BpmProcessInstanceStatusEnum;
import cn.iocoder.yudao.module.project.service.material.ProjectInboundReversalService;
import org.springframework.context.ApplicationListener;
import org.springframework.stereotype.Component;
import javax.annotation.Resource;
import java.util.Objects;
import static cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectInboundReversalDO.BUSINESS_PREFIX;

/** 业务主键前缀分派，领域服务核验提交时保存的流程、实例和租户绑定。 */
@Component
public class ProjectInboundReversalApprovalEventListener implements ApplicationListener<BpmProcessInstanceStatusEvent> {
    @Resource private ProjectInboundReversalService reversalService;

    @Override public void onApplicationEvent(BpmProcessInstanceStatusEvent event) {
        // 无关业务不查询尚可能未迁移的申请表；当前配置只控制新提交，不能丢弃旧实例结果。
        if (event.getBusinessKey() == null || !event.getBusinessKey().startsWith(BUSINESS_PREFIX)) return;
        if (Objects.equals(event.getStatus(), BpmProcessInstanceStatusEnum.APPROVE.getStatus())
                || Objects.equals(event.getStatus(), BpmProcessInstanceStatusEnum.REJECT.getStatus())) reversalService.onResult(event);
    }
}
