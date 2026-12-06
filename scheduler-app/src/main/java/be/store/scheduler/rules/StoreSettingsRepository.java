package be.store.scheduler.rules;

import org.springframework.data.jpa.repository.JpaRepository;

public interface StoreSettingsRepository extends JpaRepository<StoreSettings, Short> {

    default StoreSettings current() {
        return findById(StoreSettings.SINGLETON_ID)
                .orElseThrow(() -> new IllegalStateException("store_settings row is missing"));
    }
}
