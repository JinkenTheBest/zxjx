package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingCommandDedupDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVendorDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingCommandDedupMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingVendorMapper;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingDedupStatusEnum;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingVendorStatusEnum;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingVendorSaveDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingRequestHasher;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingStatePolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_IDEMPOTENCY_IN_PROGRESS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_VENDOR_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_VENDOR_REFERENCED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_VENDOR_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectOutsourcingVendorServiceImplTest extends BaseMockitoUnitTest {

    private static final Long VENDOR_ID = 10L;
    private static final Long OPERATOR_ID = 30L;
    private static final String DISABLE_ACTION = "DISABLE_VENDOR";
    private static final String DELETE_ACTION = "DELETE_VENDOR";
    private static final String VENDOR_BUSINESS_TYPE = "OUTSOURCING_VENDOR";
    private static final String DEFAULT_REQUEST_ID = "vendor-action-001";
    private static final String DISABLE_HASH = "disable-vendor-hash";
    private static final String DELETE_HASH = "delete-vendor-hash";

    @InjectMocks
    private ProjectOutsourcingVendorServiceImpl vendorService;

    @Mock
    private ProjectOutsourcingVendorMapper vendorMapper;
    @Mock
    private ProjectOutsourcingOrderMapper orderMapper;
    @Mock
    private ProjectOutsourcingCommandDedupMapper commandDedupMapper;
    @Mock
    private ProjectOutsourcingRequestHasher requestHasher;
    @Mock
    private ProjectOperationLogService operationLogService;
    @Spy
    private ProjectOutsourcingStatePolicy statePolicy = new ProjectOutsourcingStatePolicy();

    @Test
    void testCreateVendor_normalizesCodeAndNameAndDefaultsActive() {
        ProjectOutsourcingVendorSaveDTO request = saveRequest()
                .setVendorCode("\u2003 VENDOR-001 \u3000")
                .setName("\u00a0 精密加工厂 \u2003");
        doAnswer(invocation -> {
            ProjectOutsourcingVendorDO vendor = invocation.getArgument(0);
            vendor.setId(10L);
            return 1;
        }).when(vendorMapper).insert(any(ProjectOutsourcingVendorDO.class));

        Long id = vendorService.createVendor(request, 30L);

        assertEquals(10L, id);
        verify(vendorMapper).selectByVendorCode(eq("VENDOR-001"));
        ArgumentCaptor<ProjectOutsourcingVendorDO> captor =
                ArgumentCaptor.forClass(ProjectOutsourcingVendorDO.class);
        verify(vendorMapper).insert(captor.capture());
        ProjectOutsourcingVendorDO inserted = captor.getValue();
        assertEquals("VENDOR-001", inserted.getVendorCode());
        assertEquals("精密加工厂", inserted.getVendorName());
        assertEquals(ProjectOutsourcingVendorStatusEnum.ACTIVE.getStatus(), inserted.getStatus());
        assertEquals("张三", inserted.getContactName());
        assertEquals("13800000000", inserted.getContactPhone());
        assertEquals("91330100TEST", inserted.getTaxNumber());
        assertEquals(new BigDecimal("0.1300"), inserted.getDefaultTaxRate());
        assertEquals("长期合作", inserted.getRemark());
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(operationLogService).createOperationLog(logCaptor.capture());
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_outsourcing_vendor", log.getObjectCode());
        assertEquals(VENDOR_ID, log.getBizId());
        assertEquals("outsourcing_vendor_create", log.getActionType());
        assertEquals("新增外协供应商", log.getActionName());
        assertEquals(OPERATOR_ID, log.getOperatorUserId());
        assertEquals(Collections.emptyMap(), log.getBeforeSnapshot());
        assertEquals("VENDOR-001", log.getAfterSnapshot().get("vendorCode"));
        assertEquals(ProjectOutsourcingVendorStatusEnum.ACTIVE.getStatus(),
                log.getAfterSnapshot().get("status"));
    }

    @Test
    void testCreateVendor_logFailurePropagatesForTransactionalRollback() {
        doAnswer(invocation -> {
            ProjectOutsourcingVendorDO vendor = invocation.getArgument(0);
            vendor.setId(VENDOR_ID);
            return 1;
        }).when(vendorMapper).insert(any(ProjectOutsourcingVendorDO.class));
        doThrow(new IllegalStateException("operation log failed"))
                .when(operationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> vendorService.createVendor(saveRequest(), OPERATOR_ID));

        assertEquals("operation log failed", failure.getMessage());
        InOrder order = inOrder(vendorMapper, operationLogService);
        order.verify(vendorMapper).insert(any(ProjectOutsourcingVendorDO.class));
        order.verify(operationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testCreateVendor_rejectsMissingGeneratedIdBeforeOperationLog() {
        when(vendorMapper.insert(any(ProjectOutsourcingVendorDO.class))).thenReturn(1);

        assertServiceException(() -> vendorService.createVendor(saveRequest(), OPERATOR_ID),
                OUTSOURCING_PERSISTENCE_FAILED);

        verifyNoInteractions(operationLogService);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "\t", "\u00a0\u2003"})
    void testCreateVendor_rejectsBlankCodeBeforeMapper(String vendorCode) {
        ProjectOutsourcingVendorSaveDTO request = saveRequest().setVendorCode(vendorCode);

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.createVendor(request, 30L));

        assertEquals("vendorCode cannot be blank", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "\t", "\u00a0\u2003"})
    void testCreateVendor_rejectsBlankNameBeforeMapper(String name) {
        ProjectOutsourcingVendorSaveDTO request = saveRequest().setName(name);

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.createVendor(request, 30L));

        assertEquals("name cannot be blank", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    @Test
    void testCreateVendor_rejectsCodeOver64UnicodeCodePointsBeforeMapper() {
        ProjectOutsourcingVendorSaveDTO request = saveRequest().setVendorCode(supplementaryText(65));

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.createVendor(request, 30L));

        assertEquals("vendorCode cannot exceed 64 code points", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    @Test
    void testCreateVendor_rejectsNameOver200UnicodeCodePointsBeforeMapper() {
        ProjectOutsourcingVendorSaveDTO request = saveRequest().setName(supplementaryText(201));

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.createVendor(request, 30L));

        assertEquals("name cannot exceed 200 code points", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    @Test
    void testCreateVendor_rejectsNullDefaultTaxRateBeforeMapper() {
        ProjectOutsourcingVendorSaveDTO request = saveRequest().setDefaultTaxRate(null);

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.createVendor(request, OPERATOR_ID));

        assertEquals("defaultTaxRate cannot be null", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    @Test
    void testCreateVendor_rejectsNegativeDefaultTaxRateBeforeMapper() {
        ProjectOutsourcingVendorSaveDTO request = saveRequest().setDefaultTaxRate(new BigDecimal("-0.0001"));

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.createVendor(request, OPERATOR_ID));

        assertEquals("defaultTaxRate must be between 0 and 100", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    @Test
    void testCreateVendor_rejectsDefaultTaxRateOver100BeforeMapper() {
        ProjectOutsourcingVendorSaveDTO request = saveRequest().setDefaultTaxRate(new BigDecimal("100.0001"));

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.createVendor(request, OPERATOR_ID));

        assertEquals("defaultTaxRate must be between 0 and 100", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    @Test
    void testCreateVendor_rejectsDefaultTaxRateScaleOverFourBeforeMapper() {
        ProjectOutsourcingVendorSaveDTO request = saveRequest().setDefaultTaxRate(new BigDecimal("0.12345"));

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.createVendor(request, OPERATOR_ID));

        assertEquals("defaultTaxRate scale cannot exceed 4", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    @Test
    void testCreateVendor_rejectsContactNameOver100UnicodeCodePointsBeforeMapper() {
        ProjectOutsourcingVendorSaveDTO request = saveRequest().setContactName(supplementaryText(101));

        assertOptionalFieldTooLong(request, "contactName", 100);
    }

    @Test
    void testCreateVendor_rejectsContactPhoneOver64UnicodeCodePointsBeforeMapper() {
        ProjectOutsourcingVendorSaveDTO request = saveRequest().setContactPhone(supplementaryText(65));

        assertOptionalFieldTooLong(request, "contactPhone", 64);
    }

    @Test
    void testCreateVendor_rejectsTaxNumberOver64UnicodeCodePointsBeforeMapper() {
        ProjectOutsourcingVendorSaveDTO request = saveRequest().setTaxNumber(supplementaryText(65));

        assertOptionalFieldTooLong(request, "taxNumber", 64);
    }

    @Test
    void testCreateVendor_rejectsRemarkOver500UnicodeCodePointsBeforeMapper() {
        ProjectOutsourcingVendorSaveDTO request = saveRequest().setRemark(supplementaryText(501));

        assertOptionalFieldTooLong(request, "remark", 500);
    }

    @Test
    void testCreateVendor_rejectsTenantScopedDuplicateCode() {
        ProjectOutsourcingVendorSaveDTO request = saveRequest().setVendorCode(" VENDOR-001 ");
        when(vendorMapper.selectByVendorCode(eq("VENDOR-001")))
                .thenReturn(vendor(99L, ProjectOutsourcingVendorStatusEnum.ACTIVE.getStatus()));

        assertServiceException(() -> vendorService.createVendor(request, 30L),
                OUTSOURCING_VENDOR_CODE_DUPLICATE);

        verify(vendorMapper, never()).insert(any(ProjectOutsourcingVendorDO.class));
    }

    @Test
    void testCreateVendor_convertsTenantUniqueDatabaseConflict() {
        doThrow(new DuplicateKeyException("uk_outsourcing_vendor_code"))
                .when(vendorMapper).insert(any(ProjectOutsourcingVendorDO.class));

        assertServiceException(() -> vendorService.createVendor(saveRequest(), 30L),
                OUTSOURCING_VENDOR_CODE_DUPLICATE);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreateVendor_requiresExactlyOneInsertedRow(int actualRows) {
        when(vendorMapper.insert(any(ProjectOutsourcingVendorDO.class))).thenReturn(actualRows);

        assertServiceException(() -> vendorService.createVendor(saveRequest(), 30L),
                OUTSOURCING_PERSISTENCE_FAILED);
    }

    @Test
    void testCreateVendor_rejectsMissingOperatorBeforeMapper() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.createVendor(saveRequest(), null));

        assertEquals("operatorUserId cannot be null", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    @Test
    void testUpdateVendor_locksVendorNormalizesFieldsAndAllowsSameCodeOwner() {
        ProjectOutsourcingVendorDO existing = vendor(10L, ProjectOutsourcingVendorStatusEnum.ACTIVE.getStatus());
        ProjectOutsourcingVendorSaveDTO request = saveRequest().setId(10L)
                .setVendorCode("\u2003 VENDOR-002 \u3000")
                .setName("\u00a0 新供应商名称 \u2003");
        when(vendorMapper.selectByIdForUpdate(eq(10L))).thenReturn(existing);
        when(vendorMapper.selectByVendorCode(eq("VENDOR-002"))).thenReturn(existing);
        when(vendorMapper.updateById(any(ProjectOutsourcingVendorDO.class))).thenReturn(1);

        vendorService.updateVendor(request, 30L);

        InOrder order = inOrder(vendorMapper);
        order.verify(vendorMapper).selectByIdForUpdate(eq(10L));
        order.verify(vendorMapper).selectByVendorCode(eq("VENDOR-002"));
        ArgumentCaptor<ProjectOutsourcingVendorDO> captor =
                ArgumentCaptor.forClass(ProjectOutsourcingVendorDO.class);
        order.verify(vendorMapper).updateById(captor.capture());
        assertEquals(10L, captor.getValue().getId());
        assertEquals("VENDOR-002", captor.getValue().getVendorCode());
        assertEquals("新供应商名称", captor.getValue().getVendorName());
        assertEquals(ProjectOutsourcingVendorStatusEnum.ACTIVE.getStatus(), captor.getValue().getStatus());
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(operationLogService).createOperationLog(logCaptor.capture());
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_outsourcing_vendor", log.getObjectCode());
        assertEquals(VENDOR_ID, log.getBizId());
        assertEquals("outsourcing_vendor_update", log.getActionType());
        assertEquals("修改外协供应商", log.getActionName());
        assertEquals(OPERATOR_ID, log.getOperatorUserId());
        assertEquals("VENDOR-001", log.getBeforeSnapshot().get("vendorCode"));
        assertEquals("精密加工厂", log.getBeforeSnapshot().get("name"));
        assertEquals("VENDOR-002", log.getAfterSnapshot().get("vendorCode"));
        assertEquals("新供应商名称", log.getAfterSnapshot().get("name"));
    }

    @Test
    void testUpdateVendor_logFailurePropagatesForTransactionalRollback() {
        ProjectOutsourcingVendorSaveDTO request = saveRequest().setId(VENDOR_ID);
        when(vendorMapper.selectByIdForUpdate(VENDOR_ID))
                .thenReturn(vendor(VENDOR_ID, ProjectOutsourcingVendorStatusEnum.ACTIVE.getStatus()));
        when(vendorMapper.updateById(any(ProjectOutsourcingVendorDO.class))).thenReturn(1);
        doThrow(new IllegalStateException("operation log failed"))
                .when(operationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> vendorService.updateVendor(request, OPERATOR_ID));

        assertEquals("operation log failed", failure.getMessage());
        InOrder order = inOrder(vendorMapper, operationLogService);
        order.verify(vendorMapper).updateById(any(ProjectOutsourcingVendorDO.class));
        order.verify(operationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0L, -1L})
    void testUpdateVendor_rejectsInvalidVendorIdBeforeAnyDependencyCall(Long vendorId) {
        ProjectOutsourcingVendorSaveDTO request = saveRequest().setId(vendorId);

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.updateVendor(request, OPERATOR_ID));

        assertEquals("vendorId must be positive", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    @Test
    void testUpdateVendor_rejectsCodeOwnedByAnotherTenantVendor() {
        ProjectOutsourcingVendorSaveDTO request = saveRequest().setId(10L);
        when(vendorMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(vendor(10L, ProjectOutsourcingVendorStatusEnum.ACTIVE.getStatus()));
        when(vendorMapper.selectByVendorCode(eq("VENDOR-001")))
                .thenReturn(vendor(11L, ProjectOutsourcingVendorStatusEnum.ACTIVE.getStatus()));

        assertServiceException(() -> vendorService.updateVendor(request, 30L),
                OUTSOURCING_VENDOR_CODE_DUPLICATE);

        verify(vendorMapper, never()).updateById(any(ProjectOutsourcingVendorDO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateVendor_requiresExactlyOneUpdatedRow(int actualRows) {
        ProjectOutsourcingVendorSaveDTO request = saveRequest().setId(10L);
        when(vendorMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(vendor(10L, ProjectOutsourcingVendorStatusEnum.ACTIVE.getStatus()));
        when(vendorMapper.updateById(any(ProjectOutsourcingVendorDO.class))).thenReturn(actualRows);

        assertServiceException(() -> vendorService.updateVendor(request, 30L),
                OUTSOURCING_PERSISTENCE_FAILED);
    }

    @Test
    void testUpdateVendor_rejectsMissingOperatorBeforeMapper() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.updateVendor(saveRequest().setId(10L), null));

        assertEquals("operatorUserId cannot be null", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "\t", "\u00a0\u2003"})
    void testDisableVendor_rejectsBlankReasonBeforeAnyMapperCall(String reason) {
        ProjectOutsourcingActionDTO action = action(reason);

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.disableVendor(10L, action, 30L));

        assertEquals("reason cannot be blank", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    @Test
    void testDisableVendor_rejectsReasonOver500UnicodeCodePointsBeforeAnyMapperCall() {
        ProjectOutsourcingActionDTO action = action(supplementaryText(501));

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.disableVendor(10L, action, 30L));

        assertEquals("reason cannot exceed 500 code points", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    @Test
    void testDisableVendor_rejectsMissingOperatorBeforeAnyMapperCall() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.disableVendor(10L, action("业务调整"), null));

        assertEquals("operatorUserId cannot be null", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0L, -1L})
    void testDisableVendor_rejectsInvalidVendorIdBeforeAnyDependencyCall(Long vendorId) {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.disableVendor(vendorId, action("业务调整"), OPERATOR_ID));

        assertEquals("vendorId must be positive", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    @Test
    void testDisableVendor_locksVendorUpdatesStatusAndWritesCompleteOperationLog() {
        ProjectOutsourcingVendorDO existing = vendor(10L, ProjectOutsourcingVendorStatusEnum.ACTIVE.getStatus());
        ProjectOutsourcingCommandDedupDO[] insertedDedup = arrangeFreshActionDedup(
                DEFAULT_REQUEST_ID, DISABLE_ACTION, "业务调整", DISABLE_HASH);
        when(vendorMapper.selectByIdForUpdate(eq(10L))).thenReturn(existing);
        when(vendorMapper.updateById(any(ProjectOutsourcingVendorDO.class))).thenReturn(1);

        vendorService.disableVendor(10L, action("\u00a0 业务调整 \u2003"), 30L);

        ArgumentCaptor<ProjectOutsourcingVendorDO> updateCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingVendorDO.class);
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        Map<String, Object> expectedPayload = new LinkedHashMap<>();
        expectedPayload.put("vendorId", VENDOR_ID);
        expectedPayload.put("operatorUserId", OPERATOR_ID);
        expectedPayload.put("reason", "业务调整");
        InOrder order = inOrder(requestHasher, commandDedupMapper, vendorMapper, statePolicy, operationLogService);
        order.verify(requestHasher).hash(eq(expectedPayload));
        order.verify(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        order.verify(vendorMapper).selectByIdForUpdate(eq(10L));
        order.verify(statePolicy).validateVendorTransition(
                ProjectOutsourcingVendorStatusEnum.ACTIVE.getStatus(),
                ProjectOutsourcingVendorStatusEnum.DISABLED.getStatus());
        order.verify(vendorMapper).updateById(updateCaptor.capture());
        order.verify(commandDedupMapper).updatePendingToSucceeded(
                501L, VENDOR_ID, VENDOR_ID, mapOf("vendorId", VENDOR_ID));
        order.verify(operationLogService).createOperationLog(logCaptor.capture());

        assertEquals(10L, updateCaptor.getValue().getId());
        assertEquals(ProjectOutsourcingVendorStatusEnum.DISABLED.getStatus(), updateCaptor.getValue().getStatus());
        assertEquals(ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus(), insertedDedup[0].getStatus());
        assertEquals(VENDOR_ID, insertedDedup[0].getResultId());
        assertEquals(mapOf("vendorId", VENDOR_ID), insertedDedup[0].getResultJson());
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_outsourcing_vendor", log.getObjectCode());
        assertEquals(10L, log.getBizId());
        assertNull(log.getProjectId());
        assertEquals("outsourcing_vendor_disable", log.getActionType());
        assertEquals("停用外协供应商", log.getActionName());
        assertEquals("业务调整", log.getReason());
        assertEquals(30L, log.getOperatorUserId());
        assertEquals(ProjectOutsourcingVendorStatusEnum.ACTIVE.getStatus(),
                log.getBeforeSnapshot().get("status"));
        assertEquals(ProjectOutsourcingVendorStatusEnum.DISABLED.getStatus(),
                log.getAfterSnapshot().get("status"));
        assertEquals("VENDOR-001", log.getBeforeSnapshot().get("vendorCode"));
        assertEquals("精密加工厂", log.getAfterSnapshot().get("name"));
    }

    @Test
    void testDisableVendor_sameRequestAndPayloadIsIdempotentWithoutSecondMutationOrLog() {
        ProjectOutsourcingCommandDedupDO succeeded = succeededDedup(
                "disable-same", DISABLE_ACTION, DISABLE_HASH);
        when(requestHasher.hash(eq(actionPayload("业务调整"))))
                .thenReturn(DISABLE_HASH);
        doThrow(new DuplicateKeyException("uk_outsourcing_command_request"))
                .when(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("disable-same", DISABLE_ACTION))
                .thenReturn(succeeded);

        vendorService.disableVendor(VENDOR_ID,
                action("disable-same", "\u00a0 业务调整 \u2003"), OPERATOR_ID);

        InOrder order = inOrder(commandDedupMapper);
        order.verify(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        order.verify(commandDedupMapper).selectByRequestIdAndActionForUpdate("disable-same", DISABLE_ACTION);
        verify(commandDedupMapper, never()).updatePendingToSucceeded(any(), any(), any(), any());
        verifyNoInteractions(vendorMapper, orderMapper, operationLogService);
    }

    @Test
    void testDisableVendor_succeededReplayRejectsMismatchedBusinessId() {
        ProjectOutsourcingCommandDedupDO succeeded = succeededDedup(
                "disable-business-id-conflict", DISABLE_ACTION, DISABLE_HASH);
        succeeded.setBusinessId(99L);

        assertSucceededReplayConflict(succeeded, "disable-business-id-conflict");
    }

    @Test
    void testDisableVendor_succeededReplayRejectsMismatchedResultId() {
        ProjectOutsourcingCommandDedupDO succeeded = succeededDedup(
                "disable-result-id-conflict", DISABLE_ACTION, DISABLE_HASH);
        succeeded.setResultId(99L);

        assertSucceededReplayConflict(succeeded, "disable-result-id-conflict");
    }

    @Test
    void testDisableVendor_succeededReplayRejectsMismatchedResultJsonVendorId() {
        ProjectOutsourcingCommandDedupDO succeeded = succeededDedup(
                "disable-result-json-conflict", DISABLE_ACTION, DISABLE_HASH);
        succeeded.setResultJson(mapOf("vendorId", 99L));

        assertSucceededReplayConflict(succeeded, "disable-result-json-conflict");
    }

    @Test
    void testDisableVendor_succeededReplayRejectsFractionalResultJsonVendorId() {
        ProjectOutsourcingCommandDedupDO succeeded = succeededDedup(
                "disable-result-json-fraction", DISABLE_ACTION, DISABLE_HASH);
        succeeded.setResultJson(mapOf("vendorId", new BigDecimal("10.5")));

        assertSucceededReplayConflict(succeeded, "disable-result-json-fraction");
    }

    @Test
    void testDisableVendor_sameRequestWithDifferentPayloadFailsBeforeVendorLock() {
        ProjectOutsourcingCommandDedupDO succeeded = succeededDedup(
                "disable-conflict", DISABLE_ACTION, "persisted-different-hash");
        when(requestHasher.hash(eq(actionPayload("新的停用原因"))))
                .thenReturn(DISABLE_HASH);
        doThrow(new DuplicateKeyException("uk_outsourcing_command_request"))
                .when(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("disable-conflict", DISABLE_ACTION))
                .thenReturn(succeeded);

        assertServiceException(() -> vendorService.disableVendor(VENDOR_ID,
                        action("disable-conflict", "新的停用原因"), OPERATOR_ID),
                OUTSOURCING_IDEMPOTENCY_CONFLICT);

        InOrder order = inOrder(commandDedupMapper);
        order.verify(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        order.verify(commandDedupMapper).selectByRequestIdAndActionForUpdate("disable-conflict", DISABLE_ACTION);
        verify(commandDedupMapper, never()).updatePendingToSucceeded(any(), any(), any(), any());
        verifyNoInteractions(vendorMapper, orderMapper, operationLogService);
    }

    @Test
    void testDisableVendor_pendingRequestFailsInProgressBeforeVendorLock() {
        ProjectOutsourcingCommandDedupDO pending = ProjectOutsourcingCommandDedupDO.builder()
                .id(501L)
                .requestId("disable-pending")
                .action(DISABLE_ACTION)
                .businessType(VENDOR_BUSINESS_TYPE)
                .businessId(VENDOR_ID)
                .requestHash(DISABLE_HASH)
                .status(ProjectOutsourcingDedupStatusEnum.PENDING.getStatus())
                .build();
        when(requestHasher.hash(eq(actionPayload("业务调整"))))
                .thenReturn(DISABLE_HASH);
        doThrow(new DuplicateKeyException("uk_outsourcing_command_request"))
                .when(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate("disable-pending", DISABLE_ACTION))
                .thenReturn(pending);

        assertServiceException(() -> vendorService.disableVendor(VENDOR_ID,
                        action("disable-pending", "业务调整"), OPERATOR_ID),
                OUTSOURCING_IDEMPOTENCY_IN_PROGRESS);

        InOrder order = inOrder(commandDedupMapper);
        order.verify(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        order.verify(commandDedupMapper).selectByRequestIdAndActionForUpdate("disable-pending", DISABLE_ACTION);
        verify(commandDedupMapper, never()).updatePendingToSucceeded(any(), any(), any(), any());
        verifyNoInteractions(vendorMapper, orderMapper, operationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDisableVendor_dedupInsertMustAffectExactlyOneRowBeforeVendorLock(int actualRows) {
        ProjectOutsourcingActionDTO action = action("disable-insert-" + actualRows, "业务调整");
        when(requestHasher.hash(eq(actionPayload("业务调整"))))
                .thenReturn(DISABLE_HASH);
        when(commandDedupMapper.insert(any(ProjectOutsourcingCommandDedupDO.class))).thenReturn(actualRows);

        assertServiceException(() -> vendorService.disableVendor(VENDOR_ID, action, OPERATOR_ID),
                OUTSOURCING_PERSISTENCE_FAILED);

        verify(commandDedupMapper, never()).selectByRequestIdAndActionForUpdate(any(), any());
        verify(commandDedupMapper, never()).updatePendingToSucceeded(any(), any(), any(), any());
        verifyNoInteractions(vendorMapper, orderMapper, operationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDisableVendor_dedupCompletionMustAffectExactlyOneRowAndSuppressSuccessLog(int actualRows) {
        String requestId = "disable-complete-" + actualRows;
        arrangeFreshActionDedup(requestId, DISABLE_ACTION, "业务调整", DISABLE_HASH);
        when(commandDedupMapper.updatePendingToSucceeded(
                501L, VENDOR_ID, VENDOR_ID, mapOf("vendorId", VENDOR_ID))).thenReturn(actualRows);
        when(vendorMapper.selectByIdForUpdate(VENDOR_ID))
                .thenReturn(vendor(VENDOR_ID, ProjectOutsourcingVendorStatusEnum.ACTIVE.getStatus()));
        when(vendorMapper.updateById(any(ProjectOutsourcingVendorDO.class))).thenReturn(1);

        assertServiceException(() -> vendorService.disableVendor(VENDOR_ID,
                        action(requestId, "业务调整"), OPERATOR_ID),
                OUTSOURCING_PERSISTENCE_FAILED);

        verify(vendorMapper).selectByIdForUpdate(VENDOR_ID);
        verify(vendorMapper).updateById(any(ProjectOutsourcingVendorDO.class));
        verify(commandDedupMapper).updatePendingToSucceeded(
                501L, VENDOR_ID, VENDOR_ID, mapOf("vendorId", VENDOR_ID));
        verifyNoInteractions(operationLogService);
    }

    @Test
    void testDisableVendor_rejectsNonActiveStatusWithoutUpdateOrLog() {
        arrangeFreshActionDedup(DEFAULT_REQUEST_ID, DISABLE_ACTION, "业务调整", DISABLE_HASH);
        when(vendorMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(vendor(10L, ProjectOutsourcingVendorStatusEnum.DISABLED.getStatus()));

        assertServiceException(() -> vendorService.disableVendor(10L, action("业务调整"), 30L),
                OUTSOURCING_VENDOR_STATUS_INVALID);

        verify(vendorMapper, never()).updateById(any(ProjectOutsourcingVendorDO.class));
        verifyNoInteractions(operationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDisableVendor_requiresExactlyOneUpdatedRowBeforeSuccessLog(int actualRows) {
        arrangeFreshActionDedup(DEFAULT_REQUEST_ID, DISABLE_ACTION, "业务调整", DISABLE_HASH);
        when(vendorMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(vendor(10L, ProjectOutsourcingVendorStatusEnum.ACTIVE.getStatus()));
        when(vendorMapper.updateById(any(ProjectOutsourcingVendorDO.class))).thenReturn(actualRows);

        assertServiceException(() -> vendorService.disableVendor(10L, action("业务调整"), 30L),
                OUTSOURCING_PERSISTENCE_FAILED);

        verifyNoInteractions(operationLogService);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "\t", "\u00a0\u2003"})
    void testDeleteVendor_rejectsBlankReasonBeforeAnyMapperCall(String reason) {
        ProjectOutsourcingActionDTO action = action(reason);

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.deleteVendor(10L, action, 30L));

        assertEquals("reason cannot be blank", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    @Test
    void testDeleteVendor_rejectsReasonOver500UnicodeCodePointsBeforeAnyMapperCall() {
        ProjectOutsourcingActionDTO action = action(supplementaryText(501));

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.deleteVendor(10L, action, 30L));

        assertEquals("reason cannot exceed 500 code points", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    @Test
    void testDeleteVendor_rejectsMissingOperatorBeforeAnyMapperCall() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.deleteVendor(10L, action("重复资料"), null));

        assertEquals("operatorUserId cannot be null", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0L, -1L})
    void testDeleteVendor_rejectsInvalidVendorIdBeforeAnyDependencyCall(Long vendorId) {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.deleteVendor(vendorId, action("重复资料"), OPERATOR_ID));

        assertEquals("vendorId must be positive", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    @Test
    void testDeleteVendor_locksVendorThenRejectsHistoricalOrderReference() {
        arrangeFreshActionDedup(DEFAULT_REQUEST_ID, DELETE_ACTION, "重复资料", DELETE_HASH);
        when(vendorMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(vendor(10L, ProjectOutsourcingVendorStatusEnum.DISABLED.getStatus()));
        when(orderMapper.selectHistoricalCountByVendorId(eq(10L))).thenReturn(1L);

        assertServiceException(() -> vendorService.deleteVendor(10L, action("重复资料"), 30L),
                OUTSOURCING_VENDOR_REFERENCED);

        InOrder order = inOrder(vendorMapper, orderMapper);
        order.verify(vendorMapper).selectByIdForUpdate(eq(10L));
        order.verify(orderMapper).selectHistoricalCountByVendorId(eq(10L));
        verify(vendorMapper, never()).deleteById(any(Long.class));
        verifyNoInteractions(operationLogService);
    }

    @Test
    void testDeleteVendor_rejectsNullHistoricalReferenceCountWithoutSideEffects() {
        arrangeFreshActionDedup(DEFAULT_REQUEST_ID, DELETE_ACTION, "重复资料", DELETE_HASH);
        when(vendorMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(vendor(10L, ProjectOutsourcingVendorStatusEnum.DISABLED.getStatus()));
        when(orderMapper.selectHistoricalCountByVendorId(eq(10L))).thenReturn(null);

        assertServiceException(() -> vendorService.deleteVendor(10L, action("重复资料"), 30L),
                OUTSOURCING_PERSISTENCE_FAILED);

        verify(orderMapper).selectHistoricalCountByVendorId(eq(10L));
        verify(vendorMapper, never()).deleteById(any(Long.class));
        verify(commandDedupMapper, never()).updatePendingToSucceeded(any(), any(), any(), any());
        verifyNoInteractions(operationLogService);
    }

    @Test
    void testDeleteVendor_locksUnreferencedVendorDeletesAndWritesOperationLog() {
        ProjectOutsourcingVendorDO existing =
                vendor(10L, ProjectOutsourcingVendorStatusEnum.ACTIVE.getStatus());
        arrangeFreshActionDedup(DEFAULT_REQUEST_ID, DELETE_ACTION, "重复资料", DELETE_HASH);
        when(vendorMapper.selectByIdForUpdate(eq(10L))).thenReturn(existing);
        when(orderMapper.selectHistoricalCountByVendorId(eq(10L))).thenReturn(0L);
        when(vendorMapper.deleteById(eq(10L))).thenReturn(1);

        vendorService.deleteVendor(10L, action("\u2003 重复资料 \u3000"), 30L);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(vendorMapper, orderMapper, operationLogService);
        order.verify(vendorMapper).selectByIdForUpdate(eq(10L));
        order.verify(orderMapper).selectHistoricalCountByVendorId(eq(10L));
        order.verify(vendorMapper).deleteById(eq(10L));
        order.verify(operationLogService).createOperationLog(logCaptor.capture());

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_outsourcing_vendor", log.getObjectCode());
        assertEquals(10L, log.getBizId());
        assertEquals("outsourcing_vendor_delete", log.getActionType());
        assertEquals("删除外协供应商", log.getActionName());
        assertEquals("重复资料", log.getReason());
        assertEquals(30L, log.getOperatorUserId());
        assertEquals("VENDOR-001", log.getBeforeSnapshot().get("vendorCode"));
        assertEquals(Collections.singletonMap("deleted", true), log.getAfterSnapshot());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteVendor_requiresExactlyOneDeletedRowBeforeSuccessLog(int actualRows) {
        arrangeFreshActionDedup(DEFAULT_REQUEST_ID, DELETE_ACTION, "重复资料", DELETE_HASH);
        when(vendorMapper.selectByIdForUpdate(eq(10L)))
                .thenReturn(vendor(10L, ProjectOutsourcingVendorStatusEnum.ACTIVE.getStatus()));
        when(orderMapper.selectHistoricalCountByVendorId(eq(10L))).thenReturn(0L);
        when(vendorMapper.deleteById(eq(10L))).thenReturn(actualRows);

        assertServiceException(() -> vendorService.deleteVendor(10L, action("重复资料"), 30L),
                OUTSOURCING_PERSISTENCE_FAILED);

        verifyNoInteractions(operationLogService);
    }

    private static ProjectOutsourcingVendorSaveDTO saveRequest() {
        return ProjectOutsourcingVendorSaveDTO.builder()
                .vendorCode("VENDOR-001")
                .name("精密加工厂")
                .contactName("张三")
                .contactPhone("13800000000")
                .taxNumber("91330100TEST")
                .defaultTaxRate(new BigDecimal("0.1300"))
                .remark("长期合作")
                .build();
    }

    private static ProjectOutsourcingActionDTO action(String reason) {
        return action(DEFAULT_REQUEST_ID, reason);
    }

    private static ProjectOutsourcingActionDTO action(String requestId, String reason) {
        return ProjectOutsourcingActionDTO.builder()
                .requestId(requestId)
                .reason(reason)
                .build();
    }

    private static ProjectOutsourcingVendorDO vendor(Long id, String status) {
        return ProjectOutsourcingVendorDO.builder()
                .id(id)
                .vendorCode("VENDOR-001")
                .vendorName("精密加工厂")
                .status(status)
                .contactName("张三")
                .contactPhone("13800000000")
                .taxNumber("91330100TEST")
                .defaultTaxRate(new BigDecimal("0.1300"))
                .remark("长期合作")
                .build();
    }

    private ProjectOutsourcingCommandDedupDO[] arrangeFreshActionDedup(String requestId, String action,
                                                                        String reason, String requestHash) {
        ProjectOutsourcingCommandDedupDO[] inserted = new ProjectOutsourcingCommandDedupDO[1];
        when(requestHasher.hash(eq(actionPayload(reason))))
                .thenReturn(requestHash);
        when(commandDedupMapper.insert(any(ProjectOutsourcingCommandDedupDO.class))).thenAnswer(invocation -> {
            ProjectOutsourcingCommandDedupDO dedup = invocation.getArgument(0);
            assertEquals(requestId, dedup.getRequestId());
            assertEquals(action, dedup.getAction());
            assertEquals(VENDOR_BUSINESS_TYPE, dedup.getBusinessType());
            assertEquals(VENDOR_ID, dedup.getBusinessId());
            assertEquals(requestHash, dedup.getRequestHash());
            assertEquals(ProjectOutsourcingDedupStatusEnum.PENDING.getStatus(), dedup.getStatus());
            assertNull(dedup.getResultId());
            assertNull(dedup.getResultJson());
            dedup.setId(501L);
            inserted[0] = dedup;
            return 1;
        });
        lenient().when(commandDedupMapper.updatePendingToSucceeded(
                501L, VENDOR_ID, VENDOR_ID, mapOf("vendorId", VENDOR_ID))).thenReturn(1);
        return inserted;
    }

    private void assertOptionalFieldTooLong(ProjectOutsourcingVendorSaveDTO request,
                                            String fieldName, int maxCodePoints) {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> vendorService.createVendor(request, OPERATOR_ID));

        assertEquals(fieldName + " cannot exceed " + maxCodePoints + " code points", failure.getMessage());
        verifyNoInteractions(vendorMapper, orderMapper, commandDedupMapper, requestHasher, operationLogService);
    }

    private static ProjectOutsourcingCommandDedupDO succeededDedup(String requestId, String action,
                                                                    String requestHash) {
        return ProjectOutsourcingCommandDedupDO.builder()
                .id(501L)
                .requestId(requestId)
                .action(action)
                .businessType(VENDOR_BUSINESS_TYPE)
                .businessId(VENDOR_ID)
                .requestHash(requestHash)
                .status(ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus())
                .resultId(VENDOR_ID)
                .resultJson(mapOf("vendorId", VENDOR_ID))
                .build();
    }

    private void assertSucceededReplayConflict(ProjectOutsourcingCommandDedupDO succeeded, String requestId) {
        when(requestHasher.hash(eq(actionPayload("业务调整")))).thenReturn(DISABLE_HASH);
        doThrow(new DuplicateKeyException("uk_outsourcing_command_request"))
                .when(commandDedupMapper).insert(any(ProjectOutsourcingCommandDedupDO.class));
        when(commandDedupMapper.selectByRequestIdAndActionForUpdate(requestId, DISABLE_ACTION))
                .thenReturn(succeeded);

        assertServiceException(() -> vendorService.disableVendor(
                        VENDOR_ID, action(requestId, "业务调整"), OPERATOR_ID),
                OUTSOURCING_IDEMPOTENCY_CONFLICT);

        verifyNoInteractions(vendorMapper, orderMapper, operationLogService);
    }

    private static String supplementaryText(int codePointCount) {
        return String.join("", Collections.nCopies(codePointCount, "\uD83D\uDEE0"));
    }

    private static Map<String, Object> mapOf(Object... keyValues) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (int index = 0; index < keyValues.length; index += 2) {
            values.put((String) keyValues[index], keyValues[index + 1]);
        }
        return values;
    }

    private static Map<String, Object> actionPayload(String reason) {
        return mapOf("vendorId", VENDOR_ID, "operatorUserId", OPERATOR_ID, "reason", reason);
    }

}
