package com.yeonseong.assetmanagement.auth.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class LoginAttemptLimiterTest {

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-25T00:00:00Z"));
    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(now::get);

    private void fail(String loginId, int times) {
        for (int i = 0; i < times; i++) {
            assertThat(limiter.tryAcquire(loginId)).isTrue();
        }
    }

    private void pass(Duration time) {
        now.updateAndGet(t -> t.plus(time));
    }

    @Test
    @DisplayName("5번까지 허용하고 6번째부터 막으며, 다른 아이디는 영향이 없음")
    void blocksAfterFive() {
        fail("admin", 5);

        assertThat(limiter.tryAcquire("admin")).isFalse();
        assertThat(limiter.tryAcquire("other")).isTrue();
    }

    @Test
    @DisplayName("10분이 지나면 풀리고, 막힌 동안의 시도로 시간이 늘어나지 않음")
    void unblocksAfterTenMinutes() {
        fail("admin", 5);
        pass(Duration.ofMinutes(9));
        assertThat(limiter.tryAcquire("admin")).isFalse();

        pass(Duration.ofMinutes(1));
        fail("admin", 5);
        assertThat(limiter.tryAcquire("admin")).isFalse();
    }

    @Test
    @DisplayName("대소문자를 바꿔도 같은 아이디로 셈")
    void ignoresCase() {
        fail("admin", 3);
        fail("ADMIN", 2);

        assertThat(limiter.tryAcquire("Admin")).isFalse();
    }

    @Test
    @DisplayName("성공하면 처음부터 다시 세고, 서버 오류로 확인하지 못한 시도는 세지 않음")
    void resetAndRelease() {
        fail("admin", 4);
        limiter.reset("admin");
        fail("admin", 5);

        limiter.release("admin");
        assertThat(limiter.tryAcquire("admin")).isTrue();
        assertThat(limiter.tryAcquire("admin")).isFalse();
    }

    @Test
    @DisplayName("동시에 200번 시도해도 5번만 통과")
    void concurrent() {
        long allowed = IntStream.range(0, 200).parallel().filter(i -> limiter.tryAcquire("admin")).count();

        assertThat(allowed).isEqualTo(5);
    }

    @Test
    @DisplayName("기록이 한도를 넘으면 가장 오래된 것부터 지움")
    void evictsOldest() {
        fail("oldest", 5);
        for (int i = 0; i < LoginAttemptLimiter.MAX_ENTRIES - 1; i++) {
            limiter.tryAcquire("id" + i);
        }
        assertThat(limiter.tryAcquire("oldest")).isFalse();

        limiter.tryAcquire("one-more");
        assertThat(limiter.tryAcquire("oldest")).isTrue();
    }
}
