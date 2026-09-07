package com.lcq.usercenterbackend.user.model.enums;

import java.util.Arrays;
import java.util.Optional;

/** 封禁记录状态。 */
public enum BanRecordStatusEnum {
    ACTIVE(0, "active"),
    REVOKED(1, "revoked"),
    EXPIRED(2, "expired");

    private final int code;
    private final String value;

    BanRecordStatusEnum(int code, String value) {
        this.code = code;
        this.value = value;
    }

    public int getCode() {
        return code;
    }

    public String getValue() {
        return value;
    }

    public static Optional<BanRecordStatusEnum> fromCode(Integer code) {
        if (code == null) {
            return Optional.empty();
        }
        return Arrays.stream(values()).filter(value -> value.code == code).findFirst();
    }
}
