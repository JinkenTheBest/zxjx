package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectDashboardWarningAssemblerTest {

    private final ProjectDashboardWarningAssembler assembler = new ProjectDashboardWarningAssembler();

    @Test
    void warnsAtThirtyPercentBufferButNotAboveItEvenWithOldWarningFlag() {
        assertEquals(1L, assembler.buildWarningList(Collections.singletonList(material("78")))
                .getTotalWarningCount());
        ProjectMaterialDO recovered = material("78.0001");
        recovered.setWarningLevel("high");
        assertTrue(assembler.buildWarningList(Collections.singletonList(recovered)).getWarningList().isEmpty());
    }

    @Test
    void missingThresholdOrAvailableQuantityDoesNotInventAWarning() {
        ProjectMaterialDO missingThreshold = material("0");
        missingThreshold.setSafeStock(null);
        ProjectMaterialDO missingAvailable = material("0");
        missingAvailable.setAvailableStock(null);
        assertTrue(assembler.buildWarningList(Arrays.asList(missingThreshold, missingAvailable))
                .getWarningList().isEmpty());
    }

    @Test
    void keepsActualShortageSeparateFromEarlyWarningBuffer() {
        assertEquals("medium", assembler.buildWarningList(Collections.singletonList(material("60")))
                .getWarningList().get(0).getWarningLevel());
        assertEquals("high", assembler.buildWarningList(Collections.singletonList(material("59")))
                .getWarningList().get(0).getWarningLevel());
        assertEquals(0, assembler.buildWarningList(Collections.singletonList(material("59")))
                .getWarningList().get(0).getStockGap().compareTo(BigDecimal.ONE));
    }

    private ProjectMaterialDO material(String available) {
        ProjectMaterialDO material = new ProjectMaterialDO();
        material.setId(1L);
        material.setSafeStock(new BigDecimal("60"));
        material.setAvailableStock(new BigDecimal(available));
        material.setCurrentStock(new BigDecimal("100"));
        return material;
    }
}
