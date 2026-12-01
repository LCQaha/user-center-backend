package com.lcq.usercenterbackend.service;

import org.springframework.boot.test.mock.mockito.MockBean;
import com.lcq.usercenterbackend.mail.RegistrationEmailVerificationService;
import com.lcq.usercenterbackend.common.PageResult;
import com.lcq.usercenterbackend.common.error.CommonErrorCodeEnum;
import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.user.dto.UserSearchRequestDTO;
import com.lcq.usercenterbackend.user.model.do_.UserAccountDO;
import com.lcq.usercenterbackend.user.service.UserAccountService;
import com.lcq.usercenterbackend.user.vo.PublicUserVO;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.util.List;
import java.util.UUID;

import static com.lcq.usercenterbackend.service.RegistrationRequests.registration;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author lcq
 * @version 1.0
 */
@SpringBootTest
@Transactional
public class UserSearchServiceTest {

    @MockBean
    private RegistrationEmailVerificationService emailVerification;

    @Resource
    private UserAccountService userAccountService;

    @Test
    public void searchShouldFilterByNicknameAndReturnOnlyPublicFields() {
        String nickname = "n" + randomToken();
        UserAccountDO user = registerUserWithNickname(nickname);

        UserSearchRequestDTO request = new UserSearchRequestDTO();
        request.setNickname(nickname);

        PageResult<PublicUserVO> result = userAccountService.searchUsers(request);

        assertAll(
                () -> assertEquals(1L, result.getTotal(), "昵称过滤应该只命中一条"),
                () -> assertEquals(1, result.getList().size()),
                () -> assertEquals(user.getUserAccount(), result.getList().get(0).getUserAccount()),
                () -> assertEquals(nickname, result.getList().get(0).getNickname()),
                () -> assertNotNull(result.getList().get(0).getAvatarUrl())
        );
        // PublicUserVO 类型上只有 userAccount/nickname/avatarUrl，天然无法泄露敏感字段。
    }

    @Test
    public void searchShouldReturnEmptyResultWhenNoFilterProvided() {
        // 完全空请求：未提供任何过滤条件 → 直接返回空结果，不执行全表查询
        PageResult<PublicUserVO> emptyRequest =
                userAccountService.searchUsers(new UserSearchRequestDTO());

        assertAll(
                () -> assertNotNull(emptyRequest.getList()),
                () -> assertTrue(emptyRequest.getList().isEmpty()),
                () -> assertEquals(0L, emptyRequest.getTotal())
        );

        // 只有空白昵称：hasText 为 false，同样视为无条件
        UserSearchRequestDTO blankNicknameRequest = new UserSearchRequestDTO();
        blankNicknameRequest.setNickname("   ");
        PageResult<PublicUserVO> blankNickname =
                userAccountService.searchUsers(blankNicknameRequest);

        assertAll(
                () -> assertNotNull(blankNickname.getList()),
                () -> assertTrue(blankNickname.getList().isEmpty()),
                () -> assertEquals(0L, blankNickname.getTotal())
        );
    }

    @Test
    public void searchShouldMatchNicknamePartiallyAndTrimKeyword() {
        String keyword = randomToken();
        UserAccountDO user = registerUserWithNickname("昵称-" + keyword + "-测试");

        UserSearchRequestDTO request = new UserSearchRequestDTO();
        request.setNickname("  " + keyword + "  ");

        PageResult<PublicUserVO> result = userAccountService.searchUsers(request);

        assertAll(
                () -> assertEquals(1L, result.getTotal()),
                () -> assertEquals(user.getUserAccount(), result.getList().get(0).getUserAccount())
        );
    }

    @Test
    public void searchShouldFilterByExactUseridWhenNicknameIsAbsent() {
        UserAccountDO user = registerUserWithNickname("昵称-" + randomToken());

        UserSearchRequestDTO exactRequest = new UserSearchRequestDTO();
        exactRequest.setUserid("  " + user.getUserAccount() + "  ");
        PageResult<PublicUserVO> exactResult = userAccountService.searchUsers(exactRequest);

        UserSearchRequestDTO partialRequest = new UserSearchRequestDTO();
        partialRequest.setUserid(user.getUserAccount().substring(1));
        PageResult<PublicUserVO> partialResult = userAccountService.searchUsers(partialRequest);

        assertAll(
                () -> assertEquals(1L, exactResult.getTotal(), "userid 应去除首尾空格后精确匹配"),
                () -> assertEquals(user.getUserAccount(), exactResult.getList().get(0).getUserAccount()),
                () -> assertEquals(0L, partialResult.getTotal(), "userid 不应执行模糊匹配"),
                () -> assertTrue(partialResult.getList().isEmpty())
        );
    }

    @Test
    public void searchShouldCombineUseridAndNicknameWithAnd() {
        String sharedKeyword = randomToken();
        UserAccountDO expected = registerUserWithNickname("共同昵称-" + sharedKeyword);
        registerUserWithNickname("另一个共同昵称-" + sharedKeyword);

        UserSearchRequestDTO request = new UserSearchRequestDTO();
        request.setUserid(expected.getUserAccount());
        request.setNickname(sharedKeyword);

        PageResult<PublicUserVO> result = userAccountService.searchUsers(request);

        assertAll(
                () -> assertEquals(1L, result.getTotal(), "userid 与 nickname 应使用 AND 组合"),
                () -> assertEquals(expected.getUserAccount(), result.getList().get(0).getUserAccount())
        );
    }

