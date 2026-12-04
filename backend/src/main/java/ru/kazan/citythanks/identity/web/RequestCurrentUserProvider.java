package ru.kazan.citythanks.identity.web;

import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import ru.kazan.citythanks.identity.api.CurrentUser;
import ru.kazan.citythanks.identity.api.CurrentUserProvider;
import ru.kazan.citythanks.shared.error.ApiException;
import ru.kazan.citythanks.shared.error.ErrorCode;

@Component
public class RequestCurrentUserProvider implements CurrentUserProvider {

    @Override
    public CurrentUser currentUser() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Пользователь не авторизован");
        }
        Object currentUser = attributes.getAttribute(CurrentUser.REQUEST_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
        if (currentUser instanceof CurrentUser user) {
            return user;
        }
        throw new ApiException(ErrorCode.UNAUTHORIZED, "Пользователь не авторизован");
    }
}
