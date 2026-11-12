package cn.iocoder.yudao.module.project.service.process;

import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class ProjectProcessOverduePolicyTest {
    private final LocalDate plan = LocalDate.of(2026, 9, 20);
    @Test void unfinishedUsesCurrentBusinessDateAndDueDayIsZero() {
        assertEquals(0L, ProjectProcessOverduePolicy.days(plan, "pending", null, plan.minusDays(1)));
        assertEquals(0L, ProjectProcessOverduePolicy.days(plan, "in_progress", null, plan));
        assertEquals(2L, ProjectProcessOverduePolicy.days(plan, "paused", null, plan.plusDays(2)));
    }
    @Test void completedDelayStopsAtActualCompletionDay() {
        assertEquals(1L, ProjectProcessOverduePolicy.days(plan, "finished", plan.plusDays(1).atTime(0, 0), plan.plusDays(10)));
        assertEquals(1L, ProjectProcessOverduePolicy.days(plan, "finished", plan.plusDays(1).atTime(23, 59), plan.plusMonths(2)));
        assertEquals(0L, ProjectProcessOverduePolicy.days(plan, "finished", plan.minusDays(1).atTime(23, 59), plan.plusDays(2)));
        assertEquals(0L, ProjectProcessOverduePolicy.days(plan, "finished", plan.atTime(23, 59), plan.plusDays(2)));
    }
    @Test void crossesMonthAndLeapDayByCalendarDays() {
        assertEquals(2L, ProjectProcessOverduePolicy.days(LocalDate.of(2028,2,28), "in_progress", null, LocalDate.of(2028,3,1)));
    }
    @Test void unknownHistoricalDatesAreNotMisreportedAsOnTime() {
        assertNull(ProjectProcessOverduePolicy.days(null, "in_progress", null, plan));
        assertNull(ProjectProcessOverduePolicy.days(plan, "finished", null, plan.plusDays(2)));
    }
}