    @Test
    public void searchShouldReturnEmptyPageWhenNoUserMatches() {
        UserSearchRequestDTO request = new UserSearchRequestDTO();
        request.setNickname("不存在的昵称-" + randomToken());

        PageResult<PublicUserVO> result = userAccountService.searchUsers(request);

        assertAll(
                () -> assertEquals(0L, result.getTotal()),
                () -> assertNotNull(result.getList()),
                () -> assertTrue(result.getList().isEmpty())
        );
    }

    @Test
    public void searchShouldPaginateAndOrderByNewestUserFirst() {
        String keyword = "分页-" + randomToken();
        UserAccountDO first = registerUserWithNickname(keyword + "-first");
        UserAccountDO second = registerUserWithNickname(keyword + "-second");
        UserAccountDO third = registerUserWithNickname(keyword + "-third");

        UserSearchRequestDTO firstPageRequest = new UserSearchRequestDTO();
        firstPageRequest.setNickname(keyword);
        firstPageRequest.setCurrent(1L);
        firstPageRequest.setPageSize(2L);
        PageResult<PublicUserVO> firstPage = userAccountService.searchUsers(firstPageRequest);

        UserSearchRequestDTO secondPageRequest = new UserSearchRequestDTO();
        secondPageRequest.setNickname(keyword);
        secondPageRequest.setCurrent(2L);
        secondPageRequest.setPageSize(2L);
        PageResult<PublicUserVO> secondPage = userAccountService.searchUsers(secondPageRequest);

        List<String> firstPageAccounts = firstPage.getList().stream()
                .map(PublicUserVO::getUserAccount)
                .toList();
        List<String> secondPageAccounts = secondPage.getList().stream()
                .map(PublicUserVO::getUserAccount)
                .toList();

        assertAll(
                () -> assertEquals(3L, firstPage.getTotal(), "共享关键字应恰好命中 3 条"),
                () -> assertEquals(
                        List.of(third.getUserAccount(), second.getUserAccount()),
                        firstPageAccounts,
                        "第 1 页应按 id 倒序返回最新两条"),
                () -> assertEquals(3L, secondPage.getTotal()),
                () -> assertEquals(
                        List.of(first.getUserAccount()),
                        secondPageAccounts,
                        "第 2 页应返回最早的一条")
        );
    }

    @Test
    public void searchShouldFallBackToFirstPageAndDefaultPageSizeForNonPositiveValues() {
        UserAccountDO user = registerUserWithNickname("分页边界-" + randomToken());

        UserSearchRequestDTO request = new UserSearchRequestDTO();
        request.setUserid(user.getUserAccount());
        request.setNickname(user.getNickname());
        request.setCurrent(0L);
        request.setPageSize(-1L);

        PageResult<PublicUserVO> result = userAccountService.searchUsers(request);

        assertAll(
                () -> assertEquals(1L, result.getTotal()),
                () -> assertEquals(1, result.getList().size()),
                () -> assertEquals(user.getUserAccount(), result.getList().get(0).getUserAccount())
        );
    }

    @Test
    public void searchShouldFallBackToDefaultsForNullPagingValues() {
        UserAccountDO user = registerUserWithNickname("空分页参数-" + randomToken());

        UserSearchRequestDTO request = new UserSearchRequestDTO();
        request.setUserid(user.getUserAccount());
        request.setNickname(user.getNickname());
        request.setCurrent(null);
        request.setPageSize(null);

        PageResult<PublicUserVO> result = userAccountService.searchUsers(request);

        assertAll(
                () -> assertEquals(1L, result.getTotal()),
                () -> assertEquals(1, result.getList().size()),
                () -> assertEquals(user.getUserAccount(), result.getList().get(0).getUserAccount())
        );
    }

    @Test
    public void searchShouldAcceptMaximumPageSize() {
        String token = randomToken();
        UserSearchRequestDTO request = new UserSearchRequestDTO();
        request.setUserid("u" + token);
        request.setNickname("不存在的昵称-" + token);
        request.setPageSize(20L);

        PageResult<PublicUserVO> result = userAccountService.searchUsers(request);

        assertAll(
                () -> assertEquals(0L, result.getTotal()),
                () -> assertTrue(result.getList().isEmpty())
        );
    }

    @Test
    public void searchShouldRejectOversizedPageSize() {
        UserSearchRequestDTO request = new UserSearchRequestDTO();
        request.setPageSize(21L);

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> userAccountService.searchUsers(request)
        );
        assertSame(CommonErrorCodeEnum.PARAM_ERROR, exception.getErrorCode());
    }

    @Test
    public void searchShouldExcludeLogicallyDeletedUsers() {
        UserAccountDO user = registerUserWithNickname("已注销-" + randomToken());
        assertTrue(userAccountService.removeById(user.getId()), "逻辑删除应该成功");

        UserSearchRequestDTO request = new UserSearchRequestDTO();
        request.setUserid(user.getUserAccount());
        request.setNickname(user.getNickname());

        PageResult<PublicUserVO> result = userAccountService.searchUsers(request);

        assertAll(
                () -> assertEquals(0L, result.getTotal()),
                () -> assertTrue(result.getList().isEmpty())
        );
    }

    private UserAccountDO registerUserWithNickname(String nickname) {
        String account = "u" + randomToken();
        long userId = userAccountService.register(registration(account, account, "Passw0rd!", "Passw0rd!"))
                .getUserId();

        UserAccountDO update = new UserAccountDO();
        update.setId(userId);
        update.setNickname(nickname);
        assertTrue(userAccountService.updateById(update), "修改昵称应该成功");

        UserAccountDO user = new UserAccountDO();
        user.setId(userId);
        user.setUserAccount(account);
        user.setNickname(nickname);
        return user;
    }

    private String randomToken() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
