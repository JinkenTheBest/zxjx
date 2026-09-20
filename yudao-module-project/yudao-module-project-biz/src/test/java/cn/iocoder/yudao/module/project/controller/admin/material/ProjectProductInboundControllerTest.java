package cn.iocoder.yudao.module.project.controller.admin.material;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.service.material.ProjectProductInboundService;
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

class ProjectProductInboundControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectProductInboundController projectProductInboundController;

    @Mock
    private ProjectProductInboundService projectProductInboundService;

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
        ReflectionTestUtils.setField(projectProductInboundController, "warehouseResponseAssembler", warehouse);
    }

    @Test
    void testCreateProductInbound() {
        ProjectProductInboundSaveReqVO createReqVO = saveReqVO();
        when(projectProductInboundService.createProductInbound(eq(createReqVO))).thenReturn(100L);

        CommonResult<Long> result = projectProductInboundController.createProductInbound(createReqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
    }

    @Test
    void testDeleteProductInbound_usesLoginUser() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectProductInboundController.deleteProductInbound(100L);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectProductInboundService).deleteProductInbound(eq(100L), eq(30L));
        }
    }

    @Test
    void testConfirmProductInbound() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectProductInboundController.confirmProductInbound(100L);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectProductInboundService).confirmProductInbound(eq(100L), eq(30L));
        }
    }

    @Test
    void testReverseProductInbound() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectProductInboundController.reverseProductInbound(100L, "录入错误");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectProductInboundService).reverseProductInbound(eq(100L), eq(30L), eq("录入错误"));
        }
    }

    @Test
    void testGetProductInbound_includesItemsAndUsesValidatePath() {
        ProjectProductInboundDO inbound = inboundDO(100L);
        ProjectProductInboundItemDO item = ProjectProductInboundItemDO.builder()
                .id(200L)
                .inboundId(100L)
                .acceptanceRecordId(400L)
                .materialId(300L)
                .productName("Repair product")
                .qty(new BigDecimal("2.0000"))
                .unitPrice(new BigDecimal("5.00"))
                .amount(new BigDecimal("10.00"))
                .build();
        when(projectProductInboundService.validateProductInbound(eq(100L))).thenReturn(inbound);
        when(projectProductInboundService.getProductInboundItemList(eq(100L)))
                .thenReturn(Collections.singletonList(item));
        stubDocumentNames();
        when(materialMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(
                ProjectMaterialDO.builder().id(300L).materialName("物料名称").build()));
        when(acceptanceRecordMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(
                ProjectAcceptanceRecordDO.builder().id(400L).acceptanceNo("YS-001").build()));

        CommonResult<ProjectProductInboundRespVO> result =
                projectProductInboundController.getProductInbound(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("RK-001", result.getData().getInboundNo());
        assertEquals(1, result.getData().getItems().size());
        assertEquals(200L, result.getData().getItems().get(0).getId());
        assertEquals(300L, result.getData().getItems().get(0).getMaterialId());
        assertEquals("物料名称", result.getData().getItems().get(0).getMaterialName());
        assertEquals("YS-001", result.getData().getItems().get(0).getAcceptanceNo());
        assertEquals("Repair product", result.getData().getItems().get(0).getProductName());
        assertEquals("维修项目", result.getData().getProjectName());
        assertEquals(30L, result.getData().getConfirmUserId());
        assertEquals("仓库确认人", result.getData().getConfirmUserName());
        assertEquals(inbound.getConfirmTime(), result.getData().getConfirmTime());
    }

    @Test
    void testGetProductInboundPage() {
        ProjectProductInboundPageReqVO pageReqVO = new ProjectProductInboundPageReqVO();
        PageResult<ProjectProductInboundDO> pageResult =
                new PageResult<>(Collections.singletonList(inboundDO(100L)), 1L);
        when(projectProductInboundService.getProductInboundPage(eq(pageReqVO))).thenReturn(pageResult);
        stubDocumentNames();

        CommonResult<PageResult<ProjectProductInboundRespVO>> result =
                projectProductInboundController.getProductInboundPage(pageReqVO);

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

    private ProjectProductInboundSaveReqVO saveReqVO() {
        ProjectProductInboundSaveReqVO reqVO = new ProjectProductInboundSaveReqVO();
        reqVO.setInboundNo("RK-001");
        reqVO.setProjectId(10L);
        reqVO.setDeliveryUnit("Workshop");
        reqVO.setInboundDate(LocalDate.of(2026, 7, 7));
        ProjectProductInboundSaveReqVO.Item item = new ProjectProductInboundSaveReqVO.Item();
        item.setMaterialId(300L);
        item.setProductName("Repair product");
        item.setQty(new BigDecimal("2.0000"));
        reqVO.setItems(Collections.singletonList(item));
        return reqVO;
    }

    private ProjectProductInboundDO inboundDO(Long id) {
        return ProjectProductInboundDO.builder()
                .id(id)
                .inboundNo("RK-001")
                .projectId(10L)
                .deliveryUnit("Workshop")
                .inboundDate(LocalDate.of(2026, 7, 7))
                .status("confirmed")
                .confirmUserId(30L)
                .confirmTime(LocalDateTime.of(2026, 7, 7, 10, 11, 12))
                .build();
    }

}
