package cn.iocoder.yudao.module.project.controller.admin.contract;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractBindReqVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractRespVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractTransferReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.contract.ProjectContractDO;
import cn.iocoder.yudao.module.project.enums.ProjectContractStatusEnum;
import cn.iocoder.yudao.module.project.service.contract.ProjectContractBindingService;
import cn.iocoder.yudao.module.project.service.contract.ProjectContractService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.security.access.prepost.PreAuthorize;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import javax.validation.constraints.Size;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectContractControllerTest extends BaseMockitoUnitTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @InjectMocks
    private ProjectContractController projectContractController;

    @Mock
    private ProjectContractService projectContractService;
    @Mock
    private ProjectContractBindingService projectContractBindingService;

    @Test
    void testCreateAndUpdateContract() {
        ProjectContractSaveReqVO reqVO = saveReqVO();
        when(projectContractService.createContract(eq(reqVO))).thenReturn(10L);

        CommonResult<Long> createResult = projectContractController.createContract(reqVO);
        CommonResult<Boolean> updateResult = projectContractController.updateContract(10L, reqVO);

        assertTrue(createResult.isSuccess());
        assertEquals(10L, createResult.getData());
        assertTrue(updateResult.isSuccess());
        verify(projectContractService).updateContract(eq(10L), eq(reqVO));
    }

    @Test
    void testGetContractIncludesVisibleOrderAssociations() {
        ProjectContractDO contract = contract(10L);
        when(projectContractService.validateContract(eq(10L))).thenReturn(contract);
        when(projectContractBindingService.getProjectIdsByContractIds(eq(Collections.singletonList(10L))))
                .thenReturn(Collections.singletonMap(10L, Arrays.asList(100L, 101L)));

        CommonResult<ProjectContractRespVO> result = projectContractController.getContract(10L);

        assertTrue(result.isSuccess());
        assertEquals("HT-2026-001", result.getData().getContractNo());
        assertEquals(Arrays.asList("/files/a.pdf"), result.getData().getAttachmentUrls());
        assertEquals(Arrays.asList(100L, 101L), result.getData().getProjectIds());
    }

    @Test
    void testGetContractPageIncludesVisibleOrderAssociations() {
        ProjectContractPageReqVO reqVO = new ProjectContractPageReqVO();
        PageResult<ProjectContractDO> page = new PageResult<>(Collections.singletonList(contract(10L)), 1L);
        when(projectContractService.getContractPage(eq(reqVO))).thenReturn(page);
        when(projectContractBindingService.getProjectIdsByContractIds(eq(Collections.singletonList(10L))))
                .thenReturn(Collections.singletonMap(10L, Arrays.asList(100L, 101L)));

        CommonResult<PageResult<ProjectContractRespVO>> result = projectContractController.getContractPage(reqVO);

        assertEquals(1L, result.getData().getTotal());
        assertEquals(Arrays.asList(100L, 101L), result.getData().getList().get(0).getProjectIds());
    }

    @Test
    void testVoidContractUsesLoginUser() {
        CommonResult<Boolean> result;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            result = projectContractController.voidContract(10L);
        }

        assertTrue(result.isSuccess());
        verify(projectContractService).voidContract(eq(10L), eq(30L));
    }

    @Test
    void testBindingCommandsUseLoginUser() {
        ProjectContractBindReqVO bindReqVO = new ProjectContractBindReqVO();
        bindReqVO.setContractId(10L);
        bindReqVO.setProjectId(100L);
        ProjectContractTransferReqVO transferReqVO = new ProjectContractTransferReqVO();
        transferReqVO.setProjectId(100L);
        transferReqVO.setTargetContractId(20L);
        transferReqVO.setReason("合同主体调整");

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            projectContractController.bindContract(bindReqVO);
            projectContractController.unbindContract(100L, "客户要求拆分");
            projectContractController.transferContract(transferReqVO);
        }

        verify(projectContractBindingService).bind(eq(10L), eq(100L), eq(30L));
        verify(projectContractBindingService).unbind(eq(100L), eq("客户要求拆分"), eq(30L));
        verify(projectContractBindingService).transfer(eq(100L), eq(20L), eq("合同主体调整"), eq(30L));
    }

    @Test
    void testSaveRequestRequiresManualNumberButNotAttachment() {
        ProjectContractSaveReqVO blank = saveReqVO();
        blank.setContractNo("   ");
        assertViolation(blank, "contractNo", true);

        ProjectContractSaveReqVO tooLong = saveReqVO();
        tooLong.setContractNo(String.join("", Collections.nCopies(65, "A")));
        assertViolation(tooLong, "contractNo", true);

        ProjectContractSaveReqVO withoutAttachment = saveReqVO();
        withoutAttachment.setAttachmentUrls(null);
        assertViolation(withoutAttachment, "attachmentUrls", false);
    }

    @Test
    void testSaveRemarkDefersUnicodeLengthValidationToContractService() throws Exception {
        Field remarkField = ProjectContractSaveReqVO.class.getDeclaredField("remark");
        assertNull(remarkField.getAnnotation(Size.class));

        ProjectContractSaveReqVO reqVO = saveReqVO();
        for (int count : new int[]{500, 501}) {
            reqVO.setRemark(emojiReason(count));
            assertViolation(reqVO, "remark", false);
        }
    }

    @Test
    void testTransferRequestRequiresReasonAndDefersLengthValidation() {
        ProjectContractTransferReqVO reqVO = new ProjectContractTransferReqVO();
        reqVO.setProjectId(100L);
        reqVO.setTargetContractId(20L);
        reqVO.setReason(" ");

        assertViolation(reqVO, "reason", true);
        for (int count : new int[]{500, 501}) {
            reqVO.setReason(emojiReason(count));
            assertViolation(reqVO, "reason", false);
        }
    }

    @Test
    void testUnbindRequiresReasonAndDefersLengthValidation() throws Exception {
        Method method = ProjectContractController.class.getDeclaredMethod(
                "unbindContract", Long.class, String.class);

        Set<ConstraintViolation<ProjectContractController>> blankViolations = VALIDATOR.forExecutables()
                .validateParameters(projectContractController, method, new Object[]{100L, " "});
        assertFalse(blankViolations.isEmpty());

        for (int count : new int[]{500, 501}) {
            Set<ConstraintViolation<ProjectContractController>> violations = VALIDATOR.forExecutables()
                    .validateParameters(projectContractController, method, new Object[]{100L, emojiReason(count)});
            assertTrue(violations.isEmpty(), "reason length must be validated by the binding service: " + count);
        }
    }

    @Test
    void testContractApiModelsContainNoFinancialFieldsAndSaveHasOnlyConfirmedFields() {
        List<String> forbidden = Arrays.asList("contractAmount", "totalCostAmount", "receivedAmount",
                "profitAmount", "profitRate");
        for (Class<?> type : Arrays.asList(ProjectContractSaveReqVO.class, ProjectContractRespVO.class,
                ProjectContractPageReqVO.class)) {
            for (Field field : type.getDeclaredFields()) {
                assertFalse(forbidden.contains(field.getName()), type.getSimpleName() + "." + field.getName());
            }
        }
        Set<String> saveFields = Arrays.stream(ProjectContractSaveReqVO.class.getDeclaredFields())
                .map(Field::getName).collect(Collectors.toSet());
        assertEquals(new java.util.HashSet<>(Arrays.asList("contractNo", "attachmentUrls", "remark", "customData")),
                saveFields);
    }

    @Test
    void testEndpointsUseDedicatedContractPermissions() throws Exception {
        Map<String, String> expected = new LinkedHashMap<>();
        expected.put("createContract", "@ss.hasPermission('project:contract:create')");
        expected.put("updateContract", "@ss.hasPermission('project:contract:update')");
        expected.put("voidContract", "@ss.hasPermission('project:contract:void')");
        expected.put("getContract", null);
        expected.put("getContractPage", null);
        expected.put("bindContract", "@ss.hasPermission('project:contract:bind')");
        expected.put("unbindContract", "@ss.hasPermission('project:contract:unbind')");
        expected.put("transferContract", "@ss.hasPermission('project:contract:transfer')");

        for (Map.Entry<String, String> entry : expected.entrySet()) {
            Method method = Arrays.stream(ProjectContractController.class.getDeclaredMethods())
                    .filter(candidate -> candidate.getName().equals(entry.getKey()))
                    .findFirst().orElseThrow(() -> new AssertionError("Missing endpoint " + entry.getKey()));
            PreAuthorize annotation = method.getAnnotation(PreAuthorize.class);
            if (entry.getValue() == null) {
                assertNull(annotation, entry.getKey());
            } else {
                assertEquals(entry.getValue(), annotation == null ? null : annotation.value(), entry.getKey());
            }
        }
    }

    private void assertViolation(Object bean, String fieldName, boolean expected) {
        Set<? extends ConstraintViolation<?>> violations = VALIDATOR.validate(bean);
        boolean actual = violations.stream()
                .anyMatch(item -> item.getPropertyPath().toString().equals(fieldName));
        assertEquals(expected, actual);
    }

    private ProjectContractSaveReqVO saveReqVO() {
        ProjectContractSaveReqVO reqVO = new ProjectContractSaveReqVO();
        reqVO.setContractNo("HT-2026-001");
        reqVO.setAttachmentUrls(Collections.singletonList("/files/a.pdf"));
        reqVO.setRemark("框架采购合同");
        reqVO.setCustomData(Collections.<String, Object>singletonMap("region", "north"));
        return reqVO;
    }

    private ProjectContractDO contract(Long id) {
        ProjectContractDO contract = ProjectContractDO.builder().id(id).contractNo("HT-2026-001")
                .attachmentUrls(Collections.singletonList("/files/a.pdf"))
                .status(ProjectContractStatusEnum.ACTIVE.getStatus())
                .customData(Collections.<String, Object>singletonMap("region", "north"))
                .remark("框架采购合同").build();
        contract.setCreateTime(LocalDateTime.of(2026, 7, 14, 2, 0));
        contract.setUpdateTime(LocalDateTime.of(2026, 7, 14, 2, 0));
        return contract;
    }

    private String emojiReason(int count) {
        return String.join("", Collections.nCopies(count, "\uD83D\uDE00"));
    }

}
