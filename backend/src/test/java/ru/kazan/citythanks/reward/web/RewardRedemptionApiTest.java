package ru.kazan.citythanks.reward.web;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import ru.kazan.citythanks.reward.api.RewardApi;
import ru.kazan.citythanks.reward.domain.Reward;
import ru.kazan.citythanks.reward.domain.RewardType;
import ru.kazan.citythanks.reward.domain.port.PromoCodePoolRepository;
import ru.kazan.citythanks.reward.domain.port.RewardRepository;

import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class RewardRedemptionApiTest {

    private static final String RESIDENT = "resident";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RewardApi rewardApi;

    @Autowired
    private RewardRepository rewardRepository;

    @Autowired
    private PromoCodePoolRepository promoCodePoolRepository;

    @BeforeEach
    void seedRewards() {
        rewardRepository.save(new Reward(
                "rew-1", "Промокод в кофейню", RewardType.PROMO_CODE, 25, 2, "Кофе на выбор"));
        promoCodePoolRepository.addCodes("rew-1", List.of("KZN-COFFEE-01", "KZN-COFFEE-02"));
        rewardRepository.save(new Reward(
                "rew-2", "Сертификат на мастер-класс", RewardType.CERTIFICATE, 50, 1, "Мастер-класс"));
        rewardRepository.save(new Reward(
                "rew-3", "Награда закончилась", RewardType.PROMO_CODE, 10, 0, "Нет остатка"));
        rewardRepository.save(new Reward(
                "rew-4", "Дорогая награда", RewardType.CERTIFICATE, 500, 1, "Для проверки баланса"));
    }

    @Test
    void rewardsCatalogSupportsPagination() throws Exception {
        mockMvc.perform(get("/api/v1/rewards").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(4)))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.items[0].id").value("rew-1"))
                .andExpect(jsonPath("$.items[0].type").value("PROMO_CODE"))
                .andExpect(jsonPath("$.items[0].cost").value(25))
                .andExpect(jsonPath("$.items[0].stock").value(2));

        mockMvc.perform(get("/api/v1/rewards?page=1&size=3").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void promoCodeRedemptionDeductsPointsAndReturnsCode() throws Exception {
        rewardApi.accrueForEvent("evt-1", RESIDENT, "part-1", 30);

        mockMvc.perform(post("/api/v1/rewards/rew-1/redeem")
                        .header("X-Demo-User", RESIDENT)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"idempotencyKey":"redeem-req-1"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.issueId", startsWith("iss-")))
                .andExpect(jsonPath("$.rewardId").value("rew-1"))
                .andExpect(jsonPath("$.type").value("PROMO_CODE"))
                .andExpect(jsonPath("$.cost").value(25))
                .andExpect(jsonPath("$.code").value("KZN-COFFEE-01"))
                .andExpect(jsonPath("$.qrPayload").doesNotExist())
                .andExpect(jsonPath("$.newBalance").value(5));

        mockMvc.perform(get("/api/v1/me/rewards").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].code").value("KZN-COFFEE-01"));

        mockMvc.perform(get("/api/v1/auth/me").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(5));

        mockMvc.perform(get("/api/v1/rewards").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].stock").value(1));
    }

    @Test
    void certificateRedemptionReturnsQrPayload() throws Exception {
        rewardApi.accrueForEvent("evt-1", RESIDENT, "part-1", 50);

        mockMvc.perform(post("/api/v1/rewards/rew-2/redeem")
                        .header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CERTIFICATE"))
                .andExpect(jsonPath("$.code").doesNotExist())
                .andExpect(jsonPath("$.qrPayload", startsWith("qr_reward_iss-")))
                .andExpect(jsonPath("$.newBalance").value(0));
    }

    @Test
    void redemptionWithoutEnoughPointsIsRejected() throws Exception {
        rewardApi.accrueForEvent("evt-1", RESIDENT, "part-1", 10);

        mockMvc.perform(post("/api/v1/rewards/rew-1/redeem")
                        .header("X-Demo-User", RESIDENT))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_POINTS"));

        mockMvc.perform(get("/api/v1/rewards").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].stock").value(2));
    }

    @Test
    void redemptionWithZeroStockIsRejected() throws Exception {
        rewardApi.accrueForEvent("evt-1", RESIDENT, "part-1", 100);

        mockMvc.perform(post("/api/v1/rewards/rew-3/redeem")
                        .header("X-Demo-User", RESIDENT))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OUT_OF_STOCK"));

        mockMvc.perform(get("/api/v1/auth/me").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(100));
    }

    @Test
    void repeatedRedeemWithSameIdempotencyKeyDoesNotChargeTwice() throws Exception {
        rewardApi.accrueForEvent("evt-1", RESIDENT, "part-1", 100);

        String firstBody = mockMvc.perform(post("/api/v1/rewards/rew-1/redeem")
                        .header("X-Demo-User", RESIDENT)
                        .header("Idempotency-Key", "redeem-same"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newBalance").value(75))
                .andReturn().getResponse().getContentAsString();
        String firstIssueId = com.jayway.jsonpath.JsonPath.read(firstBody, "$.issueId");

        mockMvc.perform(post("/api/v1/rewards/rew-1/redeem")
                        .header("X-Demo-User", RESIDENT)
                        .header("Idempotency-Key", "redeem-same")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"idempotencyKey":""}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.issueId").value(firstIssueId))
                .andExpect(jsonPath("$.newBalance").value(75));

        mockMvc.perform(get("/api/v1/auth/me").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(75));

        mockMvc.perform(get("/api/v1/me/ledger").header("X-Demo-User", RESIDENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries", hasSize(2)));
    }

    @Test
    void organizerCannotRedeemRewards() throws Exception {
        mockMvc.perform(post("/api/v1/rewards/rew-1/redeem")
                        .header("X-Demo-User", "organizer"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
