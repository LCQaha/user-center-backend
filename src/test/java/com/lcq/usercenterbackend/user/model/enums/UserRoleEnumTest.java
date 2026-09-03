package com.lcq.usercenterbackend.user.model.enums;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserRoleEnumTest {

    @Test
    void shouldMapDatabaseCodesToStableAccessValues() {
        assertEquals("user", UserRoleEnum.fromCode(0).orElseThrow().getAccess());
        assertEquals("admin", UserRoleEnum.fromCode(1).orElseThrow().getAccess());
        assertEquals("super_admin", UserRoleEnum.fromCode(15).orElseThrow().getAccess());
    }

    @Test
    void shouldRejectUnknownOrMissingRoleCodes() {
        assertTrue(UserRoleEnum.fromCode(2).isEmpty());
        assertTrue(UserRoleEnum.fromCode(null).isEmpty());
    }
}
