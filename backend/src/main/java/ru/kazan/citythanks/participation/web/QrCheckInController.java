package ru.kazan.citythanks.participation.web;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.kazan.citythanks.identity.api.CurrentUser;
import ru.kazan.citythanks.identity.api.CurrentUserProvider;
import ru.kazan.citythanks.identity.api.Permissions;
import ru.kazan.citythanks.identity.api.RequirePermission;
import ru.kazan.citythanks.participation.api.CheckInResult;
import ru.kazan.citythanks.participation.api.QrCheckInService;

@RestController
@RequestMapping("/api/v1/qr")
public class QrCheckInController {

    private final QrCheckInService qrCheckInService;
    private final CurrentUserProvider currentUserProvider;

    public QrCheckInController(QrCheckInService qrCheckInService, CurrentUserProvider currentUserProvider) {
        this.qrCheckInService = qrCheckInService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping("/check-in")
    @RequirePermission(Permissions.EVENT_PARTICIPATE)
    public CheckInResult checkIn(@RequestBody QrCheckInRequest request) {
        CurrentUser resident = currentUserProvider.currentUser();
        return qrCheckInService.checkIn(resident.id(), request.token());
    }
}
