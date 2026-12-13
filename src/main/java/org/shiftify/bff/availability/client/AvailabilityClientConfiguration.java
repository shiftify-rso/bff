package org.shiftify.bff.availability.client;

import org.shiftify.bff.downstream.Downstream;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

@Configuration
class AvailabilityClientConfiguration {
    @Bean
    AvailabilityClient availabilityClient(RestClient.Builder builder, AvailabilityProperties properties, JsonMapper json) {
        var requests = Downstream.requestFactory(properties.connectTimeout(), properties.readTimeout());
        return new AvailabilityClient(Downstream.configure(builder.requestFactory(requests),
                AvailabilityClient.AVAILABILITY, properties.baseUrl(), json, Downstream::camelCase).build());
    }
}
