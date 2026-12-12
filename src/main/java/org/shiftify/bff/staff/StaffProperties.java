package org.shiftify.bff.staff;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;

@ConfigurationProperties("shiftify.staff")
record StaffProperties(URI baseUrl, Duration connectTimeout, Duration readTimeout) {
}
