package cn.iocoder.yudao.module.project.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectMainFlowEnumBaselineTest {

    @Test
    void shouldDefineMainFlowStatusEnums() {
        assertStatuses(ProjectMainStatusEnum.ARRAYS, "draft", "opened", "technical_preparing",
                "technical_confirmed", "pending_dispatch", "dispatched", "producing", "pending_acceptance",
                "reworking", "pending_inbound", "partial_inbound", "pending_outbound", "partial_outbound",
                "delivered", "warranty", "completed", "cancelled", "voided");
        assertTrue(ProjectMainStatusEnum.isValid("opened"));
        assertFalse(ProjectMainStatusEnum.isValid("unknown"));

        assertStatuses(ProjectTechnicalPrepareStatusEnum.ARRAYS, "pending", "confirmed", "returned", "voided");
        assertTrue(ProjectTechnicalPrepareStatusEnum.isValid("confirmed"));

        assertStatuses(ProjectDispatchStatusEnum.ARRAYS, "pending_dispatch", "dispatched", "producing",
                "completed", "reassigned", "withdrawn");
        assertTrue(ProjectDispatchStatusEnum.isValid("reassigned"));

        assertStatuses(ProjectAcceptanceStatusEnum.ARRAYS, "pending", "processing", "qualified", "unqualified",
                "mixed", "voided");
        assertTrue(ProjectAcceptanceStatusEnum.isValid("unqualified"));

        assertStatuses(ProjectReworkStatusEnum.ARRAYS, "pending_rectification", "rectifying", "pending_recheck",
                "recheck_qualified", "recheck_unqualified", "voided");
        assertTrue(ProjectReworkStatusEnum.isValid("pending_recheck"));

        assertStatuses(ProjectInboundStatusEnum.ARRAYS, "draft", "confirmed", "partial_inbound", "reversed",
                "voided");
        assertTrue(ProjectInboundStatusEnum.isValid("reversed"));

        assertStatuses(ProjectOutboundStatusEnum.ARRAYS, "draft", "confirmed", "partial_outbound", "delivered",
                "signed", "reversed", "voided");
        assertTrue(ProjectOutboundStatusEnum.isValid("signed"));
    }

    @Test
    void shouldExtendApprovalStatusForMainFlowApprovalDocuments() {
        assertTrue(ProjectApprovalStatusEnum.isValid("draft"));
        assertTrue(ProjectApprovalStatusEnum.isValid("submitted"));
        assertTrue(ProjectApprovalStatusEnum.isValid("processing"));
        assertTrue(ProjectApprovalStatusEnum.isValid("approved"));
        assertTrue(ProjectApprovalStatusEnum.isValid("rejected"));
        assertTrue(ProjectApprovalStatusEnum.isValid("withdrawn"));
        assertTrue(ProjectApprovalStatusEnum.isValid("voided"));
        assertFalse(ProjectApprovalStatusEnum.isValid("unknown"));
    }

    @Test
    void shouldDefineMainFlowErrorCodes() throws Exception {
        assertErrorCode("PROJECT_STATUS_TRANSITION_INVALID");
        assertErrorCode("PROJECT_STATUS_PRECONDITION_FAILED");

        assertErrorCode("TECHNICAL_PREPARE_NOT_EXISTS");
        assertErrorCode("TECHNICAL_PREPARE_NO_DUPLICATE");
        assertErrorCode("TECHNICAL_PREPARE_STATUS_INVALID");

        assertErrorCode("DISPATCH_HISTORY_NOT_EXISTS");
        assertErrorCode("DISPATCH_ACTION_INVALID");

        assertErrorCode("ACCEPTANCE_RECORD_NOT_EXISTS");
        assertErrorCode("ACCEPTANCE_RECORD_NO_DUPLICATE");
        assertErrorCode("ACCEPTANCE_STATUS_INVALID");
        assertErrorCode("ACCEPTANCE_RESULT_INVALID");

        assertErrorCode("REWORK_RECORD_NOT_EXISTS");
        assertErrorCode("REWORK_RECORD_NO_DUPLICATE");
        assertErrorCode("REWORK_STATUS_INVALID");
        assertErrorCode("REWORK_ROUND_INVALID");

        assertErrorCode("STOCK_BALANCE_NOT_EXISTS");
        assertErrorCode("STOCK_BALANCE_DUPLICATE");
        assertErrorCode("STOCK_LEDGER_IDEMPOTENCY_DUPLICATE");

        assertErrorCode("DELIVERY_SIGNOFF_NOT_EXISTS");
        assertErrorCode("DELIVERY_SIGNOFF_NO_DUPLICATE");
        assertErrorCode("DELIVERY_SIGNOFF_STATUS_INVALID");

        assertErrorCode("PLAN_APPROVAL_NOT_EXISTS");
        assertErrorCode("PLAN_APPROVAL_NO_DUPLICATE");
        assertErrorCode("PLAN_APPROVAL_STATUS_INVALID");
        assertErrorCode("PLAN_APPROVAL_PROCESS_MISSING");

        assertErrorCode("ATTACHMENT_RECORD_NOT_EXISTS");
        assertErrorCode("ATTACHMENT_OBJECT_INVALID");

        assertErrorCode("OPERATION_LOG_NOT_EXISTS");
        assertErrorCode("OPERATION_ACTION_INVALID");

        assertErrorCode("PRINT_TEMPLATE_NOT_EXISTS");
        assertErrorCode("PRINT_TEMPLATE_CODE_DUPLICATE");
        assertErrorCode("PRINT_TEMPLATE_STATUS_INVALID");
    }

    @Test
    void shouldUseChineseMessagesForExistingDocumentErrors() {
        assertChinese(ErrorCodeConstants.PRODUCT_INBOUND_NOT_EXISTS);
        assertChinese(ErrorCodeConstants.PRODUCT_INBOUND_NO_DUPLICATE);
        assertChinese(ErrorCodeConstants.PRODUCT_INBOUND_STATUS_INVALID);
        assertChinese(ErrorCodeConstants.PRODUCT_INBOUND_ITEM_EMPTY);
        assertChinese(ErrorCodeConstants.PRODUCT_INBOUND_QUANTITY_INVALID);
        assertChinese(ErrorCodeConstants.PRODUCT_INBOUND_ACCEPTANCE_INVALID);
        assertChinese(ErrorCodeConstants.PRODUCT_INBOUND_ACCEPTANCE_QUANTITY_NOT_ENOUGH);
        assertChinese(ErrorCodeConstants.PRODUCT_OUTBOUND_NOT_EXISTS);
        assertChinese(ErrorCodeConstants.PRODUCT_OUTBOUND_NO_DUPLICATE);
        assertChinese(ErrorCodeConstants.PRODUCT_OUTBOUND_STATUS_INVALID);
        assertChinese(ErrorCodeConstants.PRODUCT_OUTBOUND_ITEM_EMPTY);
    }

    @Test
    void shouldExtendExistingEnumsForRevisedFlow() {
        assertEnumConstant(ProjectProcessStatusEnum.class, "PENDING_REVIEW", "getStatus", "pending_review");
        assertEnumConstant(ProjectAcceptanceResultEnum.class, "MIXED", "getResult", "mixed");
        assertEnumConstant(ProjectAcceptanceStatusEnum.class, "MIXED", "getStatus", "mixed");

        assertStatuses(ProjectAcceptanceResultEnum.ARRAYS, "qualified", "unqualified", "mixed");
        assertTrue(ProjectAcceptanceResultEnum.isValid("mixed"));
        assertTrue(ProjectAcceptanceStatusEnum.isValid("mixed"));
    }

    @Test
    void shouldDefineProcessHandoverStatusEnum() {
        assertReflectiveEnum("ProjectProcessHandoverStatusEnum", "getStatus",
                new String[]{"PENDING", "APPROVED", "REJECTED"},
                "pending", "approved", "rejected");
    }

    @Test
    void shouldDefineAcceptanceTypeEnum() {
        assertReflectiveEnum("ProjectAcceptanceTypeEnum", "getType",
                new String[]{"INITIAL", "REINSPECTION"},
                "initial", "reinspection");
    }

    @Test
    void shouldDefineAcceptanceProgressEnum() {
        assertReflectiveEnum("ProjectAcceptanceProgressEnum", "getProgress",
                new String[]{"PENDING", "PARTIAL", "COMPLETED"},
                "pending", "partial", "completed");
    }

    @Test
    void shouldDefineContractStatusEnum() {
        assertReflectiveEnum("ProjectContractStatusEnum", "getStatus",
                new String[]{"ACTIVE", "VOIDED"},
                "active", "voided");
        assertEquals("project_contract", ProjectBizTypeConstants.CONTRACT);
    }

    @Test
    void shouldDefineRevisedFlowErrorCodes() {
        ErrorCode[] errorCodes = {
                assertErrorCode("PROJECT_PRODUCT_QUANTITY_INVALID", 1_050_100_203),
                assertErrorCode("PROJECT_PRODUCT_QUANTITY_CHANGE_FORBIDDEN", 1_050_100_204),
                assertErrorCode("PROCESS_HANDOVER_REVIEW_NOT_EXISTS", 1_050_100_210),
                assertErrorCode("PROCESS_HANDOVER_NEXT_OWNER_MISSING", 1_050_100_211),
                assertErrorCode("PROCESS_HANDOVER_TASK_NOT_ADJACENT", 1_050_100_212),
                assertErrorCode("PROCESS_HANDOVER_REVIEWER_UNAUTHORIZED", 1_050_100_213),
                assertErrorCode("PROCESS_HANDOVER_STATUS_INVALID", 1_050_100_214),
                assertErrorCode("PROCESS_HANDOVER_REJECT_REASON_REQUIRED", 1_050_100_215),
                assertErrorCode("PROCESS_HANDOVER_DUPLICATE", 1_050_100_216),
                assertErrorCode("PROCESS_TASK_OPERATOR_UNAUTHORIZED", 1_050_100_217),
                assertErrorCode("PROCESS_TASK_FINAL_HANDOVER_ATTACHMENT_UNSUPPORTED", 1_050_100_218),
                assertErrorCode("ACCEPTANCE_BATCH_QUANTITY_INVALID", 1_050_400_304),
                assertErrorCode("ACCEPTANCE_BATCH_QUANTITY_OVERFLOW", 1_050_400_305),
                assertErrorCode("ACCEPTANCE_REINSPECTION_SOURCE_INVALID", 1_050_400_306),
                assertErrorCode("ACCEPTANCE_AVAILABLE_QUANTITY_NOT_ENOUGH", 1_050_400_307),
                assertErrorCode("ACCEPTANCE_SOURCE_PROJECT_MISMATCH", 1_050_400_308),
                assertErrorCode("ACCEPTANCE_FINAL_PROCESS_NOT_READY", 1_050_400_309),
                assertErrorCode("CONTRACT_NOT_EXISTS", 1_050_401_100),
                assertErrorCode("CONTRACT_NO_DUPLICATE", 1_050_401_101),
                assertErrorCode("CONTRACT_STATUS_INVALID", 1_050_401_102),
                assertErrorCode("CONTRACT_ORDER_ALREADY_BOUND", 1_050_401_103),
                assertErrorCode("CONTRACT_CHANGE_REASON_REQUIRED", 1_050_401_104),
                assertErrorCode("CONTRACT_NO_INVALID", 1_050_401_105),
                assertErrorCode("CONTRACT_FINANCIAL_FIELD_FORBIDDEN", 1_050_401_106)
        };
        assertEquals((long) errorCodes.length,
                Arrays.stream(errorCodes).map(ErrorCode::getCode).distinct().count(),
                "新版流程错误码必须唯一");
    }

    private static void assertStatuses(String[] actual, String... expected) {
        assertArrayEquals(expected, actual);
    }

    private static ErrorCode assertErrorCode(String fieldName) {
        ErrorCode errorCode = assertDoesNotThrow(
                () -> (ErrorCode) ErrorCodeConstants.class.getField(fieldName).get(null),
                "缺少错误码字段: " + fieldName);
        assertNotNull(errorCode.getCode());
        assertChinese(errorCode);
        return errorCode;
    }

    private static ErrorCode assertErrorCode(String fieldName, int expectedCode) {
        ErrorCode errorCode = assertErrorCode(fieldName);
        assertEquals(Integer.valueOf(expectedCode), errorCode.getCode(), fieldName);
        return errorCode;
    }

    private static void assertChinese(ErrorCode errorCode) {
        assertNotNull(errorCode.getMsg());
        assertFalse(errorCode.getMsg().trim().isEmpty(), String.valueOf(errorCode.getCode()));
        assertTrue(Arrays.stream(errorCode.getMsg().split(""))
                .anyMatch(ProjectMainFlowEnumBaselineTest::isChinese), errorCode.getMsg());
    }

    private static void assertEnumConstant(Class<?> enumClass, String constantName,
                                           String getterName, String expectedValue) {
        Object constant = assertDoesNotThrow(() -> enumClass.getField(constantName).get(null),
                enumClass.getSimpleName() + "." + constantName + " 不存在");
        Object actualValue = assertDoesNotThrow(() -> enumClass.getMethod(getterName).invoke(constant),
                enumClass.getSimpleName() + "." + constantName + " 无法读取值");
        assertEquals(expectedValue, actualValue);
        String[] arrays = (String[]) assertDoesNotThrow(() -> enumClass.getField("ARRAYS").get(null),
                enumClass.getSimpleName() + ".ARRAYS 不存在");
        assertTrue(Arrays.asList(arrays).contains(expectedValue));
    }

    private static void assertReflectiveEnum(String simpleClassName, String getterName, String[] expectedNames,
                                             String... expectedValues) {
        String className = ProjectMainFlowEnumBaselineTest.class.getPackage().getName() + "." + simpleClassName;
        Class<?> enumClass = assertDoesNotThrow(() -> Class.forName(className), "枚举不存在: " + className);
        assertTrue(enumClass.isEnum(), className);
        assertTrue(ArrayValuable.class.isAssignableFrom(enumClass), className);

        String[] actualNames = Arrays.stream(enumClass.getEnumConstants())
                .map(item -> ((Enum<?>) item).name())
                .toArray(String[]::new);
        assertArrayEquals(expectedNames, actualNames);
        Method valueGetter = assertDoesNotThrow(() -> enumClass.getMethod(getterName),
                simpleClassName + "." + getterName + " 不存在");
        String[] getterValues = Arrays.stream(enumClass.getEnumConstants())
                .map(item -> (String) assertDoesNotThrow(() -> valueGetter.invoke(item)))
                .toArray(String[]::new);
        assertStatuses(getterValues, expectedValues);
        String[] actualValues = (String[]) assertDoesNotThrow(() -> enumClass.getField("ARRAYS").get(null),
                simpleClassName + ".ARRAYS 不存在");
        assertStatuses(actualValues, expectedValues);
        String[] arrayValues = (String[]) assertDoesNotThrow(
                () -> enumClass.getMethod("array").invoke(enumClass.getEnumConstants()[0]),
                simpleClassName + ".array 无法读取");
        assertStatuses(arrayValues, expectedValues);

        Method isValid = assertDoesNotThrow(() -> enumClass.getMethod("isValid", String.class),
                simpleClassName + ".isValid 不存在");
        for (String expectedValue : expectedValues) {
            assertEquals(Boolean.TRUE,
                    assertDoesNotThrow(() -> isValid.invoke(null, expectedValue)),
                    simpleClassName + " 应接受 " + expectedValue);
        }
        assertEquals(Boolean.FALSE,
                assertDoesNotThrow(() -> isValid.invoke(null, new Object[]{null})),
                simpleClassName + " 应拒绝 null");
        assertEquals(Boolean.FALSE,
                assertDoesNotThrow(() -> isValid.invoke(null, "__invalid__")),
                simpleClassName + " 应拒绝未知值");
    }

    private static boolean isChinese(String value) {
        return value.codePoints().anyMatch(code -> code >= 0x4E00 && code <= 0x9FFF);
    }

}
