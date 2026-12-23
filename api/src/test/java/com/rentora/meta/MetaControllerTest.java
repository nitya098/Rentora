package com.rentora.meta;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rentora.config.AdminProperties;
import com.rentora.config.RentoraProperties;
import com.rentora.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(MetaController.class)
@Import(SecurityConfig.class)
@EnableConfigurationProperties({RentoraProperties.class, AdminProperties.class})
@TestPropertySource(properties = {"rentora.environment=test", "rentora.cors.allowed-origins=http://localhost:3000"})
class MetaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    /** The real decoder needs auth secrets; this slice test only needs the security rules. */
    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void metaIsPublicAndReturnsNameVersionAndEnvironment() throws Exception {
        mockMvc.perform(get("/api/v1/meta"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("rentora-api"))
                .andExpect(jsonPath("$.version").isNotEmpty())
                .andExpect(jsonPath("$.environment").value("test"))
                .andExpect(header().exists("X-Request-Id"));
    }

    @Test
    void otherRoutesRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/anything")).andExpect(status().isUnauthorized());
    }

    @Test
    void unknownRouteReturnsProblemJsonForAuthenticatedUser() throws Exception {
        mockMvc.perform(get("/api/v1/does-not-exist").with(jwt()))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }
}
