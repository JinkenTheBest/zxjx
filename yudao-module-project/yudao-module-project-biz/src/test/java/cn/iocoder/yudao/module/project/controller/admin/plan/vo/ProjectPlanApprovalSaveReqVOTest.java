package cn.iocoder.yudao.module.project.controller.admin.plan.vo;

import org.junit.jupiter.api.Test;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import javax.validation.ValidatorFactory;
import java.util.Arrays;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProjectPlanApprovalSaveReqVOTest {

    @Test
    void testTextLengthsMatchDatabaseColumns() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            ProjectPlanApprovalSaveReqVO reqVO = validReqVO();

            reqVO.setPlanNo(repeat('P', 65));
            assertSingleViolation(validator, reqVO, "planNo");
            reqVO.setPlanNo("P-001");

            reqVO.setPlanType(repeat('T', 51));
            assertSingleViolation(validator, reqVO, "planType");
            reqVO.setPlanType("material");

            reqVO.setContent(repeat('C', 2001));
            assertSingleViolation(validator, reqVO, "content");
            reqVO.setContent("采购维修材料");

            reqVO.setRemark(repeat('R', 501));
            assertSingleViolation(validator, reqVO, "remark");
        }
    }

    private static ProjectPlanApprovalSaveReqVO validReqVO() {
        ProjectPlanApprovalSaveReqVO reqVO = new ProjectPlanApprovalSaveReqVO();
        reqVO.setPlanNo("P-001");
        reqVO.setProjectId(1L);
        reqVO.setPlanType("material");
        reqVO.setContent("采购维修材料");
        reqVO.setRemark("一期计划");
        return reqVO;
    }

    private static void assertSingleViolation(Validator validator, ProjectPlanApprovalSaveReqVO reqVO,
            String propertyName) {
        Set<ConstraintViolation<ProjectPlanApprovalSaveReqVO>> violations = validator.validate(reqVO);
        assertEquals(1, violations.size());
        assertEquals(propertyName, violations.iterator().next().getPropertyPath().toString());
    }

    private static String repeat(char value, int count) {
        char[] values = new char[count];
        Arrays.fill(values, value);
        return new String(values);
    }

}
