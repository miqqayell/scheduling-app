package be.store.scheduler.schedule;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ShiftRequestRepository extends JpaRepository<ShiftRequest, Long> {

    List<ShiftRequest> findByWeekIdAndDateOrderByIdAsc(Long weekId, LocalDate date);

    List<ShiftRequest> findTop20ByEmployeeIdOrderByIdDesc(Long employeeId);

    boolean existsByWeekIdAndEmployeeIdAndDateAndStatus(Long weekId, Long employeeId, LocalDate date, ShiftRequest.Status status);

    long countByEmployeeIdAndStatusAndDateGreaterThanEqual(Long employeeId, ShiftRequest.Status status, LocalDate from);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ShiftRequest r where r.id = :id")
    Optional<ShiftRequest> findForUpdate(Long id);
}
