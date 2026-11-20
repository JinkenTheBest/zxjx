package cn.iocoder.yudao.module.project.controller.admin.material;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import cn.iocoder.yudao.framework.common.biz.infra.logger.ApiErrorLogCommonApi;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.web.core.handler.GlobalExceptionHandler;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialSafeStockReqVO;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseStockRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProjectMaterialControllerTest extends BaseMockitoUnitTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    private ProjectMaterialController projectMaterialController;

    @Mock
    private ProjectMaterialService projectMaterialService;

    @Test
    void testCreateMaterial() {
        ProjectMaterialSaveReqVO createReqVO = saveReqVO();
        when(projectMaterialService.createMaterial(eq(createReqVO))).thenReturn(100L);

        CommonResult<Long> result = projectMaterialController.createMaterial(createReqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
    }

    @Test
    void testUpdateMaterial() {
        ProjectMaterialSaveReqVO updateReqVO = saveReqVO();
        updateReqVO.setId(100L);

        CommonResult<Boolean> result = projectMaterialController.updateMaterial(updateReqVO);

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectMaterialService).updateMaterial(eq(updateReqVO));
    }

    @Test
    void safetyStockEndpointKeepsMaterialEditPermissionAndAcceptsWholeNumbersIncludingZero() throws Exception {
        PreAuthorize permission = ProjectMaterialController.class.getMethod("updateSafeStock",
                ProjectMaterialSafeStockReqVO.class).getAnnotation(PreAuthorize.class);
        assertEquals("@ss.hasPermission('project:material:update')", permission.value());
        MockMvc mvc = MockMvcBuilders.standaloneSetup(projectMaterialController).build();
        for (String value : new String[]{"0", "99999999999999"}) {
            mvc.perform(put("/project/material/update-safe-stock").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"id\":\"9007199254740993\",\"safeStock\":\"" + value + "\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data").value(true));
            verify(projectMaterialService).updateSafeStock(9007199254740993L, new BigDecimal(value));
        }
        ProjectWarehouseStockRespVO row = new ProjectWarehouseStockRespVO();
        row.setSafeStock(new BigDecimal("99999999999999.9999"));
        assertEquals("99999999999999.9999",
                objectMapper.readTree(objectMapper.writeValueAsString(row)).get("safeStock").textValue());
    }

    @Test
    void safetyStockEndpointRejectsInvalidThresholdsBeforeService() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(projectMaterialController)
                .setControllerAdvice(new GlobalExceptionHandler("material-safe-stock-test",
                        mock(ApiErrorLogCommonApi.class))).build();
        for (String value : new String[]{"null", "\"-1\"", "\"100000000000000\"", "\"1.25\""}) {
            mvc.perform(put("/project/material/update-safe-stock").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"id\":\"10\",\"safeStock\":" + value + "}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(400));
        }
        org.mockito.Mockito.verifyNoInteractions(projectMaterialService);
    }

    @Test
    void testDeleteMaterial_usesLoginUser() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectMaterialController.deleteMaterial(100L, "  obsolete  ");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectMaterialService).deleteMaterial(eq(100L), eq(30L), eq("  obsolete  "));
        }
    }

    @Test
    void testGetMaterial_usesValidatePath() {
        when(projectMaterialService.validateMaterial(eq(100L))).thenReturn(materialDO(100L));

        CommonResult<ProjectMaterialRespVO> result = projectMaterialController.getMaterial(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("MAT-001", result.getData().getMaterialCode());
        assertEquals(new BigDecimal("30.0000"), result.getData().getCurrentStock());
        verify(projectMaterialService).validateMaterial(eq(100L));
    }

    @Test
    void testGetMaterialPage() {
        ProjectMaterialPageReqVO pageReqVO = new ProjectMaterialPageReqVO();
        PageResult<ProjectMaterialDO> pageResult = new PageResult<>(
                Collections.singletonList(materialDO(100L)), 1L);
        when(projectMaterialService.getMaterialPage(eq(pageReqVO))).thenReturn(pageResult);

        CommonResult<PageResult<ProjectMaterialRespVO>> result =
                projectMaterialController.getMaterialPage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals(100L, result.getData().getList().get(0).getId());
        assertEquals("Hydraulic oil", result.getData().getList().get(0).getMaterialName());
        verify(projectMaterialService).getMaterialPage(eq(pageReqVO));
    }

    @Test
    void testMaterialRespDecimalFieldsSerializeAsExactStrings() throws Exception {
        ProjectMaterialRespVO response = new ProjectMaterialRespVO();
        response.setSafeStock(new BigDecimal("99999999999999.9999"));
        response.setMaxStock(new BigDecimal("99999999999999.9999"));
        response.setCurrentStock(new BigDecimal("99999999999999.9999"));
        response.setAvailableStock(new BigDecimal("99999999999999.9999"));
        response.setReferencePrice(new BigDecimal("9999999999999999.99"));

        JsonNode json = objectMapper.readTree(objectMapper.writeValueAsString(response));

        assertTrue(json.get("safeStock").isTextual());
        assertEquals("99999999999999.9999", json.get("safeStock").textValue());
        assertEquals("99999999999999.9999", json.get("maxStock").textValue());
        assertEquals("99999999999999.9999", json.get("currentStock").textValue());
        assertEquals("99999999999999.9999", json.get("availableStock").textValue());
        assertEquals("9999999999999999.99", json.get("referencePrice").textValue());
    }

    @Test
    void testMaterialOptionPage_returnsOnlySelectionFields() throws Exception {
        PageParam pageParam = new PageParam();
        pageParam.setPageNo(2);
        pageParam.setPageSize(20);
        when(projectMaterialService.getMaterialPage(any())).thenReturn(new PageResult<>(
                Collections.singletonList(materialDO(9007199254740993L)), 21L));

        JsonNode page = objectMapper.valueToTree(projectMaterialController
                .getMaterialOptionPage(pageParam, "MAT", "Hydraulic").getData());
        JsonNode item = page.get("list").get(0);
        assertEquals(21L, page.get("total").longValue());
        assertEquals(4, item.size());
        assertEquals("9007199254740993", item.get("id").textValue());
        assertEquals("360.00", item.get("referencePrice").textValue());
        assertEquals("MAT-001", item.get("materialCode").textValue());
        assertEquals("Hydraulic oil", item.get("materialName").textValue());

        ArgumentCaptor<ProjectMaterialPageReqVO> query = ArgumentCaptor.forClass(ProjectMaterialPageReqVO.class);
        verify(projectMaterialService).getMaterialPage(query.capture());
        assertEquals(2, query.getValue().getPageNo());
        assertEquals(20, query.getValue().getPageSize());
        assertEquals("MAT", query.getValue().getMaterialCode());
        assertEquals("Hydraulic", query.getValue().getMaterialName());
        assertEquals(0, query.getValue().getStatus());
    }

    @Test
    void testMaterialOptionGet_usesExistingValidatedQuery() {
        when(projectMaterialService.validateMaterial(100L)).thenReturn(materialDO(100L));
        JsonNode item = objectMapper.valueToTree(projectMaterialController.getMaterialOption(100L).getData());
        assertEquals(4, item.size());
        assertEquals("100", item.get("id").textValue());
        assertEquals("360.00", item.get("referencePrice").textValue());
        assertEquals("Hydraulic oil", item.get("materialName").textValue());
        verify(projectMaterialService).validateMaterial(100L);
    }

    @Test
    void testOptionSecurityContract_keepsLoginAndManagementPermissions() throws Exception {
        assertEquals("isAuthenticated()", ProjectMaterialController.class
                .getMethod("getMaterialOptionPage", PageParam.class, String.class, String.class)
                .getAnnotation(PreAuthorize.class).value());
        assertEquals("isAuthenticated()", ProjectMaterialController.class
                .getMethod("getMaterialOption", Long.class).getAnnotation(PreAuthorize.class).value());
        assertNull(ProjectMaterialController.class
                .getMethod("getMaterial", Long.class).getAnnotation(PreAuthorize.class));
        assertNull(ProjectMaterialController.class
                .getMethod("getMaterialPage", ProjectMaterialPageReqVO.class).getAnnotation(PreAuthorize.class));
        assertEquals("@ss.hasPermission('project:material:create')", ProjectMaterialController.class
                .getMethod("createMaterial", ProjectMaterialSaveReqVO.class).getAnnotation(PreAuthorize.class).value());
        assertEquals("@ss.hasPermission('project:material:update')", ProjectMaterialController.class
                .getMethod("updateMaterial", ProjectMaterialSaveReqVO.class).getAnnotation(PreAuthorize.class).value());
        assertEquals("@ss.hasPermission('project:material:delete')", ProjectMaterialController.class
                .getMethod("deleteMaterial", Long.class, String.class).getAnnotation(PreAuthorize.class).value());
    }

    private ProjectMaterialSaveReqVO saveReqVO() {
        ProjectMaterialSaveReqVO reqVO = new ProjectMaterialSaveReqVO();
        reqVO.setMaterialCode("MAT-001");
        reqVO.setMaterialName("Hydraulic oil");
        reqVO.setSpecModel("46#");
        reqVO.setUnit("barrel");
        reqVO.setSafeStock(new BigDecimal("10.0000"));
        reqVO.setMaxStock(new BigDecimal("100.0000"));
        reqVO.setCurrentStock(new BigDecimal("30.0000"));
        reqVO.setAvailableStock(new BigDecimal("25.0000"));
        reqVO.setReferencePrice(new BigDecimal("360.00"));
        reqVO.setWarningLevel("low");
        reqVO.setStatus(0);
        return reqVO;
    }

    private ProjectMaterialDO materialDO(Long id) {
        return ProjectMaterialDO.builder()
                .id(id)
                .materialCode("MAT-001")
                .materialName("Hydraulic oil")
                .specModel("46#")
                .unit("barrel")
                .safeStock(new BigDecimal("10.0000"))
                .maxStock(new BigDecimal("100.0000"))
                .currentStock(new BigDecimal("30.0000"))
                .availableStock(new BigDecimal("25.0000"))
                .referencePrice(new BigDecimal("360.00"))
                .warningLevel("low")
                .status(0)
                .build();
    }

}
