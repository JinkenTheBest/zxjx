package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectObjectDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectObjectDefDO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseProcessGate;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.repository.ProcessDefinitionQuery;
import org.springframework.test.util.ReflectionTestUtils;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

class ProjectPurchaseBindingGateTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectObjectDefServiceImpl service;
    @Mock private ProjectObjectDefMapper projectObjectDefMapper;

    @Mock private RepositoryService repositoryService;
    @Mock private ProcessDefinitionQuery query;
    @BeforeEach void setup() {
        ProjectPurchaseProcessGate gate = new ProjectPurchaseProcessGate();
        ReflectionTestUtils.setField(gate, "repositoryService", repositoryService);
        ReflectionTestUtils.setField(service, "purchaseProcessGate", gate);
        when(repositoryService.createProcessDefinitionQuery()).thenReturn(query);
        when(query.processDefinitionKey(any())).thenReturn(query);
        when(query.processDefinitionTenantId(any())).thenReturn(query);
        when(query.latestVersion()).thenReturn(query);
    }
    @Test void purchaseBindingWithoutPurchaseNodeCannotBeUpdated() {
        ProjectObjectDefSaveReqVO request = new ProjectObjectDefSaveReqVO();
        request.setId(1L); request.setObjectCode("project_plan_approval");
        request.setEnableProcess(true); request.setDefaultProcessKey("missing-purchase");
        when(projectObjectDefMapper.selectById(1L)).thenReturn(new ProjectObjectDefDO());
        assertThrows(ServiceException.class, () -> service.updateObjectDef(request));
        verify(projectObjectDefMapper, never()).updateById(any(ProjectObjectDefDO.class));
    }
    @Test void purchaseBindingWithoutPurchaseNodeCannotBeSaved() {
        ProjectObjectDefSaveReqVO request = new ProjectObjectDefSaveReqVO();
        request.setObjectCode("project_plan_approval");
        request.setEnableProcess(true);
        request.setDefaultProcessKey("missing-purchase");
        assertThrows(ServiceException.class, () -> service.createObjectDef(request));
        verify(projectObjectDefMapper, never()).insert(any(ProjectObjectDefDO.class));
    }
}
