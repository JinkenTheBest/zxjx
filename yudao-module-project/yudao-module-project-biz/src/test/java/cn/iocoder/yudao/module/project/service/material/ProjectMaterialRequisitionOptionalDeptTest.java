package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionPolicy;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import javax.validation.Validation;
import javax.validation.ValidatorFactory;
import java.math.BigDecimal;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectMaterialRequisitionOptionalDeptTest {

    private ProjectMaterialRequisitionServiceImpl service;
    private ProjectMaterialRequisitionMapper headers;

    @BeforeEach
    void setUp() {
        service = new ProjectMaterialRequisitionServiceImpl();
        headers = mock(ProjectMaterialRequisitionMapper.class);
        ProjectMaterialRequisitionItemMapper items = mock(ProjectMaterialRequisitionItemMapper.class);
        ProjectMaterialMapper materials = mock(ProjectMaterialMapper.class);
        ProjectWarehouseService warehouses = mock(ProjectWarehouseService.class);
        ReflectionTestUtils.setField(service, "projectMaterialRequisitionMapper", headers);
        ReflectionTestUtils.setField(service, "projectMaterialRequisitionItemMapper", items);
        ReflectionTestUtils.setField(service, "projectMaterialMapper", materials);
        ReflectionTestUtils.setField(service, "warehouseService", warehouses);
        ReflectionTestUtils.setField(service, "requisitionStockService", mock(ProjectMaterialRequisitionStockService.class));
        ReflectionTestUtils.setField(service, "ownershipPolicy", new ProjectMaterialRequisitionOwnershipPolicy());
        ReflectionTestUtils.setField(service, "applicationActionPolicy", new ProjectApplicationActionPolicy());
        ReflectionTestUtils.setField(service, "projectCustomIndexService", mock(ProjectCustomIndexService.class));
        when(headers.insert(any(ProjectMaterialRequisitionDO.class))).thenAnswer(invocation -> {
            ProjectMaterialRequisitionDO row = invocation.getArgument(0);
            row.setId(100L);
            return 1;
        });
        when(headers.updateDraft(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);
        when(items.selectListByRequisitionId(100L)).thenReturn(Collections.emptyList());
        when(items.insert(any(ProjectMaterialRequisitionItemDO.class))).thenReturn(1);
        when(materials.selectById(20L)).thenReturn(ProjectMaterialDO.builder()
                .id(20L).referencePrice(new BigDecimal("2.35")).build());
        when(warehouses.requireAvailableInOrder(anyList(), anyString())).thenReturn(Collections.singletonMap(11L,
                ProjectWarehouseDO.builder().id(11L).code("A").name("甲仓").build()));
    }

    @Test
    void beanValidationAllowsMissingApplicantDepartment() {
        ProjectMaterialRequisitionSaveReqVO request = request();
        request.setApplicantDeptId(null);
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            assertTrue(factory.getValidator().validate(request).isEmpty(), "无部门的领料申请应通过参数校验");
        }
    }

    @Test
    void createWithoutLoginDepartmentStoresNullInsteadOfClientDepartment() {
        assertEquals(100L, service.createMaterialRequisition(7L, null, request()));

        ArgumentCaptor<ProjectMaterialRequisitionDO> captor = ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        verify(headers).insert(captor.capture());
        assertEquals(7L, captor.getValue().getApplicantUserId());
        assertNull(captor.getValue().getApplicantDeptId());
    }

    @Test
    void createUsesLoginDepartmentInsteadOfClientDepartment() {
        assertEquals(100L, service.createMaterialRequisition(7L, 40L, request()));

        ArgumentCaptor<ProjectMaterialRequisitionDO> captor = ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        verify(headers).insert(captor.capture());
        assertEquals(7L, captor.getValue().getApplicantUserId());
        assertEquals(40L, captor.getValue().getApplicantDeptId());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {40L})
    void updatePreservesPersistedApplicantAndDepartment(Long persistedDepartment) {
        ProjectMaterialRequisitionDO existing = ProjectMaterialRequisitionDO.builder()
                .id(100L).applicantUserId(7L).applicantDeptId(persistedDepartment)
                .approvalStatus("draft").versionNo(1).latestFlag(true).build();
        existing.setCreator("7");
        when(headers.selectByIdForUpdate(100L)).thenReturn(existing);
        ProjectMaterialRequisitionSaveReqVO request = request();
        request.setId(100L);

        service.updateMaterialRequisition(7L, request);

        ArgumentCaptor<ProjectMaterialRequisitionDO> captor = ArgumentCaptor.forClass(ProjectMaterialRequisitionDO.class);
        verify(headers).updateDraft(captor.capture());
        assertEquals(7L, captor.getValue().getApplicantUserId());
        assertEquals(persistedDepartment, captor.getValue().getApplicantDeptId());
    }

    private ProjectMaterialRequisitionSaveReqVO request() {
        ProjectMaterialRequisitionSaveReqVO request = new ProjectMaterialRequisitionSaveReqVO();
        request.setRequisitionNo("LL-032-OPTIONAL-DEPT");
        request.setOwnerType("COMPANY");
        request.setApplicantUserId(999L);
        request.setApplicantDeptId(888L);
        ProjectMaterialRequisitionSaveReqVO.Item item = new ProjectMaterialRequisitionSaveReqVO.Item();
        item.setWarehouseId(11L);
        item.setMaterialId(20L);
        item.setQty(BigDecimal.ONE);
        request.setItems(Collections.singletonList(item));
        return request;
    }
}
