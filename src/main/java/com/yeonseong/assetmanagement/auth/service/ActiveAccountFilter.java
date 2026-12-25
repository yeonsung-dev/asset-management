package com.yeonseong.assetmanagement.auth.service;

import com.yeonseong.assetmanagement.auth.repository.UserAccountRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

// 세션에는 로그인한 시점의 정보가 남아 있어서, 계정을 잠그거나 권한을 바꿔도 그대로 통과한다.
// 요청마다 DB를 확인해 더 이상 유효하지 않으면 세션을 끊는다(이후 401).
@RequiredArgsConstructor
public class ActiveAccountFilter extends OncePerRequestFilter {

    private final UserAccountRepository userAccountRepository;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof LoginUser user
                && !userAccountRepository.existsByIdAndRoleAndEnabledTrue(user.getId(), user.getRole())) {
            SecurityContextHolder.clearContext();
            HttpSession session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
        }
        chain.doFilter(request, response);
    }
}
