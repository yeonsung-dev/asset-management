package com.yeonseong.assetmanagement.auth.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

// 같은 아이디로 연속 5번 틀리면 10분 동안 로그인을 막는다.
// 기록은 메모리에만 둔다. 서버가 한 대라 충분하고, 앱을 재시작하면 초기화된다.
@Component
public class LoginAttemptLimiter {

    static final int MAX_FAILURES = 5;
    static final Duration BLOCK_TIME = Duration.ofMinutes(10);
    // 없는 아이디를 무한히 보내 메모리를 채우지 못하게 한다. 넘으면 가장 오래된 기록부터 지운다.
    static final int MAX_ENTRIES = 10_000;

    private record Attempts(int count, Instant last) {
    }

    private final InstantSource clock;
    private final Map<String, Attempts> attempts = new LinkedHashMap<>();

    @Autowired
    public LoginAttemptLimiter() {
        this(InstantSource.system());
    }

    LoginAttemptLimiter(InstantSource clock) {
        this.clock = clock;
    }

    // 비밀번호를 확인하기 전에 횟수를 먼저 올린다. 확인한 뒤에 올리면 동시에 보낸 요청이 모두 통과한다.
    // 막힌 상태면 false. 막힌 동안의 시도는 세지 않으므로 마지막 허용된 시도부터 10분 뒤에 풀린다.
    public synchronized boolean tryAcquire(String loginId) {
        String key = key(loginId);
        Instant now = clock.instant();
        Attempts previous = attempts.get(key);
        boolean expired = previous == null || !now.isBefore(previous.last().plus(BLOCK_TIME));
        if (!expired && previous.count() >= MAX_FAILURES) {
            return false;
        }
        attempts.remove(key);   // 다시 넣어 맨 뒤(최신)로 보낸다
        attempts.put(key, new Attempts(expired ? 1 : previous.count() + 1, now));
        if (attempts.size() > MAX_ENTRIES) {
            attempts.remove(attempts.keySet().iterator().next());
        }
        return true;
    }

    // 로그인에 성공하면 처음부터 다시 센다.
    public synchronized void reset(String loginId) {
        attempts.remove(key(loginId));
    }

    // 서버 문제로 비밀번호를 확인하지 못했으면 올린 횟수를 되돌린다.
    public synchronized void release(String loginId) {
        attempts.computeIfPresent(key(loginId),
                (key, a) -> a.count() <= 1 ? null : new Attempts(a.count() - 1, a.last()));
    }

    // DB는 아이디의 대소문자를 구분하지 않는다. 따로 세면 admin, Admin, ADMIN으로 바꿔 가며 피할 수 있다.
    private String key(String loginId) {
        return loginId.toLowerCase(Locale.ROOT);
    }
}
