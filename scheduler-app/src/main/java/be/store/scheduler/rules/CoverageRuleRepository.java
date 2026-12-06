package be.store.scheduler.rules;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CoverageRuleRepository extends JpaRepository<CoverageRule, Long> {

    List<CoverageRule> findAllByOrderByStartTimeAscIdAsc();
}
