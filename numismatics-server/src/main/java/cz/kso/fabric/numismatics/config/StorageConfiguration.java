package cz.kso.fabric.numismatics.config;

import cz.kso.fabric.storage.client.DirectoryApi;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClientException;

import java.util.UUID;

@Slf4j
@Getter
@Configuration
public class StorageConfiguration {

    private UUID directoryId;

    @Bean
    ApplicationRunner validateStorageDirectory(DirectoryApi directoryApi,
                                               NumismaticsProperties properties) {
        return _ -> {
            log.info("Checking Storage directory: {}", directoryId);
            this.directoryId = properties.getStorage().getDirectoryId();

            try {
                directoryApi.getDirectory(directoryId);
            } catch (RestClientException e) {
                throw new IllegalStateException("Storage directory validation failed: " + directoryId, e);
            }

            log.info("Storage directory validated successfully");
        };
    }
}
