package cn.iocoder.yudao.module.bpm.service.definition;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.api.event.BpmModelValidationEvent;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.repository.Model;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.springframework.context.ApplicationEventPublisher;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

class BpmModelBusinessValidationTest extends BaseMockitoUnitTest {
    @Spy @InjectMocks private BpmModelServiceImpl service;
    @Mock private RepositoryService repositoryService;
    @Mock private ApplicationEventPublisher applicationEventPublisher;
    @Mock private BpmProcessDefinitionService processDefinitionService;
    @Test void businessRejectionPropagatesBeforeDeploy() {
        Model model = mock(Model.class); when(model.getKey()).thenReturn("purchase"); when(model.getTenantId()).thenReturn("166");
        when(model.getId()).thenReturn("model"); when(model.getMetaInfo()).thenReturn("{\"type\":10,\"sort\":1,\"managerUserIds\":[1]}");
        doReturn(model).when(service).getModel("model");
        String xml = "<?xml version=\"1.0\"?><definitions xmlns=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" targetNamespace=\"test\"><process id=\"purchase\" isExecutable=\"true\"><startEvent id=\"start\"/><sequenceFlow id=\"f\" sourceRef=\"start\" targetRef=\"end\"/><endEvent id=\"end\"/></process></definitions>";
        when(repositoryService.getModelEditorSource("model")).thenReturn(xml.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        IllegalStateException failure = new IllegalStateException("采购流程缺少采购权限节点");
        doThrow(failure).when(applicationEventPublisher).publishEvent(any(BpmModelValidationEvent.class));
        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.deployModel(1L,"model")));
        verifyNoInteractions(processDefinitionService); verify(repositoryService,never()).saveModel(any());
    }
    @Test void businessRejectionPropagatesBeforeGraphWrite() {
        Model model = mock(Model.class); when(model.getKey()).thenReturn("purchase"); when(model.getTenantId()).thenReturn("166");
        doReturn(model).when(service).getModel("model");
        IllegalStateException failure = new IllegalStateException("采购流程缺少采购权限节点");
        doThrow(failure).when(applicationEventPublisher).publishEvent(any(BpmModelValidationEvent.class));
        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.updateModelBpmnXml("model", "<definitions/>")));
        verify(repositoryService,never()).addModelEditorSource(anyString(),any());
    }
}

