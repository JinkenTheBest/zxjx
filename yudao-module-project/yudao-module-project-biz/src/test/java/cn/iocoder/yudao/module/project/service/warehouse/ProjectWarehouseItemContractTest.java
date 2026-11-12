package cn.iocoder.yudao.module.project.service.warehouse;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.json.databind.NumberSerializer;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.*;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileMaterialRequisitionCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.ProjectPurchaseInboundItemDO;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import javax.validation.Validation;
import javax.validation.Validator;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class ProjectWarehouseItemContractTest {
    private static final long LARGE_ID = 9007199254740993L;
    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    static Stream<Arguments> requests() {
        return Stream.of(
                Arguments.of(ProjectPurchaseInboundSaveReqVO.class, ProjectPurchaseInboundSaveReqVO.Item.class),
                Arguments.of(ProjectProductInboundSaveReqVO.class, ProjectProductInboundSaveReqVO.Item.class),
                Arguments.of(ProjectProductOutboundSaveReqVO.class, ProjectProductOutboundSaveReqVO.Item.class),
                Arguments.of(ProjectMaterialRequisitionSaveReqVO.class, ProjectMaterialRequisitionSaveReqVO.Item.class),
                Arguments.of(ProjectMobileMaterialRequisitionCreateReqVO.class, ProjectMobileMaterialRequisitionCreateReqVO.Item.class));
    }

    static Stream<Arguments> storedItems() {
        return Stream.of(
                Arguments.of(ProjectPurchaseInboundItemDO.class, ProjectPurchaseInboundRespVO.Item.class),
                Arguments.of(ProjectProductInboundItemDO.class, ProjectProductInboundRespVO.Item.class),
                Arguments.of(ProjectProductOutboundItemDO.class, ProjectProductOutboundRespVO.Item.class),
                Arguments.of(ProjectMaterialRequisitionItemDO.class, ProjectMaterialRequisitionRespVO.Item.class));
    }

    @ParameterizedTest
    @MethodSource("requests")
    void missingWarehouseIsRejectedWithChineseBusinessNode(Class<?> parentType, Class<?> itemType) throws Exception {
        Object item = itemType.newInstance();
        assertNotNull(field(itemType, "warehouseId"), "明细必须声明warehouseId");
        assertTrue(VALIDATOR.validate(item).stream().anyMatch(v ->
                "warehouseId".equals(v.getPropertyPath().toString()) && v.getMessage().contains("明细")
                        && v.getMessage().contains("仓库")), "漏选仓库应有中文明细节点提示");
    }

    @ParameterizedTest
    @MethodSource("requests")
    void nonPositiveWarehouseCannotPassValidation(Class<?> parentType, Class<?> itemType) throws Exception {
        for (long id : Arrays.asList(0L, -1L)) {
            Object item = itemType.newInstance();
            set(item, "warehouseId", id);
            assertTrue(VALIDATOR.validate(item).stream().anyMatch(v ->
                    "warehouseId".equals(v.getPropertyPath().toString()) && v.getMessage().contains("大于零")));
        }
    }

    @ParameterizedTest
    @MethodSource("requests")
    void validLargeWarehouseIdNeedsNoClientCodeOrName(Class<?> parentType, Class<?> itemType) throws Exception {
        Object item = itemType.newInstance();
        set(item, "warehouseId", LARGE_ID);
        assertFalse(VALIDATOR.validate(item).stream().anyMatch(v -> "warehouseId".equals(v.getPropertyPath().toString())));
        assertNull(fieldOrNull(itemType, "warehouseCode"));
        assertNull(fieldOrNull(itemType, "warehouseName"));
    }

    @ParameterizedTest
    @MethodSource("requests")
    void parentRequestCascadesWarehouseValidation(Class<?> parentType, Class<?> itemType) throws Exception {
        Object request = parentType.newInstance();
        set(request, "items", Collections.singletonList(itemType.newInstance()));
        assertTrue(VALIDATOR.validate(request).stream().anyMatch(v ->
                "items[0].warehouseId".equals(v.getPropertyPath().toString())), "创建和草稿保存必须逐行校验仓库");
    }

    @ParameterizedTest
    @MethodSource("storedItems")
    void persistenceToResponsePreservesWarehouseAndAmounts(Class<?> storedType, Class<?> responseType) throws Exception {
        Object stored = storedType.newInstance();
        set(stored, "warehouseId", LARGE_ID);
        set(stored, "warehouseCode", "WH_SAMPLE");
        set(stored, "warehouseName", "物料库");
        set(stored, "qty", new BigDecimal("12.3456"));
        set(stored, "unitPrice", new BigDecimal("9.87"));
        set(stored, "amount", new BigDecimal("121.85"));
        Object response = BeanUtils.toBean(stored, responseType);
        for (String name : Arrays.asList("warehouseId", "warehouseCode", "warehouseName", "qty", "unitPrice", "amount")) {
            assertEquals(field(storedType, name).get(stored), field(responseType, name).get(response), name);
        }
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new SimpleModule().addSerializer(Long.class, NumberSerializer.INSTANCE));
        assertEquals(String.valueOf(LARGE_ID), mapper.readTree(mapper.writeValueAsString(response)).get("warehouseId").textValue());
    }

    @Test
    void mobileNestedConversionRetainsEachWarehouseId() throws Exception {
        ProjectMobileMaterialRequisitionCreateReqVO mobile = new ObjectMapper().readValue(
                "{\"items\":[{\"materialId\":1,\"qty\":1,\"warehouseId\":\"9007199254740993\"},"
                        + "{\"materialId\":1,\"qty\":2,\"warehouseId\":\"9007199254740994\"}]}",
                ProjectMobileMaterialRequisitionCreateReqVO.class);
        ProjectMaterialRequisitionSaveReqVO pc = BeanUtils.toBean(mobile, ProjectMaterialRequisitionSaveReqVO.class);
        assertEquals(2, pc.getItems().size());
        assertEquals(LARGE_ID, field(ProjectMaterialRequisitionSaveReqVO.Item.class, "warehouseId").get(pc.getItems().get(0)));
        assertEquals(LARGE_ID + 1, field(ProjectMaterialRequisitionSaveReqVO.Item.class, "warehouseId").get(pc.getItems().get(1)));
    }

    private static Field field(Class<?> type, String name) {
        Field result = fieldOrNull(type, name);
        assertNotNull(result, type.getSimpleName() + " 缺少 " + name);
        result.setAccessible(true);
        return result;
    }

    private static Field fieldOrNull(Class<?> type, String name) {
        try {
            return type.getDeclaredField(name);
        } catch (NoSuchFieldException absent) {
            return null;
        }
    }

    private static void set(Object value, String name, Object fieldValue) throws Exception {
        field(value.getClass(), name).set(value, fieldValue);
    }
}
