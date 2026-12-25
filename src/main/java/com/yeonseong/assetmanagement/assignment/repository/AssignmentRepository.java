package com.yeonseong.assetmanagement.assignment.repository;

import com.yeonseong.assetmanagement.assignment.domain.Assignment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

// ReturnedAtIsNull = 사용 중인 지급 건
public interface AssignmentRepository extends JpaRepository<Assignment, Long> {

    boolean existsByAssetId(Long assetId);

    boolean existsByAssetIdAndReturnedAtIsNull(Long assetId);

    boolean existsByEmployeeIdAndReturnedAtIsNull(Long employeeId);

    @EntityGraph(attributePaths = {"employee", "employee.department"})
    Optional<Assignment> findFirstByAssetIdAndReturnedAtIsNullOrderByAssignedAtDesc(Long assetId);

    // 이력 응답에 자산·직원·부서 정보를 넣으므로 JOIN 한 번으로 가져온다(N+1 방지).
    @EntityGraph(attributePaths = {"asset", "employee", "employee.department", "assignedBy"})
    Page<Assignment> findByAssetId(Long assetId, Pageable pageable);

    @EntityGraph(attributePaths = {"asset", "employee", "employee.department", "assignedBy"})
    Page<Assignment> findByAssetIdAndReturnedAtIsNull(Long assetId, Pageable pageable);

    @EntityGraph(attributePaths = {"asset", "employee", "employee.department", "assignedBy"})
    Page<Assignment> findByEmployeeId(Long employeeId, Pageable pageable);

    @EntityGraph(attributePaths = {"asset", "employee", "employee.department", "assignedBy"})
    Page<Assignment> findByEmployeeIdAndReturnedAtIsNull(Long employeeId, Pageable pageable);
}
