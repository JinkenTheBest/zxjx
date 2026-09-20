package cn.iocoder.yudao.module.bpm.service.message;

import cn.iocoder.yudao.module.bpm.service.message.dto.BpmMessageSendWhenProcessInstanceApproveReqDTO;
import cn.iocoder.yudao.module.bpm.service.message.dto.BpmMessageSendWhenProcessInstanceRejectReqDTO;
import cn.iocoder.yudao.module.bpm.service.message.dto.BpmMessageSendWhenTaskCreatedReqDTO;
import cn.iocoder.yudao.module.bpm.service.message.dto.BpmMessageSendWhenTaskTimeoutReqDTO;
import cn.iocoder.yudao.module.system.api.sms.SmsSendApi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class BpmMessageServiceImplTest {

    @Mock
    private SmsSendApi smsSendApi;

    @InjectMocks
    private BpmMessageServiceImpl messageService;

    @Test
    void processNotifications_skipExternalNotification() {
        assertDoesNotThrow(() -> {
            messageService.sendMessageWhenProcessInstanceApprove(
                    new BpmMessageSendWhenProcessInstanceApproveReqDTO()
                            .setProcessInstanceId("process-1").setProcessInstanceName("计划审批").setStartUserId(1L));
            messageService.sendMessageWhenProcessInstanceReject(
                    new BpmMessageSendWhenProcessInstanceRejectReqDTO()
                            .setProcessInstanceId("process-1").setProcessInstanceName("计划审批")
                            .setStartUserId(1L).setReason("测试驳回"));
            messageService.sendMessageWhenTaskAssigned(
                    new BpmMessageSendWhenTaskCreatedReqDTO()
                            .setProcessInstanceId("process-1").setProcessInstanceName("计划审批")
                            .setStartUserId(1L).setStartUserNickname("申请人")
                            .setTaskId("task-1").setTaskName("采购审批").setAssigneeUserId(2L));
            messageService.sendMessageWhenTaskTimeout(
                    new BpmMessageSendWhenTaskTimeoutReqDTO()
                            .setProcessInstanceId("process-1").setProcessInstanceName("计划审批")
                            .setTaskId("task-1").setTaskName("采购审批").setAssigneeUserId(2L));
        });

        verifyNoInteractions(smsSendApi);
    }

    @Test
    void implementation_hasNoSmsSendApiDependency() {
        boolean hasSmsDependency = Arrays.stream(BpmMessageServiceImpl.class.getDeclaredFields())
                .anyMatch(field -> SmsSendApi.class.isAssignableFrom(field.getType()));

        assertFalse(hasSmsDependency);
    }

}
