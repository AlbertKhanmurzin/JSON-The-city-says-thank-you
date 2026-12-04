package ru.kazan.citythanks.identity.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import ru.kazan.citythanks.identity.api.CurrentUser;
import ru.kazan.citythanks.identity.api.IdentityApi;
import ru.kazan.citythanks.shared.error.ErrorCode;
import ru.kazan.citythanks.shared.web.ErrorResponseWriter;

import java.io.IOException;
import java.util.Optional;

/**
 * Псевдовход: определяет текущего пользователя по заголовку X-Demo-User.
 * Без заголовка или с неизвестным логином возвращает 401 в едином формате ошибки.
 */
@Component
public class DemoUserAuthenticationFilter extends OncePerRequestFilter {

    public static final String DEMO_USER_HEADER = "X-Demo-User";
    private static final String PUBLIC_DEMO_USERS_PATH = "/api/v1/auth/demo-users";

    private final IdentityApi identityApi;
    private final ErrorResponseWriter errorResponseWriter;

    public DemoUserAuthenticationFilter(IdentityApi identityApi, ErrorResponseWriter errorResponseWriter) {
        this.identityApi = identityApi;
        this.errorResponseWriter = errorResponseWriter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return PUBLIC_DEMO_USERS_PATH.equals(path) || !path.startsWith("/api/v1/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String login = request.getHeader(DEMO_USER_HEADER);
        if (login == null || login.isBlank()) {
            errorResponseWriter.write(response, ErrorCode.UNAUTHORIZED, "Укажите заголовок X-Demo-User");
            return;
        }

        Optional<CurrentUser> currentUser = identityApi.findByLogin(login.trim());
        if (currentUser.isEmpty()) {
            errorResponseWriter.write(response, ErrorCode.UNAUTHORIZED, "Неизвестный пользователь");
            return;
        }

        request.setAttribute(CurrentUser.REQUEST_ATTRIBUTE, currentUser.get());
        filterChain.doFilter(request, response);
    }
}
