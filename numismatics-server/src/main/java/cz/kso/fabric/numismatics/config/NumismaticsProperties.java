package cz.kso.fabric.numismatics.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;

import java.util.UUID;

@Getter
@Setter
@Configuration
@Validated
@ConfigurationProperties(prefix = "cz.kso.fabric.numismatics")
public class NumismaticsProperties {

    @NotBlank
    private String tempDiscRoot;

    @Valid
    private Storage storage = new Storage();

    @Getter
    @Setter
    public static class Storage {

        @NotNull
        private UUID directoryId;
    }
}
