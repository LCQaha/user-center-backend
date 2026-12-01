package com.lcq.usercenterbackend.user.controller;

import com.lcq.usercenterbackend.common.BaseResponse;
import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.security.LoginUserPrincipal;
import com.lcq.usercenterbackend.security.UserSessionService;
import com.lcq.usercenterbackend.user.dto.CurrentUserDTO;
import com.lcq.usercenterbackend.user.dto.LoginResultDTO;
import com.lcq.usercenterbackend.user.dto.RegisterResultDTO;
import com.lcq.usercenterbackend.user.dto.UserDeleteRequestDTO;
import com.lcq.usercenterbackend.user.dto.UserLoginRequestDTO;
import com.lcq.usercenterbackend.user.dto.UserRegisterRequestDTO;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.model.enums.UserRoleEnum;
import com.lcq.usercenterbackend.user.service.UserAccountService;
import com.lcq.usercenterbackend.user.vo.CurrentUserVO;
import com.lcq.usercenterbackend.user.vo.LoginResultVO;
import com.lcq.usercenterbackend.user.vo.RegisterUserVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.csrf.CsrfTokenRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserAccountControllerTest {

    private UserAccountService userAccountService;
    private CsrfTokenRepository csrfTokenRepository;
    private UserSessionService userSessionService;
    private UserAccountController controller;

    @BeforeEach
    void setUp() {
        userAccountService = mock(UserAccountService.class);
        csrfTokenRepository = mock(CsrfTokenRepository.class);
        userSessionService = mock(UserSessionService.class);
        controller = new UserAccountController(
                userAccountService,
                csrfTokenRepository,
                userSessionService
        );
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void loginShouldSaveNativeSecurityContext() {
        UserLoginRequestDTO requestDTO = new UserLoginRequestDTO();
        requestDTO.setUsername("testUser");
        requestDTO.setPassword("Passw0rd!");
        when(userAccountService.login("testUser", "Passw0rd!"))
                .thenReturn(new LoginResultDTO(42L, "user"));
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession session = (MockHttpSession) request.getSession(true);
        String previousSessionId = session.getId();
        doAnswer(invocation -> {
            assertNotEquals(previousSessionId, session.getId());
            return null;
        }).when(userSessionService).register(42L, session);
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();

        BaseResponse<LoginResultVO> response =
                controller.login(requestDTO, request, servletResponse);

        SecurityContext securityContext = SecurityContextHolder.getContext();
        LoginUserPrincipal principal =
                (LoginUserPrincipal) securityContext.getAuthentication().getPrincipal();
        assertEquals(42L, principal.getUserId());
        assertEquals(UserRoleEnum.USER, principal.getRole());
        assertTrue(securityContext.getAuthentication().isAuthenticated());
        assertSame(session, request.getSession(false));
        assertEquals("ok", response.getData().getStatus());
        assertEquals("account", response.getData().getType());
        assertEquals("user", response.getData().getCurrentAuthority());
        verify(csrfTokenRepository).saveToken(null, request, servletResponse);
        verify(userSessionService).register(42L, session);
    }

    @Test
    void currentUserShouldRejectRequestWithoutLoginSession() {
        MockHttpServletRequest request = new MockHttpServletRequest();

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> controller.currentUser(null)
        );

        assertSame(UserErrorCodeEnum.NOT_LOGGED_IN, exception.getErrorCode());
        verify(userAccountService, never()).getCurrentUser(42L);
    }

    @Test
    void currentUserShouldQueryFreshDataByAuthenticatedPrincipal() {
        CurrentUserDTO currentUserDTO =
                new CurrentUserDTO(
                        42L, "testUser", "测试用户", "/avatar.png", "user");
        LoginUserPrincipal principal =
                new LoginUserPrincipal(42L, UserRoleEnum.USER);
        when(userAccountService.getCurrentUser(42L)).thenReturn(currentUserDTO);

        BaseResponse<CurrentUserVO> response = controller.currentUser(principal);

        CurrentUserVO currentUser = response.getData();
        assertEquals("testUser", currentUser.getUserAccount());
        assertEquals("测试用户", currentUser.getName());
        assertEquals("/avatar.png", currentUser.getAvatar());
        assertEquals("user", currentUser.getAccess());
        verify(userAccountService).getCurrentUser(42L);
    }

    @Test
    void logoutShouldInvalidateExistingSession() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession session = (MockHttpSession) request.getSession(true);
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();

        BaseResponse<Void> response = controller.logout(request, servletResponse);

        assertTrue(session.isInvalid());
        assertNull(response.getData());
        verify(csrfTokenRepository).saveToken(null, request, servletResponse);
    }

    @Test
    void registerShouldNotTreatRegistrationAsLogin() {
        UserRegisterRequestDTO requestDTO = new UserRegisterRequestDTO();
        requestDTO.setUsername("testUser");
        requestDTO.setNickname("测试昵称");
        requestDTO.setPassword("Passw0rd!");
        requestDTO.setConfirm("Passw0rd!");
        requestDTO.setEmail("user@example.test");
        requestDTO.setIssueId("issue");
        requestDTO.setCode("123456");
        when(userAccountService.register(requestDTO))
                .thenReturn(new RegisterResultDTO(42L, "testUser"));

        BaseResponse<RegisterUserVO> response = controller.register(requestDTO);

        assertEquals("ok", response.getData().getStatus());
        assertEquals("account", response.getData().getType());
        assertEquals("guest", response.getData().getCurrentAuthority());
        assertEquals("testUser", response.getData().getUsername());
        verify(userAccountService).register(requestDTO);
    }

    @Test
    void deleteUserShouldForwardConfirmationToServiceAndInvalidateSession() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession session = (MockHttpSession) request.getSession(true);
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();
        LoginUserPrincipal principal = new LoginUserPrincipal(42L, UserRoleEnum.USER);
        when(userAccountService.deleteUser(42L, "Passw0rd!", "DELETE")).thenReturn(true);

        UserDeleteRequestDTO deleteRequest = new UserDeleteRequestDTO();
        deleteRequest.setPassword("Passw0rd!");
        deleteRequest.setConfirmation("DELETE");

        BaseResponse<Void> response =
                controller.deleteUser(principal, deleteRequest, request, servletResponse);

        assertNull(response.getData());
        verify(userAccountService).deleteUser(42L, "Passw0rd!", "DELETE");
        verify(csrfTokenRepository).saveToken(null, request, servletResponse);
        assertTrue(session.isInvalid(), "注销成功后会话应立即失效");
    }

    @Test
    void deleteUserShouldRejectWhenNoLoginSession() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();
        UserDeleteRequestDTO deleteRequest = new UserDeleteRequestDTO();
        deleteRequest.setPassword("Passw0rd!");
        deleteRequest.setConfirmation("DELETE");

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> controller.deleteUser(null, deleteRequest, request, servletResponse)
        );

        assertSame(UserErrorCodeEnum.NOT_LOGGED_IN, exception.getErrorCode());
        verify(userAccountService, never()).deleteUser(42L, "Passw0rd!", "DELETE");
        verify(csrfTokenRepository, never()).saveToken(null, request, servletResponse);
    }

    @Test
    void deleteUserShouldKeepSessionValidWhenConfirmationFails() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession session = (MockHttpSession) request.getSession(true);
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();
        LoginUserPrincipal principal = new LoginUserPrincipal(42L, UserRoleEnum.USER);
        when(userAccountService.deleteUser(42L, "WrongPass1!", "DELETE"))
                .thenThrow(new BusinessException(UserErrorCodeEnum.DELETE_PASSWORD_INVALID));

        UserDeleteRequestDTO deleteRequest = new UserDeleteRequestDTO();
        deleteRequest.setPassword("WrongPass1!");
        deleteRequest.setConfirmation("DELETE");

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> controller.deleteUser(principal, deleteRequest, request, servletResponse)
        );

        assertSame(UserErrorCodeEnum.DELETE_PASSWORD_INVALID, exception.getErrorCode());
        assertFalse(session.isInvalid(), "确认失败应保留会话以便用户重试");
        verify(csrfTokenRepository, never()).saveToken(null, request, servletResponse);
    }
}
