package com.lcq.usercenterbackend.user.controller;

import com.lcq.usercenterbackend.common.BaseResponse;
import com.lcq.usercenterbackend.common.SessionConstants;
import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.user.dto.CurrentUserDTO;
import com.lcq.usercenterbackend.user.dto.LoginResultDTO;
import com.lcq.usercenterbackend.user.dto.UserLoginRequestDTO;
import com.lcq.usercenterbackend.user.dto.UserRegisterRequestDTO;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;
import com.lcq.usercenterbackend.user.service.UserAccountService;
import com.lcq.usercenterbackend.user.vo.CurrentUserVO;
import com.lcq.usercenterbackend.user.vo.LoginResultVO;
import com.lcq.usercenterbackend.user.vo.RegisterUserVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserAccountControllerTest {

    private UserAccountService userAccountService;
    private UserAccountController controller;

    @BeforeEach
    void setUp() {
        userAccountService = mock(UserAccountService.class);
        controller = new UserAccountController(userAccountService);
    }

    @Test
    void loginShouldCreateSessionWithOnlyUserId() {
        UserLoginRequestDTO requestDTO = new UserLoginRequestDTO();
        requestDTO.setUsername("testUser");
        requestDTO.setPassword("Passw0rd!");
        when(userAccountService.login("testUser", "Passw0rd!"))
                .thenReturn(new LoginResultDTO(42L, "user"));
        MockHttpServletRequest request = new MockHttpServletRequest();

        BaseResponse<LoginResultVO> response = controller.login(requestDTO, request);

        assertEquals(42L, request.getSession(false)
                .getAttribute(SessionConstants.LOGIN_USER_ID));
        assertEquals("ok", response.getData().getStatus());
        assertEquals("account", response.getData().getType());
        assertEquals("user", response.getData().getCurrentAuthority());
    }

    @Test
    void currentUserShouldRejectRequestWithoutLoginSession() {
        MockHttpServletRequest request = new MockHttpServletRequest();

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> controller.currentUser(request)
        );

        assertSame(UserErrorCodeEnum.NOT_LOGGED_IN, exception.getErrorCode());
        verify(userAccountService, never()).getCurrentUser(42L);
    }

    @Test
    void currentUserShouldQueryFreshUserDataBySessionUserId() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.getSession(true).setAttribute(SessionConstants.LOGIN_USER_ID, 42L);
        when(userAccountService.getCurrentUser(42L)).thenReturn(
                new CurrentUserDTO(42L, "测试用户", "/avatar.png", "user")
        );

        BaseResponse<CurrentUserVO> response = controller.currentUser(request);

        CurrentUserVO currentUser = response.getData();
        assertEquals("42", currentUser.getUserId());
        assertEquals("测试用户", currentUser.getName());
        assertEquals("/avatar.png", currentUser.getAvatar());
        assertEquals("user", currentUser.getAccess());
        verify(userAccountService).getCurrentUser(42L);
    }

    @Test
    void logoutShouldInvalidateExistingSession() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession session = (MockHttpSession) request.getSession(true);

        BaseResponse<Void> response = controller.logout(request);

        assertTrue(session.isInvalid());
        assertNull(response.getData());
    }

    @Test
    void registerShouldNotTreatRegistrationAsLogin() {
        UserRegisterRequestDTO requestDTO = new UserRegisterRequestDTO();
        requestDTO.setUsername("testUser");
        requestDTO.setPassword("Passw0rd!");
        requestDTO.setConfirm("Passw0rd!");
        when(userAccountService.register("testUser", "Passw0rd!", "Passw0rd!"))
                .thenReturn(42L);

        BaseResponse<RegisterUserVO> response = controller.register(requestDTO);

        assertEquals("ok", response.getData().getStatus());
        assertEquals("account", response.getData().getType());
        assertEquals("guest", response.getData().getCurrentAuthority());
        verify(userAccountService).register("testUser", "Passw0rd!", "Passw0rd!");
    }
}
