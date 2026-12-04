package ru.kazan.citythanks.participation.api;

import org.springframework.stereotype.Service;
import ru.kazan.citythanks.event.api.EventVersionView;
import ru.kazan.citythanks.participation.domain.DuplicateParticipationException;
import ru.kazan.citythanks.participation.domain.Participation;
import ru.kazan.citythanks.participation.domain.ParticipationStatus;
import ru.kazan.citythanks.participation.domain.SurveyAnswer;
import ru.kazan.citythanks.participation.domain.port.ParticipationRepository;
import ru.kazan.citythanks.reward.api.AccrualResult;
import ru.kazan.citythanks.reward.api.RewardApi;
import ru.kazan.citythanks.shared.error.ApiException;
import ru.kazan.citythanks.shared.error.ErrorCode;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Атомарно создаёт Participation и начисляет баллы. Используется всеми типами подтверждения.
 */
@Service
public class ParticipationRecorder {

    private final ParticipationRepository participationRepository;
    private final RewardApi rewardApi;
    private final Clock clock;
    private final AtomicLong sequence = new AtomicLong();

    public ParticipationRecorder(
            ParticipationRepository participationRepository,
            RewardApi rewardApi,
            Clock clock
    ) {
        this.participationRepository = participationRepository;
        this.rewardApi = rewardApi;
        this.clock = clock;
    }

    public synchronized ParticipationResult record(
            EventVersionView version,
            String userId,
            List<SurveyAnswer> answers
    ) {
        Participation participation = new Participation(
                "part-" + sequence.incrementAndGet(),
                version.eventId(),
                userId,
                version.version(),
                ParticipationStatus.AUTO_ACCEPTED,
                answers,
                clock.instant()
        );
        try {
            participationRepository.create(participation);
        } catch (DuplicateParticipationException exception) {
            throw new ApiException(ErrorCode.ALREADY_PARTICIPATED, "Участие уже подтверждено");
        }

        AccrualResult accrual = rewardApi.accrueForEvent(
                version.eventId(),
                userId,
                participation.id(),
                version.points()
        );
        return new ParticipationResult(
                participation.id(),
                participation.status().name(),
                accrual.entry().amount(),
                accrual.balance()
        );
    }
}
