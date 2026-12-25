package com.yeonseong.assetmanagement.assignment.domain;

import com.yeonseong.assetmanagement.asset.domain.Asset;
import com.yeonseong.assetmanagement.auth.domain.UserAccount;
import com.yeonseong.assetmanagement.employee.domain.Employee;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

// 지급·회수 이력. 한 행이 "누가 언제부터 언제까지 썼는가" 한 건이다.
// assignedAt·returnedAt이 시각을 기록하므로 BaseTimeEntity는 상속하지 않는다.
@Entity
@Table(name = "assignment")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Assignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    // 지급을 처리한 관리자. 로그인이 없던 2단계에 만든 이력은 알 수 없어서 NULL을 허용한다.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_by")
    private UserAccount assignedBy;

    @Column(nullable = false)
    private LocalDateTime assignedAt;

    // NULL이면 아직 사용 중
    private LocalDateTime returnedAt;

    // 지급 메모와 회수 메모(각 200자)를 이어 붙여 보관한다.
    @Column(length = 500)
    private String note;

    @Builder
    private Assignment(Asset asset, Employee employee, UserAccount assignedBy,
                       LocalDateTime assignedAt, String note) {
        this.asset = asset;
        this.employee = employee;
        this.assignedBy = assignedBy;
        this.assignedAt = assignedAt;
        this.note = note;
    }

    public void returnAsset(LocalDateTime returnedAt, String returnNote) {
        this.returnedAt = returnedAt;
        if (returnNote != null) {
            String text = "회수: " + returnNote;
            this.note = (note == null) ? text : note + " / " + text;
        }
    }

    public boolean isReturned() {
        return returnedAt != null;
    }
}
