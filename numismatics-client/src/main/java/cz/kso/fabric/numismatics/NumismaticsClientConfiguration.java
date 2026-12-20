package cz.kso.fabric.numismatics;

import cz.kso.fabric.numismatics.client.invoker.ApiClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class NumismaticsClientConfiguration {

    @Bean
    public ApiClient numismaticsApiClient(@Value("${cz.kso.fabric.numismatics.base-url}") String baseUrl) {
        ApiClient client = new ApiClient();
        client.setBasePath(baseUrl);
        return client;
    }
}
