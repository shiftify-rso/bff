package org.shiftify.bff.staff;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;

@Configuration
class StaffClientConfiguration {
    @Bean
    StaffClient staffClient(RestClient.Builder builder, StaffProperties properties, JsonMapper json) {
        var http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.connectTimeout())
                .build();
        var requests = new JdkClientHttpRequestFactory(http);
        requests.setReadTimeout(properties.readTimeout());
        return new StaffClient(StaffClient.configure(builder.requestFactory(requests), properties.baseUrl(), json).build());
    }
}
