package guru.springframework.spring7restmvc.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Modified by Pierrot on 28-11-2026
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BeerOAuthE2E {

    @LocalServerPort
    private int port;

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    void beerListRequiresAndAcceptsAnAccessToken() throws IOException, InterruptedException {
        RestTestClient api = RestTestClient.bindToServer()
                .baseUrl("http://localhost:" + port)
                .build();

        var anonymousResponse = api.get().uri(BeerController.BEER_PATH).exchange().returnResult();
        assertThat(anonymousResponse.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);

        String token = getAccessToken();

        // Assert on the returned values so failures don't print the Authorization header.
        var authenticatedResponse = api.get().uri(BeerController.BEER_PATH)
                .headers(headers -> headers.setBearerAuth(token))
                .exchange()
                .returnResult(String.class);
        assertThat(authenticatedResponse.getStatus()).isEqualTo(HttpStatus.OK);
        assertThat(authenticatedResponse.getResponseBody()).isNotBlank();
        var beers = jsonMapper.readTree(authenticatedResponse.getResponseBody()).path("content");
        assertThat(beers.isArray()).isTrue();
        assertThat(beers.size()).isPositive();
    }

    private String getAccessToken() throws IOException, InterruptedException {
        String clientSecret = System.getenv("AUTH_E2E_CLIENT_SECRET");
        assertThat(clientSecret != null && !clientSecret.isBlank())
                .as("AUTH_E2E_CLIENT_SECRET must be set for the OAuth E2E test")
                .isTrue();

        String encodedSecret = URLEncoder.encode(clientSecret, StandardCharsets.UTF_8);
        String credentials = Base64.getEncoder()
                .encodeToString(("oidc-client:" + encodedSecret).getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:9000/oauth2/token"))
                .timeout(Duration.ofSeconds(10))
                .header(HttpHeaders.AUTHORIZATION, "Basic " + credentials)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_FORM_URLENCODED_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString("grant_type=client_credentials"))
                .build();

        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).as("OAuth token endpoint status").isEqualTo(HttpStatus.OK.value());

            String token;
            try {
                token = jsonMapper.readTree(response.body()).path("access_token").asString("");
            }
            catch (JacksonException ex) {
                throw new AssertionError("OAuth token endpoint returned malformed JSON");
            }
            assertThat(!token.isBlank()).as("OAuth token endpoint returned an access token").isTrue();
            return token;
        }
    }
}
