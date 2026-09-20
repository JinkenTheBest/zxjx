package cn.iocoder.yudao.module.bpm.api.task;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmProcessInstanceCancelReqVO;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

class BpmProcessInstanceApiImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private BpmProcessInstanceApiImpl processInstanceApi;

    @Mock
    private BpmProcessInstanceService processInstanceService;

    @Test
    void testCancelProcessInstanceByAdmin_delegatesToService() {
        processInstanceApi.cancelProcessInstanceByAdmin(10L, "process-1", "version changed");

        ArgumentCaptor<BpmProcessInstanceCancelReqVO> captor =
                ArgumentCaptor.forClass(BpmProcessInstanceCancelReqVO.class);
        verify(processInstanceService).cancelProcessInstanceByAdmin(eq(10L), captor.capture());
        assertEquals("process-1", captor.getValue().getId());
        assertEquals("version changed", captor.getValue().getReason());
    }

}
