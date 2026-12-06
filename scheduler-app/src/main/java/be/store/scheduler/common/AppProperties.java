package be.store.scheduler.common;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties("app")
public record AppProperties(
        @NotBlank String baseUrl,
        @DefaultValue Admin admin,
        @DefaultValue Mail mail,
        @DefaultValue Tokens tokens) {

    public AppProperties {
        baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    public record Admin(String email, String password,
                        @DefaultValue("Store") String firstName,
                        @DefaultValue("Manager") String lastName) {
    }

    public record Mail(@DefaultValue("smtp") String mode,
                       @DefaultValue("Store Schedule <no-reply@localhost>") String from) {
    }

    public record Tokens(@DefaultValue("48h") Duration inviteValidity,
                         @DefaultValue("2h") Duration resetValidity) {
    }
}
