package ru.kazan.citythanks.reward.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import ru.kazan.citythanks.reward.api.AccrualResult;
import ru.kazan.citythanks.reward.api.RewardApi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class RewardLedgerApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RewardApi rewardApi;

    @Test
    void repeatedAccrualWithSameKeyDoesNotDuplicatePoints() {
        AccrualResult first = rewardApi.accrueForEvent("evt-1", "resident", "part-1", 25);
        AccrualResult second = rewardApi.accrueForEvent("evt-1", "resident", "part-1", 25);

        assertThat(first.created()).isTrue();
        assertThat(first.balance()).isEqualTo(25);
        assertThat(second.created()).isFalse();
        assertThat(second.balance()).isEqualTo(25);
        assertThat(second.entry().id()).isEqualTo(first.entry().id());
        assertThat(rewardApi.ledger("resident")).hasSize(1);
    }

    @Test
    void ledgerEndpointReturnsBalanceAndHistory() throws Exception {
        rewardApi.accrueForEvent("evt-1", "resident", "part-1", 25);

        mockMvc.perform(get("/api/v1/me/ledger").header("X-Demo-User", "resident"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(25))
                .andExpect(jsonPath("$.entries", hasSize(1)))
                .andExpect(jsonPath("$.entries[0].type").value("ACCRUAL"))
                .andExpect(jsonPath("$.entries[0].amount").value(25))
                .andExpect(jsonPath("$.entries[0].eventId").value("evt-1"))
                .andExpect(jsonPath("$.entries[0].rewardId").doesNotExist())
                .andExpect(jsonPath("$.entries[0].createdAt").isString());
    }

    @Test
    void profileContainsActualBalance() throws Exception {
        rewardApi.accrueForEvent("evt-1", "resident", "part-1", 25);

        mockMvc.perform(get("/api/v1/auth/me").header("X-Demo-User", "resident"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(25));
    }

    @Test
    void ledgerOfOtherUserIsNotVisible() throws Exception {
        rewardApi.accrueForEvent("evt-1", "resident2", "part-2", 10);

        mockMvc.perform(get("/api/v1/me/ledger").header("X-Demo-User", "resident"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(0))
                .andExpect(jsonPath("$.entries", hasSize(0)));
    }

    @Test
    void organizerCannotViewResidentLedger() throws Exception {
        mockMvc.perform(get("/api/v1/me/ledger").header("X-Demo-User", "organizer"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
