package cn.iocoder.yudao.module.project.service.outsourcing.policy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectOutsourcingRequestHasherTest {

    private static final String FIXED_VECTOR_WITH_NULL =
            "751793851daedb0e73f69de8bfdef084cf84312a72b7158851b7cc3193e631e8";
    private static final String FIXED_VECTOR_MISSING_NULL =
            "992ee191c63e97eb0f99d4142f9debfcdf1f03eea416bc3b9d107d167b42304e";
    private static final String FIXED_VECTOR_REVERSED_LIST =
            "bfba78baa3bc1d746eee894c69200decdc64093bd3cdcfc6dadd3b53eaec9907";

    private final ProjectOutsourcingRequestHasher hasher = new ProjectOutsourcingRequestHasher();

    @Test
    void testHash_matchesFixedCanonicalVectorAcrossInstancesAndEquivalentRepresentations() {
        Map<String, Object> canonical = fixedVectorPayload(true, false);
        Map<String, Object> equivalent = equivalentFixedVectorPayload();

        assertEquals(FIXED_VECTOR_WITH_NULL, new ProjectOutsourcingRequestHasher().hash(canonical));
        assertEquals(FIXED_VECTOR_WITH_NULL, new ProjectOutsourcingRequestHasher().hash(equivalent));
    }

    @Test
    void testHash_matchesFixedVectorsForListOrderAndNullVersusMissing() {
        String missingNull = new ProjectOutsourcingRequestHasher().hash(fixedVectorPayload(false, false));
        String reversedList = new ProjectOutsourcingRequestHasher().hash(fixedVectorPayload(true, true));

        assertEquals(FIXED_VECTOR_MISSING_NULL, missingNull);
        assertEquals(FIXED_VECTOR_REVERSED_LIST, reversedList);
        assertNotEquals(FIXED_VECTOR_WITH_NULL, missingNull);
        assertNotEquals(FIXED_VECTOR_WITH_NULL, reversedList);
    }

    @Test
    void testHash_isStableForSamePayloadAndProducesSha256Hex() {
        Map<String, Object> request = request();

        String first = hasher.hash(request);
        String second = hasher.hash(request);

        assertEquals(first, second);
        assertTrue(first.matches("[0-9a-f]{64}"));
    }

    @Test
    void testHash_canonicalizesMapKeysTrimmedStringsAndDecimalScale() {
        Map<String, Object> first = request();
        Map<String, Object> second = new LinkedHashMap<>();
        second.put("items", normalizedItems());
        second.put("remark", " urgent order ");
        second.put("plannedEndDate", LocalDate.of(2026, 8, 31));
        second.put("plannedStartDate", LocalDate.of(2026, 8, 1));
        second.put("orderType", " PROCESSING ");
        second.put("vendorId", 31L);
        second.put("planApprovalId", 21L);
        second.put("projectId", 11L);
        second.put("orderNo", " OS-2026-001 ");

        assertEquals(hasher.hash(first), hasher.hash(second));
    }

    @ParameterizedTest(name = "changed field: {0}")
    @MethodSource("topLevelFieldMutations")
    void testHash_changesWhenAnyTopLevelFieldChanges(String fieldName,
                                                      Consumer<Map<String, Object>> mutation) {
        Map<String, Object> original = request();
        Map<String, Object> changed = request();
        mutation.accept(changed);

        assertNotEquals(hasher.hash(original), hasher.hash(changed), fieldName);
    }

    @ParameterizedTest(name = "changed item field: {0}")
    @MethodSource("itemFieldMutations")
    void testHash_changesWhenAnyOrderedItemFieldChanges(String fieldName,
                                                         Consumer<Map<String, Object>> mutation) {
        Map<String, Object> original = request();
        Map<String, Object> changed = request();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) changed.get("items");
        mutation.accept(items.get(0));

        assertNotEquals(hasher.hash(original), hasher.hash(changed), fieldName);
    }

    @Test
    void testHash_preservesItemOrder() {
        Map<String, Object> original = request();
        Map<String, Object> reordered = request();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) reordered.get("items");
        Collections.reverse(items);

        assertNotEquals(hasher.hash(original), hasher.hash(reordered));
    }

    @Test
    void testHash_handlesNullExplicitlyAndDistinguishesItFromMissingField() {
        String firstNullRootHash = hasher.hash(null);
        String secondNullRootHash = hasher.hash(null);
        Map<String, Object> explicitNull = request();
        explicitNull.put("remark", null);
        Map<String, Object> missing = request();
        missing.remove("remark");

        assertEquals(firstNullRootHash, secondNullRootHash);
        assertTrue(firstNullRootHash.matches("[0-9a-f]{64}"));
        assertNotEquals(firstNullRootHash, hasher.hash(Collections.emptyMap()));
        assertNotEquals(hasher.hash(explicitNull), hasher.hash(missing));
    }

    private static Stream<Arguments> topLevelFieldMutations() {
        return Stream.of(
                Arguments.of("orderNo", mutation("orderNo", "OS-2026-002")),
                Arguments.of("projectId", mutation("projectId", 12L)),
                Arguments.of("planApprovalId", mutation("planApprovalId", 22L)),
                Arguments.of("vendorId", mutation("vendorId", 32L)),
                Arguments.of("orderType", mutation("orderType", "REPAIR")),
                Arguments.of("plannedStartDate", mutation("plannedStartDate", LocalDate.of(2026, 8, 2))),
                Arguments.of("plannedEndDate", mutation("plannedEndDate", LocalDate.of(2026, 9, 1))),
                Arguments.of("remark", mutation("remark", "changed"))
        );
    }

    private static Stream<Arguments> itemFieldMutations() {
        return Stream.of(
                Arguments.of("itemRole", mutation("itemRole", "OUTPUT")),
                Arguments.of("materialId", mutation("materialId", 102L)),
                Arguments.of("plannedQuantity", mutation("plannedQuantity", new BigDecimal("11.0000"))),
                Arguments.of("settlementBasis", mutation("settlementBasis", "FIXED")),
                Arguments.of("taxIncludedUnitPrice", mutation("taxIncludedUnitPrice", new BigDecimal("9.51"))),
                Arguments.of("taxRate", mutation("taxRate", new BigDecimal("0.0900"))),
                Arguments.of("returnOfItemId", mutation("returnOfItemId", 1001L))
        );
    }

    private static Consumer<Map<String, Object>> mutation(String fieldName, Object value) {
        return target -> target.put(fieldName, value);
    }

    private static Map<String, Object> fixedVectorPayload(boolean includeNullable, boolean reverseItems) {
        Map<String, Object> firstMeta = new LinkedHashMap<>();
        firstMeta.put("beta", null);
        firstMeta.put("alpha", " \u2003ready\u202f");
        Map<String, Object> firstItem = new LinkedHashMap<>();
        firstItem.put("sku", "\u3000A-01\u00a0");
        firstItem.put("qty", new BigDecimal("1.2300"));
        firstItem.put("meta", firstMeta);

        Map<String, Object> secondMeta = new LinkedHashMap<>();
        secondMeta.put("beta", "\u00a0done ");
        secondMeta.put("alpha", "kept internal\u2003space");
        Map<String, Object> secondItem = new LinkedHashMap<>();
        secondItem.put("meta", secondMeta);
        secondItem.put("qty", new BigDecimal("2.000"));
        secondItem.put("sku", "\u202fB-02\u3000");

        List<Map<String, Object>> vectorItems = new ArrayList<>(Arrays.asList(firstItem, secondItem));
        if (reverseItems) {
            Collections.reverse(vectorItems);
        }

        Map<String, Object> nestedDetails = new LinkedHashMap<>();
        nestedDetails.put("quantity", new BigDecimal("12.34000"));
        nestedDetails.put("note", "\u00a0 ready \u2003");
        Map<String, Object> nested = new LinkedHashMap<>();
        nested.put("z", Arrays.asList(new BigDecimal("0.0000"), "\u3000line\u202f", null));
        nested.put("a", nestedDetails);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("title", "\u00a0\u2003\u5916\u534f \u03b1\u3000");
        payload.put("amount", new BigDecimal("1000.0000"));
        payload.put("nested", nested);
        payload.put("items", vectorItems);
        if (includeNullable) {
            payload.put("nullable", null);
        }
        return payload;
    }

    private static Map<String, Object> equivalentFixedVectorPayload() {
        Map<String, Object> firstMeta = new LinkedHashMap<>();
        firstMeta.put("alpha", "\u3000ready\u00a0");
        firstMeta.put("beta", null);
        Map<String, Object> firstItem = new LinkedHashMap<>();
        firstItem.put("meta", firstMeta);
        firstItem.put("qty", new BigDecimal("1.23"));
        firstItem.put("sku", " A-01 ");

        Map<String, Object> secondMeta = new LinkedHashMap<>();
        secondMeta.put("alpha", "kept internal\u2003space");
        secondMeta.put("beta", "\u202fdone\u3000");
        Map<String, Object> secondItem = new LinkedHashMap<>();
        secondItem.put("sku", " B-02 ");
        secondItem.put("qty", new BigDecimal("2"));
        secondItem.put("meta", secondMeta);

        Map<String, Object> nestedDetails = new LinkedHashMap<>();
        nestedDetails.put("note", " ready ");
        nestedDetails.put("quantity", new BigDecimal("12.34"));
        Map<String, Object> nested = new LinkedHashMap<>();
        nested.put("a", nestedDetails);
        nested.put("z", Arrays.asList(BigDecimal.ZERO, " line ", null));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("nullable", null);
        payload.put("items", Arrays.asList(firstItem, secondItem));
        payload.put("nested", nested);
        payload.put("amount", new BigDecimal("1000"));
        payload.put("title", " \u5916\u534f \u03b1 ");
        return payload;
    }

    private static Map<String, Object> request() {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("orderNo", "OS-2026-001");
        request.put("projectId", 11L);
        request.put("planApprovalId", 21L);
        request.put("vendorId", 31L);
        request.put("orderType", "PROCESSING");
        request.put("plannedStartDate", LocalDate.of(2026, 8, 1));
        request.put("plannedEndDate", LocalDate.of(2026, 8, 31));
        request.put("remark", "urgent order");
        request.put("items", items());
        return request;
    }

    private static List<Map<String, Object>> items() {
        List<Map<String, Object>> items = new ArrayList<>();
        items.add(item("INPUT", 101L, "10.0000", "PROCESSED_OUTPUT", "9.50", "0.1300", null));
        items.add(item("OUTPUT", 201L, "8.0000", "PROCESSED_OUTPUT", "12.00", "0.1300", null));
        return items;
    }

    private static List<Map<String, Object>> normalizedItems() {
        Map<String, Object> first = reversedItem(
                " INPUT ", 101L, "10", " PROCESSED_OUTPUT ", "9.500", "0.13", null);
        Map<String, Object> second = reversedItem(
                " OUTPUT ", 201L, "8", " PROCESSED_OUTPUT ", "12.0", "0.130", null);
        return Arrays.asList(first, second);
    }

    private static Map<String, Object> reversedItem(String itemRole, Long materialId, String plannedQuantity,
                                                     String settlementBasis, String unitPrice, String taxRate,
                                                     Long returnOfItemId) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("returnOfItemId", returnOfItemId);
        item.put("taxRate", new BigDecimal(taxRate));
        item.put("taxIncludedUnitPrice", new BigDecimal(unitPrice));
        item.put("settlementBasis", settlementBasis);
        item.put("plannedQuantity", new BigDecimal(plannedQuantity));
        item.put("materialId", materialId);
        item.put("itemRole", itemRole);
        return item;
    }

    private static Map<String, Object> item(String itemRole, Long materialId, String plannedQuantity,
                                             String settlementBasis, String unitPrice, String taxRate,
                                             Long returnOfItemId) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("itemRole", itemRole);
        item.put("materialId", materialId);
        item.put("plannedQuantity", new BigDecimal(plannedQuantity));
        item.put("settlementBasis", settlementBasis);
        item.put("taxIncludedUnitPrice", new BigDecimal(unitPrice));
        item.put("taxRate", new BigDecimal(taxRate));
        item.put("returnOfItemId", returnOfItemId);
        return item;
    }

}
