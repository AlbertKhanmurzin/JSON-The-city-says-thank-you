package ru.kazan.citythanks.identity.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.kazan.citythanks.identity.api.Permissions;
import ru.kazan.citythanks.identity.api.RequirePermission;

import java.util.Map;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(IdentityApiTest.TestPermissionController.class)
class IdentityApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void demoUsersAreAvailableWithoutHeader() throws Exception {
        mockMvc.perform(get("/api/v1/auth/demo-users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[0].login").value("resident"))
                .andExpect(jsonPath("$[0].displayName").value("Айгуль"))
                .andExpect(jsonPath("$[0].role").value("RESIDENT"))
                .andExpect(jsonPath("$[1].login").value("resident2"))
                .andExpect(jsonPath("$[2].login").value("resident3"))
                .andExpect(jsonPath("$[3].login").value("organizer"))
                .andExpect(jsonPath("$[3].role").value("ORGANIZER"))
                .andExpect(jsonPath("$[4].login").value("moderator"))
                .andExpect(jsonPath("$[4].role").value("MODERATOR"));
    }

    @Test
    void requestWithoutDemoUserHeaderIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Укажите заголовок X-Demo-User"))
                .andExpect(jsonPath("$.timestamp").isString());
    }

    @Test
    void requestWithUnknownDemoUserIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me").header("X-Demo-User", "unknown"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Неизвестный пользователь"));
    }

    @Test
    void meReturnsCurrentResidentProfile() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me").header("X-Demo-User", "resident"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("resident"))
                .andExpect(jsonPath("$.displayName").value("Айгуль"))
                .andExpect(jsonPath("$.role").value("RESIDENT"))
                .andExpect(jsonPath("$.permissions", contains(
                        "CATALOG_VIEW", "EVENT_PARTICIPATE", "REWARD_REDEEM")))
                .andExpect(jsonPath("$.balance").value(0))
                .andExpect(jsonPath("$.limits.maxPointsPerEvent").value(100))
                .andExpect(jsonPath("$.limits.maxEventsPerDay").value(10));
    }

    @Test
    void meReturnsOrganizerPermissions() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me").header("X-Demo-User", "organizer"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ORGANIZER"))
                .andExpect(jsonPath("$.permissions", contains(
                        "CATALOG_VIEW", "EVENT_CREATE", "EVENT_EDIT_OWN", "EVENT_VIEW_OWN", "QR_GENERATE_OWN")));
    }

    @Test
    void requestWithoutRequiredPermissionIsForbidden() throws Exception {
        mockMvc.perform(get("/api/v1/test/moderation-only").header("X-Demo-User", "resident"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.message").value("Недостаточно прав"));
    }

    @Test
    void requestWithRequiredPermissionIsAllowed() throws Exception {
        mockMvc.perform(get("/api/v1/test/moderation-only").header("X-Demo-User", "moderator"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));
    }

    @RestController
    static class TestPermissionController {

        @GetMapping("/api/v1/test/moderation-only")
        @RequirePermission(Permissions.MODERATION_DECIDE)
        Map<String, Object> moderationOnly() {
            return Map.of("ok", true);
        }
    }
}
