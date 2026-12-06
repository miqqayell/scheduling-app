package be.store.scheduler.employee;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class HoursTest {

    @Test
    void wholeAndHalfHoursAreShownPlainly() {
        assertThat(Hours.fromMinutes(1200).toString()).isEqualTo("20");
        assertThat(Hours.fromMinutes(600).toString()).isEqualTo("10");
        assertThat(Hours.fromMinutes(570).toString()).isEqualTo("9.5");
        assertThat(Hours.fromMinutes(0).toString()).isEqualTo("0");
    }

    @Test
    void hoursConvertBackToMinutes() {
        assertThat(Hours.toMinutes(new BigDecimal("19.5"))).isEqualTo(1170);
        assertThat(Hours.toMinutes(null)).isNull();
    }
}
