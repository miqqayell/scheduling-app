package be.store.scheduler.scheduling.validation;

import be.store.scheduler.scheduling.model.DayPlan;
import be.store.scheduler.scheduling.model.EmployeeData;
import be.store.scheduler.scheduling.model.Gap;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.scheduling.model.Shift;
import be.store.scheduler.scheduling.time.DayGrid;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class CoverageCheck {

    private CoverageCheck() {
    }

    public static List<Gap> gaps(SchedulingInput input, List<Shift> shifts) {
        Map<String, EmployeeData> employees = input.employeesById();
        List<Gap> gaps = new ArrayList<>();
        for (DayPlan day : input.days()) {
            DayGrid grid = new DayGrid(day, input.settings().slotMinutes());
            List<Shift> dayShifts = shifts.stream().filter(s -> s.date().equals(day.date())).toList();

            Gap open = null;
            for (DayGrid.Slot slot : grid.slots()) {
                int planned = (int) dayShifts.stream().filter(s -> s.covers(slot.start(), slot.end())).count();
                if (planned < slot.needed()) {
                    if (open != null && open.needed() == slot.needed() && open.planned() == planned) {
                        open = new Gap(day.date(), open.start(), slot.end(), Gap.Kind.NOT_ENOUGH_PEOPLE, slot.needed(), planned, null);
                    } else {
                        if (open != null) {
                            gaps.add(open);
                        }
                        open = new Gap(day.date(), slot.start(), slot.end(), Gap.Kind.NOT_ENOUGH_PEOPLE, slot.needed(), planned, null);
                    }
                } else if (open != null) {
                    gaps.add(open);
                    open = null;
                }
            }
            if (open != null) {
                gaps.add(open);
            }

            skillGap(day.openingSkill(), grid.first(), dayShifts, employees, Gap.Kind.NO_OPENER, day, gaps);
            skillGap(day.closingSkill(), grid.last(), dayShifts, employees, Gap.Kind.NO_CLOSER, day, gaps);
        }
        return gaps;
    }

    private static void skillGap(String skill, DayGrid.Slot slot, List<Shift> dayShifts, Map<String, EmployeeData> employees,
                                 Gap.Kind kind, DayPlan day, List<Gap> gaps) {
        if (skill == null || slot.needed() == 0) {
            return;
        }
        boolean present = dayShifts.stream()
                .filter(s -> s.covers(slot.start(), slot.end()))
                .map(s -> employees.get(s.employeeId()))
                .anyMatch(e -> e != null && e.hasSkill(skill));
        if (!present) {
            gaps.add(new Gap(day.date(), slot.start(), slot.end(), kind, 1, 0, skill));
        }
    }
}
