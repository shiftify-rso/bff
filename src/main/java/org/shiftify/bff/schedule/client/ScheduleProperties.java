package org.shiftify.bff.schedule.client;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;

@ConfigurationProperties("shiftify.schedule")
record ScheduleProperties(URI baseUrl, Duration connectTimeout, Duration readTimeout) {
}
