package cn.iocoder.yudao.module.project.controller.admin.receipt;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Controller;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectReceiptRecordControllerTest {

    @Test
    void ordinaryReceiptRecordEndpointsAreNotRegistered() {
        ClassPathScanningCandidateComponentProvider scan = new ClassPathScanningCandidateComponentProvider(false);
        scan.addIncludeFilter(new AnnotationTypeFilter(Controller.class));

        assertTrue(scan.findCandidateComponents(getClass().getPackage().getName()).isEmpty());
    }

    @Test
    void ordinaryProjectResponseOmitsHistoricalReceiptAmount() {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .receivedAmount(new BigDecimal("20000.00"))
                .totalCostAmount(new BigDecimal("1000.00"))
                .build();
        ProjectBaseRespVO response = BeanUtils.toBean(project, ProjectBaseRespVO.class);

        JsonNode json = JsonUtils.getObjectMapper().valueToTree(response);
        assertFalse(json.has("receivedAmount"));
        assertTrue(json.hasNonNull("totalCostAmount"));
    }
}
