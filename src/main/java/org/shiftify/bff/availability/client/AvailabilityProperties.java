package org.shiftify.bff.availability.client;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;

@ConfigurationProperties("shiftify.availability")
record AvailabilityProperties(URI baseUrl, Duration connectTimeout, Duration readTimeout) {
}
