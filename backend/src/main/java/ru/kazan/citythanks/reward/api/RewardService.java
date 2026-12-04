package ru.kazan.citythanks.reward.api;

import org.springframework.stereotype.Service;
import ru.kazan.citythanks.reward.domain.LedgerEntry;
import ru.kazan.citythanks.reward.domain.LedgerEntryType;
import ru.kazan.citythanks.reward.domain.Reward;
import ru.kazan.citythanks.reward.domain.RewardIssue;
import ru.kazan.citythanks.reward.domain.RewardType;
import ru.kazan.citythanks.reward.domain.port.LedgerRepository;
import ru.kazan.citythanks.reward.domain.port.PromoCodePoolRepository;
import ru.kazan.citythanks.reward.domain.port.RewardIssueRepository;
import ru.kazan.citythanks.reward.domain.port.RewardRepository;
import ru.kazan.citythanks.shared.api.AuditService;
import ru.kazan.citythanks.shared.error.ApiException;
import ru.kazan.citythanks.shared.error.ErrorCode;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class RewardService implements RewardApi {

    private final RewardRepository rewardRepository;
    private final PromoCodePoolRepository promoCodePoolRepository;
    private final RewardIssueRepository rewardIssueRepository;
    private final LedgerRepository ledgerRepository;
    private final LedgerService ledgerService;
    private final AuditService auditService;
    private final Clock clock;
    private final AtomicLong sequence = new AtomicLong();

    public RewardService(
            RewardRepository rewardRepository,
            PromoCodePoolRepository promoCodePoolRepository,
            RewardIssueRepository rewardIssueRepository,
            LedgerRepository ledgerRepository,
            LedgerService ledgerService,
            AuditService auditService,
            Clock clock
    ) {
        this.rewardRepository = rewardRepository;
        this.promoCodePoolRepository = promoCodePoolRepository;
        this.rewardIssueRepository = rewardIssueRepository;
        this.ledgerRepository = ledgerRepository;
        this.ledgerService = ledgerService;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Override
    public int balance(String userId) {
        return ledgerService.balance(userId);
    }

    @Override
    public List<LedgerEntryView> ledger(String userId) {
        return ledgerService.ledger(userId);
    }

    @Override
    public int accruedForEvent(String eventId, String userId) {
        return ledgerService.accruedForEvent(eventId, userId);
    }

    @Override
    public AccrualResult accrueForEvent(String eventId, String userId, String participationId, int points) {
        return ledgerService.accrueForEvent(eventId, userId, participationId, points);
    }

    @Override
    public List<RewardView> rewards() {
        return rewardRepository.findAll().stream()
                .map(RewardService::toView)
                .toList();
    }

    @Override
    public List<RewardIssueView> issues(String userId) {
        return rewardIssueRepository.findByUserId(userId).stream()
                .map(RewardService::toView)
                .toList();
    }

    @Override
    public synchronized RedeemResult redeem(String rewardId, String userId, String idempotencyKey) {
        String key = trimToNull(idempotencyKey);
        if (key != null) {
            Optional<RewardIssue> existing = rewardIssueRepository.findByIdempotencyKey(key);
            if (existing.isPresent()) {
                RewardIssue issue = existing.get();
                if (!issue.userId().equals(userId) || !issue.rewardId().equals(rewardId)) {
                    throw new ApiException(ErrorCode.CONFLICT, "idempotencyKey уже использован");
                }
                return toRedeemResult(issue, ledgerRepository.balance(userId));
            }
        }

        Reward reward = rewardRepository.findById(rewardId)
                .orElseThrow(() -> ApiException.notFound("Награда не найдена"));
        if (reward.stock() <= 0) {
            throw new ApiException(ErrorCode.OUT_OF_STOCK, "Награда закончилась");
        }
        int balance = ledgerRepository.balance(userId);
        if (balance <= 0 || balance < reward.cost()) {
            throw new ApiException(ErrorCode.INSUFFICIENT_POINTS, "Недостаточно баллов");
        }

        String issueId = "iss-" + sequence.incrementAndGet();
        String code = null;
        String qrPayload = null;
        if (reward.type() == RewardType.PROMO_CODE) {
            code = promoCodePoolRepository.takeCode(rewardId)
                    .orElseThrow(() -> new ApiException(ErrorCode.OUT_OF_STOCK, "Награда закончилась"));
        } else {
            qrPayload = "qr_reward_" + issueId;
        }

        String effectiveKey = key == null ? "redeem:" + UUID.randomUUID() : key;
        RewardIssue issue = new RewardIssue(
                issueId,
                userId,
                rewardId,
                reward.title(),
                reward.type(),
                reward.cost(),
                code,
                qrPayload,
                effectiveKey,
                clock.instant()
        );

        rewardRepository.save(reward.withStock(reward.stock() - 1));
        rewardIssueRepository.save(issue);

        LedgerEntry redemption = new LedgerEntry(
                "led-r-" + issueId,
                userId,
                LedgerEntryType.REDEMPTION,
                -reward.cost(),
                null,
                rewardId,
                null,
                "redemption:" + issueId,
                clock.instant()
        );
        ledgerRepository.appendIfAbsent(redemption);
        auditService.log(
                userId,
                "REWARD_REDEEM",
                "Reward",
                rewardId,
                "issueId=" + issueId + "; cost=" + reward.cost()
        );
        return toRedeemResult(issue, ledgerRepository.balance(userId));
    }

    @Override
    public boolean hasEventAccruals(String eventId) {
        return ledgerService.hasEventAccruals(eventId);
    }

    @Override
    public void revokeEventPoints(String eventId, List<String> userIds) {
        ledgerService.revokeEventPoints(eventId, userIds);
    }

    private static RewardView toView(Reward reward) {
        return new RewardView(
                reward.id(),
                reward.title(),
                reward.type().name(),
                reward.cost(),
                reward.stock(),
                reward.description()
        );
    }

    private static RewardIssueView toView(RewardIssue issue) {
        return new RewardIssueView(
                issue.id(),
                issue.rewardId(),
                issue.title(),
                issue.type().name(),
                issue.cost(),
                issue.code(),
                issue.qrPayload(),
                issue.createdAt()
        );
    }

    private static RedeemResult toRedeemResult(RewardIssue issue, int newBalance) {
        return new RedeemResult(
                issue.id(),
                issue.rewardId(),
                issue.title(),
                issue.type().name(),
                issue.cost(),
                issue.code(),
                issue.qrPayload(),
                newBalance,
                issue.createdAt()
        );
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
