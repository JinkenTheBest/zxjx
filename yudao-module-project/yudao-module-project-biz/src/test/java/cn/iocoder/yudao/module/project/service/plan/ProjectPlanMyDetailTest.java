package cn.iocoder.yudao.module.project.service.plan;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PLAN_APPROVAL_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectPlanMyDetailTest {

    @Test
    void workerReadsOwnPlanButCannotReadAnotherApplicant() {
        ProjectPlanApprovalMapper mapper = mock(ProjectPlanApprovalMapper.class);
        ProjectPlanApprovalServiceImpl service = new ProjectPlanApprovalServiceImpl();
        ReflectionTestUtils.setField(service, "projectPlanApprovalMapper", mapper);
        when(mapper.selectById(9L)).thenReturn(ProjectPlanApprovalDO.builder().id(9L).applicantUserId(2L).build());

        assertEquals(9L, service.validateMyPlanApproval(2L, 9L).getId());
        ServiceException denied = assertThrows(ServiceException.class,
                () -> service.validateMyPlanApproval(3L, 9L));
        assertEquals(PLAN_APPROVAL_NOT_EXISTS.getCode(), denied.getCode());
    }
}
