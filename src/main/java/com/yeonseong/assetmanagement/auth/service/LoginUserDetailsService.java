package com.yeonseong.assetmanagement.auth.service;

import com.yeonseong.assetmanagement.auth.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Spring Security가 로그인할 때 계정을 찾는 통로
@Service
@RequiredArgsConstructor
public class LoginUserDetailsService implements UserDetailsService {

    private final UserAccountRepository userAccountRepository;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String loginId) {
        return userAccountRepository.findByLoginId(loginId)
                .map(LoginUser::new)
                .orElseThrow(() -> new UsernameNotFoundException("계정 없음"));
    }
}
