package com.lcq.usercenterbackend.security;

import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.InvalidCsrfTokenException;
import org.springframework.security.web.csrf.MissingCsrfTokenException;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/** 权限不足或 CSRF 校验失败时返回对应业务码的 403 JSON。 */
@Component
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    private final SecurityErrorResponseWriter responseWriter;

    public RestAccessDeniedHandler(SecurityErrorResponseWriter responseWriter) {
        this.responseWriter = responseWriter;
    }

    @Override
    public void handle(HttpServletRequest request,
                       HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        UserErrorCodeEnum errorCode = accessDeniedException instanceof MissingCsrfTokenException
                || accessDeniedException instanceof InvalidCsrfTokenException
                ? UserErrorCodeEnum.CSRF_VALIDATION_FAILED
                : UserErrorCodeEnum.ACCESS_DENIED;
        responseWriter.write(response, HttpStatus.FORBIDDEN.value(),
                errorCode);
    }
}
