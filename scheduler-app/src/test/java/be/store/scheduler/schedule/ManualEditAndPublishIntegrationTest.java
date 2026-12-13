package be.store.scheduler.schedule;

import be.store.scheduler.auth.InviteService;
import be.store.scheduler.availability.AvailabilityService;
import be.store.scheduler.availability.AvailabilityService.Actor;
import be.store.scheduler.availability.AvailabilitySlotRepository;
import be.store.scheduler.employee.Employee;
import be.store.scheduler.employee.Role;
import be.store.scheduler.employee.Skill;
import be.store.scheduler.employee.SkillRepository;
import be.store.scheduler.mail.OutgoingMail;
import be.store.scheduler.rules.CoverageRule;
import be.store.scheduler.rules.CoverageRuleRepository;
import be.store.scheduler.scheduling.GenerationService;
import be.store.scheduler.scheduling.SolverRun;
import be.store.scheduler.scheduling.SolverRunRepository;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ManualEditAndPublishIntegrationTest {

    private static final LocalTime OPEN = LocalTime.of(5, 30);
    private static final LocalTime CLOSE = LocalTime.of(21, 0);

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
    AvailabilitySlotRepository slots;
    @Autowired
    ScheduleWeekService weekService;
    @Autowired
    ScheduleWeekRepository weeks;
    @Autowired
    ScheduleEditService edits;
    @Autowired
    GenerationService generation;
    @Autowired
    SolverRunRepository runs;
    @Autowired
    ShiftAssignmentRepository assignments;
    @Autowired
    CoverageRuleRepository coverageRules;
    @Autowired
    SkillRepository skills;

    MockHttpSession admin;

    @BeforeEach
    void setUp() throws Exception {
        clock.setLocal(LocalDate.of(2027, 6, 1).atTime(9, 0));
        admin = Sessions.admin(mvc);
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private Employee person(String name, Set<String> skills) {
        return TestUsers.create(invites, mails, name, Role.STUDENT, skills);
    }

    private void available(Employee e, LocalDate date, LocalTime from, LocalTime to) {
        availability.addRange(Actor.manager(1L), e.getId(), date, from, to, false, false);
    }

    private List<ShiftAssignment> shiftsOf(ScheduleWeek week, Employee e) {
        return assignments.findByWeekIdOrderByDateAscStartTimeAsc(week.getId()).stream()
                .filter(a -> a.getEmployeeId().equals(e.getId())).toList();
    }

    private String dayUrl(ScheduleWeek week, LocalDate date) {
        return "/admin/weeks/" + week.getId() + "/days/" + date;
    }

    private MockHttpServletRequestBuilder addShift(ScheduleWeek week, LocalDate date, Employee e, String start, String end) {
        return post(dayUrl(week, date) + "/shifts").session(admin).with(csrf())
                .param("employeeId", e.getId().toString()).param("start", start).param("end", end);
    }

    private List<OutgoingMail> waitForMails(Employee e, String subject) throws InterruptedException {
        for (int i = 0; i < 50; i++) {
            List<OutgoingMail> found = mails.sentTo(e.getEmail()).stream().filter(m -> m.subject().contains(subject)).toList();
            if (!found.isEmpty()) {
                return found;
            }
            Thread.sleep(100);
        }
        return List.of();
    }

    @Test
    void handMadeChangesSurviveRegenerating() throws Exception {
        LocalDate monday = LocalDate.of(2027, 6, 7);
        ScheduleWeek week = weekService.create(monday);
        Employee early = person("Early", Set.of("OPEN"));
        Employee late = person("Late", Set.of("CLOSE"));
        Employee spare = person("Spare", Set.of("OPEN", "CLOSE"));
        available(early, monday, OPEN, LocalTime.of(14, 0));
        available(late, monday, LocalTime.of(12, 0), CLOSE);
        available(spare, monday, OPEN, CLOSE);
        assertThat(edits.add(week.getId(), early.getId(), monday, OPEN, LocalTime.of(12, 30), false).saved()).isTrue();
        assertThat(edits.add(week.getId(), late.getId(), monday, LocalTime.of(12, 30), CLOSE, false).saved()).isTrue();
        edits.remove(week.getId(), shiftsOf(week, late).getFirst().getId());

        SolverRun run = generation.generateNow(week.getId(), null);

        assertThat(run.hasSchedule()).as(run.getDiagnostics()).isTrue();
        assertThat(shiftsOf(week, early)).singleElement().satisfies(s -> {
            assertThat(s.isLocked()).isTrue();
            assertThat(s.getEndTime()).isEqualTo(LocalTime.of(12, 30));
        });
        assertThat(shiftsOf(week, late)).as("removed by hand, so not planned again").isEmpty();
        assertThat(shiftsOf(week, spare)).isNotEmpty();

        mvc.perform(get(dayUrl(week, monday)).session(admin)).andExpect(status().isOk())
                .andExpect(content().string(containsString("You removed this person")));
        mvc.perform(post(dayUrl(week, monday) + "/removals/" + late.getId() + "/undo").session(admin).with(csrf()))
                .andExpect(redirectedUrl(dayUrl(week, monday)));
        mvc.perform(get(dayUrl(week, monday)).session(admin))
                .andExpect(content().string(not(containsString("You removed this person"))));
    }

    @Test
    void breakingARuleNeedsConfirmationAndTheWeeklyMaximumIsNeverBroken() throws Exception {
        LocalDate monday = LocalDate.of(2027, 6, 14);
        ScheduleWeek week = weekService.create(monday);
        Employee dora = person("Dora", Set.of());
        available(dora, monday, LocalTime.of(15, 0), CLOSE);

        mvc.perform(addShift(week, monday, dora, "13:00", "21:00"))
                .andExpect(redirectedUrl(dayUrl(week, monday)))
                .andExpect(flash().attributeExists("pending"));
        assertThat(shiftsOf(week, dora)).isEmpty();

        mvc.perform(addShift(week, monday, dora, "13:00", "21:00").param("anyway", "true"))
                .andExpect(flash().attribute("flashKey", "edit.flash.added"));
        assertThat(shiftsOf(week, dora)).hasSize(1);
        mvc.perform(get(dayUrl(week, monday)).session(admin))
                .andExpect(content().string(allOf(containsString("Broken by hand"), containsString("not available for the whole shift"))));

        mvc.perform(addShift(week, monday.plusDays(1), dora, "13:00", "21:00").param("anyway", "true"))
                .andExpect(flash().attribute("flashKey", "edit.flash.added"));
        mvc.perform(addShift(week, monday.plusDays(2), dora, "13:00", "21:00").param("anyway", "true"))
                .andExpect(flash().attribute("flashKey", "edit.error.cap"));
        assertThat(shiftsOf(week, dora)).hasSize(2);

        mvc.perform(addShift(week, monday, dora, "05:30", "09:00"))
                .andExpect(flash().attribute("flashKey", "edit.error.sameDay"));
        mvc.perform(addShift(week, monday.plusDays(3), dora, "04:00", "09:00"))
                .andExpect(flash().attribute("flashKey", "edit.error.times"));
    }

    @Test
    void publishingInformsEveryoneAndLaterChangesOnlyTheAffectedPerson() throws Exception {
        LocalDate monday = LocalDate.of(2027, 6, 21);
        ScheduleWeek week = weekService.create(monday);
        Employee vera = person("Vera", Set.of("OPEN"));
        Employee wout = person("Wout", Set.of("CLOSE"));
        available(vera, monday, OPEN, LocalTime.of(14, 0));
        available(wout, monday, LocalTime.of(13, 0), CLOSE);
        edits.add(week.getId(), vera.getId(), monday, OPEN, LocalTime.of(14, 0), false);
        edits.add(week.getId(), wout.getId(), monday, LocalTime.of(13, 0), CLOSE, false);
        MockHttpSession veraSession = Sessions.logIn(mvc, vera.getEmail(), TestUsers.PASSWORD);

        mvc.perform(get("/my-shifts").param("week", monday.toString()).session(veraSession))
                .andExpect(content().string(not(containsString("05:30 – 14:00"))));

        mvc.perform(post("/admin/weeks/{id}/publish", week.getId()).session(admin).with(csrf()))
                .andExpect(flash().attribute("flashKey", "publish.flash"));

        assertThat(weeks.findById(week.getId()).orElseThrow().getStatus()).isEqualTo(WeekStatus.PUBLISHED);
        assertThat(waitForMails(vera, "Your schedule for week 25")).singleElement()
                .satisfies(m -> assertThat(m.body()).contains("Mon 21 Jun, 05:30–14:00"));
        mvc.perform(get("/my-shifts").param("week", monday.toString()).session(veraSession))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(containsString("05:30 – 14:00"), containsString("8.5 h / 20 h"),
                        containsString("with Wout"), containsString("Whole team this week"))));

        mvc.perform(post("/admin/weeks/{id}/generate", week.getId()).session(admin).with(csrf()))
                .andExpect(flash().attribute("flashKey", "generate.error.published"));
        mvc.perform(post("/admin/weeks/{id}/publish", week.getId()).session(admin).with(csrf()))
                .andExpect(flash().attribute("flashKey", "publish.error.already"));

        Long shiftId = shiftsOf(week, vera).getFirst().getId();
        mvc.perform(post(dayUrl(week, monday) + "/shifts/" + shiftId).session(admin).with(csrf())
                .param("start", "05:30").param("end", "13:00")).andExpect(flash().attribute("flashKey", "edit.flash.changed"));
        assertThat(waitForMails(vera, "Your shift changed")).singleElement().satisfies(m -> assertThat(m.body())
                .contains("Was: Mon 21 Jun, 05:30–14:00").contains("Now: Mon 21 Jun, 05:30–13:00"));
        assertThat(mails.sentTo(wout.getEmail())).noneMatch(m -> m.subject().contains("Your shift changed"));
        mvc.perform(get("/my-shifts").param("week", monday.toString()).session(veraSession))
                .andExpect(content().string(containsString("changed")));
    }

    @Test
    void askingSomeoneToWorkAddsTheirAvailabilityWhenTheySayYes() throws Exception {
        LocalDate monday = LocalDate.of(2027, 6, 28);
        ScheduleWeek week = weekService.create(monday);
        Employee xena = person("Xena", Set.of("CLOSE"));
        Employee other = person("Other", Set.of());
        clock.setLocal(LocalDate.of(2027, 6, 25).atTime(12, 0));

        mvc.perform(post(dayUrl(week, monday) + "/requests").session(admin).with(csrf())
                        .param("employeeId", xena.getId().toString()).param("start", "17:00").param("end", "21:00"))
                .andExpect(flash().attribute("flashKey", "request.flash.sent"));
        assertThat(waitForMails(xena, "Can you work an extra shift?")).singleElement()
                .satisfies(m -> assertThat(m.body()).contains("Mon 28 Jun, 17:00–21:00"));
        mvc.perform(post(dayUrl(week, monday) + "/requests").session(admin).with(csrf())
                        .param("employeeId", xena.getId().toString()).param("start", "17:00").param("end", "21:00"))
                .andExpect(flash().attribute("flashKey", "request.error.pending"));

        MockHttpSession session = Sessions.logIn(mvc, xena.getEmail(), TestUsers.PASSWORD);
        String page = mvc.perform(get("/notifications").session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Yes, I can"))).andReturn().getResponse().getContentAsString();
        String requestId = page.replaceAll("(?s).*/requests/(\\d+)/accept.*", "$1");

        mvc.perform(post("/requests/{id}/accept", requestId).with(csrf())
                .session(Sessions.logIn(mvc, other.getEmail(), TestUsers.PASSWORD))).andExpect(status().isNotFound());
        mvc.perform(post("/requests/{id}/accept", requestId).session(session).with(csrf()))
                .andExpect(flash().attribute("flashKey", "request.flash.accepted"));
        mvc.perform(post("/requests/{id}/decline", requestId).session(session).with(csrf()))
                .andExpect(flash().attribute("flashKey", "request.error.closed"));

        assertThat(slots.findByEmployeeIdAndDateOrderByStartTimeAsc(xena.getId(), monday)).singleElement()
                .satisfies(s -> assertThat(s.getStartTime()).isEqualTo(LocalTime.of(17, 0)));
        mvc.perform(get(dayUrl(week, monday)).session(admin)).andExpect(content().string(containsString("said yes")));
        mvc.perform(addShift(week, monday, xena, "17:00", "21:00"))
                .andExpect(flash().attribute("flashKey", "edit.flash.added"));
    }

    @Test
    void nothingCanBeChangedWhileTheGeneratorRuns() {
        LocalDate monday = LocalDate.of(2027, 7, 5);
        ScheduleWeek week = weekService.create(monday);
        Employee yara = person("Yara", Set.of());
        available(yara, monday, OPEN, LocalTime.of(14, 0));
        SolverRun running = runs.save(new SolverRun(week.getId(), null, Instant.now(clock)));
        try {
            org.assertj.core.api.Assertions.assertThatThrownBy(
                            () -> edits.add(week.getId(), yara.getId(), monday, OPEN, LocalTime.of(12, 0), false))
                    .hasMessage("edit.error.running");
        } finally {
            runs.delete(running);
        }
    }

    @Test
    void changeLogExplainsWhatHappenedInAWeek() throws Exception {
        LocalDate monday = LocalDate.of(2027, 7, 12);
        ScheduleWeek week = weekService.create(monday);
        Employee zoe = person("Zoe", Set.of());
        mvc.perform(addShift(week, monday, zoe, "09:00", "14:00").param("anyway", "true"))
                .andExpect(flash().attribute("flashKey", "edit.flash.added"));

        mvc.perform(get("/admin/log").param("week", monday.toString()).param("type", "SCHEDULE").session(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("Week 28: added Zoe T. on Mon 12 Jul, 09:00–14:00"),
                        containsString("Against a rule: "),
                        containsString("Week 28: planning started"),
                        not(containsString("Invited Zoe")))));
        mvc.perform(get("/admin/log").param("week", "").param("type", "").session(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Invited Zoe T.")));
    }

    @Test
    void studentsCannotEditPublishOrReadTheLog() throws Exception {
        LocalDate monday = LocalDate.of(2027, 7, 19);
        ScheduleWeek week = weekService.create(monday);
        TestUsers.LoggedIn student = TestUsers.student(mvc, invites, mails, "Curious", Set.of());

        mvc.perform(get(dayUrl(week, monday)).session(student.session())).andExpect(status().isForbidden());
        mvc.perform(get("/admin/log").session(student.session())).andExpect(status().isForbidden());
        mvc.perform(post("/admin/weeks/{id}/publish", week.getId()).session(student.session()).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/admin/weeks/{id}/days/2030-01-01", week.getId()).session(admin)).andExpect(status().isNotFound());
    }

    private MockHttpServletRequestBuilder arrange(ScheduleWeek week, Employee e, LocalDate date, Long shiftId, String start, String end) {
        MockHttpServletRequestBuilder request = post("/admin/weeks/{id}/arrange", week.getId()).session(admin).with(csrf())
                .param("employeeId", e.getId().toString()).param("date", date.toString()).param("start", start).param("end", end);
        return shiftId == null ? request : request.param("shiftId", shiftId.toString());
    }

    @Test
    void shiftsCanBeDraggedToAnotherDayOrPerson() throws Exception {
        clock.setLocal(LocalDate.of(2027, 7, 27).atTime(9, 0));
        LocalDate monday = LocalDate.of(2027, 8, 2);
        LocalDate tuesday = monday.plusDays(1);
        ScheduleWeek week = weekService.create(monday);
        Employee anna = person("Anna", Set.of());
        Employee bert = person("Bert", Set.of());
        for (LocalDate day : List.of(monday, tuesday)) {
            available(anna, day, OPEN, LocalTime.of(14, 0));
            available(bert, day, LocalTime.of(8, 0), CLOSE);
        }

        mvc.perform(get("/admin/weeks/{id}/arrange", week.getId()).session(admin)
                        .param("employeeId", anna.getId().toString()).param("date", monday.toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(containsString("05:30–14:00"), containsString("Add shift"))));
        mvc.perform(arrange(week, anna, monday, null, "05:30", "12:00"))
                .andExpect(redirectedUrl("/admin/weeks/" + week.getId()));
        Long shiftId = shiftsOf(week, anna).getFirst().getId();

        mvc.perform(arrange(week, anna, tuesday, shiftId, "05:30", "12:00"))
                .andExpect(flash().attribute("flashKey", "arrange.flash.MOVE"));
        assertThat(shiftsOf(week, anna)).singleElement().satisfies(a -> {
            assertThat(a.getDate()).isEqualTo(tuesday);
            assertThat(a.isLocked()).isTrue();
        });

        mvc.perform(arrange(week, bert, tuesday, shiftId, "05:30", "12:00"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(containsString("This breaks a rule"), containsString("Save anyway"))));
        assertThat(shiftsOf(week, bert)).isEmpty();
        mvc.perform(arrange(week, bert, tuesday, shiftId, "08:00", "13:00"))
                .andExpect(flash().attribute("flashKey", "arrange.flash.REPLACE"));
        assertThat(shiftsOf(week, anna)).isEmpty();
        assertThat(shiftsOf(week, bert)).singleElement()
                .satisfies(a -> assertThat(a.getStartTime()).isEqualTo(LocalTime.of(8, 0)));

        generation.generateNow(week.getId(), null);
        assertThat(shiftsOf(week, anna)).as("moved away from Monday and replaced on Tuesday").isEmpty();
        mvc.perform(get("/admin/log").param("week", monday.toString()).session(admin))
                .andExpect(content().string(allOf(
                        containsString("moved Anna T. from Mon 2 Aug, 05:30–12:00 to Tue 3 Aug, 05:30–12:00"),
                        containsString("Bert T. replaces Anna T. on Tue 3 Aug, 08:00–13:00"))));
    }

    @Test
    void aShiftCannotBeDraggedOntoADayThePersonAlreadyWorks() throws Exception {
        clock.setLocal(LocalDate.of(2027, 7, 27).atTime(9, 0));
        LocalDate monday = LocalDate.of(2027, 8, 9);
        ScheduleWeek week = weekService.create(monday);
        Employee carl = person("Carl", Set.of());
        available(carl, monday, OPEN, CLOSE);
        available(carl, monday.plusDays(1), OPEN, CLOSE);
        edits.add(week.getId(), carl.getId(), monday, OPEN, LocalTime.of(11, 0), false);
        edits.add(week.getId(), carl.getId(), monday.plusDays(1), OPEN, LocalTime.of(11, 0), false);
        Long shiftId = shiftsOf(week, carl).getFirst().getId();

        mvc.perform(arrange(week, carl, monday.plusDays(1), shiftId, "12:00", "17:00"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("This person already works that day")));
        assertThat(shiftsOf(week, carl)).extracting(ShiftAssignment::getDate).containsExactly(monday, monday.plusDays(1));
    }

    @Test
    void publishedShiftsAreInTheStudentCalendarUntilTheWeekIsUnpublished() throws Exception {
        clock.setLocal(LocalDate.of(2027, 8, 10).atTime(9, 0));
        LocalDate monday = LocalDate.of(2027, 8, 23);
        ScheduleWeek week = weekService.create(monday);
        LocalDate friday = monday.plusDays(4);
        Employee finn = person("Finn", Set.of());
        available(finn, friday, OPEN, CLOSE);
        edits.add(week.getId(), finn.getId(), friday, LocalTime.of(9, 30), LocalTime.of(15, 0), false);
        MockHttpSession session = Sessions.logIn(mvc, finn.getEmail(), TestUsers.PASSWORD);
        MockHttpServletRequestBuilder calendar = get("/availability").param("month", "2027-08").session(session);

        mvc.perform(calendar).andExpect(content().string(not(containsString("cal-shift"))));

        mvc.perform(post("/admin/weeks/{id}/publish", week.getId()).session(admin).with(csrf()))
                .andExpect(flash().attribute("flashKey", "publish.flash"));
        mvc.perform(calendar).andExpect(content().string(allOf(
                containsString("Your next shift"), containsString("Friday 27 August, 09:30–15:00"), containsString("cal-shift"))));

        mvc.perform(post("/admin/weeks/{id}/unpublish", week.getId()).session(admin).with(csrf()))
                .andExpect(flash().attribute("flashKey", "unpublish.flash"));
        assertThat(weeks.findById(week.getId()).orElseThrow().getStatus()).isEqualTo(WeekStatus.DRAFT);
        assertThat(waitForMails(finn, "is being changed")).hasSize(1);
        mvc.perform(calendar).andExpect(content().string(not(containsString("cal-shift"))));

        edits.publish(week.getId());
        clock.setLocal(monday.atTime(8, 0));
        mvc.perform(post("/admin/weeks/{id}/unpublish", week.getId()).session(Sessions.admin(mvc)).with(csrf()))
                .andExpect(flash().attribute("flashKey", "unpublish.error.started"));
    }

    @Test
    void aMissingBakeryPersonIsShownAsAGapAndAskedForOnTheDayPage() throws Exception {
        clock.setLocal(LocalDate.of(2027, 8, 10).atTime(9, 0));
        LocalDate monday = LocalDate.of(2027, 8, 30);
        Skill bakery = skills.findByCode("BAKERY").orElseThrow();
        CoverageRule rule = coverageRules.save(new CoverageRule(Set.of(DayOfWeek.MONDAY), LocalTime.of(8, 0), LocalTime.of(12, 0),
                1, bakery, Instant.now(clock)));
        try {
            ScheduleWeek week = weekService.create(monday);
            Employee till = person("Till", Set.of());
            Employee baker = person("Baker", Set.of("BAKERY"));
            available(till, monday, OPEN, LocalTime.of(14, 0));
            available(baker, monday, OPEN, LocalTime.of(14, 0));
            edits.add(week.getId(), till.getId(), monday, LocalTime.of(8, 0), LocalTime.of(13, 0), false);

            mvc.perform(get("/admin/weeks/{id}", week.getId()).session(admin)).andExpect(status().isOk())
                    .andExpect(content().string(allOf(containsString("08:00–12:00: nobody who can do Bakery"), containsString("cov-skill"))));
            mvc.perform(get(dayUrl(week, monday)).session(admin)).andExpect(content().string(containsString("Baker")));

            edits.add(week.getId(), baker.getId(), monday, LocalTime.of(8, 0), LocalTime.of(12, 0), false);
            mvc.perform(get("/admin/weeks/{id}", week.getId()).session(admin))
                    .andExpect(content().string(not(containsString("nobody who can do Bakery"))));
        } finally {
            coverageRules.delete(rule);
        }
    }
}
