package be.store.scheduler.web;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Component("hours")
public class HoursFormat {

    public String format(Integer minutes) {
        if (minutes == null) {
            return "";
        }
        if (minutes % 60 == 0) {
            return (minutes / 60) + " h";
        }
        return BigDecimal.valueOf(minutes).divide(BigDecimal.valueOf(60), 1, RoundingMode.HALF_UP).stripTrailingZeros()
                .toPlainString() + " h";
    }
}
