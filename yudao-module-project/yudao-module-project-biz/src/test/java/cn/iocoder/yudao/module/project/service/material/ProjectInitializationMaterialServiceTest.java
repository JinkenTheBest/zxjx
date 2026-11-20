package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectStockInitializationReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectInitializationMaterialMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectInitializationMaterialServiceTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectInitializationMaterialService service;
    @Mock private ProjectInitializationMaterialMapper mapper;
    @Mock private ProjectUnifiedStockService stock;

    private ProjectStockInitializationReqVO request() {
        ProjectStockInitializationReqVO request=new ProjectStockInitializationReqVO();
        request.setMaterialName("成品甲");request.setSpecModel("规格甲");request.setUnit("件");return request;
    }
    private ProjectMaterialDO material(long id) {
        return ProjectMaterialDO.builder().id(id).materialName("成品甲").specModel("规格甲").unit("件").build();
    }
    @Test void ambiguousIdentityRejectsWithoutChoosingOrCreatingArchive() {
        when(mapper.findIdentity(1L,"成品甲","规格甲","件")).thenReturn(Arrays.asList(material(20L),material(21L)));
        ServiceException error=assertThrows(ServiceException.class,()->service.resolve(request(),1L,30L));
        assertEquals("库存初始化失败：存在多个同名称、规格和单位的档案，请先核对档案",error.getMessage());
        verifyNoInteractions(stock);verify(mapper,never()).insertIdentity(anyLong(),anyString(),anyString(),anyString(),anyString(),anyString());
    }
    @ParameterizedTest @ValueSource(strings={"name","spec","unit"})
    void archiveIdentityChangedAfterLookupRejectsLockedEntity(String field) {
        when(mapper.findIdentity(1L,"成品甲","规格甲","件")).thenReturn(Collections.singletonList(material(20L)));
        ProjectMaterialDO changed=material(20L);
        if("name".equals(field)) changed.setMaterialName("成品乙");
        if("spec".equals(field)) changed.setSpecModel("规格乙");
        if("unit".equals(field)) changed.setUnit("套");
        when(stock.lockMaterial(20L)).thenReturn(changed);
        ServiceException error=assertThrows(ServiceException.class,()->service.resolve(request(),1L,30L));
        assertEquals("库存初始化失败：名称规格单位已变化，请刷新后重试",error.getMessage());
        verify(stock).lockMaterial(20L);verify(mapper,never()).insertIdentity(anyLong(),anyString(),anyString(),anyString(),anyString(),anyString());
    }
    @Test void matchingLockedEntityIsReusedWithOptionalEmptySpec() {
        ProjectStockInitializationReqVO request=request();request.setSpecModel(null);
        ProjectMaterialDO found=material(20L);found.setSpecModel("");
        ProjectMaterialDO locked=material(20L);locked.setSpecModel(null);
        when(mapper.findIdentity(1L,"成品甲","","件")).thenReturn(Collections.singletonList(found));
        when(stock.lockMaterial(20L)).thenReturn(locked);
        assertSame(locked,service.resolve(request,1L,30L));
        verify(mapper,never()).insertIdentity(anyLong(),anyString(),anyString(),anyString(),anyString(),anyString());
    }
    @Test void purchaseReusesExactExistingIdentityWithoutChangingArchive() {
        ProjectMaterialDO existing=material(20L);
        when(mapper.findIdentity(1L,"成品甲","规格甲","件")).thenReturn(Collections.singletonList(existing));

        assertSame(existing,service.resolveForPurchase("成品甲","规格甲","件",1L,30L));

        verify(mapper,never()).insertIdentity(anyLong(),anyString(),anyString(),anyString(),anyString(),anyString());
        verifyNoInteractions(stock);
    }
    @Test void purchaseCreatesArchiveUsingApprovedUnitWhenNoExactMatchExists() {
        ProjectMaterialDO expected=material(21L);
        expected.setUnit("套");
        when(mapper.findIdentity(1L,"成品甲","规格甲","套")).thenReturn(Collections.emptyList());
        when(mapper.lockCode(eq(1L),anyString())).thenReturn(expected);

        assertSame(expected,service.resolveForPurchase("成品甲","规格甲","套",1L,30L));

        verify(mapper).insertIdentity(eq(1L),matches("[0-9a-f]{64}"),eq("成品甲"),eq("规格甲"),eq("套"),eq("30"));
        verifyNoInteractions(stock);
    }

    @Test void purchaseCreatesFreshArchiveWhenOriginalCodeBelongsToRenamedMaterial() {
        when(mapper.findIdentity(1L,"成品甲","规格甲","件")).thenReturn(Collections.emptyList());
        ProjectMaterialDO renamed=material(20L);
        renamed.setMaterialName("已改名");
        ProjectMaterialDO expected=material(21L);
        when(mapper.lockCode(eq(1L),anyString())).thenReturn(renamed,expected);

        assertSame(expected,service.resolveForPurchase("成品甲","规格甲","件",1L,30L));

        org.mockito.ArgumentCaptor<String> codes=org.mockito.ArgumentCaptor.forClass(String.class);
        verify(mapper,times(2)).insertIdentity(eq(1L),codes.capture(),eq("成品甲"),eq("规格甲"),eq("件"),eq("30"));
        assertNotEquals(codes.getAllValues().get(0),codes.getAllValues().get(1));
        assertEquals("已改名",renamed.getMaterialName());
    }
    @Test void newlyCreatedArchiveAlsoRejectsDifferentLockedIdentity() {
        when(mapper.findIdentity(1L,"成品甲","规格甲","件")).thenReturn(Collections.emptyList());
        when(mapper.lockCode(eq(1L),anyString())).thenReturn(material(20L));
        ProjectMaterialDO changed=material(20L);changed.setUnit("套");when(stock.lockMaterial(20L)).thenReturn(changed);
        ServiceException error=assertThrows(ServiceException.class,()->service.resolve(request(),1L,30L));
        assertEquals("库存初始化失败：名称规格单位已变化，请刷新后重试",error.getMessage());
    }
}
