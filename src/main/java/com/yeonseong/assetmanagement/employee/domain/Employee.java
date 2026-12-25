package com.yeonseong.assetmanagement.employee.domain;

import com.yeonseong.assetmanagement.department.domain.Department;
import com.yeonseong.assetmanagement.global.entity.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "employee")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Employee extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 사번. PK가 아니라 UNIQUE 제약으로만 건다.
    @Column(nullable = false, unique = true, length = 20)
    private String empNo;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false, unique = true, length = 100)
    private String email;

    // LAZY: 직원을 조회할 때 부서가 실제로 필요할 때만 SELECT 한다.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "department_id", nullable = false)
    private Department department;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EmployeeStatus status;

    @Builder
    private Employee(String empNo, String name, String email, Department department) {
        this.empNo = empNo;
        this.name = name;
        this.email = email;
        this.department = department;
        this.status = EmployeeStatus.ACTIVE;
    }

    public void update(String empNo, String name, String email, Department department) {
        this.empNo = empNo;
        this.name = name;
        this.email = email;
        this.department = department;
    }

    // 퇴사는 삭제가 아니라 상태 변경. 지급 이력의 FK가 끊기지 않게 하기 위해서다.
    public void resign() {
        this.status = EmployeeStatus.RESIGNED;
    }

    public boolean isResigned() {
        return status == EmployeeStatus.RESIGNED;
    }
}
