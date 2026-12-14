package com.example.shop.controller;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
public class TokenController {

    private static final Logger LOGGER = LoggerFactory.getLogger(TokenController.class);
    private static final String SHOP = "red-flower-beauty";
    private static final String ADMIN_ACCESS_TOKEN = "d3400949441841afb36363a0ee776f11";
    private static final String TOKEN_TITLE = "meow-platform";
    private static final String ADMIN_API_PATH = "/admin/api/open/graphql";
    private static final String ACCESS_TOKEN_HEADER = "Custom-AllValue-Access-Token";
    private static final String STOREFRONT_ACCESS_TOKEN_MUTATION =
            "mutation storefrontAccessTokenCreate($input: StorefrontAccessTokenInput!) { "
                    + "storefrontAccessTokenCreate(input: $input) { storefrontAccessToken } }";

    private final RestTemplate restTemplate;

    public TokenController(RestTemplateBuilder restTemplateBuilder) {
        this.restTemplate = restTemplateBuilder.build();
    }

    @GetMapping("/api/token")
    public ResponseEntity<Map<String, String>> getToken() {
        try {
            String token = generateStorefrontAccessToken(SHOP, ADMIN_ACCESS_TOKEN, TOKEN_TITLE);
            return ResponseEntity.ok(Collections.singletonMap("token", token));
        } catch (IOException e) {
            LOGGER.error("Failed to obtain AllValue storefront access token", e);
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Collections.singletonMap("message", "Failed to obtain token"));
        }
    }

    /**
     * Creates an AllValue Storefront API access token through the Admin GraphQL API.
     */
    public String generateStorefrontAccessToken(
            String shop, String adminAccessToken, String title) throws IOException {
        requireNotBlank(shop, "shop");
        requireNotBlank(adminAccessToken, "adminAccessToken");
        requireNotBlank(title, "title");

        String normalizedShop = shop.trim();
        if (!normalizedShop.matches("[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?")) {
            throw new IllegalArgumentException("shop must be a valid AllValue shop subdomain");
        }

        Map<String, Object> input = new LinkedHashMap<>();
        input.put("title", title.trim());
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("input", input);
        Map<String, Object> requestBody = new LinkedHashMap<>();
        requestBody.put("query", STOREFRONT_ACCESS_TOKEN_MUTATION);
        requestBody.put("variables", variables);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set(ACCESS_TOKEN_HEADER, adminAccessToken.trim());

        ResponseEntity<JsonNode> response;
        try {
            response = restTemplate.exchange(
                    "https://" + normalizedShop + ".myallvalue.com" + ADMIN_API_PATH,
                    HttpMethod.POST,
                    new HttpEntity<>(requestBody, headers),
                    JsonNode.class);
        } catch (RestClientException e) {
            throw new IOException("AllValue Admin API request failed", e);
        }

        JsonNode responseJson = response.getBody();
        if (responseJson == null) {
            throw new IOException("AllValue Admin API returned an empty response body");
        }
        if (responseJson.path("errors").isArray() && responseJson.path("errors").size() > 0) {
            throw new IOException("AllValue GraphQL mutation failed: " + responseJson.path("errors"));
        }

        JsonNode tokenNode = responseJson.path("data")
                .path("storefrontAccessTokenCreate")
                .path("storefrontAccessToken");
        if (!tokenNode.isTextual() || tokenNode.asText().trim().isEmpty()) {
            throw new IOException("AllValue response does not contain storefrontAccessToken");
        }
        return tokenNode.asText();
    }

    private void requireNotBlank(String value, String fieldName) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
    }
}
