package com.rentora.meta;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rentora.config.RentoraProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(MetaController.class)
@EnableConfigurationProperties(RentoraProperties.class)
@TestPropertySource(properties = {"rentora.environment=test", "rentora.cors.allowed-origins=http://localhost:3000"})
class MetaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void returnsNameVersionAndEnvironment() throws Exception {
        mockMvc.perform(get("/api/v1/meta"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("rentora-api"))
                .andExpect(jsonPath("$.version").isNotEmpty())
                .andExpect(jsonPath("$.environment").value("test"));
    }
}
