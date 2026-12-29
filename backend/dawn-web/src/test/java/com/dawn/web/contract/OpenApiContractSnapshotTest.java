package com.dawn.web.contract;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/**
 * Locks the OpenAPI 3 contract against accidental breaking changes.
 * Run with -DupdateOpenApiSnapshot=true to regenerate src/test/resources/openapi-snapshot.json.
 */
@Tag("contract")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OpenApiContractSnapshotTest {

    private static final Path SNAPSHOT_PATH = Path.of("src/test/resources/openapi-snapshot.json");
    private static final ObjectMapper MAPPER = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    @Autowired
    private TestRestTemplate rest;

    @Test
    void openApiContractMatchesSnapshot() throws IOException {
        ResponseEntity<String> response = rest.getForEntity("/api-docs", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotBlank();

        JsonNode root = MAPPER.readTree(response.getBody());
        if (root instanceof ObjectNode obj) {
            obj.remove("servers");
        }
        String normalized = MAPPER.writeValueAsString(sortKeys(root)).replace("\r\n", "\n") + "\n";

        if (Boolean.getBoolean("updateOpenApiSnapshot")) {
            Files.createDirectories(SNAPSHOT_PATH.getParent());
            Files.writeString(SNAPSHOT_PATH, normalized, StandardCharsets.UTF_8);
            return;
        }

        if (!Files.exists(SNAPSHOT_PATH)) {
            fail("Missing OpenAPI snapshot at " + SNAPSHOT_PATH.toAbsolutePath()
                    + ". Run ./scripts/check-openapi-contract.sh --update to generate it.");
        }

        String expected = Files.readString(SNAPSHOT_PATH, StandardCharsets.UTF_8).replace("\r\n", "\n");
        assertThat(normalized)
                .as("OpenAPI contract drifted! Run ./scripts/check-openapi-contract.sh --update if intentional.")
                .isEqualTo(expected);
    }

    private static JsonNode sortKeys(JsonNode node) {
        if (node instanceof ObjectNode obj) {
            Map<String, JsonNode> sorted = new TreeMap<>();
            obj.properties().forEach(e -> sorted.put(e.getKey(), sortKeys(e.getValue())));
            ObjectNode out = MAPPER.createObjectNode();
            sorted.forEach(out::set);
            return out;
        }
        if (node instanceof ArrayNode arr) {
            ArrayNode out = MAPPER.createArrayNode();
            arr.forEach(item -> out.add(sortKeys(item)));
            return out;
        }
        return node;
    }
}
