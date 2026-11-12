package cn.iocoder.yudao.module.project.service.customer;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.customer.vo.ProjectCustomerSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.customer.vo.ProjectCustomerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.customer.ProjectCustomerDO;
import cn.iocoder.yudao.module.project.dal.mysql.customer.ProjectCustomerMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.DataAccessResourceFailureException;
import java.time.LocalDate;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.*;

class ProjectCustomerServiceImplTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectCustomerServiceImpl service;
    @Mock private ProjectCustomerMapper mapper;

    private ProjectCustomerSaveReqVO request() {
        ProjectCustomerSaveReqVO req = new ProjectCustomerSaveReqVO();
        req.setCustomerName("客户甲");
        req.setCustomerDate(LocalDate.of(2020, 1, 2));
        return req;
    }

    @Test
    void createPreservesBusinessDateAndDoesNotAcceptClientIdOrAudit() {
        ProjectCustomerSaveReqVO req = request();
        req.setId(999L);
        when(mapper.insert(any(ProjectCustomerDO.class))).thenAnswer(invocation -> {
            ProjectCustomerDO customer = invocation.getArgument(0);
            assertNull(customer.getId());
            assertNull(customer.getCreateTime());
            assertNull(customer.getTenantId());
            customer.setId(7L);
            return 1;
        });
        assertEquals(7L, service.createCustomer(req));
        ArgumentCaptor<ProjectCustomerDO> saved = ArgumentCaptor.forClass(ProjectCustomerDO.class);
        verify(mapper).insert(saved.capture());
        assertEquals(req.getCustomerDate(), saved.getValue().getCustomerDate());
        assertEquals("客户甲", saved.getValue().getCustomerName());
    }

    @Test
    void createRejectsExistingNameBeforeInsert() {
        when(mapper.selectByCustomerName("客户甲")).thenReturn(ProjectCustomerDO.builder().id(2L).build());
        assertEquals(CUSTOMER_NAME_DUPLICATE.getCode(),
                assertThrows(ServiceException.class, () -> service.createCustomer(request())).getCode());
        verify(mapper, never()).insert(any(ProjectCustomerDO.class));
    }

    @Test
    void updateRejectsOtherCustomerNameButAllowsOwnName() {
        ProjectCustomerSaveReqVO req = request();
        req.setId(7L);
        when(mapper.selectById(7L)).thenReturn(ProjectCustomerDO.builder().id(7L).build());
        when(mapper.selectByCustomerName("客户甲")).thenReturn(ProjectCustomerDO.builder().id(2L).build());
        assertEquals(CUSTOMER_NAME_DUPLICATE.getCode(),
                assertThrows(ServiceException.class, () -> service.updateCustomer(req)).getCode());
        verify(mapper, never()).updateById(any(ProjectCustomerDO.class));
        when(mapper.selectByCustomerName("客户甲")).thenReturn(ProjectCustomerDO.builder().id(7L).build());
        when(mapper.updateById(any(ProjectCustomerDO.class))).thenReturn(1);
        service.updateCustomer(req);
        ArgumentCaptor<ProjectCustomerDO> saved = ArgumentCaptor.forClass(ProjectCustomerDO.class);
        verify(mapper).updateById(saved.capture());
        assertEquals(req.getCustomerDate(), saved.getValue().getCustomerDate());
        assertNull(saved.getValue().getCreateTime());
        assertNull(saved.getValue().getCreator());
    }

    @Test
    void concurrentCreateDuplicateIsTranslated() {
        when(mapper.insert(any(ProjectCustomerDO.class))).thenThrow(new DuplicateKeyException("sql secret"));
        ServiceException error = assertThrows(ServiceException.class, () -> service.createCustomer(request()));
        assertEquals(CUSTOMER_NAME_DUPLICATE.getCode(), error.getCode());
        assertTrue(error.getMessage().contains("客户新增"));
        assertFalse(error.getMessage().contains("sql secret"));
    }

    @Test
    void concurrentUpdateDuplicateIsTranslated() {
        ProjectCustomerSaveReqVO req = request();
        req.setId(7L);
        when(mapper.selectById(7L)).thenReturn(ProjectCustomerDO.builder().id(7L).build());
        when(mapper.updateById(any(ProjectCustomerDO.class))).thenThrow(new DuplicateKeyException("sql secret"));
        ServiceException error = assertThrows(ServiceException.class, () -> service.updateCustomer(req));
        assertEquals(CUSTOMER_NAME_DUPLICATE.getCode(), error.getCode());
        assertTrue(error.getMessage().contains("客户编辑"));
    }

    @Test
    void missingCustomerAndLostUpdateNeverReportSuccess() {
        assertEquals(CUSTOMER_NOT_EXISTS.getCode(),
                assertThrows(ServiceException.class, () -> service.getCustomer(7L)).getCode());
        ProjectCustomerSaveReqVO req = request();
        req.setId(7L);
        assertEquals(CUSTOMER_NOT_EXISTS.getCode(),
                assertThrows(ServiceException.class, () -> service.updateCustomer(req)).getCode());
        when(mapper.selectById(7L)).thenReturn(ProjectCustomerDO.builder().id(7L).build());
        assertEquals(CUSTOMER_SAVE_FAILED.getCode(),
                assertThrows(ServiceException.class, () -> service.updateCustomer(req)).getCode());
    }

    @Test
    void zeroInsertAndMissingGeneratedIdNeverReportSuccess() {
        assertEquals(CUSTOMER_SAVE_FAILED.getCode(),
                assertThrows(ServiceException.class, () -> service.createCustomer(request())).getCode());
        when(mapper.insert(any(ProjectCustomerDO.class))).thenReturn(1);
        assertEquals(CUSTOMER_SAVE_FAILED.getCode(),
                assertThrows(ServiceException.class, () -> service.createCustomer(request())).getCode());
    }

    @Test
    void pageGetAndSimpleListReturnMapperData() {
        ProjectCustomerDO customer = ProjectCustomerDO.builder().id(7L).customerName("客户甲").build();
        when(mapper.selectById(7L)).thenReturn(customer);
        assertSame(customer, service.getCustomer(7L));
        ProjectCustomerPageReqVO req = new ProjectCustomerPageReqVO();
        PageResult<ProjectCustomerDO> page = new PageResult<>(Collections.singletonList(customer), 1L);
        when(mapper.selectPage(req)).thenReturn(page);
        assertSame(page, service.getCustomerPage(req));
        when(mapper.selectSimpleList()).thenReturn(Collections.singletonList(customer));
        assertEquals(7L, service.getCustomerSimpleList().get(0).getId());
    }

    @Test
    void serviceRejectsInvalidFieldsAndMissingUpdateIdBeforeDatabase() {
        assertThrows(ServiceException.class, () -> service.createCustomer(null));
        ProjectCustomerSaveReqVO req = request();
        req.setCustomerName(" ");
        assertThrows(ServiceException.class, () -> service.createCustomer(req));
        req.setCustomerName(String.join("", Collections.nCopies(256, "甲")));
        assertThrows(ServiceException.class, () -> service.createCustomer(req));
        req.setCustomerName("客户甲");
        req.setCustomerDate(null);
        assertThrows(ServiceException.class, () -> service.createCustomer(req));
        assertThrows(ServiceException.class, () -> service.updateCustomer(request()));
        assertThrows(ServiceException.class, () -> service.getCustomer(null));
        assertThrows(ServiceException.class, () -> service.getCustomer(0L));
        verifyNoInteractions(mapper);
    }

    @Test
    void databaseFailuresAreTranslatedWithoutLeakingDriverText() {
        DataAccessResourceFailureException db = new DataAccessResourceFailureException("driver secret");
        when(mapper.insert(any(ProjectCustomerDO.class))).thenThrow(db);
        ServiceException create = assertThrows(ServiceException.class, () -> service.createCustomer(request()));
        assertEquals(CUSTOMER_SAVE_FAILED.getCode(), create.getCode());
        assertTrue(create.getMessage().contains("客户新增"));
        assertFalse(create.getMessage().contains("driver secret"));
        when(mapper.selectById(7L)).thenReturn(ProjectCustomerDO.builder().id(7L).build());
        when(mapper.updateById(any(ProjectCustomerDO.class))).thenThrow(db);
        ProjectCustomerSaveReqVO req = request();
        req.setId(7L);
        assertEquals(CUSTOMER_SAVE_FAILED.getCode(),
                assertThrows(ServiceException.class, () -> service.updateCustomer(req)).getCode());
        when(mapper.selectById(7L)).thenThrow(db);
        assertEquals(CUSTOMER_QUERY_FAILED.getCode(),
                assertThrows(ServiceException.class, () -> service.getCustomer(7L)).getCode());
        when(mapper.selectByCustomerName("客户甲")).thenThrow(db);
        assertTrue(assertThrows(ServiceException.class, () -> service.createCustomer(request()))
                .getMessage().contains("客户新增"));
        when(mapper.selectPage(any(ProjectCustomerPageReqVO.class))).thenThrow(db);
        assertTrue(assertThrows(ServiceException.class, () -> service.getCustomerPage(new ProjectCustomerPageReqVO()))
                .getMessage().contains("客户分页查询"));
        when(mapper.selectSimpleList()).thenThrow(db);
        assertTrue(assertThrows(ServiceException.class, () -> service.getCustomerSimpleList())
                .getMessage().contains("客户简表查询"));
    }
}
