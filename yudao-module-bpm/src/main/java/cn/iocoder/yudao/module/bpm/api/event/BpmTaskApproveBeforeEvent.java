package cn.iocoder.yudao.module.bpm.api.event;

import lombok.Data;
import org.springframework.context.ApplicationEvent;
import org.flowable.task.api.Task;
import org.flowable.engine.runtime.ProcessInstance;
import java.util.HashMap;
import java.util.Map;

/** 同步前置校验事件；业务校验异常必须向调用者传播。 */
@Data
public class BpmTaskApproveBeforeEvent extends ApplicationEvent {
    private Task task;
    private ProcessInstance instance;
    /** 业务锁内取得的权威变量，在旧快照与客户端变量合并后应用；默认不改变通用流程。 */
    private final Map<String, Object> authoritativeVariables = new HashMap<>();

    public BpmTaskApproveBeforeEvent(Object source) {
        super(source);
    }
}
