package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueItemDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Locale;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_QUANTITY_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_WAREHOUSE_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProjectOutsourcingIssueCommandValidatorTest {

    private static final Long OPERATOR_ID = 9L;

    private final ProjectOutsourcingIssueCommandValidator validator =
            new ProjectOutsourcingIssueCommandValidator();

    @Test
    void testValidateCreate_usesUnicodeCodePointsAndLocaleRootNormalization() {
        Locale originalLocale = Locale.getDefault();
        Locale.setDefault(new Locale("tr", "TR"));
        try {
            String boundaryIssueNo = repeat("\uD83D\uDE80", 64);
            ProjectOutsourcingIssueCreateDTO request = request(
                    "\u3000" + boundaryIssueNo + "\u3000", new BigDecimal("1.0000"),
                    "\u3000izmir-i\u3000");
            request.setRequestId("\u2002 request-1 \u2002");
            request.setRemark("\u00A0 Unicode remark \u00A0");

            validator.validateCreate(request, OPERATOR_ID);

            assertEquals(boundaryIssueNo, request.getIssueNo());
            assertEquals("request-1", request.getRequestId());
            assertEquals("Unicode remark", request.getRemark());
            assertEquals("IZMIR-I", request.getItems().get(0).getSourceWarehouseCode());
        } finally {
            Locale.setDefault(originalLocale);
        }
    }

    @Test
    void testValidateCreate_rejectsIssueNoAboveUnicodeCodePointLimit() {
        ProjectOutsourcingIssueCreateDTO request = request(
                repeat("\uD83D\uDE80", 65), new BigDecimal("1.0000"), "WH-A");

        assertThrows(IllegalArgumentException.class,
                () -> validator.validateCreate(request, OPERATOR_ID));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "-0.0001", "1.00000", "100000000000000.0000"})
    void testValidateCreate_rejectsInvalidQuantityWithDedicatedErrorCode(String quantity) {
        ProjectOutsourcingIssueCreateDTO request = request(
                "ISSUE-1", quantity == null ? null : new BigDecimal(quantity), "WH-A");

        assertServiceException(() -> validator.validateCreate(request, OPERATOR_ID),
                OUTSOURCING_QUANTITY_INVALID);
    }

    @Test
    void testValidateCreate_rejectsVirtualWarehouseCaseInsensitively() {
        ProjectOutsourcingIssueCreateDTO request = request(
                "ISSUE-1", new BigDecimal("1.0000"), "\u3000OuTsOuRcInG:7\u3000");

        assertServiceException(() -> validator.validateCreate(request, OPERATOR_ID),
                OUTSOURCING_WAREHOUSE_INVALID);
    }

    private static ProjectOutsourcingIssueCreateDTO request(String issueNo, BigDecimal quantity,
                                                             String sourceWarehouseCode) {
        return ProjectOutsourcingIssueCreateDTO.builder()
                .issueNo(issueNo)
                .orderId(101L)
                .requestId("request-1")
                .remark("remark")
                .items(Collections.singletonList(ProjectOutsourcingIssueItemDTO.builder()
                        .orderItemId(201L)
                        .quantity(quantity)
                        .sourceWarehouseCode(sourceWarehouseCode)
                        .build()))
                .build();
    }

    private static String repeat(String value, int count) {
        StringBuilder result = new StringBuilder(value.length() * count);
        for (int i = 0; i < count; i++) {
            result.append(value);
        }
        return result.toString();
    }

}
