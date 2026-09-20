package cn.iocoder.yudao.module.bpm.api.event;

import lombok.Data;
import org.springframework.context.ApplicationEvent;

import java.time.LocalDateTime;

/**
 * Flowable 用户任务完成事件。
 *
 * <p>事件字段来自完成任务本身，避免末节点完成后运行中的流程实例已经不存在时丢失事件。</p>
 */
@Data
public class BpmTaskCompletedEvent extends ApplicationEvent {

    private String processInstanceId;
    private String processDefinitionId;
    private String processDefinitionKey;
    private String taskId;
    private String taskDefinitionKey;
    private String tenantId;
    private LocalDateTime completedAt;

    public BpmTaskCompletedEvent(Object source) {
        super(source);
    }

}
