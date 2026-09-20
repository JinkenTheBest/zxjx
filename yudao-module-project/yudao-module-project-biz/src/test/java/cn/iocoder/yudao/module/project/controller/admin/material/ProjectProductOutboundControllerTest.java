package cn.iocoder.yudao.module.project.controller.admin.material;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductOutboundPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductOutboundRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductOutboundSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.service.material.ProjectProductOutboundService;
import cn.iocoder.yudao.module.project.service.material.ProjectWarehouseResponseAssembler;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectProductOutboundControllerTest extends BaseMockitoUnitTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    private ProjectProductOutboundController projectProductOutboundController;

    @Mock
    private ProjectProductOutboundService projectProductOutboundService;

    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private ProjectMaterialMapper materialMapper;
    @Mock
    private ProjectAcceptanceRecordMapper acceptanceRecordMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;

    @BeforeEach
    void setUpResponseAssembler() {
        ProjectResponseNameAssembler projectNames = new ProjectResponseNameAssembler();
        ReflectionTestUtils.setField(projectNames, "projectBaseMapper", projectBaseMapper);
        ProjectWarehouseResponseAssembler warehouse = new ProjectWarehouseResponseAssembler();
        ReflectionTestUtils.setField(warehouse, "projectResponseNameAssembler", projectNames);
        ReflectionTestUtils.setField(warehouse, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(warehouse, "materialMapper", materialMapper);
        ReflectionTestUtils.setField(warehouse, "acceptanceRecordMapper", acceptanceRecordMapper);
        ReflectionTestUtils.setField(projectProductOutboundController, "warehouseResponseAssembler", warehouse);
    }

    @Test
    void testCreateProductOutbound() {
        ProjectProductOutboundSaveReqVO createReqVO = saveReqVO();
        when(projectProductOutboundService.createProductOutbound(eq(createReqVO))).thenReturn(100L);

        CommonResult<Long> result = projectProductOutboundController.createProductOutbound(createReqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
    }

    @Test
    void testDeleteProductOutbound_usesLoginUser() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectProductOutboundController.deleteProductOutbound(100L);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectProductOutboundService).deleteProductOutbound(eq(100L), eq(30L));
        }
    }

    @Test
    void testConfirmProductOutbound() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectProductOutboundController.confirmProductOutbound(100L);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectProductOutboundService).confirmProductOutbound(eq(100L), eq(30L));
        }
    }

    @Test
    void testReverseProductOutbound() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectProductOutboundController.reverseProductOutbound(100L, "发货取消");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectProductOutboundService).reverseProductOutbound(eq(100L), eq(30L), eq("发货取消"));
        }
    }

    @Test
    void testGetProductOutbound_includesItemsAndUsesValidatePath() {
        ProjectProductOutboundDO outbound = outboundDO(100L);
        ProjectProductOutboundItemDO item = ProjectProductOutboundItemDO.builder()
                .id(200L)
                .outboundId(100L)
                .materialId(300L)
                .productName("Repair product")
                .qty(new BigDecimal("2.0000"))
                .unitPrice(new BigDecimal("5.00"))
                .amount(new BigDecimal("10.00"))
                .build();
        when(projectProductOutboundService.validateProductOutbound(eq(100L))).thenReturn(outbound);
        when(projectProductOutboundService.getProductOutboundItemList(eq(100L)))
                .thenReturn(Collections.singletonList(item));
        stubDocumentNames();
        when(materialMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(
                ProjectMaterialDO.builder().id(300L).materialName("物料名称").build()));

        CommonResult<ProjectProductOutboundRespVO> result =
                projectProductOutboundController.getProductOutbound(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("CK-001", result.getData().getOutboundNo());
        assertEquals("A01", result.getData().getWarehouseCode());
        assertEquals("成品仓", result.getData().getWarehouseName());
        assertEquals(1, result.getData().getItems().size());
        assertEquals(200L, result.getData().getItems().get(0).getId());
        assertEquals(300L, result.getData().getItems().get(0).getMaterialId());
        assertEquals("物料名称", result.getData().getItems().get(0).getMaterialName());
        assertEquals("Repair product", result.getData().getItems().get(0).getProductName());
        assertEquals("维修项目", result.getData().getProjectName());
        assertEquals(30L, result.getData().getConfirmUserId());
        assertEquals("仓库确认人", result.getData().getConfirmUserName());
        assertEquals(outbound.getConfirmTime(), result.getData().getConfirmTime());
    }

    @Test
    void testProductOutboundItemDecimalsSerializeAsExactStrings() throws Exception {
        ProjectProductOutboundRespVO.Item item = new ProjectProductOutboundRespVO.Item();
        item.setQty(new BigDecimal("99999999999999.9999"));
        item.setUnitPrice(new BigDecimal("9999999999999999.99"));
        item.setAmount(new BigDecimal("9999999999999999.99"));

        JsonNode json = objectMapper.readTree(objectMapper.writeValueAsString(item));

        assertTrue(json.get("qty").isTextual());
        assertEquals("99999999999999.9999", json.get("qty").textValue());
        assertTrue(json.get("unitPrice").isTextual());
        assertEquals("9999999999999999.99", json.get("unitPrice").textValue());
        assertTrue(json.get("amount").isTextual());
        assertEquals("9999999999999999.99", json.get("amount").textValue());
    }

    @Test
    void testGetProductOutboundPage() {
        ProjectProductOutboundPageReqVO pageReqVO = new ProjectProductOutboundPageReqVO();
        PageResult<ProjectProductOutboundDO> pageResult =
                new PageResult<>(Collections.singletonList(outboundDO(100L)), 1L);
        when(projectProductOutboundService.getProductOutboundPage(eq(pageReqVO))).thenReturn(pageResult);
        stubDocumentNames();

        CommonResult<PageResult<ProjectProductOutboundRespVO>> result =
                projectProductOutboundController.getProductOutboundPage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals(100L, result.getData().getList().get(0).getId());
        assertEquals("维修项目", result.getData().getList().get(0).getProjectName());
        assertEquals("仓库确认人", result.getData().getList().get(0).getConfirmUserName());
        assertEquals(pageResult.getList().get(0).getConfirmTime(), result.getData().getList().get(0).getConfirmTime());
    }

    private void stubDocumentNames() {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("仓库确认人");
        when(adminUserApi.getUserList(anyCollection())).thenReturn(Collections.singletonList(user));
        when(projectBaseMapper.selectNamesByAuthorizedIds(anyCollection())).thenReturn(Collections.singletonList(
                ProjectBaseDO.builder().id(10L).projectName("维修项目").build()));
    }

    private ProjectProductOutboundSaveReqVO saveReqVO() {
        ProjectProductOutboundSaveReqVO reqVO = new ProjectProductOutboundSaveReqVO();
        reqVO.setOutboundNo("CK-001");
        reqVO.setProjectId(10L);
        reqVO.setCustomerName("Customer");
        reqVO.setOutboundDate(LocalDate.of(2026, 7, 7));
        ProjectProductOutboundSaveReqVO.Item item = new ProjectProductOutboundSaveReqVO.Item();
        item.setMaterialId(300L);
        item.setProductName("Repair product");
        item.setQty(new BigDecimal("2.0000"));
        reqVO.setItems(Collections.singletonList(item));
        return reqVO;
    }

    private ProjectProductOutboundDO outboundDO(Long id) {
        return ProjectProductOutboundDO.builder()
                .id(id)
                .outboundNo("CK-001")
                .projectId(10L)
                .customerName("Customer")
                .outboundDate(LocalDate.of(2026, 7, 7))
                .warehouseCode("A01")
                .warehouseName("成品仓")
                .status("confirmed")
                .confirmUserId(30L)
                .confirmTime(LocalDateTime.of(2026, 7, 7, 10, 11, 12))
                .build();
    }

}
