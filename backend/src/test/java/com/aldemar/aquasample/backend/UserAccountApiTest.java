package com.aldemar.aquasample.backend;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class UserAccountApiTest {
    private static final MediaType JSON = MediaType.APPLICATION_JSON;
    @Autowired MockMvc mvc;

    private static String account(String email, String role, boolean active) {
        return "{\"email\":\"" + email + "\",\"displayName\":\"Persona\",\"role\":\"" + role + "\",\"active\":" + active + "}";
    }

    private static String sample(String code, String status, String extra) {
        return "{\"code\":\"" + code + "\",\"center\":\"Centro Huar\",\"train\":\"T1\",\"line\":\"L1\","
                + "\"sectionLengthCm\":100,\"timestamp\":1700000000000,\"operatorName\":\"Carlos\",\"manualCount\":5,"
                + "\"markerCoordinatesJson\":\"[]\",\"observations\":\"ok\",\"reviewStatus\":\"" + status + "\"" + extra + "}";
    }

    private String token(String username, String role) throws Exception {
        return mvc.perform(post("/api/auth/token").contentType(JSON)
                        .content("{\"username\":\"" + username + "\",\"role\":\"" + role + "\"}"))
                .andReturn().getResponse().getContentAsString().replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    @Test
    @WithMockUser(username = "jefa@aldemar.cl", roles = "ADMIN")
    void adminListsCreatesAndValidatesAccounts() throws Exception {
        mvc.perform(get("/api/users")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", Matchers.greaterThanOrEqualTo(3)));
        mvc.perform(put("/api/users/nuevo@aldemar.cl").contentType(JSON).content(account("nuevo@aldemar.cl", "analyst", true)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ANALYST"))
                .andExpect(jsonPath("$.email").value("nuevo@aldemar.cl"));
        mvc.perform(put("/api/users/nuevo@aldemar.cl").contentType(JSON).content(account("nuevo@aldemar.cl", "ROOT", true)))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/users/otro@aldemar.cl").contentType(JSON).content(account("nuevo@aldemar.cl", "ADMIN", true)))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/users/malo").contentType(JSON).content(account("malo", "ADMIN", true)))
                .andExpect(status().isBadRequest());
        // Un administrador no puede quitarse su propio rol ni desactivarse.
        mvc.perform(put("/api/users/jefa@aldemar.cl").contentType(JSON).content(account("jefa@aldemar.cl", "OPERATOR", true)))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/users/jefa@aldemar.cl").contentType(JSON).content(account("jefa@aldemar.cl", "ADMIN", false)))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/users/jefa@aldemar.cl").contentType(JSON).content(account("jefa@aldemar.cl", "ADMIN", true)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/users/me")).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN")).andExpect(jsonPath("$.displayName").value("Persona"));
    }

    @Test
    @WithMockUser(roles = "SUPERVISOR")
    void nonAdminCannotManageAccounts() throws Exception {
        mvc.perform(get("/api/users")).andExpect(status().isForbidden());
        mvc.perform(put("/api/users/x@aldemar.cl").contentType(JSON).content(account("x@aldemar.cl", "ADMIN", true)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/users/me")).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("SUPERVISOR")).andExpect(jsonPath("$.active").value(true));
    }

    @Test
    @WithAnonymousUser
    void accountRoleOverridesTokenAndDisabledAccountsLoseAccess() throws Exception {
        String admin = token("defensa", "ADMIN");
        String person = token("rol@aldemar.cl", "SUPERVISOR");
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + person))
                .andExpect(jsonPath("$.role").value("SUPERVISOR"));
        mvc.perform(put("/api/users/rol@aldemar.cl").header("Authorization", "Bearer " + admin)
                .contentType(JSON).content(account("rol@aldemar.cl", "ANALYST", true))).andExpect(status().isOk());
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + person))
                .andExpect(jsonPath("$.role").value("ANALYST"));
        mvc.perform(get("/api/samples").header("Authorization", "Bearer " + person)).andExpect(status().isOk());
        mvc.perform(delete("/api/samples/ANY").header("Authorization", "Bearer " + person)).andExpect(status().isForbidden());
        mvc.perform(put("/api/users/rol@aldemar.cl").header("Authorization", "Bearer " + admin)
                .contentType(JSON).content(account("rol@aldemar.cl", "ANALYST", false))).andExpect(status().isOk());
        mvc.perform(get("/api/samples").header("Authorization", "Bearer " + person)).andExpect(status().isForbidden());
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + person))
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void operatorResendsObservedSampleWithoutChangingTheReview() throws Exception {
        var operator = user("o").roles("OPERATOR");
        var supervisor = user("s").roles("SUPERVISOR");
        mvc.perform(post("/api/samples").with(operator).contentType(JSON).content(sample("RS-1", "PENDIENTE_REVISION", "")))
                .andExpect(status().isCreated());
        mvc.perform(put("/api/samples/RS-1/review").with(supervisor).contentType(JSON)
                .content("{\"reviewStatus\":\"OBSERVADA\",\"supervisorComment\":\"Recontar\",\"supervisorName\":\"Marcelo\"}"))
                .andExpect(status().isOk());
        String review = ",\"supervisorComment\":\"Recontar\",\"supervisorName\":\"Marcelo\"";
        mvc.perform(put("/api/samples/RS-1").with(operator).contentType(JSON).content(sample("RS-1", "VALIDADA", review)))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/samples/RS-1").with(operator).contentType(JSON)
                .content(sample("RS-1", "CORREGIDA", ",\"supervisorComment\":\"Todo bien\",\"supervisorName\":\"Marcelo\"")))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/samples/RS-1").with(operator).contentType(JSON).content(sample("RS-1", "CORREGIDA", review)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reviewStatus").value("CORREGIDA"));
    }
}
