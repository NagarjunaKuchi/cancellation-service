package ug.go.nira.cancellation.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "CS_TEST_DB_URL", matches = ".+")
class ApiSecurityIT {
    static final String SCHEMA = "sec_" + Long.toHexString(System.nanoTime());

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        String url = System.getenv().getOrDefault("CS_TEST_DB_URL", "jdbc:postgresql://localhost/x");
        ug.go.nira.cancellation.support.TestDb.create(url, System.getenv().getOrDefault("CS_TEST_DB_USER", "postgres"), System.getenv().getOrDefault("CS_TEST_DB_PASSWORD", ""), SCHEMA);
        r.add("spring.datasource.url", () -> url + "?currentSchema=" + SCHEMA);
        r.add("spring.datasource.username", () -> System.getenv().getOrDefault("CS_TEST_DB_USER", "postgres"));
        r.add("spring.datasource.password", () -> System.getenv().getOrDefault("CS_TEST_DB_PASSWORD", ""));
        r.add("spring.datasource.hikari.schema", () -> SCHEMA);
        r.add("cancellation.directory.type", () -> "static");
        r.add("cancellation.integration.mode", () -> "stub");
        r.add("cancellation.storage.path", () -> System.getProperty("java.io.tmpdir") + "/cs-it-docs2");
    }

    @MockitoBean JwtDecoder jwtDecoder;
    @Autowired MockMvc mvc;

    @Test void healthIsPublicButApiRequiresToken() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/queues")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/prometheus")).andExpect(status().isUnauthorized());
        mvc.perform(get("/something-else")).andExpect(status().isUnauthorized());
    }

    @Test void tokenWithoutAnApplicationRoleIsForbidden() throws Exception {
        mvc.perform(get("/api/v1/queues").with(jwt().jwt(j -> j.subject("u1").claim("realm_access", Map.of("roles", List.of("offline_access"))))))
                .andExpect(status().isForbidden());
    }

    @Test void roleMappedFromKeycloakRealmRolesAndQueuesAreRoleScoped() throws Exception {
        mvc.perform(get("/api/v1/queues").with(jwt().jwt(j -> j.subject("lo-9").claim("name", "Officer").claim("realm_access", Map.of("roles", List.of("CAN_LEGAL_OFFICER"))))
                        .authorities(new SimpleGrantedAuthority("ROLE_CAN_LEGAL_OFFICER"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.code=='REVIEW')]").exists()).andExpect(jsonPath("$[?(@.code=='REVERSAL_DECISION')]").doesNotExist());
        mvc.perform(get("/api/v1/me").with(jwt().jwt(j -> j.subject("lo-9").claim("realm_access", Map.of("roles", List.of("CAN_LEGAL_OFFICER"))))
                        .authorities(new SimpleGrantedAuthority("ROLE_CAN_LEGAL_OFFICER"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.roles[0]").value("LEGAL_OFFICER"));
    }

    @Test void adminEndpointsNeedTheAdminRole() throws Exception {
        mvc.perform(get("/api/v1/admin/workflow/versions").with(jwt().jwt(j -> j.subject("lo-9").claim("realm_access", Map.of("roles", List.of("CAN_LEGAL_OFFICER"))))
                        .authorities(new SimpleGrantedAuthority("ROLE_CAN_LEGAL_OFFICER")))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/workflow/versions").with(jwt().jwt(j -> j.subject("a1").claim("realm_access", Map.of("roles", List.of("CAN_ADMIN"))))
                        .authorities(new SimpleGrantedAuthority("ROLE_CAN_ADMIN")))).andExpect(status().isOk());
    }

    @Test void malformedParametersGive400NotAServerError() throws Exception {
        var admin = jwt().jwt(j -> j.subject("a1").claim("realm_access", Map.of("roles", List.of("CAN_ADMIN")))).authorities(new SimpleGrantedAuthority("ROLE_CAN_ADMIN"));
        mvc.perform(get("/api/v1/queues/REVIEW/cases").param("page", "abc").with(admin)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("REQUEST_REJECTED"));
        mvc.perform(get("/api/v1/documents/not-a-uuid/content").with(admin)).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/admin/workflow/abc/publish").with(admin)).andExpect(status().isBadRequest());
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor as(String kcRole) {
        return jwt().jwt(j -> j.subject("u-" + kcRole).claim("realm_access", Map.of("roles", List.of(kcRole)))).authorities(new SimpleGrantedAuthority("ROLE_" + kcRole));
    }

    @Test void idValidationAnswersValidNotFoundAndDeceasedForSubmittingRolesOnly() throws Exception {
        var lo = as("CAN_LEGAL_OFFICER");
        mvc.perform(post("/api/v1/ids/validate").with(lo).contentType("application/json").content("{\"idValue\":\" cm941864868 \"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("VALID")).andExpect(jsonPath("$.idType").value("NIN"));
        mvc.perform(post("/api/v1/ids/validate").with(lo).contentType("application/json").content("{\"idValue\":\"A12345678\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.idType").value("AIN"));
        mvc.perform(post("/api/v1/ids/validate").with(lo).contentType("application/json").content("{\"idValue\":\"MISSING01\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("NOT_FOUND")).andExpect(jsonPath("$.idType").doesNotExist());
        mvc.perform(post("/api/v1/ids/validate").with(lo).contentType("application/json").content("{\"idValue\":\"DECEASED01\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DECEASED"));
        mvc.perform(post("/api/v1/ids/validate").with(as("CAN_STOPLIST_SUBMITTER")).contentType("application/json").content("{\"idValue\":\"CM1\"}")).andExpect(status().isOk());
        mvc.perform(post("/api/v1/ids/validate").with(as("CAN_AUDITOR")).contentType("application/json").content("{\"idValue\":\"CM1\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/ids/validate").with(lo).contentType("application/json").content("{\"idValue\":\"bad value!\"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/ids/validate").with(lo).contentType("application/json").content("{}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/ids/validate").contentType("application/json").content("{\"idValue\":\"CM1\"}")).andExpect(status().isUnauthorized());
    }

    @Test void idDetailsRequireLoginAndAKnownCase() throws Exception {
        mvc.perform(get("/api/v1/ids/by-case/CSP-0000-000000000")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/ids/by-case/CSP-0000-000000000").with(as("CAN_LEGAL_OFFICER"))).andExpect(status().isNotFound());
    }
}
