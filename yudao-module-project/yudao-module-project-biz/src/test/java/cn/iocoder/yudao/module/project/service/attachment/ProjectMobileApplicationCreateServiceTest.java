package cn.iocoder.yudao.module.project.service.attachment;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileApplicationAttachmentReqVO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileApplicationWithAttachmentsReqVO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileCostApplyCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileMaterialRequisitionCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplySaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionPolicy;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostApplyService;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectMobileApplicationCreateServiceTest extends BaseMockitoUnitTest {
    private static final long USER = 30L;
    private static final long DEPT = 40L;
    private static final long BIZ = 100L;
    private static final String COST = "project_cost_apply";

    @InjectMocks private ProjectMobileApplicationCreateService service;
    @Mock private PermissionCommonApi permissionApi;
    @Mock private ProjectCostApplyMapper costMapper;
    @Mock private ProjectMaterialRequisitionMapper materialMapper;
    @Mock private ProjectCostApplyService costService;
    @Mock private ProjectMaterialRequisitionService materialService;
    @Mock private ProjectMobileApplicationAttachmentService attachmentService;
    @Mock private ProjectOperationLogService operationLogService;
    @Mock private ProjectOperationLogMapper operationLogMapper;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "actionPolicy", new ProjectApplicationActionPolicy());
    }

    @Test
    void createCostUsesCreatePermissionAndRecordsReceiptAfterAttachment() {
        ProjectMobileApplicationWithAttachmentsReqVO.Cost request = cost();
        allowCost();
        when(costService.createMyCostApply(eq(USER), eq(DEPT), any())).thenReturn(BIZ);

        assertEquals(BIZ, service.createCost(request, USER, DEPT));
        ArgumentCaptor<ProjectCostApplySaveReqVO> saved = ArgumentCaptor.forClass(ProjectCostApplySaveReqVO.class);
        verify(costService).createMyCostApply(eq(USER), eq(DEPT), saved.capture());
        assertEquals(USER, saved.getValue().getApplicantUserId());
        assertEquals(DEPT, saved.getValue().getApplicantDeptId());
        ArgumentCaptor<ProjectMobileApplicationAttachmentReqVO> file =
                ArgumentCaptor.forClass(ProjectMobileApplicationAttachmentReqVO.class);
        verify(attachmentService).createForValidatedDraft(file.capture(), eq(USER));
        assertEquals(COST, file.getValue().getObjectCode());
        assertEquals(BIZ, file.getValue().getBizId());
        assertEquals("a.txt", file.getValue().getFileName());
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> log =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(operationLogService).createOperationLog(log.capture());
        assertEquals("request-1", log.getValue().getAfterSnapshot().get("requestId"));
        assertEquals(JsonUtils.toJsonString(request), log.getValue().getAfterSnapshot().get("payload"));
        InOrder order = inOrder(costService, attachmentService, operationLogService);
        order.verify(costService).createMyCostApply(eq(USER), eq(DEPT), any());
        order.verify(attachmentService).createForValidatedDraft(any(), eq(USER));
        order.verify(operationLogService).createOperationLog(any());
    }

    @Test
    void createMaterialAssociatesTheNewApplication() {
        ProjectMobileApplicationWithAttachmentsReqVO.Material request = material();
        when(permissionApi.hasAnyPermissions(USER, "project:material-requisition:create")).thenReturn(true);
        when(materialService.createMyMaterialRequisition(eq(USER), eq(DEPT), any())).thenReturn(BIZ);
        assertEquals(BIZ, service.createMaterial(request, USER, DEPT));
        ArgumentCaptor<ProjectMaterialRequisitionSaveReqVO> saved =
                ArgumentCaptor.forClass(ProjectMaterialRequisitionSaveReqVO.class);
        verify(materialService).createMyMaterialRequisition(eq(USER), eq(DEPT), saved.capture());
        assertEquals(USER, saved.getValue().getApplicantUserId());
        assertEquals(DEPT, saved.getValue().getApplicantDeptId());
        ArgumentCaptor<ProjectMobileApplicationAttachmentReqVO> file =
                ArgumentCaptor.forClass(ProjectMobileApplicationAttachmentReqVO.class);
        verify(attachmentService).createForValidatedDraft(file.capture(), eq(USER));
        assertEquals("project_material_requisition", file.getValue().getObjectCode());
        assertEquals(BIZ, file.getValue().getBizId());
        verify(operationLogService).createOperationLog(any());
    }

    @Test
    void matchingRetryReturnsExistingIdWithoutCreatingOrReattaching() {
        ProjectMobileApplicationWithAttachmentsReqVO.Cost request = cost();
        allowCost();
        existing("30", request, "request-1", JsonUtils.toJsonString(request));
        assertEquals(BIZ, service.createCost(request, USER, DEPT));
        verifyNoInteractions(costService, attachmentService, operationLogService);
    }

    @Test
    void mismatchedRequestOrPayloadCannotRecoverExistingApplication() {
        ProjectMobileApplicationWithAttachmentsReqVO.Cost request = cost();
        allowCost();
        existing("30", request, "another-request", JsonUtils.toJsonString(request));
        assertThrows(ServiceException.class, () -> service.createCost(request, USER, DEPT));
        existing("30", request, "request-1", "different-payload");
        assertThrows(ServiceException.class, () -> service.createCost(request, USER, DEPT));
        verifyNoInteractions(costService, attachmentService, operationLogService);
    }

    @Test
    void anotherApplicantsNumberCannotBeRecovered() {
        ProjectMobileApplicationWithAttachmentsReqVO.Cost request = cost();
        allowCost();
        ProjectCostApplyDO existing = ProjectCostApplyDO.builder().id(BIZ).build();
        existing.setCreator("31");
        when(costMapper.selectByApplyNo("C-1")).thenReturn(existing);
        assertThrows(ServiceException.class, () -> service.createCost(request, USER, DEPT));
        verifyNoInteractions(operationLogMapper, costService, attachmentService, operationLogService);
    }

    @Test
    void attachmentFailurePropagatesWithoutReceipt() {
        ProjectMobileApplicationWithAttachmentsReqVO.Cost request = cost();
        allowCost();
        when(costService.createMyCostApply(eq(USER), eq(DEPT), any())).thenReturn(BIZ);
        RuntimeException failure = new IllegalStateException("附件关联失败");
        when(attachmentService.createForValidatedDraft(any(), eq(USER))).thenThrow(failure);
        assertSame(failure, assertThrows(RuntimeException.class, () -> service.createCost(request, USER, DEPT)));
        verifyNoInteractions(operationLogService);
    }

    @Test
    void noCreatePermissionStopsBeforeAnyBusinessReadOrWrite() {
        assertThrows(ServiceException.class, () -> service.createCost(cost(), USER, DEPT));
        verifyNoInteractions(costMapper, costService, attachmentService, operationLogService);
    }

    private void allowCost() {
        when(permissionApi.hasAnyPermissions(USER, "project:cost-apply:create")).thenReturn(true);
    }

    private void existing(String creator, ProjectMobileApplicationWithAttachmentsReqVO.Cost request,
            String requestId, String payload) {
        ProjectCostApplyDO value = ProjectCostApplyDO.builder().id(BIZ).build();
        value.setCreator(creator);
        when(costMapper.selectByApplyNo(request.getApplication().getApplyNo())).thenReturn(value);
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("requestId", requestId);
        snapshot.put("payload", payload);
        ProjectOperationLogDO log = ProjectOperationLogDO.builder().actionType("mobile_create_with_attachments")
                .operatorUserId(USER).afterSnapshot(snapshot).build();
        when(operationLogMapper.selectListByObjectCodeAndBizId(COST, BIZ)).thenReturn(Collections.singletonList(log));
    }

    private ProjectMobileApplicationWithAttachmentsReqVO.Cost cost() {
        ProjectMobileCostApplyCreateReqVO application = new ProjectMobileCostApplyCreateReqVO();
        application.setApplyNo("C-1");
        ProjectMobileApplicationWithAttachmentsReqVO.Cost request = new ProjectMobileApplicationWithAttachmentsReqVO.Cost();
        request.setRequestId("request-1");
        request.setApplication(application);
        request.setAttachments(Collections.singletonList(file()));
        return request;
    }

    private ProjectMobileApplicationWithAttachmentsReqVO.Material material() {
        ProjectMobileMaterialRequisitionCreateReqVO application = new ProjectMobileMaterialRequisitionCreateReqVO();
        application.setRequisitionNo("M-1");
        ProjectMobileApplicationWithAttachmentsReqVO.Material request = new ProjectMobileApplicationWithAttachmentsReqVO.Material();
        request.setRequestId("request-1");
        request.setApplication(application);
        request.setAttachments(Collections.singletonList(file()));
        return request;
    }

    private ProjectMobileApplicationWithAttachmentsReqVO.Attachment file() {
        ProjectMobileApplicationWithAttachmentsReqVO.Attachment file = new ProjectMobileApplicationWithAttachmentsReqVO.Attachment();
        file.setFileName("a.txt");
        file.setFileUrl("https://files.example.com/a.txt");
        return file;
    }
}
