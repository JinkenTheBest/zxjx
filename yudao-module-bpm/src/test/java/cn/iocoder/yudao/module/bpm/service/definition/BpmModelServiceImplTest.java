package cn.iocoder.yudao.module.bpm.service.definition;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.bpm.controller.admin.definition.vo.model.BpmModelMetaInfoVO;
import cn.iocoder.yudao.module.bpm.dal.dataobject.definition.BpmFormDO;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.BpmTaskCandidateInvoker;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.util.BpmnModelUtils;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.util.FlowableUtils;
import cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceCopyService;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.EndEvent;
import org.flowable.bpmn.model.SequenceFlow;
import org.flowable.bpmn.model.StartEvent;
import org.flowable.bpmn.model.UserTask;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.repository.Model;
import org.flowable.engine.repository.ModelQuery;
import org.flowable.engine.repository.ProcessDefinition;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class BpmModelServiceImplTest extends BaseMockitoUnitTest {

    private static final String MODEL_ID = "model-1";
    private static final String TENANT_ID = "tenant-1";
    private static final Long MANAGER_ID = 30L;

    @Mock
    private org.springframework.context.ApplicationEventPublisher applicationEventPublisher;

    @InjectMocks
    private BpmModelServiceImpl modelService;

    @Mock
    private RepositoryService repositoryService;
    @Mock
    private ModelQuery modelQuery;
    @Mock
    private Model model;
    @Mock
    private BpmProcessDefinitionService processDefinitionService;
    @Mock
    private BpmFormService bpmFormService;
    @Mock
    private BpmTaskCandidateInvoker taskCandidateInvoker;
    @Mock
    private HistoryService historyService;
    @Mock
    private RuntimeService runtimeService;
    @Mock
    private TaskService taskService;
    @Mock
    private BpmProcessInstanceCopyService processInstanceCopyService;

    @Test
    void deployModel_existingTenantModelWithoutBpmn_reportsBpmnMissing() {
        BpmModelMetaInfoVO metaInfo = validMetaInfo(Collections.singletonList(MANAGER_ID));
        when(repositoryService.createModelQuery()).thenReturn(modelQuery);
        when(modelQuery.modelId(MODEL_ID)).thenReturn(modelQuery);
        when(modelQuery.modelTenantId(TENANT_ID)).thenReturn(modelQuery);
        when(modelQuery.singleResult()).thenReturn(model);
        when(model.getId()).thenReturn(MODEL_ID);
        when(model.getMetaInfo()).thenReturn(JsonUtils.toJsonString(metaInfo));
        when(repositoryService.getModelEditorSource(MODEL_ID)).thenReturn(null);

        try (MockedStatic<FlowableUtils> flowableUtils = mockStatic(FlowableUtils.class)) {
            flowableUtils.when(FlowableUtils::getTenantId).thenReturn(TENANT_ID);

            ServiceException failure = assertThrows(ServiceException.class,
                    () -> modelService.deployModel(MANAGER_ID, MODEL_ID));

            assertEquals(1_009_002_009, failure.getCode());
            verifyNoInteractions(processDefinitionService, bpmFormService, taskCandidateInvoker);
        }
    }

    @Test
    void getModel_crossTenantModel_isNotVisible() {
        when(repositoryService.createModelQuery()).thenReturn(modelQuery);
        when(modelQuery.modelId(MODEL_ID)).thenReturn(modelQuery);
        when(modelQuery.modelTenantId(TENANT_ID)).thenReturn(modelQuery);
        when(modelQuery.singleResult()).thenReturn(null);

        try (MockedStatic<FlowableUtils> flowableUtils = mockStatic(FlowableUtils.class)) {
            flowableUtils.when(FlowableUtils::getTenantId).thenReturn(TENANT_ID);

            assertNull(modelService.getModel(MODEL_ID));
            verify(repositoryService, never()).getModel(MODEL_ID);
        }
    }

    @Test
    void deployModel_existingTenantModelWithoutManagerPermission_isRejected() {
        BpmModelMetaInfoVO metaInfo = validMetaInfo(Collections.singletonList(99L));
        when(repositoryService.createModelQuery()).thenReturn(modelQuery);
        when(modelQuery.modelId(MODEL_ID)).thenReturn(modelQuery);
        when(modelQuery.modelTenantId(TENANT_ID)).thenReturn(modelQuery);
        when(modelQuery.singleResult()).thenReturn(model);
        when(model.getMetaInfo()).thenReturn(JsonUtils.toJsonString(metaInfo));
        when(model.getName()).thenReturn("项目审批");

        try (MockedStatic<FlowableUtils> flowableUtils = mockStatic(FlowableUtils.class)) {
            flowableUtils.when(FlowableUtils::getTenantId).thenReturn(TENANT_ID);

            ServiceException failure = assertThrows(ServiceException.class,
                    () -> modelService.deployModel(MANAGER_ID, MODEL_ID));

            assertEquals(1_009_002_007, failure.getCode());
            verify(repositoryService, never()).getModelEditorSource(MODEL_ID);
            verifyNoInteractions(processDefinitionService, bpmFormService, taskCandidateInvoker);
        }
    }

    @Test
    void deployModel_bpmnWithoutStartEvent_isRejectedBeforeDeployment() {
        BpmModelMetaInfoVO metaInfo = validMetaInfo(Collections.singletonList(MANAGER_ID));
        givenModel(metaInfo);
        BpmnModel bpmnModel = bpmnModel(false, true);

        try (MockedStatic<FlowableUtils> flowableUtils = mockStatic(FlowableUtils.class);
             MockedStatic<BpmnModelUtils> bpmnModelUtils = mockStatic(BpmnModelUtils.class, CALLS_REAL_METHODS)) {
            flowableUtils.when(FlowableUtils::getTenantId).thenReturn(TENANT_ID);
            bpmnModelUtils.when(() -> BpmnModelUtils.getBpmnModel(any(byte[].class))).thenReturn(bpmnModel);

            ServiceException failure = assertThrows(ServiceException.class,
                    () -> modelService.deployModel(MANAGER_ID, MODEL_ID));

            assertEquals(1_009_002_005, failure.getCode());
            verifyNoDeploymentSideEffects();
            verifyNoInteractions(bpmFormService);
        }
    }

    @Test
    void deployModel_bpmnWithoutEndEvent_isRejectedBeforeDeployment() {
        BpmModelMetaInfoVO metaInfo = validMetaInfo(Collections.singletonList(MANAGER_ID));
        givenModel(metaInfo);
        BpmnModel bpmnModel = bpmnModel(true, false);

        try (MockedStatic<FlowableUtils> flowableUtils = mockStatic(FlowableUtils.class);
             MockedStatic<BpmnModelUtils> bpmnModelUtils = mockStatic(BpmnModelUtils.class, CALLS_REAL_METHODS)) {
            flowableUtils.when(FlowableUtils::getTenantId).thenReturn(TENANT_ID);
            bpmnModelUtils.when(() -> BpmnModelUtils.getBpmnModel(any(byte[].class))).thenReturn(bpmnModel);

            ServiceException failure = assertThrows(ServiceException.class,
                    () -> modelService.deployModel(MANAGER_ID, MODEL_ID));

            assertEquals(1_009_002_010, failure.getCode());
            verifyNoDeploymentSideEffects();
            verifyNoInteractions(bpmFormService);
        }
    }

    @Test
    void deployModel_userTaskWithoutName_isRejectedBeforeDeployment() {
        BpmModelMetaInfoVO metaInfo = validMetaInfo(Collections.singletonList(MANAGER_ID));
        givenModel(metaInfo);
        BpmnModel bpmnModel = bpmnModel(true, true);
        ((UserTask) bpmnModel.getMainProcess().getFlowElement("approve")).setName("   ");

        try (MockedStatic<FlowableUtils> flowableUtils = mockStatic(FlowableUtils.class);
             MockedStatic<BpmnModelUtils> bpmnModelUtils = mockStatic(BpmnModelUtils.class, CALLS_REAL_METHODS)) {
            flowableUtils.when(FlowableUtils::getTenantId).thenReturn(TENANT_ID);
            bpmnModelUtils.when(() -> BpmnModelUtils.getBpmnModel(any(byte[].class))).thenReturn(bpmnModel);

            ServiceException failure = assertThrows(ServiceException.class,
                    () -> modelService.deployModel(MANAGER_ID, MODEL_ID));

            assertEquals(1_009_002_006, failure.getCode());
            verifyNoDeploymentSideEffects();
            verifyNoInteractions(bpmFormService);
        }
    }

    @Test
    void deployModel_missingFormConfiguration_isRejectedBeforeDeployment() {
        BpmModelMetaInfoVO metaInfo = validMetaInfo(Collections.singletonList(MANAGER_ID));
        metaInfo.setFormType(null);
        givenModel(metaInfo);
        BpmnModel bpmnModel = bpmnModel(true, true);

        try (MockedStatic<FlowableUtils> flowableUtils = mockStatic(FlowableUtils.class);
             MockedStatic<BpmnModelUtils> bpmnModelUtils = mockStatic(BpmnModelUtils.class, CALLS_REAL_METHODS)) {
            flowableUtils.when(FlowableUtils::getTenantId).thenReturn(TENANT_ID);
            bpmnModelUtils.when(() -> BpmnModelUtils.getBpmnModel(any(byte[].class))).thenReturn(bpmnModel);

            ServiceException failure = assertThrows(ServiceException.class,
                    () -> modelService.deployModel(MANAGER_ID, MODEL_ID));

            assertEquals(1_009_002_003, failure.getCode());
            verifyNoDeploymentSideEffects();
            verifyNoInteractions(bpmFormService);
        }
    }

    @Test
    void deployModel_unsavedNormalForm_isRejectedBeforeDeployment() {
        BpmModelMetaInfoVO metaInfo = validMetaInfo(Collections.singletonList(MANAGER_ID));
        givenModel(metaInfo);
        BpmnModel bpmnModel = bpmnModel(true, true);
        when(bpmFormService.getForm(100L)).thenReturn(null);

        try (MockedStatic<FlowableUtils> flowableUtils = mockStatic(FlowableUtils.class);
             MockedStatic<BpmnModelUtils> bpmnModelUtils = mockStatic(BpmnModelUtils.class, CALLS_REAL_METHODS)) {
            flowableUtils.when(FlowableUtils::getTenantId).thenReturn(TENANT_ID);
            bpmnModelUtils.when(() -> BpmnModelUtils.getBpmnModel(any(byte[].class))).thenReturn(bpmnModel);

            ServiceException failure = assertThrows(ServiceException.class,
                    () -> modelService.deployModel(MANAGER_ID, MODEL_ID));

            assertEquals(1_009_010_000, failure.getCode());
            verifyNoDeploymentSideEffects();
            verify(bpmFormService).getForm(100L);
        }
    }

    @Test
    void deployModel_completeBpmnAndSavedForm_delegatesDeployment() {
        BpmModelMetaInfoVO metaInfo = validMetaInfo(Collections.singletonList(MANAGER_ID));
        metaInfo.setStartUserIds(Collections.emptyList());
        givenModel(metaInfo);
        BpmnModel bpmnModel = bpmnModel(true, true);
        BpmFormDO form = new BpmFormDO();
        ProcessDefinition definition = mock(ProcessDefinition.class);
        when(bpmFormService.getForm(100L)).thenReturn(form);
        when(processDefinitionService.createProcessDefinition(eq(model), eq(metaInfo), any(byte[].class), isNull(),
                same(form))).thenReturn("definition-1");
        when(processDefinitionService.getProcessDefinition("definition-1")).thenReturn(definition);
        when(definition.getDeploymentId()).thenReturn("deployment-1");

        try (MockedStatic<FlowableUtils> flowableUtils = mockStatic(FlowableUtils.class);
             MockedStatic<BpmnModelUtils> bpmnModelUtils = mockStatic(BpmnModelUtils.class, CALLS_REAL_METHODS)) {
            flowableUtils.when(FlowableUtils::getTenantId).thenReturn(TENANT_ID);
            bpmnModelUtils.when(() -> BpmnModelUtils.getBpmnModel(any(byte[].class))).thenReturn(bpmnModel);

            modelService.deployModel(MANAGER_ID, MODEL_ID);

            verify(taskCandidateInvoker).validateBpmnConfig(any(byte[].class));
            verify(processDefinitionService).createProcessDefinition(eq(model), eq(metaInfo), any(byte[].class),
                    isNull(), same(form));
            verify(model).setDeploymentId("deployment-1");
            verify(repositoryService).saveModel(model);
        }
    }

    private void givenModel(BpmModelMetaInfoVO metaInfo) {
        when(repositoryService.createModelQuery()).thenReturn(modelQuery);
        when(modelQuery.modelId(MODEL_ID)).thenReturn(modelQuery);
        when(modelQuery.modelTenantId(TENANT_ID)).thenReturn(modelQuery);
        when(modelQuery.singleResult()).thenReturn(model);
        when(model.getId()).thenReturn(MODEL_ID);
        when(model.getMetaInfo()).thenReturn(JsonUtils.toJsonString(metaInfo));
        when(repositoryService.getModelEditorSource(MODEL_ID)).thenReturn(new byte[]{1});
    }

    private BpmnModel bpmnModel(boolean hasStartEvent, boolean hasEndEvent) {
        BpmnModel bpmnModel = new BpmnModel();
        org.flowable.bpmn.model.Process process = new org.flowable.bpmn.model.Process();
        StartEvent startEvent = new StartEvent();
        startEvent.setId("start");
        UserTask userTask = new UserTask();
        userTask.setId("approve");
        userTask.setName("审批");
        EndEvent endEvent = new EndEvent();
        endEvent.setId("end");
        if (hasStartEvent) {
            process.addFlowElement(startEvent);
            SequenceFlow startToTask = new SequenceFlow(startEvent.getId(), userTask.getId());
            startToTask.setId("start-to-approve");
            process.addFlowElement(startToTask);
        }
        process.addFlowElement(userTask);
        if (hasEndEvent) {
            process.addFlowElement(endEvent);
            SequenceFlow taskToEnd = new SequenceFlow(userTask.getId(), endEvent.getId());
            taskToEnd.setId("approve-to-end");
            process.addFlowElement(taskToEnd);
        }
        bpmnModel.addProcess(process);
        return bpmnModel;
    }

    private void verifyNoDeploymentSideEffects() {
        verifyNoInteractions(processDefinitionService, taskCandidateInvoker);
        verify(repositoryService, never()).saveModel(model);
    }

    private BpmModelMetaInfoVO validMetaInfo(java.util.List<Long> managerUserIds) {
        BpmModelMetaInfoVO metaInfo = new BpmModelMetaInfoVO();
        metaInfo.setType(10);
        metaInfo.setFormType(10);
        metaInfo.setFormId(100L);
        metaInfo.setVisible(true);
        metaInfo.setManagerUserIds(managerUserIds);
        metaInfo.setSort(1L);
        return metaInfo;
    }

}
