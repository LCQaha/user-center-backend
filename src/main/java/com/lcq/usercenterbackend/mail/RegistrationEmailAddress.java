package com.lcq.usercenterbackend.mail;

import com.lcq.usercenterbackend.common.exception.BusinessException;
import com.lcq.usercenterbackend.user.error.UserErrorCodeEnum;

import javax.mail.internet.AddressException;
import javax.mail.internet.InternetAddress;
import java.util.Locale;
import java.util.regex.Pattern;

/** 注册、绑定及找回密码共用同一邮箱规范化规则，收件人仅接受单个裸地址。 */
public final class RegistrationEmailAddress {
    private static final Pattern ADDRESS = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private RegistrationEmailAddress() {}

    /** 只计算收件箱标识，旧表内手填的地址也能换出；新收件人先由 normalize 校验。 */
    public static String mailboxKey(String address) {
        String email = address.trim().toLowerCase(Locale.ROOT);
        int at = email.indexOf('@');
        if (at < 0) return email;
        String domain = email.substring(at + 1);
        if (!domain.equals("gmail.com") && !domain.equals("googlemail.com")) {
            return email;
        }
        int tag = email.indexOf('+');
        String local = email.substring(0, tag >= 0 && tag < at ? tag : at);
        return local.replace(".", "") + "@gmail.com";
    }

    public static String normalize(String raw) {
        if (raw == null || raw.indexOf('\r') >= 0 || raw.indexOf('\n') >= 0) {
            throw new BusinessException(UserErrorCodeEnum.EMAIL_FORMAT_INVALID);
        }
        String email = raw.trim().toLowerCase(Locale.ROOT);
        if (email.length() > 254 || !ADDRESS.matcher(email).matches()) {
            throw new BusinessException(UserErrorCodeEnum.EMAIL_FORMAT_INVALID);
        }
        try {
            InternetAddress address = new InternetAddress(email, true);
            address.validate();
            if (address.isGroup() || !email.equals(address.getAddress())) {
                throw new BusinessException(UserErrorCodeEnum.EMAIL_FORMAT_INVALID);
            }
        } catch (AddressException e) {
            throw new BusinessException(UserErrorCodeEnum.EMAIL_FORMAT_INVALID);
        }
        return email;
    }
}
