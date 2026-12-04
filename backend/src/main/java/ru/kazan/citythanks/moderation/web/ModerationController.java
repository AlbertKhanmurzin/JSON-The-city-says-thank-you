package ru.kazan.citythanks.moderation.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.kazan.citythanks.identity.api.CurrentUser;
import ru.kazan.citythanks.identity.api.CurrentUserProvider;
import ru.kazan.citythanks.identity.api.Permissions;
import ru.kazan.citythanks.identity.api.RequirePermission;
import ru.kazan.citythanks.moderation.api.AuditLogItemResponse;
import ru.kazan.citythanks.moderation.api.EventDiffResponse;
import ru.kazan.citythanks.moderation.api.ModerationEventDetailResponse;
import ru.kazan.citythanks.moderation.api.ModerationFilter;
import ru.kazan.citythanks.moderation.api.ModerationQueryService;
import ru.kazan.citythanks.moderation.api.ModeratorDecisionService;
import ru.kazan.citythanks.shared.web.PageResponse;

import java.util.List;

@RestController
@RequestMapping("/api/v1/moderation")
public class ModerationController {

    private final ModerationQueryService moderationQueryService;
    private final ModeratorDecisionService moderatorDecisionService;
    private final CurrentUserProvider currentUserProvider;

    public ModerationController(
            ModerationQueryService moderationQueryService,
            ModeratorDecisionService moderatorDecisionService,
            CurrentUserProvider currentUserProvider
    ) {
        this.moderationQueryService = moderationQueryService;
        this.moderatorDecisionService = moderatorDecisionService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/events")
    @RequirePermission(Permissions.MODERATION_VIEW_ALL)
    public List<ModerationEventDetailResponse> list(
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String verdict,
            @RequestParam(required = false) String source,
            @RequestParam(required = false) String verificationType,
            @RequestParam(required = false) String organizerId,
            @RequestParam(defaultValue = "false") boolean changedOnly,
            @RequestParam(defaultValue = "false") boolean includeFinished
    ) {
        return moderationQueryService.list(new ModerationFilter(
                group,
                verdict,
                source,
                verificationType,
                organizerId,
                changedOnly,
                includeFinished
        ));
    }

    @GetMapping("/events/{id}")
    @RequirePermission(Permissions.MODERATION_VIEW_ALL)
    public ModerationEventDetailResponse detail(@PathVariable String id) {
        return moderationQueryService.detail(id);
    }

    @GetMapping("/events/{id}/diff")
    @RequirePermission(Permissions.MODERATION_DIFF_VIEW)
    public EventDiffResponse diff(
            @PathVariable String id,
            @RequestParam(required = false) Integer fromVersion,
            @RequestParam(required = false) Integer toVersion
    ) {
        return moderationQueryService.diff(id, fromVersion, toVersion);
    }

    @GetMapping("/audit-logs")
    @RequirePermission(Permissions.AUDIT_VIEW)
    public PageResponse<AuditLogItemResponse> auditLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return moderationQueryService.auditLogs(page, size);
    }

    @PostMapping("/events/{id}/decisions")
    @RequirePermission(Permissions.MODERATION_DECIDE)
    public ModerationEventDetailResponse decide(
            @PathVariable String id,
            @RequestBody ModerationDecisionRequest request
    ) {
        CurrentUser moderator = currentUserProvider.currentUser();
        moderatorDecisionService.decide(id, moderator.id(), request.toCommand());
        return moderationQueryService.detail(id);
    }
}
