package cn.iocoder.yudao.module.project.controller.admin.mobile;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractBindReqVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractRespVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractTransferReqVO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileContractUnbindReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.contract.ProjectContractDO;
import cn.iocoder.yudao.module.project.service.contract.ProjectContractBindingService;
import cn.iocoder.yudao.module.project.service.contract.ProjectContractService;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.security.access.prepost.PreAuthorize;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectMobileContractControllerTest extends BaseMockitoUnitTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @InjectMocks
    private ProjectMobileContractController controller;

    @Mock
    private ProjectContractService contractService;
    @Mock
    private ProjectContractBindingService bindingService;
    @Mock
    private ProjectResponseNameAssembler projectNameAssembler;

    @Test
    void testCreateAndUpdateDelegateOnlyMetadata() {
        ProjectContractSaveReqVO reqVO = new ProjectContractSaveReqVO();
        reqVO.setContractNo("HT-2026-001");
        reqVO.setAttachmentUrls(Collections.singletonList("contract.pdf"));
        when(contractService.createContract(eq(reqVO))).thenReturn(31L);

        assertEquals(31L, controller.createContract(reqVO).getData());
        assertTrue(controller.updateContract(31L, reqVO).getData());
        verify(contractService).updateContract(eq(31L), eq(reqVO));
    }

    @Test
    void testVoidContractUsesLoginUser() {
        CommonResult<Boolean> result;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            result = controller.voidContract(31L);
        }

        assertTrue(result.getData());
        verify(contractService).voidContract(eq(31L), eq(30L));
    }

    @Test
    void testGetAndPageIncludeVisibleOrderAssociationsAndEffectiveAmount() {
        ProjectContractDO contract = ProjectContractDO.builder()
                .id(31L).contractNo("HT-2026-001").status("active").build();
        ProjectContractPageReqVO pageReqVO = new ProjectContractPageReqVO();
        when(contractService.validateContract(eq(31L))).thenReturn(contract);
        when(contractService.getContractPage(eq(pageReqVO)))
                .thenReturn(new PageResult<>(Collections.singletonList(contract), 1L));
        when(bindingService.getProjectIdsByContractIds(eq(Collections.singletonList(31L))))
                .thenReturn(Collections.singletonMap(31L, Arrays.asList(10L, 11L)));
        BigDecimal effectiveAmount = new BigDecimal("1978.45776106");
        when(bindingService.getProjectAmountsByContractIds(Collections.singletonList(31L)))
                .thenReturn(Collections.singletonMap(31L, effectiveAmount));

        CommonResult<ProjectContractRespVO> detail = controller.getContract(31L);
        CommonResult<PageResult<ProjectContractRespVO>> page = controller.getContractPage(pageReqVO);

        assertEquals(Arrays.asList(10L, 11L), detail.getData().getProjectIds());
        assertEquals(Arrays.asList(10L, 11L), page.getData().getList().get(0).getProjectIds());
        assertEquals(effectiveAmount, detail.getData().getContractAmount());
        assertEquals(effectiveAmount, page.getData().getList().get(0).getContractAmount());
    }

    @Test
    void testGetAndPageReturnZeroAmountWithoutVisibleOrders() {
        ProjectContractDO contract = ProjectContractDO.builder()
                .id(31L).contractNo("HT-2026-001").status("active").build();
        ProjectContractPageReqVO pageReqVO = new ProjectContractPageReqVO();
        when(contractService.validateContract(31L)).thenReturn(contract);
        when(contractService.getContractPage(pageReqVO))
                .thenReturn(new PageResult<>(Collections.singletonList(contract), 1L));

        assertEquals(BigDecimal.ZERO, controller.getContract(31L).getData().getContractAmount());
        assertEquals(BigDecimal.ZERO, controller.getContractPage(pageReqVO).getData().getList().get(0).getContractAmount());
    }

    @Test
    void testAssociationCommandsDeriveOperatorFromLoginUserAndUnbindBody() {
        ProjectContractBindReqVO bindReqVO = new ProjectContractBindReqVO();
        bindReqVO.setContractId(31L);
        bindReqVO.setProjectId(10L);
        ProjectMobileContractUnbindReqVO unbindReqVO = new ProjectMobileContractUnbindReqVO();
        unbindReqVO.setProjectId(10L);
        unbindReqVO.setReason("订单独立执行");
        ProjectContractTransferReqVO transferReqVO = new ProjectContractTransferReqVO();
        transferReqVO.setProjectId(10L);
        transferReqVO.setTargetContractId(32L);
        transferReqVO.setReason("合同调整");

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            controller.bindContract(bindReqVO);
            controller.unbindContract(unbindReqVO);
            controller.transferContract(transferReqVO);
        }

        verify(bindingService).bind(eq(31L), eq(10L), eq(30L));
        verify(bindingService).unbind(eq(10L), eq("订单独立执行"), eq(30L));
        verify(bindingService).transfer(eq(10L), eq(32L), eq("合同调整"), eq(30L));
    }

    @Test
    void testEndpointsUseSameContractPermissionsAsPcController() throws Exception {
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
            Method method = Arrays.stream(ProjectMobileContractController.class.getDeclaredMethods())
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

    @Test
    void testUnbindRequestRequiresReasonAndDefersLengthValidation() {
        ProjectMobileContractUnbindReqVO reqVO = new ProjectMobileContractUnbindReqVO();
        reqVO.setProjectId(10L);
        reqVO.setReason(" ");
        assertReasonViolation(reqVO, true);

        for (int count : new int[]{500, 501}) {
            reqVO.setReason(emojiReason(count));
            assertReasonViolation(reqVO, false);
        }
    }

    private void assertReasonViolation(ProjectMobileContractUnbindReqVO reqVO, boolean expected) {
        Set<ConstraintViolation<ProjectMobileContractUnbindReqVO>> violations = VALIDATOR.validate(reqVO);
        boolean actual = violations.stream()
                .anyMatch(item -> item.getPropertyPath().toString().equals("reason"));
        assertEquals(expected, actual);
    }

    private String emojiReason(int count) {
        return String.join("", Collections.nCopies(count, "\uD83D\uDE00"));
    }

}
