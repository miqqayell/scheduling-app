package be.store.scheduler.rules;

import be.store.scheduler.audit.AuditAction;
import be.store.scheduler.audit.AuditService;
import be.store.scheduler.audit.AuditService.Target;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.Errors;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class SettingsService {

    private final StoreSettingsRepository repository;
    private final AuditService audit;
    private final Clock clock;

    public SettingsService(StoreSettingsRepository repository, AuditService audit, Clock clock) {
        this.repository = repository;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public StoreSettings current() {
        return repository.current();
    }

    public void validate(SettingsForm form, Errors errors) {
        if (form.getStoreOpensAt() != null && form.getStoreOpensAt().equals(form.getStoreClosesAt())) {
            errors.rejectValue("storeClosesAt", "validation.time.sameAsStart");
        }
        if (form.getMaxHoursPerDay() != null && form.getDefaultMaxHoursPerWeek() != null
                && form.getMaxHoursPerDay().compareTo(form.getDefaultMaxHoursPerWeek()) > 0) {
            errors.rejectValue("maxHoursPerDay", "validation.hoursPerDay.aboveWeek");
        }
    }

    @Transactional
    public void update(SettingsForm form) {
        StoreSettings settings = repository.current();
        Map<String, Object> before = snapshot(settings);
        settings.update(form, Instant.now(clock));
        Map<String, Object> after = snapshot(settings);
        if (!before.equals(after)) {
            Map<String, Object> changedBefore = new LinkedHashMap<>();
            Map<String, Object> changedAfter = new LinkedHashMap<>();
            after.forEach((key, value) -> {
                if (!value.equals(before.get(key))) {
                    changedBefore.put(key, before.get(key));
                    changedAfter.put(key, value);
                }
            });
            audit.record(AuditAction.SETTINGS_UPDATED, new Target("SETTINGS", "1", "Store rules"), changedBefore, changedAfter);
        }
    }

    private static Map<String, Object> snapshot(StoreSettings s) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("defaultMaxMinutesPerWeek", s.getDefaultMaxMinutesPerWeek());
        state.put("maxMinutesPerDay", s.getMaxMinutesPerDay());
        state.put("maxShiftsPerDay", s.getMaxShiftsPerDay());
        state.put("minRestMinutes", s.getMinRestMinutes());
        state.put("maxConsecutiveDays", s.getMaxConsecutiveDays());
        state.put("availabilityDeadline", s.getAvailabilityDeadlineDay() + " " + s.getAvailabilityDeadlineTime());
        state.put("reminderHoursBefore", s.getReminderHoursBefore());
        state.put("hoursWarningMinutes", s.getHoursWarningMinutes());
        state.put("storeOpensAt", s.getStoreOpensAt().toString());
        state.put("storeClosesAt", s.getStoreClosesAt().toString());
        state.put("solverTimeLimitSeconds", s.getSolverTimeLimitSeconds());
        state.put("weightMinHoursShortfall", s.getWeightMinHoursShortfall());
        state.put("weightFairnessDeviation", s.getWeightFairnessDeviation());
        state.put("weightPreferredSlot", s.getWeightPreferredSlot());
        state.put("retentionDays", s.getRetentionDays());
        return state;
    }
}
