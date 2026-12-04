package ru.kazan.citythanks.identity.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import ru.kazan.citythanks.identity.api.CurrentUser;
import ru.kazan.citythanks.identity.api.RequirePermission;
import ru.kazan.citythanks.shared.error.ErrorCode;
import ru.kazan.citythanks.shared.web.ErrorResponseWriter;

import java.io.IOException;

/**
 * Проверяет разрешения роли для методов/контроллеров, помеченных @RequirePermission.
 */
@Component
public class PermissionInterceptor implements HandlerInterceptor {

    private final ErrorResponseWriter errorResponseWriter;

    public PermissionInterceptor(ErrorResponseWriter errorResponseWriter) {
        this.errorResponseWriter = errorResponseWriter;
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler
    ) throws IOException {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }

        RequirePermission requiredPermission = AnnotatedElementUtils.findMergedAnnotation(
                handlerMethod.getMethod(), RequirePermission.class);
        if (requiredPermission == null) {
            requiredPermission = AnnotatedElementUtils.findMergedAnnotation(
                    handlerMethod.getBeanType(), RequirePermission.class);
        }
        if (requiredPermission == null) {
            return true;
        }

        Object currentUserAttribute = request.getAttribute(CurrentUser.REQUEST_ATTRIBUTE);
        if (!(currentUserAttribute instanceof CurrentUser currentUser)) {
            errorResponseWriter.write(response, ErrorCode.UNAUTHORIZED, "Пользователь не авторизован");
            return false;
        }

        for (String permission : requiredPermission.value()) {
            if (!currentUser.hasPermission(permission)) {
                errorResponseWriter.write(response, ErrorCode.FORBIDDEN, "Недостаточно прав");
                return false;
            }
        }
        return true;
    }
}
