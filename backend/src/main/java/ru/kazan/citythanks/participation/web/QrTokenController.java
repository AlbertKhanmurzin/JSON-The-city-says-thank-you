package ru.kazan.citythanks.participation.web;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.kazan.citythanks.identity.api.CurrentUser;
import ru.kazan.citythanks.identity.api.CurrentUserProvider;
import ru.kazan.citythanks.identity.api.Permissions;
import ru.kazan.citythanks.identity.api.RequirePermission;
import ru.kazan.citythanks.participation.api.QrTokenResult;
import ru.kazan.citythanks.participation.api.QrTokenService;

@RestController
@RequestMapping("/api/v1/organizer/events")
public class QrTokenController {

    private final QrTokenService qrTokenService;
    private final CurrentUserProvider currentUserProvider;

    public QrTokenController(QrTokenService qrTokenService, CurrentUserProvider currentUserProvider) {
        this.qrTokenService = qrTokenService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping("/{id}/qr-token")
    @RequirePermission(Permissions.QR_GENERATE_OWN)
    public QrTokenResult generate(@PathVariable String id) {
        CurrentUser organizer = currentUserProvider.currentUser();
        return qrTokenService.generate(id, organizer.id());
    }
}
