package be.store.scheduler.scheduling;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditLogRepository;
import be.store.scheduler.auth.InviteService;
import be.store.scheduler.availability.AvailabilityService;
import be.store.scheduler.availability.AvailabilityService.Actor;
import be.store.scheduler.employee.Employee;
import be.store.scheduler.employee.Role;
import be.store.scheduler.schedule.ScheduleWeek;
import be.store.scheduler.schedule.ScheduleWeekRepository;
import be.store.scheduler.schedule.ScheduleWeekService;
import be.store.scheduler.schedule.ShiftAssignment;
import be.store.scheduler.schedule.ShiftAssignmentRepository;
import be.store.scheduler.schedule.WeekStatus;
import be.store.scheduler.scheduling.io.WeekFiles;
import be.store.scheduler.scheduling.model.SchedulingInput;
import be.store.scheduler.support.CapturingMailService;
import be.store.scheduler.support.IntegrationTest;
import be.store.scheduler.support.MutableClock;
import be.store.scheduler.support.Sessions;
import be.store.scheduler.support.TestUsers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class GenerationIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    MutableClock clock;
    @Autowired
    InviteService invites;
    @Autowired
    CapturingMailService mails;
    @Autowired
    AvailabilityService availability;
    @Autowired
    ScheduleWeekService weekService;
    @Autowired
    ScheduleWeekRepository weeks;
    @Autowired
    GenerationService generation;
    @Autowired
    ShiftAssignmentRepository assignments;
    @Autowired
    AuditLogRepository auditLog;

    @BeforeEach
    void beforeTheDeadline() {
        clock.setLocal(LocalDate.of(2027, 5, 3).atTime(9, 0));
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private ScheduleWeek weekWithTeam(LocalDate monday) {
        ScheduleWeek week = weekService.create(monday);
        Employee opener = TestUsers.create(invites, mails, "Opal", Role.SENIOR_STUDENT, Set.of("OPEN", "CLOSE"));
        Employee closer = TestUsers.create(invites, mails, "Cleo", Role.STUDENT, Set.of("CLOSE", "OPEN"));
        Employee middle = TestUsers.create(invites, mails, "Mo", Role.STUDENT, Set.of());
        for (int d = 0; d < 7; d++) {
            LocalDate date = monday.plusDays(d);
            LocalTime opens = d < 5 ? LocalTime.of(5, 30) : LocalTime.of(6, 30);
            if (d % 2 == 0) {
                availability.addRange(Actor.manager(1L), opener.getId(), date, opens, LocalTime.of(13, 0), false, false);
                availability.addRange(Actor.manager(1L), closer.getId(), date, LocalTime.of(13, 0), null, false, false);
            } else {
                availability.addRange(Actor.manager(1L), closer.getId(), date, opens, LocalTime.of(13, 0), false, false);
                availability.addRange(Actor.manager(1L), opener.getId(), date, LocalTime.of(13, 0), null, false, false);
            }
            availability.addRange(Actor.manager(1L), middle.getId(), date, LocalTime.of(10, 0), LocalTime.of(16, 0), true, false);
        }
        return week;
    }

    @Test
    void generatingStoresADraftThatCoversTheWeekAndIsLogged() throws Exception {
        LocalDate monday = LocalDate.of(2027, 5, 10);
        ScheduleWeek week = weekWithTeam(monday);

        SolverRun run = generation.generateNow(week.getId(), null);

        assertThat(run.hasSchedule()).as(run.getDiagnostics()).isTrue();
        List<ShiftAssignment> shifts = assignments.findByWeekIdOrderByDateAscStartTimeAsc(week.getId());
        assertThat(shifts).isNotEmpty().allMatch(a -> a.getSource() == ShiftAssignment.Source.SOLVER);
        assertThat(shifts).allSatisfy(a -> assertThat(a.minutes()).isBetween(180, 510));
        assertThat(weeks.findById(week.getId()).orElseThrow().getStatus()).isEqualTo(WeekStatus.DRAFT);
        assertThat(auditLog.findByActionOrderByIdAsc(AuditAction.SCHEDULE_GENERATED))
                .anyMatch(e -> e.getTargetId().equals(week.getId().toString()) && e.getActorName().equals("System"));

        MockHttpSession admin = Sessions.admin(mvc);
        mvc.perform(get("/admin/weeks/{id}", week.getId()).session(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Draft schedule")))
                .andExpect(content().string(containsString("How it was decided")))
                .andExpect(content().string(containsString("Opal Tester")));
    }

    @Test
    void generateButtonRunsInTheBackgroundAndThePageRefreshesWhenDone() throws Exception {
        LocalDate monday = LocalDate.of(2027, 5, 17);
        ScheduleWeek week = weekWithTeam(monday);
        MockHttpSession admin = Sessions.admin(mvc);

        mvc.perform(post("/admin/weeks/{id}/generate", week.getId()).session(admin).with(csrf()))
                .andExpect(redirectedUrl("/admin/weeks/" + week.getId()));

        String refresh = null;
        for (int i = 0; i < 60 && refresh == null; i++) {
            MvcResult result = mvc.perform(get("/admin/weeks/{id}/run-status", week.getId()).session(admin)
                    .header("HX-Request", "true")).andReturn();
            refresh = result.getResponse().getHeader("HX-Refresh");
            if (refresh == null) {
                Thread.sleep(500);
            }
        }
        assertThat(refresh).isEqualTo("true");
        assertThat(assignments.findByWeekIdOrderByDateAscStartTimeAsc(week.getId())).isNotEmpty();
    }

    @Test
    void solverInputCanBeDownloadedAndReadByTheCommandLineTool() throws Exception {
        LocalDate monday = LocalDate.of(2027, 5, 24);
        ScheduleWeek week = weekWithTeam(monday);
        MockHttpSession admin = Sessions.admin(mvc);

        MvcResult result = mvc.perform(get("/admin/weeks/{id}/solver-input.json", week.getId()).session(admin))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(result.getResponse().getHeader("Content-Disposition")).contains("week-21-2027.json");

        SchedulingInput input = new WeekFiles().load(new ByteArrayInputStream(
                result.getResponse().getContentAsString().getBytes(StandardCharsets.UTF_8)));
        assertThat(input.days()).hasSize(7);
        assertThat(input.days().getFirst().opensAt()).isEqualTo(LocalTime.of(5, 30));
        assertThat(input.employees()).anyMatch(e -> e.name().equals("Mo Tester") && e.submitted());
    }

    @Test
    void studentsCannotGenerateOrDownload() throws Exception {
        TestUsers.LoggedIn student = TestUsers.student(mvc, invites, mails, "Sneaky", Set.of());
        ScheduleWeek week = weekService.create(LocalDate.of(2027, 5, 31));

        mvc.perform(post("/admin/weeks/{id}/generate", week.getId()).session(student.session()).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/admin/weeks/{id}/solver-input.json", week.getId()).session(student.session()))
                .andExpect(status().isForbidden());
    }
}
