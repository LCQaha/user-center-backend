package com.lcq.usercenterbackend.security;

import com.lcq.usercenterbackend.mail.RegistrationEmailController;
import com.lcq.usercenterbackend.mail.RegistrationEmailVerificationService;
import com.lcq.usercenterbackend.common.PageResult;
import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.config.SecurityConfig;
import com.lcq.usercenterbackend.user.controller.UserAccountController;
import com.lcq.usercenterbackend.user.controller.AccountSettingsController;
import com.lcq.usercenterbackend.user.controller.PasswordRecoveryController;
import com.lcq.usercenterbackend.user.dto.BindEmailRequestDTO;
import com.lcq.usercenterbackend.user.controller.AdminUserController;
import com.lcq.usercenterbackend.user.dto.CurrentUserDTO;
import com.lcq.usercenterbackend.user.dto.LoginResultDTO;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.exception.AccountBannedException;
import com.lcq.usercenterbackend.user.mapper.UserAccountMapper;
import com.lcq.usercenterbackend.user.mapper.UserBanRecordMapper;
import com.lcq.usercenterbackend.user.model.enums.UserRoleEnum;
import com.lcq.usercenterbackend.user.service.UserAccountService;
import com.lcq.usercenterbackend.user.service.UserBanService;
import com.lcq.usercenterbackend.user.vo.BanNoticeVO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        UserAccountController.class,
        RegistrationEmailController.class,
        CsrfTokenController.class,
        AccountSettingsController.class,
        PasswordRecoveryController.class,
        AdminUserController.class
})
@Import({
        SecurityConfig.class,
        SecurityErrorResponseWriter.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        SecurityAuthorizationTest.AdminTestController.class
})
class SecurityAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private UserAccountService userAccountService;

    @MockBean
    private RegistrationEmailVerificationService emailVerification;

    @MockBean
    private UserBanService userBanService;

    @MockBean
    private UserSessionService userSessionService;

    @MockBean
    private CookieSerializer cookieSerializer;

    // 主应用上的 @MapperScan 在 WebMvcTest 中仍会注册 Mapper，需要用 Mock 隔离数据库。
    @MockBean
    private UserAccountMapper userAccountMapper;

    @MockBean
    private UserBanRecordMapper userBanRecordMapper;

    @Test
    void registrationEmailCodeShouldRequireCsrfAndAllowAnonymousRequestsWithToken() throws Exception {
        String body = "{\"email\":\"test@example.test\"}";
        mockMvc.perform(post("/register/email-code").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A0206"));

        verify(emailVerification, never()).issue(any(), any());
        when(emailVerification.issue("test@example.test", "127.0.0.1"))
                .thenReturn(new RegistrationEmailVerificationService.Issue("example-issue", 60, 1800000000000L));
        mockMvc.perform(post("/register/email-code").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("00000"))
                .andExpect(jsonPath("$.data.issueId").value("example-issue"))
                .andExpect(jsonPath("$.data.retryAfterSeconds").value(60))
                .andExpect(jsonPath("$.data.expiresAt").value(1800000000000L));
    }

    @Test
    void registerShouldRejectLegacyRequestWithoutEmailProof() throws Exception {
        String body = "{\"nickname\":\"张三\",\"password\":\"Passw0rd!\",\"confirm\":\"Passw0rd!\"}";
        mockMvc.perform(post("/register").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0001"));
        verify(userAccountService, never()).register(any());
    }

    @Test
    void loginShouldRequireCsrfTokenEvenThoughItDoesNotRequireAuthentication() throws Exception {
        mockMvc.perform(post("/login/account")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"normalUser\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A0206"));

        verify(userAccountService, never()).login("normalUser", "Passw0rd!");
    }

    @Test
    void loginShouldSucceedWithCsrfTokenWithoutAuthentication() throws Exception {
        when(userAccountService.login("normalUser", "Passw0rd!"))
                .thenReturn(new LoginResultDTO(1L, "user"));

        MvcResult loginResult = mockMvc.perform(post("/login/account")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"normalUser\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("00000"))
                .andExpect(jsonPath("$.data.currentAuthority").value("user"))
                .andReturn();

        // 模拟浏览器继续携带同一个 JSESSIONID，验证框架能自动恢复登录身份。
        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
        assertNotNull(session);
        when(userAccountService.getCurrentUser(1L))
                .thenReturn(new CurrentUserDTO(
                        1L, "normalUser", "普通用户", null, "user"));

        mockMvc.perform(get("/currentUser").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userid").value("normalUser"))
                .andExpect(jsonPath("$.data.access").value("user"));
    }

    @Test
    void disabledAccountLoginShouldReturnForbiddenWithBusinessCode() throws Exception {
        LocalDateTime startAt = LocalDateTime.of(2026, 9, 6, 8, 0);
        LocalDateTime endAt = LocalDateTime.of(2026, 9, 13, 8, 0);
        when(userAccountService.login("disabledUser", "Passw0rd!"))
                .thenThrow(new AccountBannedException(
                        new BanNoticeVO("发布违规内容", startAt, endAt, false)));

        mockMvc.perform(post("/login/account")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"disabledUser\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A0202"))
                .andExpect(jsonPath("$.message").value("账号已被禁用"))
                .andExpect(jsonPath("$.data.reason").value("发布违规内容"))
                .andExpect(jsonPath("$.data.endAt").value("2026-09-13T08:00:00"))
                .andExpect(jsonPath("$.data.permanent").value(false))
                .andExpect(jsonPath("$.data.internalRemark").doesNotExist());
    }

    @Test
    void protectedApiShouldRejectAnonymousRequest() throws Exception {
        mockMvc.perform(get("/currentUser"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("A0201"));
    }

    @Test
    void ordinaryApiShouldAllowLoggedInUser() throws Exception {
        when(userAccountService.searchUsers(any()))
                .thenReturn(new PageResult<>(Collections.emptyList(), 0L));

        mockMvc.perform(get("/users/search").with(loginAs(1L, "user")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("00000"));
    }

    @Test
    void legacyApiPrefixShouldNotBeMappedByBackend() throws Exception {
        mockMvc.perform(get("/api/currentUser").with(loginAs(1L, "user")))
                .andExpect(status().isNotFound());
    }

    @Test
    void currentUserShouldExposeFreshRole() throws Exception {
        when(userAccountService.getCurrentUser(2L))
                .thenReturn(new CurrentUserDTO(
                        2L, "adminUser", "用户2", "/avatar.png", "admin"));

        mockMvc.perform(get("/currentUser").with(loginAs(2L, "admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userid").value("adminUser"))
                .andExpect(jsonPath("$.data.access").value("admin"));
    }

    @Test
    void adminApiShouldRejectOrdinaryUser() throws Exception {
        mockMvc.perform(get("/admin/test").with(loginAs(1L, "user")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A0205"));
    }

    @Test
    void adminApiShouldAllowAdministrator() throws Exception {
        mockMvc.perform(get("/admin/test").with(loginAs(2L, "admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("00000"));
    }

    @Test
    void adminApiShouldAllowSuperAdministrator() throws Exception {
        mockMvc.perform(get("/admin/test").with(loginAs(5L, "super_admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("00000"));
    }

    @Test
    void disabledAccountShouldBeRejectedWhenCurrentUserIsReloaded() throws Exception {
        when(userAccountService.getCurrentUser(3L))
                .thenThrow(new BusinessException(UserErrorCodeEnum.ACCOUNT_DISABLED));

        mockMvc.perform(get("/currentUser").with(loginAs(3L, "user")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A0202"));
    }

    @Test
    void csrfEndpointShouldIssueSessionBackedToken() throws Exception {
        mockMvc.perform(get("/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.headerName").value("X-CSRF-TOKEN"))
                .andExpect(jsonPath("$.data.token").isNotEmpty());
    }

    @Test
    void authenticatedWriteShouldRequireCsrfToken() throws Exception {
        mockMvc.perform(delete("/account")
                        .with(loginAs(1L, "user"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Passw0rd!\",\"confirmation\":\"DELETE\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A0206"));

        verify(userAccountService, never()).deleteUser(anyLong(), any(), any());
    }

    @Test
    void authenticatedWriteShouldPassWithCsrfToken() throws Exception {
        when(userAccountService.deleteUser(1L, "Passw0rd!", "DELETE")).thenReturn(true);

        mockMvc.perform(delete("/account")
                        .with(loginAs(1L, "user"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Passw0rd!\",\"confirmation\":\"DELETE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("00000"));

        verify(userAccountService).deleteUser(1L, "Passw0rd!", "DELETE");
    }

    @Test
    void profileUpdateShouldRequireCsrfToken() throws Exception {
        mockMvc.perform(patch("/account/profile")
                        .with(loginAs(1L, "user"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"新昵称\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A0206"));

        verify(userAccountService, never()).updateProfile(anyLong(), any());
    }

    @Test
    void emailBindingRequiresCurrentCredentialsAndProof() throws Exception {
        mockMvc.perform(delete("/account/email").with(loginAs(1L, "user")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"Password1!\"}"))
                .andExpect(jsonPath("$.code").value("A0002"));
        mockMvc.perform(post("/account/email").with(loginAs(1L, "user")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"User@Example.com\"}"))
                .andExpect(jsonPath("$.code").value("A0001"));
        verify(userAccountService, never()).bindEmail(anyLong(), any());

        mockMvc.perform(post("/account/email").with(loginAs(1L, "user")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"User@Example.com\",\"password\":\"Password1!\",\"issueId\":\"issue\",\"code\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("00000"));
        verify(userAccountService).bindEmail(1L, new BindEmailRequestDTO("User@Example.com", "Password1!", "issue", "123456"));
    }

    @Test
    void forgotPasswordIsAnonymousButRequiresCsrf() throws Exception {
        String json = "{\"email\":\"user@example.com\"}";
        mockMvc.perform(post("/password/forgot/email-code").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/password/forgot/email-code").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("00000"));
        verify(userAccountService).issuePasswordResetCode("user@example.com", "127.0.0.1");
    }

    @Test
    void adminUserListShouldRejectOrdinaryUser() throws Exception {
        mockMvc.perform(get("/admin/users").with(loginAs(1L, "user")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A0205"));

        verify(userAccountService, never()).listAdminUsers(anyLong(), any());
    }

    @Test
    void adminUserListShouldAllowAdministrator() throws Exception {
        when(userAccountService.listAdminUsers(anyLong(), any()))
                .thenReturn(new PageResult<>(Collections.emptyList(), 0L));

        mockMvc.perform(get("/admin/users").with(loginAs(2L, "admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("00000"))
                .andExpect(jsonPath("$.data.total").value(0));

        verify(userAccountService).listAdminUsers(anyLong(), any());
    }

    @Test
    void superAdministratorShouldChangeRoleWithCsrfToken() throws Exception {
        when(userAccountService.changeUserRole(5L, "zhangsan", "admin"))
                .thenReturn(true);

        mockMvc.perform(post("/admin/users/zhangsan/role")
                        .with(loginAs(5L, "super_admin"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"admin\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("00000"));

        verify(userAccountService).changeUserRole(5L, "zhangsan", "admin");
    }

    @Test
    void ordinaryUserShouldNotCallBanEndpoint() throws Exception {
        mockMvc.perform(post("/admin/users/zhangsan/ban")
                        .with(loginAs(1L, "user"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"违规内容\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A0205"));

        verify(userBanService, never()).banUser(anyLong(), any(), any());
    }

    @Test
    void administratorShouldBanUserWithCsrfToken() throws Exception {
        mockMvc.perform(post("/admin/users/zhangsan/ban")
                        .with(loginAs(2L, "admin"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"违规内容\","
                                + "\"endAt\":\"2026-09-13T08:00:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("00000"));

        verify(userBanService).banUser(anyLong(), any(), any());
    }

    @Test
    void banEndpointShouldValidateReason() throws Exception {
        mockMvc.perform(post("/admin/users/zhangsan/ban")
                        .with(loginAs(2L, "admin"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0001"))
                .andExpect(jsonPath("$.message").value("封禁原因不能为空"));

        verify(userBanService, never()).banUser(anyLong(), any(), any());
    }

    @Test
    void administratorShouldListBanHistory() throws Exception {
        when(userBanService.listBanRecords(2L, "zhangsan"))
                .thenReturn(Collections.emptyList());

        mockMvc.perform(get("/admin/users/zhangsan/ban-records")
                        .with(loginAs(2L, "admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    void deleteAccountShouldRejectWhenRequestBodyIsMissing() throws Exception {
        mockMvc.perform(delete("/account")
                        .with(loginAs(1L, "user"))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0003"));

        verify(userAccountService, never()).deleteUser(anyLong(), any(), any());
    }

    private RequestPostProcessor loginAs(long userId, String access) {
        UserRoleEnum role = UserRoleEnum.fromAccess(access).orElseThrow();
        LoginUserPrincipal principal = new LoginUserPrincipal(userId, role);
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(
                        principal,
                        null,
                        Collections.singletonList(
                                new SimpleGrantedAuthority(role.getAuthority()))
                );
        return authentication(authentication);
    }

    @RestController
    @RequestMapping("/admin")
    static class AdminTestController {

        @GetMapping("/test")
        public com.lcq.usercenterbackend.common.BaseResponse<Void> test() {
            return com.lcq.usercenterbackend.common.BaseResponse.success(null);
        }
    }
}
