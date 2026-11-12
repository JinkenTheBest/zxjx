package cn.iocoder.yudao.module.bpm.api.event;

import lombok.Data;
import org.springframework.context.ApplicationEvent;

/** 同步前置校验事件；业务校验异常必须向调用者传播。 */
@Data
public class BpmModelValidationEvent extends ApplicationEvent {
    private String processDefinitionKey;
    private String tenantId;
    private byte[] bpmnXml;

    public BpmModelValidationEvent(Object source) {
        super(source);
    }
}
