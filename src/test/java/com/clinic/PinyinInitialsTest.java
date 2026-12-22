package com.clinic;

import com.clinic.common.PinyinInitials;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PinyinInitialsTest {

    @Test
    void buildsInitialsForMedicineDoctorAndDepartmentNames() {
        assertTrue(PinyinInitials.of("布洛芬缓释胶囊").startsWith("blf"));
        assertTrue(PinyinInitials.matches("布洛芬缓释胶囊", "blf"));
        assertTrue(PinyinInitials.matches("王建国", "wjg"));
        assertTrue(PinyinInitials.matches("心血管内科", "xxg"));
        assertTrue(PinyinInitials.matchesAny("blf", "商品名", "布洛芬"));
        assertFalse(PinyinInitials.matches("阿莫西林胶囊", "blf"));
    }
}
