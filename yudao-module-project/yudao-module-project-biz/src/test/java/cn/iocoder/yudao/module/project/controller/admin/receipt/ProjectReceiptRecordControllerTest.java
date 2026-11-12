package cn.iocoder.yudao.module.project.controller.admin.receipt;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.receipt.vo.ProjectReceiptRecordPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.receipt.vo.ProjectReceiptRecordRespVO;
import cn.iocoder.yudao.module.project.controller.admin.receipt.vo.ProjectReceiptRecordSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.receipt.ProjectReceiptRecordDO;
import cn.iocoder.yudao.module.project.service.receipt.ProjectReceiptRecordService;
import cn.iocoder.yudao.module.project.service.receipt.ProjectReceiptResponseAssembler;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectReceiptRecordControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectReceiptRecordController projectReceiptRecordController;

    @Mock
    private ProjectReceiptRecordService projectReceiptRecordService;
    @Mock
    private ProjectBaseMapper projectBaseMapper;

    @BeforeEach
    void setUpResponseAssembler() {
        ProjectReceiptResponseAssembler assembler = new ProjectReceiptResponseAssembler();
        ReflectionTestUtils.setField(assembler, "projectBaseMapper", projectBaseMapper);
        ReflectionTestUtils.setField(projectReceiptRecordController, "projectNameAssembler", assembler);
    }

    @Test
    void testCreateReceiptRecord() {
        ProjectReceiptRecordSaveReqVO createReqVO = saveReqVO();
        when(projectReceiptRecordService.createReceiptRecord(eq(createReqVO))).thenReturn(100L);

        CommonResult<Long> result = projectReceiptRecordController.createReceiptRecord(createReqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
    }

    @Test
    void testUpdateReceiptRecord() {
        ProjectReceiptRecordSaveReqVO updateReqVO = saveReqVO();
        updateReqVO.setId(100L);

        CommonResult<Boolean> result = projectReceiptRecordController.updateReceiptRecord(updateReqVO);

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectReceiptRecordService).updateReceiptRecord(eq(updateReqVO));
    }

    @Test
    void testDeleteReceiptRecord_usesLoginUserAndReason() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectReceiptRecordController.deleteReceiptRecord(100L, "  duplicate  ");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectReceiptRecordService).deleteReceiptRecord(eq(100L), eq(30L), eq("  duplicate  "));
        }
    }

    @Test
    void testGetReceiptRecord_usesValidatePath() {
        ProjectReceiptRecordDO receiptRecord = receiptRecordDO(100L);
        when(projectReceiptRecordService.validateReceiptRecord(eq(100L))).thenReturn(receiptRecord);
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L))).thenReturn(
                Collections.singletonList(ProjectBaseDO.builder().id(10L).projectCode("XM-001").projectName("维修项目").build()));

        CommonResult<ProjectReceiptRecordRespVO> result =
                projectReceiptRecordController.getReceiptRecord(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("SK-001", result.getData().getReceiptNo());
        assertEquals("XM-001", result.getData().getProjectCode());
        assertEquals(new BigDecimal("20000.00"), result.getData().getReceiptAmount());
        assertEquals("draft", result.getData().getApprovalStatus());
        assertEquals("process-1", result.getData().getProcessInstanceId());
        verify(projectReceiptRecordService).validateReceiptRecord(eq(100L));
    }

    @Test
    void testGetReceiptRecordPage() {
        ProjectReceiptRecordPageReqVO pageReqVO = new ProjectReceiptRecordPageReqVO();
        PageResult<ProjectReceiptRecordDO> pageResult = new PageResult<>(
                Collections.singletonList(receiptRecordDO(100L)), 1L);
        when(projectReceiptRecordService.getReceiptRecordPage(eq(pageReqVO))).thenReturn(pageResult);

        CommonResult<PageResult<ProjectReceiptRecordRespVO>> result =
                projectReceiptRecordController.getReceiptRecordPage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals(100L, result.getData().getList().get(0).getId());
        assertEquals("SK-001", result.getData().getList().get(0).getReceiptNo());
        verify(projectReceiptRecordService).getReceiptRecordPage(eq(pageReqVO));
    }

    @Test
    void testSaveVODoesNotExposeApprovalFields() {
        boolean exposesApprovalFields = Arrays.stream(ProjectReceiptRecordSaveReqVO.class.getDeclaredFields())
                .anyMatch(field -> "approvalStatus".equals(field.getName())
                        || "processInstanceId".equals(field.getName()));

        assertFalse(exposesApprovalFields);
    }

    private ProjectReceiptRecordSaveReqVO saveReqVO() {
        ProjectReceiptRecordSaveReqVO reqVO = new ProjectReceiptRecordSaveReqVO();
        reqVO.setReceiptNo("SK-001");
        reqVO.setProjectId(10L);
        reqVO.setReceiptAmount(new BigDecimal("20000.00"));
        reqVO.setReceiptDate(LocalDate.of(2026, 7, 1));
        reqVO.setPayerName("Customer A");
        reqVO.setRemark("First receipt");
        return reqVO;
    }

    private ProjectReceiptRecordDO receiptRecordDO(Long id) {
        return ProjectReceiptRecordDO.builder()
                .id(id)
                .receiptNo("SK-001")
                .projectId(10L)
                .receiptAmount(new BigDecimal("20000.00"))
                .receiptDate(LocalDate.of(2026, 7, 1))
                .payerName("Customer A")
                .processInstanceId("process-1")
                .approvalStatus("draft")
                .remark("First receipt")
                .build();
    }

}
