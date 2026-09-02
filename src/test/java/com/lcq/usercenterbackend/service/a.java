//package com.lcq.usercenterbackend.service;
//
//import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
//import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
//import com.lcq.usercenterbackend.user.mapper.UserAccountMapper;
//import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
//import org.springframework.stereotype.Service;
//import org.springframework.transaction.annotation.Transactional;
//
//import java.util.regex.Pattern;
//
//@Service
//public class UsrTestServiceImpl extends ServiceImpl<UserAccountMapper, UserAccountMapper>
//        implements UserAccountService {
//
//    /**
//     * 账号规则：字母开头，只允许字母、数字、下划线，长度 4~20
//     */
//    private static final Pattern ACCOUNT_PATTERN =
//            Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]{3,19}$");
//
//    /**
//     * 密码最小长度
//     */
//    private static final int MIN_PASSWORD_LENGTH = 8;
//
//    /**
//     * 默认用户名
//     */
//    private static final String DEFAULT_USERNAME = "新用户";
//
//    /**
//     * 默认用户状态：0 正常
//     */
//    private static final int DEFAULT_STATUS = 0;
//
//    /**
//     * 密码加密器
//     */
//    private static final BCryptPasswordEncoder PASSWORD_ENCODER = new BCryptPasswordEncoder();
//
//    @Transactional(rollbackFor = Exception.class)
//    @Override
//    public long userRegisterPro(String userAccount, String password, String checkPassword) {
//
//        // 1. 校验参数是否为空
//        if (StringUtils.isAnyBlank(userAccount, password, checkPassword)) {
//            return -1;
//        }
//
//        // 2. 去除账号首尾空格
//        String account = userAccount.trim();
//
//        // 3. 校验账号格式
//        if (!ACCOUNT_PATTERN.matcher(account).matches()) {
//            return -1;
//        }
//
//        // 4. 校验密码长度
//        if (password.length() < MIN_PASSWORD_LENGTH) {
//            return -1;
//        }
//
//        // 5. 校验两次密码是否一致
//        if (!password.equals(checkPassword)) {
//            return -1;
//        }
//
//        // 6. 校验账号是否重复
//        LambdaQueryWrapper<UsrTest> queryWrapper = new LambdaQueryWrapper<>();
//        queryWrapper.eq(UsrTest::getAccount, account);
//
//        long count = this.count(queryWrapper);
//        if (count > 0) {
//            return -1;
//        }
//
//        // 7. 加密密码
//        String encryptPassword = PASSWORD_ENCODER.encode(password);
//
//        // 8. 创建用户对象
//        UsrTest user = new UsrTest();
//        user.setAccount(account);
//        user.setUsername(DEFAULT_USERNAME);
//        user.setPassword(encryptPassword);
//        user.setStatus(DEFAULT_STATUS);
//        user.setGender(0);
//
//        // 9. 保存用户
//        try {
//            boolean saveResult = this.save(user);
//            if (!saveResult || user.getId() == null) {
//                return -1;
//            }
//        } catch (DuplicateKeyException e) {
//            return -1;
//        }
//
//        // 10. 返回用户 id
//        return user.getId();
//    }
//}