package org.shiftify.bff.staff;

import org.shiftify.bff.downstream.Downstream;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

@Configuration
class StaffClientConfiguration {
    @Bean
    StaffClient staffClient(RestClient.Builder builder, StaffProperties properties, JsonMapper json) {
        var requests = Downstream.requestFactory(properties.connectTimeout(), properties.readTimeout());
        return new StaffClient(Downstream.configure(builder.requestFactory(requests), StaffClient.STAFF,
                properties.baseUrl(), json, StaffClient::inputName).build());
    }
}
