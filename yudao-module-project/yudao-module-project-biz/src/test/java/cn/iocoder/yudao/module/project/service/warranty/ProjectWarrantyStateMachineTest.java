package cn.iocoder.yudao.module.project.service.warranty;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProjectWarrantyStateMachineTest {

    private final ProjectWarrantyStateMachine stateMachine = new ProjectWarrantyStateMachine();

    @Test
    void startDerivesActiveWarrantyFromSignoffSource() {
        ProjectWarrantyStateMachine.State state = stateMachine.start(
                100L, 200L, LocalDate.of(2026, 8, 1), LocalDate.of(2027, 7, 31),
                LocalDate.of(2026, 8, 25));

        assertEquals(ProjectWarrantyStateMachine.WarrantyStatus.ACTIVE, state.getWarrantyStatus());
        assertEquals(ProjectWarrantyStateMachine.AfterSaleStatus.NONE, state.getAfterSaleStatus());
        assertEquals(100L, state.getProjectId());
        assertEquals(200L, state.getSignoffId());
        assertEquals(0, state.getHistory().size());
    }

    @Test
    void startDerivesExpiredWarrantyAfterEndDate() {
        ProjectWarrantyStateMachine.State state = stateMachine.start(
                100L, 200L, LocalDate.of(2026, 8, 1), LocalDate.of(2027, 7, 31),
                LocalDate.of(2027, 8, 1));

        assertEquals(ProjectWarrantyStateMachine.WarrantyStatus.EXPIRED, state.getWarrantyStatus());
    }

    @Test
    void openCaseCapturesResponsibleProblemAndAttachments() {
        ProjectWarrantyStateMachine.State initial = activeState();

        ProjectWarrantyStateMachine.State opened = stateMachine.openCase(initial, 300L, 301L,
                "设备无法启动", Arrays.asList("file-1", "file-2"),
                LocalDateTime.of(2026, 8, 25, 10, 0));

        assertEquals(ProjectWarrantyStateMachine.AfterSaleStatus.OPEN, opened.getAfterSaleStatus());
        assertEquals(301L, opened.getResponsibleUserId());
        assertEquals("设备无法启动", opened.getProblem());
        assertEquals(Arrays.asList("file-1", "file-2"), opened.getAttachmentRefs());
        assertEquals(1, opened.getHistory().size());
        assertEquals("OPEN_CASE", opened.getHistory().get(0).getAction());
    }

    @Test
    void caseLifecyclePreservesHandlingHistoryAndMovesThroughStates() {
        ProjectWarrantyStateMachine.State opened = stateMachine.openCase(activeState(), 300L, 301L,
                "设备无法启动", Collections.singletonList("file-1"),
                LocalDateTime.of(2026, 8, 25, 10, 0));
        ProjectWarrantyStateMachine.State processing = stateMachine.startHandling(opened, 302L,
                "已定位电源模块", Collections.singletonList("diagnosis-1"),
                LocalDateTime.of(2026, 8, 25, 11, 0));
        ProjectWarrantyStateMachine.State resolved = stateMachine.resolve(processing, 302L,
                "已更换电源模块", Collections.singletonList("result-1"),
                LocalDateTime.of(2026, 8, 25, 12, 0));
        ProjectWarrantyStateMachine.State closed = stateMachine.close(resolved, 300L,
                LocalDateTime.of(2026, 8, 25, 13, 0));

        assertEquals(ProjectWarrantyStateMachine.AfterSaleStatus.CLOSED, closed.getAfterSaleStatus());
        assertEquals(2, closed.getHandlingRecords().size());
        assertEquals("已定位电源模块", closed.getHandlingRecords().get(0).getContent());
        assertEquals("已更换电源模块", closed.getHandlingRecords().get(1).getContent());
        assertEquals(4, closed.getHistory().size());
        assertEquals("CLOSE_CASE", closed.getHistory().get(3).getAction());
    }

    @Test
    void invalidTransitionAndInvalidInputFailLoud() {
        ProjectWarrantyStateMachine.State initial = activeState();

        assertThrows(IllegalArgumentException.class,
                () -> stateMachine.start(null, 200L, LocalDate.of(2026, 8, 1),
                        LocalDate.of(2027, 7, 31), LocalDate.of(2026, 8, 25)));
        assertThrows(IllegalArgumentException.class,
                () -> stateMachine.openCase(initial, 300L, null, "问题", Collections.emptyList(),
                        LocalDateTime.of(2026, 8, 25, 10, 0)));
        assertThrows(IllegalStateException.class,
                () -> stateMachine.startHandling(initial, 302L, "处理", Collections.emptyList(),
                        LocalDateTime.of(2026, 8, 25, 11, 0)));
    }

    @Test
    void restoreCopiesAttachmentReferencesAndExposesImmutableState() {
        List<String> sourceAttachments = new ArrayList<>(Collections.singletonList("file-1"));

        ProjectWarrantyStateMachine.State restored = ProjectWarrantyStateMachine.restore(
                100L, 200L, LocalDate.of(2026, 8, 1), LocalDate.of(2027, 7, 31),
                ProjectWarrantyStateMachine.WarrantyStatus.ACTIVE,
                ProjectWarrantyStateMachine.AfterSaleStatus.NONE, null, null,
                sourceAttachments, Collections.emptyList(), Collections.emptyList());

        sourceAttachments.add("file-2");

        assertEquals(Collections.singletonList("file-1"), restored.getAttachmentRefs());
        assertThrows(UnsupportedOperationException.class,
                () -> restored.getAttachmentRefs().add("file-3"));
    }

    private ProjectWarrantyStateMachine.State activeState() {
        return stateMachine.start(100L, 200L, LocalDate.of(2026, 8, 1),
                LocalDate.of(2027, 7, 31), LocalDate.of(2026, 8, 25));
    }
}
