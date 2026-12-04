package ru.kazan.citythanks.event.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.kazan.citythanks.event.api.CatalogEventView;
import ru.kazan.citythanks.event.api.CatalogService;
import ru.kazan.citythanks.identity.api.CurrentUser;
import ru.kazan.citythanks.identity.api.CurrentUserProvider;
import ru.kazan.citythanks.identity.api.Permissions;
import ru.kazan.citythanks.identity.api.RequirePermission;

import java.util.List;

@RestController
@RequestMapping("/api/v1/catalog/events")
public class CatalogController {

    private final CatalogService catalogService;
    private final CurrentUserProvider currentUserProvider;

    public CatalogController(CatalogService catalogService, CurrentUserProvider currentUserProvider) {
        this.catalogService = catalogService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping
    @RequirePermission(Permissions.CATALOG_VIEW)
    public List<CatalogEventView> list() {
        CurrentUser user = currentUserProvider.currentUser();
        return catalogService.list(user.id());
    }

    @GetMapping("/{id}")
    @RequirePermission(Permissions.CATALOG_VIEW)
    public CatalogEventView get(@PathVariable String id) {
        CurrentUser user = currentUserProvider.currentUser();
        return catalogService.get(id, user.id());
    }
}
