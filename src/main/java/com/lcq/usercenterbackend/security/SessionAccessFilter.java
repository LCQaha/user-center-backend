package com.lcq.usercenterbackend.security;

import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import org.springframework.http.HttpStatus;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/** 在 Security 加载身份、CSRF 校验以及 Session 续期前执行设备准入。 */
public class SessionAccessFilter extends OncePerRequestFilter {

    private final UserSessionService sessions;
    private final SecurityErrorResponseWriter errors;
    private final CookieSerializer cookies;

    public SessionAccessFilter(UserSessionService sessions, SecurityErrorResponseWriter errors, CookieSerializer cookies) {
        this.sessions = sessions;
        this.errors = errors;
        this.cookies = cookies;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        UserErrorCodeEnum reason = sessions.checkRequest(request);
        if (reason == null) {
            chain.doFilter(request, response);
            return;
        }
        CookieSerializer.CookieValue cookie = new CookieSerializer.CookieValue(request, response, "");
        cookie.setCookieMaxAge(0);
        cookies.writeCookieValue(cookie);
        HttpStatus status = reason == UserErrorCodeEnum.SESSION_DEVICE_LIMIT || reason == UserErrorCodeEnum.NOT_LOGGED_IN
                ? HttpStatus.UNAUTHORIZED : HttpStatus.FORBIDDEN;
        errors.write(response, status.value(), reason);
    }
}
