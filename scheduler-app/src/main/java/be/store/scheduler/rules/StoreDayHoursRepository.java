package be.store.scheduler.rules;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StoreDayHoursRepository extends JpaRepository<StoreDayHours, Integer> {

    List<StoreDayHours> findAllByOrderByDayOfWeekAsc();
}
