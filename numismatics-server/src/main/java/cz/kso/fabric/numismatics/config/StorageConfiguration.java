package cz.kso.fabric.numismatics.config;

import cz.kso.fabric.storage.client.DirectoryApi;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClientException;

import java.util.UUID;

@Slf4j
@Configuration
public class StorageConfiguration {

    @Bean
    ApplicationRunner validateStorageDirectory(DirectoryApi directoryApi,
                                               @Value("${cz.kso.fabric.numismatics.storage.directory-id}")
                                               UUID directoryId) {
        return args -> {
            log.info("Checking Storage directory: {}", directoryId);

            try {
                directoryApi.getDirectory(directoryId);
            } catch (RestClientException e) {
                throw new IllegalStateException("Storage directory validation failed: " + directoryId, e);
            }

            log.info("Storage directory validated successfully");
        };
    }
}
