package cn.iocoder.yudao.module.project.service.print.adapter;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.delivery.ProjectDeliverySignoffMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectPrintLogisticsAdaptersTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectPrintInboundAdapter inboundAdapter;
    @InjectMocks
    private ProjectPrintOutboundAdapter outboundAdapter;
    @InjectMocks
    private ProjectPrintDeliverySignoffAdapter deliverySignoffAdapter;
    @InjectMocks
    private ProjectPrintPlanApprovalAdapter planApprovalAdapter;

    @Mock
    private ProjectProductInboundMapper inboundMapper;
    @Mock
    private ProjectProductOutboundMapper outboundMapper;
    @Mock
    private ProjectDeliverySignoffMapper deliverySignoffMapper;
    @Mock
    private ProjectPlanApprovalMapper planApprovalMapper;

    @Test
    void testInboundAdapter_objectCodeAndFixedFields() {
        assertEquals("project_product_inbound", inboundAdapter.getObjectCode());
        assertEquals(Arrays.asList("inboundNo", "projectId", "deliveryUnit", "inboundDate", "warehouseCode",
                        "totalQty", "status"),
                new ArrayList<>(inboundAdapter.getFixedFieldCodes()));
    }

    @Test
    void testInboundAdapter_loadsFieldsAndReturnsNullWhenMissing() {
        Map<String, Object> customData = customData();
        ProjectProductInboundDO inbound = ProjectProductInboundDO.builder()
                .id(11L)
                .inboundNo("IN-001")
                .projectId(101L)
                .deliveryUnit("供货单位")
                .inboundDate(LocalDate.of(2026, 7, 1))
                .warehouseCode("WH-01")
                .totalQty(new BigDecimal("12.5000"))
                .status("confirmed")
                .customData(customData)
                .build();
        when(inboundMapper.selectById(11L)).thenReturn(inbound);

        ProjectPrintFieldData data = inboundAdapter.loadFieldData(11L);

        assertFieldData(data, linkedMap(
                "inboundNo", "IN-001",
                "projectId", 101L,
                "deliveryUnit", "供货单位",
                "inboundDate", LocalDate.of(2026, 7, 1),
                "warehouseCode", "WH-01",
                "totalQty", new BigDecimal("12.5000"),
                "status", "confirmed"), customData);
        verify(inboundMapper).selectById(11L);

        when(inboundMapper.selectById(12L)).thenReturn(null);
        assertNull(inboundAdapter.loadFieldData(12L));
        verify(inboundMapper).selectById(12L);
    }

    @Test
    void testOutboundAdapter_objectCodeAndFixedFields() {
        assertEquals("project_product_outbound", outboundAdapter.getObjectCode());
        assertEquals(Arrays.asList("outboundNo", "projectId", "customerName", "outboundDate", "vehicleNo",
                        "warehouseCode", "totalQty", "signoffStatus", "status"),
                new ArrayList<>(outboundAdapter.getFixedFieldCodes()));
    }

    @Test
    void testOutboundAdapter_loadsFieldsAndReturnsNullWhenMissing() {
        Map<String, Object> customData = customData();
        ProjectProductOutboundDO outbound = ProjectProductOutboundDO.builder()
                .id(21L)
                .outboundNo("OUT-001")
                .projectId(101L)
                .customerName("客户甲")
                .outboundDate(LocalDate.of(2026, 7, 2))
                .vehicleNo("浙A12345")
                .warehouseCode("WH-02")
                .totalQty(new BigDecimal("8.0000"))
                .signoffStatus("pending")
                .status("confirmed")
                .customData(customData)
                .build();
        when(outboundMapper.selectById(21L)).thenReturn(outbound);

        ProjectPrintFieldData data = outboundAdapter.loadFieldData(21L);

        assertFieldData(data, linkedMap(
                "outboundNo", "OUT-001",
                "projectId", 101L,
                "customerName", "客户甲",
                "outboundDate", LocalDate.of(2026, 7, 2),
                "vehicleNo", "浙A12345",
                "warehouseCode", "WH-02",
                "totalQty", new BigDecimal("8.0000"),
                "signoffStatus", "pending",
                "status", "confirmed"), customData);
        verify(outboundMapper).selectById(21L);

        when(outboundMapper.selectById(22L)).thenReturn(null);
        assertNull(outboundAdapter.loadFieldData(22L));
        verify(outboundMapper).selectById(22L);
    }

    @Test
    void testDeliverySignoffAdapter_objectCodeAndFixedFields() {
        assertEquals("project_delivery_signoff", deliverySignoffAdapter.getObjectCode());
        assertEquals(Arrays.asList("signoffNo", "projectId", "outboundId", "customerName", "signoffUser",
                        "signoffDate", "status", "warrantyStartDate", "warrantyEndDate"),
                new ArrayList<>(deliverySignoffAdapter.getFixedFieldCodes()));
    }

    @Test
    void testDeliverySignoffAdapter_loadsFieldsAndReturnsNullWhenMissing() {
        Map<String, Object> customData = customData();
        ProjectDeliverySignoffDO signoff = ProjectDeliverySignoffDO.builder()
                .id(31L)
                .signoffNo("SIGN-001")
                .projectId(101L)
                .outboundId(21L)
                .customerName("客户甲")
                .signoffUser("张三")
                .signoffDate(LocalDate.of(2026, 7, 3))
                .status("signed")
                .warrantyStartDate(LocalDate.of(2026, 7, 4))
                .warrantyEndDate(LocalDate.of(2027, 7, 3))
                .customData(customData)
                .build();
        when(deliverySignoffMapper.selectById(31L)).thenReturn(signoff);

        ProjectPrintFieldData data = deliverySignoffAdapter.loadFieldData(31L);

        assertFieldData(data, linkedMap(
                "signoffNo", "SIGN-001",
                "projectId", 101L,
                "outboundId", 21L,
                "customerName", "客户甲",
                "signoffUser", "张三",
                "signoffDate", LocalDate.of(2026, 7, 3),
                "status", "signed",
                "warrantyStartDate", LocalDate.of(2026, 7, 4),
                "warrantyEndDate", LocalDate.of(2027, 7, 3)), customData);
        verify(deliverySignoffMapper).selectById(31L);

        when(deliverySignoffMapper.selectById(32L)).thenReturn(null);
        assertNull(deliverySignoffAdapter.loadFieldData(32L));
        verify(deliverySignoffMapper).selectById(32L);
    }

    @Test
    void testPlanApprovalAdapter_objectCodeAndFixedFields() {
        assertEquals("project_plan_approval", planApprovalAdapter.getObjectCode());
        assertEquals(Arrays.asList("planNo", "projectId", "planType", "status", "applicantUserId",
                        "applicantDeptId", "submitTime", "approveTime"),
                new ArrayList<>(planApprovalAdapter.getFixedFieldCodes()));
    }

    @Test
    void testPlanApprovalAdapter_loadsFieldsAndReturnsNullWhenMissing() {
        Map<String, Object> customData = customData();
        LocalDateTime submitTime = LocalDateTime.of(2026, 7, 4, 9, 30);
        LocalDateTime approveTime = LocalDateTime.of(2026, 7, 4, 11, 0);
        ProjectPlanApprovalDO approval = ProjectPlanApprovalDO.builder()
                .id(41L)
                .planNo("PLAN-001")
                .projectId(101L)
                .planType("delivery")
                .status("approved")
                .applicantUserId(201L)
                .applicantDeptId(301L)
                .submitTime(submitTime)
                .approveTime(approveTime)
                .customData(customData)
                .build();
        when(planApprovalMapper.selectById(41L)).thenReturn(approval);

        ProjectPrintFieldData data = planApprovalAdapter.loadFieldData(41L);

        assertFieldData(data, linkedMap(
                "planNo", "PLAN-001",
                "projectId", 101L,
                "planType", "delivery",
                "status", "approved",
                "applicantUserId", 201L,
                "applicantDeptId", 301L,
                "submitTime", submitTime,
                "approveTime", approveTime), customData);
        verify(planApprovalMapper).selectById(41L);

        when(planApprovalMapper.selectById(42L)).thenReturn(null);
        assertNull(planApprovalAdapter.loadFieldData(42L));
        verify(planApprovalMapper).selectById(42L);
    }

    private void assertFieldData(ProjectPrintFieldData data, Map<String, Object> expectedFixedFields,
            Map<String, Object> expectedCustomFields) {
        assertInstanceOf(LinkedHashMap.class, data.getFixedFields());
        assertEquals(expectedFixedFields, data.getFixedFields());
        assertSame(expectedCustomFields, data.getCustomFields());
    }

    private Map<String, Object> customData() {
        Map<String, Object> customData = new LinkedHashMap<>();
        customData.put("batch", "A-01");
        return customData;
    }

    private Map<String, Object> linkedMap(Object... keyValues) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            result.put((String) keyValues[i], keyValues[i + 1]);
        }
        return result;
    }

}
