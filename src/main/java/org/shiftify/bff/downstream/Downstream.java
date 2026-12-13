package org.shiftify.bff.downstream;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

/**
 * Shared HTTP setup for the services bff calls: timeouts, HTTP/1.1, and their problem+json answers turned into
 * {@link DownstreamRejection} (4xx) or {@link DownstreamUnavailable} (5xx, unreachable).
 */
public final class Downstream {
    private static final Pattern SNAKE = Pattern.compile("_([a-z])");

    private Downstream() {
    }

    /** @param inputName renames the service's {@code field} to the GraphQL input's name */
    public static RestClient.Builder configure(RestClient.Builder builder, String service, URI baseUrl, JsonMapper json,
                                               UnaryOperator<String> inputName) {
        return builder
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .defaultStatusHandler(HttpStatusCode::is4xxClientError,
                        (_, response) -> { throw rejection(service, response, json, inputName); })
                .defaultStatusHandler(HttpStatusCode::is5xxServerError, (_, response) -> {
                    throw new DownstreamUnavailable(service, service + " answered " + response.getStatusCode());
                });
    }

    /** HTTP/1.1 with both timeouts; the JDK client's default would try HTTP/2 upgrades and wait forever. */
    public static ClientHttpRequestFactory requestFactory(Duration connectTimeout, Duration readTimeout) {
        var http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(connectTimeout)
                .build();
        var requests = new JdkClientHttpRequestFactory(http);
        requests.setReadTimeout(readTimeout);
        return requests;
    }

    public static <T> T call(String service, Supplier<@Nullable T> request) {
        try {
            T body = request.get();
            if (body == null) {
                throw new DownstreamUnavailable(service, service + " answered without a body");
            }
            return body;
        } catch (ResourceAccessException unreachable) {
            throw new DownstreamUnavailable(service, service + " is unreachable", unreachable);
        }
    }

    /** contract_hours_per_week → contractHoursPerWeek */
    public static String camelCase(String snakeCase) {
        return SNAKE.matcher(snakeCase).replaceAll(match -> match.group(1).toUpperCase(Locale.ROOT));
    }

    private static DownstreamRejection rejection(String service, ClientHttpResponse response, JsonMapper json,
                                                 UnaryOperator<String> inputName) throws IOException {
        int status = response.getStatusCode().value();
        var fallback = service + " rejected the request";
        try {
            var problem = json.readValue(response.getBody(), Problem.class);
            var extensions = new LinkedHashMap<String, Object>();
            if (problem.field() != null) {
                extensions.put("field", inputName.apply(problem.field()));
            }
            if (problem.code() != null) {
                extensions.put("code", problem.code());
            }
            if (problem.currentVersion() != null) {
                extensions.put("currentVersion", problem.currentVersion());
            }
            return new DownstreamRejection(status, problem.detail() != null ? problem.detail() : fallback, extensions);
        } catch (JacksonException unreadable) {
            return new DownstreamRejection(status, fallback, Map.of());
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Problem(@Nullable String detail, @Nullable String field, @Nullable String code,
                   @JsonProperty("current_version") @Nullable Integer currentVersion) {
    }
}
