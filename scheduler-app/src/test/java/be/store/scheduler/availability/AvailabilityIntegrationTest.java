package be.store.scheduler.availability;

import be.store.scheduler.auth.InviteService;
import be.store.scheduler.employee.EmployeeRepository;
import be.store.scheduler.schedule.ScheduleWeek;
import be.store.scheduler.schedule.ScheduleWeekService;
import be.store.scheduler.support.CapturingMailService;
import be.store.scheduler.support.IntegrationTest;
import be.store.scheduler.support.MutableClock;
import be.store.scheduler.support.Sessions;
import be.store.scheduler.support.TestUsers;
import be.store.scheduler.support.TestUsers.LoggedIn;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class AvailabilityIntegrationTest {

    private static final LocalDate THIS_MONDAY = LocalDate.of(2027, 3, 1);
    private static final LocalDate NEXT_MONDAY = THIS_MONDAY.plusWeeks(1);
    private static final LocalDate NEXT_TUESDAY = NEXT_MONDAY.plusDays(1);

    @Autowired
    MockMvc mvc;
    @Autowired
    MutableClock clock;
    @Autowired
    InviteService invites;
    @Autowired
    CapturingMailService mails;
    @Autowired
    AvailabilitySlotRepository slots;
    @Autowired
    AvailabilityWeekRepository weekStates;
    @Autowired
    AvailabilityService availability;
    @Autowired
    ScheduleWeekService weekService;
    @Autowired
    EmployeeRepository employees;

    @BeforeEach
    void mondayMorning() {
        clock.setLocal(THIS_MONDAY.atTime(10, 0));
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private MockHttpServletRequestBuilder addRange(MockHttpSession session, LocalDate date, String start, String end) {
        return post("/availability/day/{date}", date).session(session).with(csrf()).header("HX-Request", "true")
                .param("start", start).param("end", end).param("month", "2027-03");
    }

    private List<AvailabilitySlot> slotsOf(Long employeeId, LocalDate from, LocalDate to) {
        return slots.findByEmployeeIdAndDateBetweenOrderByDateAscStartTimeAsc(employeeId, from, to);
    }

    @Test
    void studentAddsATimeRangeWhichIsCutToStoreHours() throws Exception {
        LoggedIn anna = TestUsers.student(mvc, invites, mails, "Anna", Set.of());

        mvc.perform(addRange(anna.session(), NEXT_TUESDAY, "15:00", "23:59"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("from 15:00")))
                .andExpect(content().string(containsString("id=\"calendar\"")));

        List<AvailabilitySlot> saved = slotsOf(anna.employee().getId(), NEXT_TUESDAY, NEXT_TUESDAY);
        assertThat(saved).singleElement().satisfies(s -> {
            assertThat(s.getStartTime()).isEqualTo(LocalTime.of(15, 0));
            assertThat(s.getEndTime()).isEqualTo(LocalTime.of(21, 0));
        });
    }

    @Test
    void overlappingOrClosedTimesAreRejectedInTheSheet() throws Exception {
        LoggedIn bram = TestUsers.student(mvc, invites, mails, "Bram", Set.of());
        mvc.perform(addRange(bram.session(), NEXT_TUESDAY, "10:00", "16:00")).andExpect(status().isOk());

        mvc.perform(addRange(bram.session(), NEXT_TUESDAY, "15:00", "20:00"))
                .andExpect(header().string("HX-Retarget", "#sheet"))
                .andExpect(content().string(containsString("This overlaps a time you already added.")));
        mvc.perform(addRange(bram.session(), NEXT_TUESDAY, "21:30", "23:00"))
                .andExpect(content().string(containsString("The store is closed at that time.")));
        mvc.perform(addRange(bram.session(), NEXT_TUESDAY, "12:00", "09:00"))
                .andExpect(content().string(containsString("The end time must be after the start time.")));

        assertThat(slotsOf(bram.employee().getId(), NEXT_TUESDAY, NEXT_TUESDAY)).hasSize(1);
    }

    @Test
    void repeatWeeklyFillsTheSameDayInLaterOpenWeeks() throws Exception {
        LoggedIn cas = TestUsers.student(mvc, invites, mails, "Cas", Set.of());

        mvc.perform(addRange(cas.session(), NEXT_TUESDAY, "16:00", "21:00").param("repeat", "true"))
                .andExpect(content().string(containsString("more weeks")));

        List<AvailabilitySlot> tuesdays = slotsOf(cas.employee().getId(), NEXT_TUESDAY, NEXT_TUESDAY.plusWeeks(10));
        assertThat(tuesdays).hasSizeGreaterThanOrEqualTo(5)
                .allMatch(s -> s.getDate().getDayOfWeek() == NEXT_TUESDAY.getDayOfWeek());
    }

    @Test
    void afterTheDeadlineStudentsAreLockedOutButTheManagerIsNot() throws Exception {
        LoggedIn dina = TestUsers.student(mvc, invites, mails, "Dina", Set.of());
        clock.setLocal(LocalDateTime.of(2027, 3, 3, 20, 0));

        mvc.perform(addRange(dina.session(), NEXT_TUESDAY, "09:00", "14:00"))
                .andExpect(content().string(containsString("This week is closed.")));
        assertThat(slotsOf(dina.employee().getId(), NEXT_TUESDAY, NEXT_TUESDAY)).isEmpty();

        MockHttpSession admin = Sessions.admin(mvc);
        mvc.perform(post("/admin/availability/{id}/day/{date}", dina.employee().getId(), NEXT_TUESDAY)
                        .session(admin).with(csrf()).header("HX-Request", "true")
                        .param("start", "09:00").param("end", "14:00"))
                .andExpect(status().isOk());
        assertThat(slotsOf(dina.employee().getId(), NEXT_TUESDAY, NEXT_TUESDAY)).hasSize(1);
    }

    @Test
    void submittingAWeekShowsUpForTheManagerAndNonRespondersAreListed() throws Exception {
        LoggedIn eva = TestUsers.student(mvc, invites, mails, "Eva", Set.of("OPEN"));
        LoggedIn finn = TestUsers.student(mvc, invites, mails, "Finn", Set.of());
        mvc.perform(addRange(eva.session(), NEXT_MONDAY, "05:30", "13:00")).andExpect(status().isOk());

        mvc.perform(post("/availability/week/{monday}/submit", NEXT_MONDAY).session(eva.session()).with(csrf())
                        .header("HX-Request", "true").param("note", "Exam on Thursday"))
                .andExpect(content().string(containsString("Filled in")));

        AvailabilityViews.WeekMatrix matrix = availability.matrix(NEXT_MONDAY);
        assertThat(matrix.rows()).anySatisfy(r -> {
            assertThat(r.employeeId()).isEqualTo(eva.employee().getId());
            assertThat(r.submitted()).isTrue();
            assertThat(r.note()).isEqualTo("Exam on Thursday");
            assertThat(r.availableMinutes()).isEqualTo(450);
        });
        assertThat(matrix.missing()).extracting(AvailabilityViews.MatrixRow::employeeId).contains(finn.employee().getId());
        assertThat(matrix.canOpen()).isGreaterThanOrEqualTo(1);

        MockHttpSession admin = Sessions.admin(mvc);
        mvc.perform(get("/admin").session(admin))
                .andExpect(content().string(containsString("Missing availability")))
                .andExpect(content().string(containsString("Finn Tester")));
    }

    @Test
    void studentsCannotTouchSomeoneElsesAvailability() throws Exception {
        LoggedIn gus = TestUsers.student(mvc, invites, mails, "Gus", Set.of());
        LoggedIn hana = TestUsers.student(mvc, invites, mails, "Hana", Set.of());
        mvc.perform(addRange(gus.session(), NEXT_TUESDAY, "09:00", "14:00")).andExpect(status().isOk());
        Long gusSlot = slotsOf(gus.employee().getId(), NEXT_TUESDAY, NEXT_TUESDAY).getFirst().getId();

        mvc.perform(post("/availability/slot/{id}/delete", gusSlot).session(hana.session()).with(csrf())
                        .param("date", NEXT_TUESDAY.toString()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/admin/availability/{id}", gus.employee().getId()).session(hana.session()))
                .andExpect(status().isForbidden());
        assertThat(slots.findById(gusSlot)).isPresent();

        mvc.perform(post("/availability/slot/{id}/delete", gusSlot).session(gus.session()).with(csrf())
                        .header("HX-Request", "true").param("date", NEXT_TUESDAY.toString()))
                .andExpect(content().string(not(containsString("09:00–14:00"))));
        assertThat(slots.findById(gusSlot)).isEmpty();
    }

    @Test
    void allDayFollowsStoreHoursAndChangedHoursForOneWeek() throws Exception {
        LoggedIn ivo = TestUsers.student(mvc, invites, mails, "Ivo", Set.of());
        LocalDate week = LocalDate.of(2027, 3, 15);
        LocalDate saturday = week.plusDays(5);
        LocalDate tuesday = week.plusDays(1);
        ScheduleWeek planned = weekService.create(week);
        weekService.changeDayHours(planned.getId(), tuesday, LocalTime.of(4, 30), LocalTime.of(21, 0), "Unfinished delivery");

        mvc.perform(post("/availability/day/{date}/all-day", saturday).session(ivo.session()).with(csrf())
                .header("HX-Request", "true")).andExpect(status().isOk());
        mvc.perform(post("/availability/day/{date}/all-day", tuesday).session(ivo.session()).with(csrf())
                        .header("HX-Request", "true"))
                .andExpect(content().string(containsString("Unfinished delivery")));

        assertThat(slotsOf(ivo.employee().getId(), saturday, saturday)).singleElement()
                .satisfies(s -> assertThat(s.getStartTime()).isEqualTo(LocalTime.of(6, 30)));
        assertThat(slotsOf(ivo.employee().getId(), tuesday, tuesday)).singleElement()
                .satisfies(s -> assertThat(s.getStartTime()).isEqualTo(LocalTime.of(4, 30)));
    }

    @Test
    void endTimeIsOptionalAndMeansUntilClosing() throws Exception {
        LoggedIn jo = TestUsers.student(mvc, invites, mails, "Jo", Set.of());

        mvc.perform(post("/availability/day/{date}", NEXT_TUESDAY).session(jo.session()).with(csrf())
                        .header("HX-Request", "true").param("start", "15:00").param("end", "").param("month", "2027-03"))
                .andExpect(content().string(containsString("from 15:00")));

        assertThat(slotsOf(jo.employee().getId(), NEXT_TUESDAY, NEXT_TUESDAY)).singleElement()
                .satisfies(s -> assertThat(s.getEndTime()).isEqualTo(LocalTime.of(21, 0)));
        assertThat(weekStates.findForWeek(NEXT_MONDAY)).anyMatch(w -> w.getEmployeeId().equals(jo.employee().getId())
                && w.isSubmitted());
    }

    @Test
    void cannotWorkThisWeekClearsTimesAndCountsAsAnswered() throws Exception {
        LoggedIn lia = TestUsers.student(mvc, invites, mails, "Lia", Set.of());
        mvc.perform(addRange(lia.session(), NEXT_TUESDAY, "09:00", "14:00")).andExpect(status().isOk());

        mvc.perform(post("/availability/week/{monday}/cannot-work", NEXT_MONDAY).session(lia.session()).with(csrf())
                .header("HX-Request", "true")).andExpect(status().isOk());

        assertThat(slotsOf(lia.employee().getId(), NEXT_MONDAY, NEXT_MONDAY.plusDays(6))).isEmpty();
        assertThat(availability.matrix(NEXT_MONDAY).missing())
                .noneMatch(r -> r.employeeId().equals(lia.employee().getId()));
    }

    @Test
    void monthPageShowsWeeksWithDeadlines() throws Exception {
        LoggedIn kim = TestUsers.student(mvc, invites, mails, "Kim", Set.of());

        mvc.perform(get("/availability").param("month", "2027-03").session(kim.session()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("March 2027")))
                .andExpect(content().string(containsString("Week 10")))
                .andExpect(content().string(containsString("Deadline Wed 3 Mar, 20:00")))
                .andExpect(content().string(containsString("Not filled in yet")))
                .andExpect(content().string(containsString("class=\"cal-grid\"")));
    }

    @Test
    void managerAsksOnlyThePeopleWhoDidNotFillInTheWeek() throws Exception {
        LoggedIn lazy = TestUsers.student(mvc, invites, mails, "Lazy", Set.of());
        LoggedIn quick = TestUsers.student(mvc, invites, mails, "Quick", Set.of());
        mvc.perform(addRange(quick.session(), NEXT_TUESDAY, "09:00", "14:00")).andExpect(status().isOk());
        MockHttpSession admin = Sessions.admin(mvc);

        mvc.perform(get("/admin/weeks").session(admin)).andExpect(content().string(containsString("Ask for availability")));
        mvc.perform(post("/admin/weeks/remind").session(admin).with(csrf()).param("monday", NEXT_MONDAY.toString()))
                .andExpect(flash().attribute("flashKey", "reminder.flash"));

        for (int i = 0; i < 50 && mails.sentTo(lazy.employee().getEmail()).stream().noneMatch(m -> m.subject().contains("When can you work")); i++) {
            Thread.sleep(100);
        }
        assertThat(mails.sentTo(lazy.employee().getEmail())).filteredOn(m -> m.subject().contains("When can you work in week 10"))
                .singleElement().satisfies(m -> assertThat(m.body()).contains("8 Mar – 14 Mar").contains("/availability?month=2027-03"));
        assertThat(mails.sentTo(quick.employee().getEmail())).noneMatch(m -> m.subject().contains("When can you work"));
        mvc.perform(get("/admin/weeks").session(admin)).andExpect(content().string(containsString("Last asked Mon 1 Mar, 10:00")));

        mvc.perform(get("/notifications").session(lazy.session()))
                .andExpect(content().string(containsString("When can you work in week 10?")));
        mvc.perform(get("/notifications").session(quick.session()))
                .andExpect(content().string(not(containsString("When can you work in week 10?"))));

        clock.setLocal(LocalDateTime.of(2027, 3, 3, 20, 0));
        mvc.perform(post("/admin/weeks/remind").session(Sessions.admin(mvc)).with(csrf()).param("monday", NEXT_MONDAY.toString()))
                .andExpect(flash().attribute("flashKey", "reminder.error.closed"));
        mvc.perform(post("/admin/weeks/remind").session(lazy.session()).with(csrf()).param("monday", NEXT_MONDAY.toString()))
                .andExpect(status().isForbidden());
    }
}
