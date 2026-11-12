package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductOutboundRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ProjectWarehouseResponseAssemblerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectWarehouseResponseAssembler assembler;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private ProjectMaterialMapper materialMapper;
    @Mock
    private ProjectAcceptanceRecordMapper acceptanceRecordMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectProductOutboundItemMapper outboundItemMapper;

    @Test
    void fillOutboundPage_usesOnlyCurrentPageItemWarehouseSnapshots() {
        ProjectProductOutboundRespVO first = new ProjectProductOutboundRespVO().setId(20L);
        ProjectProductOutboundRespVO second = new ProjectProductOutboundRespVO().setId(10L);
        when(outboundItemMapper.selectWarehouseSnapshotsByOutboundIds(anyCollection())).thenReturn(Arrays.asList(
                ProjectProductOutboundItemDO.builder().outboundId(20L).warehouseCode("W1").warehouseName("成品库").build(),
                ProjectProductOutboundItemDO.builder().outboundId(20L).warehouseCode("W1").warehouseName("成品库").build(),
                ProjectProductOutboundItemDO.builder().outboundId(10L).warehouseCode("W2").warehouseName("备件库").build()));
        PageResult<ProjectProductOutboundRespVO> page = new PageResult<>(Arrays.asList(first, second), 32L);

        assembler.fillOutbound(page);

        assertEquals("成品库", first.getWarehouseName());
        assertEquals("W1", first.getWarehouseCode());
        assertEquals("备件库", second.getWarehouseName());
        assertEquals(32L, page.getTotal());
        assertSame(first, page.getList().get(0));
        assertNull(first.getItems());
        verify(outboundItemMapper).selectWarehouseSnapshotsByOutboundIds(Arrays.asList(20L, 10L));
        verifyNoMoreInteractions(outboundItemMapper);
    }

    @BeforeEach
    void setUpProjectNames() {
        ProjectResponseNameAssembler projectNames = new ProjectResponseNameAssembler();
        ReflectionTestUtils.setField(projectNames, "projectBaseMapper", projectBaseMapper);
        ReflectionTestUtils.setField(assembler, "projectResponseNameAssembler", projectNames);
    }

    @Test
    void fillInbound_mapsPersistedConfirmationAndRealItemNamesWithoutChangingSnapshot() {
        LocalDateTime confirmedAt = LocalDateTime.of(2026, 8, 31, 10, 11, 12);
        ProjectProductInboundDO source = ProjectProductInboundDO.builder().id(100L).inboundNo("RK-001")
                .projectId(200L).status("confirmed").inboundDate(LocalDate.of(2026, 8, 31))
                .confirmUserId(30L).confirmTime(confirmedAt).build();
        ProjectProductInboundItemDO sourceItem = ProjectProductInboundItemDO.builder()
                .id(400L).inboundId(100L).materialId(10L).acceptanceRecordId(50L)
                .productName("入库时产品名称").qty(new BigDecimal("2.0000"))
                .unitPrice(new BigDecimal("5.00")).amount(new BigDecimal("10.00")).build();
        ProjectProductInboundRespVO response = BeanUtils.toBean(source, ProjectProductInboundRespVO.class);
        response.setItems(BeanUtils.toBean(Collections.singletonList(sourceItem), ProjectProductInboundRespVO.Item.class));
        stubNames();
        when(acceptanceRecordMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(
                ProjectAcceptanceRecordDO.builder().id(50L).acceptanceNo("YS-001").build()));

        assertSame(response, assembler.fillInbound(response));

        assertEquals(100L, response.getId());
        assertEquals("RK-001", response.getInboundNo());
        assertEquals(200L, response.getProjectId());
        assertEquals("维修项目", response.getProjectName());
        assertEquals(source.getInboundDate(), response.getInboundDate());
        assertEquals("confirmed", response.getStatus());
        assertEquals(30L, response.getConfirmUserId());
        assertEquals("仓库确认人", response.getConfirmUserName());
        assertEquals(confirmedAt, response.getConfirmTime());
        ProjectProductInboundRespVO.Item item = response.getItems().get(0);
        assertEquals(400L, item.getId());
        assertEquals(100L, item.getInboundId());
        assertEquals(50L, item.getAcceptanceRecordId());
        assertEquals("YS-001", item.getAcceptanceNo());
        assertEquals(10L, item.getMaterialId());
        assertEquals("物料档案名称", item.getMaterialName());
        assertEquals("入库时产品名称", item.getProductName());
        assertEquals(sourceItem.getQty(), item.getQty());
        assertEquals(sourceItem.getUnitPrice(), item.getUnitPrice());
        assertEquals(sourceItem.getAmount(), item.getAmount());
    }

    @Test
    void fillOutbound_mapsPersistedConfirmationAndKeepsOriginalItemValues() {
        LocalDateTime confirmedAt = LocalDateTime.of(2026, 8, 30, 9, 8, 7);
        ProjectProductOutboundDO source = ProjectProductOutboundDO.builder().id(101L).outboundNo("CK-001")
                .projectId(200L).status("confirmed").outboundDate(LocalDate.of(2026, 8, 30))
                .confirmUserId(30L).confirmTime(confirmedAt).build();
        ProjectProductOutboundItemDO sourceItem = ProjectProductOutboundItemDO.builder()
                .id(401L).outboundId(101L).materialId(10L).productName("出库时产品名称")
                .qty(new BigDecimal("3.0000")).unitPrice(new BigDecimal("5.00"))
                .amount(new BigDecimal("15.00")).build();
        ProjectProductOutboundRespVO response = BeanUtils.toBean(source, ProjectProductOutboundRespVO.class);
        response.setItems(BeanUtils.toBean(Collections.singletonList(sourceItem), ProjectProductOutboundRespVO.Item.class));
        stubNames();

        assertSame(response, assembler.fillOutbound(response));

        assertEquals(source.getId(), response.getId());
        assertEquals(source.getOutboundNo(), response.getOutboundNo());
        assertEquals(source.getProjectId(), response.getProjectId());
        assertEquals("维修项目", response.getProjectName());
        assertEquals(source.getOutboundDate(), response.getOutboundDate());
        assertEquals(source.getStatus(), response.getStatus());
        assertEquals(30L, response.getConfirmUserId());
        assertEquals("仓库确认人", response.getConfirmUserName());
        assertEquals(confirmedAt, response.getConfirmTime());
        ProjectProductOutboundRespVO.Item item = response.getItems().get(0);
        assertEquals(sourceItem.getId(), item.getId());
        assertEquals(sourceItem.getOutboundId(), item.getOutboundId());
        assertEquals(sourceItem.getMaterialId(), item.getMaterialId());
        assertEquals("物料档案名称", item.getMaterialName());
        assertEquals("出库时产品名称", item.getProductName());
        assertEquals(sourceItem.getQty(), item.getQty());
        assertEquals(sourceItem.getUnitPrice(), item.getUnitPrice());
        assertEquals(sourceItem.getAmount(), item.getAmount());
        verifyNoInteractions(acceptanceRecordMapper);
    }

    @Test
    void fillInboundPage_batchesAndDeduplicatesIdsWithoutChangingOrderOrTotal() {
        ProjectProductInboundRespVO first = inbound(2L, 30L);
        ProjectProductInboundRespVO second = inbound(1L, 30L);
        ProjectProductInboundRespVO.Item item = new ProjectProductInboundRespVO.Item();
        item.setMaterialId(10L);
        item.setAcceptanceRecordId(50L);
        first.setItems(Arrays.asList(item, item));
        second.setItems(Collections.singletonList(item));
        PageResult<ProjectProductInboundRespVO> page = new PageResult<>(Arrays.asList(first, second), 45L);
        stubNames();
        when(acceptanceRecordMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(
                ProjectAcceptanceRecordDO.builder().id(50L).acceptanceNo("YS-001").build()));

        assertSame(page, assembler.fillInbound(page));

        assertEquals(45L, page.getTotal());
        assertEquals(Arrays.asList(first, second), page.getList());
        assertEquals("仓库确认人", first.getConfirmUserName());
        assertEquals("仓库确认人", second.getConfirmUserName());
        assertEquals("YS-001", item.getAcceptanceNo());
        verify(adminUserApi).getUserList(Collections.singleton(30L));
        verify(materialMapper).selectBatchIds(Collections.singleton(10L));
        verify(acceptanceRecordMapper).selectBatchIds(Collections.singleton(50L));
        verifyNoMoreInteractions(adminUserApi, materialMapper, acceptanceRecordMapper);
    }

    @Test
    void fillOutboundPage_fillsNamesWithoutLoadingAbsentItems() {
        ProjectProductOutboundRespVO first = new ProjectProductOutboundRespVO();
        first.setConfirmUserId(30L);
        ProjectProductOutboundRespVO second = new ProjectProductOutboundRespVO();
        second.setConfirmUserId(30L);
        PageResult<ProjectProductOutboundRespVO> page = new PageResult<>(Arrays.asList(first, second), 12L);
        when(adminUserApi.getUserList(anyCollection())).thenReturn(Collections.singletonList(user()));

        assertSame(page, assembler.fillOutbound(page));

        assertEquals(12L, page.getTotal());
        assertSame(first, page.getList().get(0));
        assertSame(second, page.getList().get(1));
        assertEquals("仓库确认人", first.getConfirmUserName());
        assertEquals("仓库确认人", second.getConfirmUserName());
        assertNull(first.getItems());
        verify(adminUserApi).getUserList(Collections.singleton(30L));
        verifyNoInteractions(materialMapper, acceptanceRecordMapper, projectBaseMapper);
    }

    @Test
    void fill_emptyAndNullResponsesNeverQueryDependencies() {
        assertNull(assembler.fillInbound((ProjectProductInboundRespVO) null));
        assertNull(assembler.fillOutbound((ProjectProductOutboundRespVO) null));
        assertNull(assembler.fillInbound((PageResult<ProjectProductInboundRespVO>) null));
        assertNull(assembler.fillOutbound((PageResult<ProjectProductOutboundRespVO>) null));
        assertNull(assembler.fillInbound((List<ProjectProductInboundRespVO>) null));
        assertNull(assembler.fillOutbound((List<ProjectProductOutboundRespVO>) null));
        assembler.fillInbound(new PageResult<>(Collections.emptyList(), 0L));
        assembler.fillOutbound(new PageResult<>(Collections.emptyList(), 0L));
        verifyNoInteractions(adminUserApi, materialMapper, acceptanceRecordMapper, projectBaseMapper);
    }

    @Test
    void fill_historicalConfirmationIsNotInventedFromStatusOrCreator() {
        ProjectProductInboundDO inbound = ProjectProductInboundDO.builder().status("confirmed").build();
        inbound.setCreator("30");
        ProjectProductOutboundDO outbound = ProjectProductOutboundDO.builder().status("confirmed").build();
        outbound.setCreator("30");
        ProjectProductInboundRespVO inboundResponse = BeanUtils.toBean(inbound, ProjectProductInboundRespVO.class);
        ProjectProductOutboundRespVO outboundResponse = BeanUtils.toBean(outbound, ProjectProductOutboundRespVO.class);

        assembler.fillInbound(inboundResponse);
        assembler.fillOutbound(outboundResponse);

        assertNull(inboundResponse.getConfirmUserId());
        assertNull(inboundResponse.getConfirmUserName());
        assertNull(inboundResponse.getConfirmTime());
        assertNull(outboundResponse.getConfirmUserId());
        assertNull(outboundResponse.getConfirmUserName());
        assertNull(outboundResponse.getConfirmTime());
        verifyNoInteractions(adminUserApi, materialMapper, acceptanceRecordMapper, projectBaseMapper);
    }

    @Test
    void fillInbound_missingAssociationsRemainUnknownAndDoNotExposeIdsAsNames() {
        ProjectProductInboundRespVO response = inbound(100L, 999L);
        ProjectProductInboundRespVO.Item item = new ProjectProductInboundRespVO.Item();
        item.setMaterialId(888L);
        item.setAcceptanceRecordId(777L);
        item.setProductName("历史产品名称");
        response.setItems(Collections.singletonList(item));

        assembler.fillInbound(response);

        assertEquals(999L, response.getConfirmUserId());
        assertNull(response.getConfirmUserName());
        assertEquals(888L, item.getMaterialId());
        assertNull(item.getMaterialName());
        assertEquals(777L, item.getAcceptanceRecordId());
        assertNull(item.getAcceptanceNo());
        assertEquals("历史产品名称", item.getProductName());
    }

    @Test
    void fillInbound_dependencyFailureIsPropagated() {
        ProjectProductInboundRespVO response = new ProjectProductInboundRespVO();
        response.setConfirmUserId(30L);
        IllegalStateException failure = new IllegalStateException("用户查询失败");
        when(adminUserApi.getUserList(anyCollection())).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class, () -> assembler.fillInbound(response)));
    }

    private ProjectProductInboundRespVO inbound(Long id, Long confirmUserId) {
        ProjectProductInboundRespVO response = new ProjectProductInboundRespVO();
        response.setId(id);
        response.setProjectId(200L);
        response.setConfirmUserId(confirmUserId);
        return response;
    }

    private void stubNames() {
        when(adminUserApi.getUserList(anyCollection())).thenReturn(Collections.singletonList(user()));
        when(materialMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(
                ProjectMaterialDO.builder().id(10L).materialName("物料档案名称").build()));
        when(projectBaseMapper.selectNamesByAuthorizedIds(anyCollection())).thenReturn(Collections.singletonList(
                ProjectBaseDO.builder().id(200L).projectName("维修项目").build()));
    }

    private AdminUserRespDTO user() {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("仓库确认人");
        return user;
    }

}
