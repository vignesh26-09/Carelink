package com.learning.carelink;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties="springdoc.api-docs.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
class OpenApiContractTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @Test void generateOpenApiContract() throws Exception {
        String body=mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode document=json.readTree(body);
        assertThat(document.path("paths").has("/api/v1/appointments")).isTrue();
        assertThat(document.path("paths").has("/api/v1/doctors")).isTrue();
        Files.writeString(Path.of("target","openapi.json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(sorted(document)).replace("\r\n","\n")+"\n");
    }

    private JsonNode sorted(JsonNode node) {
        if(node.isObject()) {
            var fields=new TreeMap<String,JsonNode>();
            node.fields().forEachRemaining(entry->fields.put(entry.getKey(),entry.getValue()));
            ObjectNode result=json.createObjectNode();
            fields.forEach((name,value)->result.set(name,sorted(value)));
            return result;
        }
        if(node.isArray()) {
            ArrayNode result=json.createArrayNode();
            node.forEach(value->result.add(sorted(value)));
            return result;
        }
        return node;
    }
}
