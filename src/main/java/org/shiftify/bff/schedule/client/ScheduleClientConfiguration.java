package org.shiftify.bff.schedule.client;

import org.shiftify.bff.downstream.Downstream;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

@Configuration
class ScheduleClientConfiguration {
    @Bean
    ScheduleClient scheduleClient(RestClient.Builder builder, ScheduleProperties properties, JsonMapper json) {
        var requests = Downstream.requestFactory(properties.connectTimeout(), properties.readTimeout());
        return new ScheduleClient(Downstream.configure(builder.requestFactory(requests),
                ScheduleClient.SCHEDULE, properties.baseUrl(), json, Downstream::camelCase).build());
    }
}
