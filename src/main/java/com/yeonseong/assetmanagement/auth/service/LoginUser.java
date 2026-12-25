package com.yeonseong.assetmanagement.auth.service;

import com.yeonseong.assetmanagement.auth.domain.Role;
import com.yeonseong.assetmanagement.auth.domain.UserAccount;
import lombok.Getter;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

// 세션에 저장되는 로그인 사용자. 엔티티 대신 필요한 값만 복사해 담는다.
@Getter
public class LoginUser implements UserDetails, CredentialsContainer {

    private final Long id;
    private final String username;
    private final Role role;
    private final Long employeeId;
    private final boolean enabled;
    private String password;

    public LoginUser(UserAccount account) {
        this.id = account.getId();
        this.username = account.getLoginId();
        this.role = account.getRole();
        this.employeeId = account.getEmployee() == null ? null : account.getEmployee().getId();
        this.enabled = account.isEnabled();
        this.password = account.getPasswordHash();
    }

    // hasRole("ADMIN")은 "ROLE_ADMIN" 권한을 찾는다.
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    // 인증이 끝나면 Spring Security가 호출한다. 해시가 세션에 남지 않게 지운다.
    @Override
    public void eraseCredentials() {
        this.password = null;
    }
}
