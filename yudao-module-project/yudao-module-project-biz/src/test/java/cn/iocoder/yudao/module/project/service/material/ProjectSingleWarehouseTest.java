package cn.iocoder.yudao.module.project.service.material;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class ProjectSingleWarehouseTest {
    @Test
    void keepsExplicitWarehouseCodeInsteadOfReplacingWithDefault() {
        assertEquals("WH-A", ProjectSingleWarehouse.normalize("WH-A"));
        assertEquals("WH-B", ProjectSingleWarehouse.normalize("WH-B"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "outsourcing:9", "OUTSOURCING:9"})
    void missingOrVirtualCodeIsNotPhysicalWarehouse(String code) {
        assertFalse(ProjectSingleWarehouse.isPhysical(code));
        assertThrows(RuntimeException.class, () -> ProjectSingleWarehouse.normalize(code));
    }
}
