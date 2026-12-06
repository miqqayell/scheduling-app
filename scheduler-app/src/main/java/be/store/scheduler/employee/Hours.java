package be.store.scheduler.employee;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class Hours {

    private Hours() {
    }

    public static BigDecimal fromMinutes(int minutes) {
        BigDecimal hours = BigDecimal.valueOf(minutes).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP).stripTrailingZeros();
        return hours.scale() < 0 ? hours.setScale(0) : hours;
    }

    public static Integer toMinutes(BigDecimal hours) {
        return hours == null ? null : hours.multiply(BigDecimal.valueOf(60)).setScale(0, RoundingMode.HALF_UP).intValueExact();
    }
}
