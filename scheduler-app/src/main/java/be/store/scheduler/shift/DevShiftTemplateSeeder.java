package be.store.scheduler.shift;

import be.store.scheduler.employee.Skill;
import be.store.scheduler.employee.SkillRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.Map;

@Component
@Profile("dev")
public class DevShiftTemplateSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DevShiftTemplateSeeder.class);

    private final ShiftTemplateRepository templates;
    private final ShiftTemplateService templateService;
    private final SkillRepository skills;

    public DevShiftTemplateSeeder(ShiftTemplateRepository templates, ShiftTemplateService templateService,
                                  SkillRepository skills) {
        this.templates = templates;
        this.templateService = templateService;
        this.skills = skills;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (templates.count() > 0) {
            return;
        }
        templateService.create(form("Morning", "07:00", "13:00", 2, 3, Map.of("OPEN", 1)));
        templateService.create(form("Afternoon", "13:00", "17:00", 1, 2, Map.of()));
        templateService.create(form("Closing", "17:00", "22:00", 2, 3, Map.of("CLOSE", 1, "CASH_COUNT", 1, "BAKERY", 1)));
        log.info("Demo shift templates created");
    }

    private ShiftTemplateForm form(String name, String start, String end, int min, int max, Map<String, Integer> requires) {
        ShiftTemplateForm form = new ShiftTemplateForm();
        form.setName(name);
        form.setDays(EnumSet.allOf(DayOfWeek.class));
        form.setStartTime(LocalTime.parse(start));
        form.setEndTime(LocalTime.parse(end));
        form.setMinStaff(min);
        form.setMaxStaff(max);
        requires.forEach((code, count) -> {
            Skill skill = skills.findByCode(code).orElseThrow();
            form.getRequirements().put(skill.getId(), count);
        });
        return form;
    }
}
