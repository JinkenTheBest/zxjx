package cn.iocoder.yudao.module.project.controller.admin.mobile;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileMaterialRequisitionCreateReqVO;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/** 仅验证移动入口的真实转换与参数传递，不替代保存、权限或库存过账测试。 */
class ProjectMaterialRequisitionMobileWarehouseTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectMobileApplyController controller;
    @Mock
    private ProjectMaterialRequisitionService requisitionService;

    @ParameterizedTest
    @ValueSource(strings = {"PROJECT", "COMPANY"})
    void createPreservesEachWarehouseAndUsesLoginIdentity(String owner) throws Exception {
        ProjectMobileMaterialRequisitionCreateReqVO request = requestWithTwoWarehouses(owner);
        when(requisitionService.createMyMaterialRequisition(eq(30L), eq(40L),
                any(ProjectMaterialRequisitionSaveReqVO.class))).thenReturn(100L);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            security.when(SecurityFrameworkUtils::getLoginUserDeptId).thenReturn(40L);

            CommonResult<Long> result = controller.createMyMaterialRequisition(request);

            assertTrue(result.isSuccess());
            assertEquals(Long.valueOf(100L), result.getData());
            ArgumentCaptor<ProjectMaterialRequisitionSaveReqVO> saved =
                    ArgumentCaptor.forClass(ProjectMaterialRequisitionSaveReqVO.class);
            verify(requisitionService).createMyMaterialRequisition(eq(30L), eq(40L), saved.capture());
            assertNull(saved.getValue().getId());
            assertMappedRowsAndIdentity(saved.getValue(), owner);
            verifyNoMoreInteractions(requisitionService);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"PROJECT", "COMPANY"})
    void updatePreservesEachWarehouseAndUsesPathIdAndLoginIdentity(String owner) throws Exception {
        ProjectMobileMaterialRequisitionCreateReqVO request = requestWithTwoWarehouses(owner);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            security.when(SecurityFrameworkUtils::getLoginUserDeptId).thenReturn(40L);

            CommonResult<Boolean> result = controller.updateMyMaterialRequisition(101L, request);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            ArgumentCaptor<ProjectMaterialRequisitionSaveReqVO> saved =
                    ArgumentCaptor.forClass(ProjectMaterialRequisitionSaveReqVO.class);
            verify(requisitionService).updateMyMaterialRequisition(eq(30L), saved.capture());
            assertEquals(Long.valueOf(101L), saved.getValue().getId());
            assertMappedRowsAndIdentity(saved.getValue(), owner);
            verifyNoMoreInteractions(requisitionService);
        }
    }

    private ProjectMobileMaterialRequisitionCreateReqVO requestWithTwoWarehouses(String owner) throws Exception {
        ProjectMobileMaterialRequisitionCreateReqVO request = new ObjectMapper().readValue("{\"requisitionNo\":\"LL-MOBILE-WH\",\"projectId\":200,"
                + "\"items\":[{\"materialId\":300,\"warehouseId\":\"9007199254740993\","
                + "\"qty\":1.2500,\"remark\":\"第一仓\"},"
                + "{\"materialId\":300,\"warehouseId\":\"9007199254740994\","
                + "\"qty\":2.5000,\"remark\":\"第二仓\"}]}",
                ProjectMobileMaterialRequisitionCreateReqVO.class);
        request.setOwnerType(owner);
        if ("COMPANY".equals(owner)) request.setProjectId(null);
        return request;
    }

    private void assertMappedRowsAndIdentity(ProjectMaterialRequisitionSaveReqVO actual, String owner) {
        assertEquals("LL-MOBILE-WH", actual.getRequisitionNo());
        assertEquals(owner, actual.getOwnerType());
        assertEquals("PROJECT".equals(owner) ? Long.valueOf(200L) : null, actual.getProjectId());
        assertEquals(Long.valueOf(30L), actual.getApplicantUserId());
        assertEquals(Long.valueOf(40L), actual.getApplicantDeptId());
        assertEquals(2, actual.getItems().size());
        ProjectMaterialRequisitionSaveReqVO.Item first = actual.getItems().get(0);
        assertEquals(Long.valueOf(300L), first.getMaterialId());
        assertEquals(Long.valueOf(9007199254740993L), first.getWarehouseId());
        assertEquals(0, new BigDecimal("1.2500").compareTo(first.getQty()));
        assertEquals("第一仓", first.getRemark());
        ProjectMaterialRequisitionSaveReqVO.Item second = actual.getItems().get(1);
        assertEquals(Long.valueOf(300L), second.getMaterialId());
        assertEquals(Long.valueOf(9007199254740994L), second.getWarehouseId());
        assertEquals(0, new BigDecimal("2.5000").compareTo(second.getQty()));
        assertEquals("第二仓", second.getRemark());
    }
}
