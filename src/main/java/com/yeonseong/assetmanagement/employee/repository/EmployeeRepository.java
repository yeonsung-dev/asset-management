package com.yeonseong.assetmanagement.employee.repository;

import com.yeonseong.assetmanagement.employee.domain.Employee;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface EmployeeRepository extends JpaRepository<Employee, Long>, JpaSpecificationExecutor<Employee> {

    boolean existsByEmpNo(String empNo);

    boolean existsByEmail(String email);

    boolean existsByEmpNoAndIdNot(String empNo, Long id);

    boolean existsByEmailAndIdNot(String email, Long id);

    boolean existsByDepartmentId(Long departmentId);

    // 목록 응답에 부서명을 넣으므로 부서를 한 번에 JOIN 해서 가져온다.
    // 이게 없으면 직원 20명 목록에 부서 SELECT가 최대 20번 더 나간다(N+1 문제).
    @Override
    @EntityGraph(attributePaths = "department")
    Page<Employee> findAll(Specification<Employee> spec, Pageable pageable);
}
