package com.yeonseong.assetmanagement.auth.domain;

import com.yeonseong.assetmanagement.employee.domain.Employee;
import com.yeonseong.assetmanagement.global.entity.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 로그인 계정. 직원 정보(employee)와 분리해서, 계정이 없는 직원과 직원이 아닌 관리자 계정을 모두 허용한다.
@Entity
@Table(name = "user_account")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserAccount extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String loginId;

    // BCrypt 해시(되돌릴 수 없게 변환한 값)만 저장한다. 원래 비밀번호는 어디에도 남기지 않는다.
    @Column(nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    // 직원 한 명당 계정은 최대 하나(UNIQUE). 직원과 연결하지 않은 계정은 NULL
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id", unique = true)
    private Employee employee;

    @Column(nullable = false)
    private boolean enabled;

    @Builder
    private UserAccount(String loginId, String passwordHash, Role role, Employee employee) {
        this.loginId = loginId;
        this.passwordHash = passwordHash;
        this.role = role;
        this.employee = employee;
        this.enabled = true;
    }

    // 계정도 삭제하지 않고 잠근다. 지급 이력의 처리자(assigned_by)가 이 행을 가리키기 때문이다.
    public void disable() {
        this.enabled = false;
    }
}
