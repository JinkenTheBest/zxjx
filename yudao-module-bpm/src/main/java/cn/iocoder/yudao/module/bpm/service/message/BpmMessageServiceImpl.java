package cn.iocoder.yudao.module.bpm.service.message;

import cn.iocoder.yudao.module.bpm.service.message.dto.BpmMessageSendWhenProcessInstanceApproveReqDTO;
import cn.iocoder.yudao.module.bpm.service.message.dto.BpmMessageSendWhenProcessInstanceRejectReqDTO;
import cn.iocoder.yudao.module.bpm.service.message.dto.BpmMessageSendWhenTaskCreatedReqDTO;
import cn.iocoder.yudao.module.bpm.service.message.dto.BpmMessageSendWhenTaskTimeoutReqDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

/**
 * BPM 消息 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class BpmMessageServiceImpl implements BpmMessageService {

    @Override
    public void sendMessageWhenProcessInstanceApprove(BpmMessageSendWhenProcessInstanceApproveReqDTO reqDTO) {
        log.debug("[sendMessageWhenProcessInstanceApprove][按产品策略跳过 BPM 外部通知，processInstanceId({})]",
                reqDTO.getProcessInstanceId());
    }

    @Override
    public void sendMessageWhenProcessInstanceReject(BpmMessageSendWhenProcessInstanceRejectReqDTO reqDTO) {
        log.debug("[sendMessageWhenProcessInstanceReject][按产品策略跳过 BPM 外部通知，processInstanceId({})]",
                reqDTO.getProcessInstanceId());
    }

    @Override
    public void sendMessageWhenTaskAssigned(BpmMessageSendWhenTaskCreatedReqDTO reqDTO) {
        log.debug("[sendMessageWhenTaskAssigned][按产品策略跳过 BPM 外部通知，processInstanceId({}), taskId({})]",
                reqDTO.getProcessInstanceId(), reqDTO.getTaskId());
    }

    @Override
    public void sendMessageWhenTaskTimeout(BpmMessageSendWhenTaskTimeoutReqDTO reqDTO) {
        log.debug("[sendMessageWhenTaskTimeout][按产品策略跳过 BPM 外部通知，processInstanceId({}), taskId({})]",
                reqDTO.getProcessInstanceId(), reqDTO.getTaskId());
    }

}
