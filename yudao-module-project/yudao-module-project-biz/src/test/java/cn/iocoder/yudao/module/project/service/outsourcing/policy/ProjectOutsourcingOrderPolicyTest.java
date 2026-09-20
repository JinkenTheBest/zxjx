package cn.iocoder.yudao.module.project.service.outsourcing.policy;

import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import org.junit.jupiter.api.Test;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ProjectOutsourcingOrderPolicyTest {

    private final ProjectOutsourcingOrderPolicy policy = new ProjectOutsourcingOrderPolicy();

    @Test
    void testValidateAction_countsRequestIdByUnicodeCodePoint() {
        String requestId = repeatCodePoint(0x1F680, 100);
        ProjectOutsourcingActionDTO action = action(requestId);

        policy.validateAndNormalizeAction(1L, action, 2L, true);

        assertEquals(requestId, action.getRequestId());
    }

    @Test
    void testValidateAction_rejectsMoreThanOneHundredUnicodeCodePoints() {
        ProjectOutsourcingActionDTO action = action(repeatCodePoint(0x1F680, 101));

        assertServiceException(() -> policy.validateAndNormalizeAction(1L, action, 2L, true),
                OUTSOURCING_ORDER_STATUS_INVALID);
    }

    private static ProjectOutsourcingActionDTO action(String requestId) {
        return ProjectOutsourcingActionDTO.builder()
                .requestId(requestId)
                .reason("valid reason")
                .build();
    }

    private static String repeatCodePoint(int codePoint, int count) {
        StringBuilder value = new StringBuilder();
        for (int i = 0; i < count; i++) {
            value.appendCodePoint(codePoint);
        }
        return value.toString();
    }

}
