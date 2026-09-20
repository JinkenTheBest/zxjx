package cn.iocoder.yudao.module.project.controller.admin.trace;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.trace.vo.ProjectQualityTraceReqVO;
import cn.iocoder.yudao.module.project.controller.admin.trace.vo.ProjectQualityTraceRespVO;
import cn.iocoder.yudao.module.project.service.trace.ProjectQualityTraceService;
import cn.iocoder.yudao.module.project.service.trace.dto.ProjectQualityTraceEventDTO;
import cn.iocoder.yudao.module.project.service.trace.dto.ProjectQualityTraceItemDTO;
import cn.iocoder.yudao.module.project.service.trace.dto.ProjectQualityTraceQueryDTO;
import cn.iocoder.yudao.module.project.service.trace.dto.ProjectQualityTraceResultDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.security.access.prepost.PreAuthorize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import javax.validation.Validation;
import javax.validation.Validator;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class ProjectQualityTraceControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectQualityTraceController controller;

    @Mock
    private ProjectQualityTraceService traceService;

    @Test
    void shouldQueryAndMapTracePage() {
        ProjectQualityTraceReqVO reqVO = new ProjectQualityTraceReqVO();
        reqVO.setProjectId(10L);
        reqVO.setPageNo(2);
        reqVO.setPageSize(20);
        ProjectQualityTraceQueryDTO query = ProjectQualityTraceQueryDTO.builder()
                .projectId(10L).pageNo(2).pageSize(20).build();
        ProjectQualityTraceEventDTO event = ProjectQualityTraceEventDTO.builder()
                .eventType("acceptance").eventId(101L).eventNo("ACC-1")
                .eventTime(LocalDateTime.of(2026, 7, 3, 0, 0)).acceptanceId(101L)
                .sourceAcceptanceId(100L).verifyAcceptanceId(102L)
                .processTaskIds(java.util.Arrays.asList(11L, 12L))
                .items(Collections.singletonList(ProjectQualityTraceItemDTO.builder()
                        .itemId(1001L).acceptanceId(101L).materialId(301L)
                        .quantity(new java.math.BigDecimal("40.0000")).build()))
                .relationScope("acceptance_batch").build();
        ProjectQualityTraceResultDTO trace = ProjectQualityTraceResultDTO.builder()
                .projectId(10L).projectCode("P-10").productName("Pump")
                .outboundBatchLinked(false).events(Collections.singletonList(event)).build();
        when(traceService.queryQualityTrace(eq(query)))
                .thenReturn(new PageResult<>(Collections.singletonList(trace), 1L));

        CommonResult<PageResult<ProjectQualityTraceRespVO>> result = controller.queryQualityTrace(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("P-10", result.getData().getList().get(0).getProjectCode());
        assertEquals(Boolean.FALSE, result.getData().getList().get(0).getOutboundBatchLinked());
        assertEquals("ACC-1", result.getData().getList().get(0).getEvents().get(0).getEventNo());
        assertEquals(100L, result.getData().getList().get(0).getEvents().get(0).getSourceAcceptanceId());
        assertEquals(102L, result.getData().getList().get(0).getEvents().get(0).getVerifyAcceptanceId());
        assertEquals(java.util.Arrays.asList(11L, 12L),
                result.getData().getList().get(0).getEvents().get(0).getProcessTaskIds());
        assertEquals(1001L, result.getData().getList().get(0).getEvents().get(0).getItems().get(0).getItemId());
    }

    @Test
    void shouldRequireAtLeastOneTraceCondition() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        assertFalse(validator.validate(new ProjectQualityTraceReqVO()).isEmpty());

        ProjectQualityTraceReqVO valid = new ProjectQualityTraceReqVO();
        valid.setCustomerName("Customer A");
        assertTrue(validator.validate(valid).isEmpty());

        ProjectQualityTraceReqVO tooShort = new ProjectQualityTraceReqVO();
        tooShort.setProductName("P");
        assertFalse(validator.validate(tooShort).isEmpty());

        ProjectQualityTraceReqVO wildcard = new ProjectQualityTraceReqVO();
        wildcard.setCustomerName("%x");
        assertFalse(validator.validate(wildcard).isEmpty());
    }

    @Test
    void shouldNotDeclareQueryOperationPermission() throws Exception {
        Method method = ProjectQualityTraceController.class.getMethod(
                "queryQualityTrace", ProjectQualityTraceReqVO.class);
        PreAuthorize annotation = method.getAnnotation(PreAuthorize.class);

        assertNull(annotation);
    }

    @Test
    void shouldSerializeQuantitiesAsStrings() throws Exception {
        JsonSerialize eventQuantity = ProjectQualityTraceRespVO.Event.class.getDeclaredField("quantity")
                .getAnnotation(JsonSerialize.class);
        JsonSerialize itemQuantity = ProjectQualityTraceRespVO.Item.class.getDeclaredField("quantity")
                .getAnnotation(JsonSerialize.class);

        assertEquals(ToStringSerializer.class, eventQuantity.using());
        assertEquals(ToStringSerializer.class, itemQuantity.using());
    }

}
