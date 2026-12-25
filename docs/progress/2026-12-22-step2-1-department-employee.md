# 2단계-1 완료 보고 — 부서·직원

날짜: 2026-12-22

2단계를 세 덩이로 나눈 것 중 첫 번째다. (부서·직원 → 지급·회수 → @Version·상태 전이·delete() 보완)

---

## 바꾼·추가한 파일

| 파일 | 역할 |
|---|---|
| `global/dto/PageResponse.java` (이동) | `asset/dto`에서 옮김. 자산·부서·직원 목록이 같은 페이징 응답을 쓴다 |
| `asset/service/AssetService.java`, `asset/controller/AssetController.java` | 위 이동에 맞춰 import만 수정 |
| `global/error/ErrorCode.java` | 부서·직원 에러 코드 7개 추가 |
| `global/error/GlobalExceptionHandler.java` | 쿼리 파라미터 타입 변환 실패(`?status=RETIRED`)를 통일된 400 형식으로 응답 |
| `department/domain/Department.java` | department 테이블 엔티티. `update()`로만 수정 |
| `department/repository/DepartmentRepository.java` | 코드 중복 검사 메서드 |
| `department/dto/DepartmentRequest.java` | 등록·수정 공용 요청 DTO |
| `department/dto/DepartmentResponse.java` | 응답 DTO |
| `department/service/DepartmentService.java` | 등록·목록·수정·삭제. 소속 직원 있으면 삭제 거부 |
| `department/controller/DepartmentController.java` | `/api/v1/departments` 4개 엔드포인트 |
| `employee/domain/EmployeeStatus.java` | ACTIVE, RESIGNED |
| `employee/domain/Employee.java` | employee 테이블 엔티티. 부서와 N:1(LAZY), `update()`, `resign()` |
| `employee/repository/EmployeeRepository.java` | 중복 검사 + 목록 조회 시 부서를 JOIN으로 함께 가져오는 `@EntityGraph` |
| `employee/dto/EmployeeRequest.java` | 등록·수정 공용 요청 DTO (status 없음) |
| `employee/dto/EmployeeResponse.java` | 응답 DTO. 부서 id·코드·이름 포함 |
| `employee/service/EmployeeService.java` | 등록·단건·목록(필터)·수정·퇴사 |
| `employee/controller/EmployeeController.java` | `/api/v1/employees` 5개 엔드포인트 |
| `test/.../DepartmentServiceTest.java` | 6개 (성공 2, 중복 2, 404 1, 소속 직원 있음 1) |
| `test/.../EmployeeServiceTest.java` | 7개 (성공 2, 중복 2, 404 2, 이미 퇴사 1) |
| `test/.../GlobalExceptionHandlerTest.java` | 타입 변환 실패 400 테스트 1개 추가 |
| `http/department.http` | 12개 요청 (201·200·204·400·404·409) |
| `http/employee.http` | 19개 요청 (201·200·400·404·409) |

## 추가한 ErrorCode

| 코드 | 상태 | 언제 |
|---|---|---|
| `DEPARTMENT_NOT_FOUND` | 404 | 없는 부서 수정·삭제, 직원 등록·수정 시 없는 departmentId |
| `DUPLICATE_DEPARTMENT_CODE` | 409 | 부서 코드 중복 |
| `DEPARTMENT_HAS_EMPLOYEES` | 409 | 소속 직원(퇴사자 포함)이 있는 부서 삭제 |
| `EMPLOYEE_NOT_FOUND` | 404 | 없는 직원 |
| `DUPLICATE_EMP_NO` | 409 | 사번 중복 |
| `DUPLICATE_EMAIL` | 409 | 이메일 중복 |
| `EMPLOYEE_ALREADY_RESIGNED` | 409 | 이미 퇴사한 직원을 다시 퇴사 처리 |

---

## 대표 요청 처리 흐름

`POST /api/v1/employees` (직원 등록)

```
EmployeeController.create(@Valid @RequestBody EmployeeRequest)
  → (검증 실패면 MethodArgumentNotValidException → 400 INVALID_INPUT)
  → EmployeeService.create(request)
      → EmployeeRepository.existsByEmpNo()      # SELECT ... WHERE emp_no = ?
      → EmployeeRepository.existsByEmail()      # SELECT ... WHERE email = ?
      → DepartmentRepository.findById()         # SELECT ... FROM department WHERE id = ?  (없으면 404)
      → EmployeeRepository.save(employee)       # INSERT INTO employee (..., department_id, status='ACTIVE')
  ← EmployeeResponse.from(saved)                # 부서 코드·이름 포함
← 201 Created + Location: /api/v1/employees/{id}
```

`GET /api/v1/employees?departmentId=1&keyword=hong` (목록) 실제 SQL — 부서를 JOIN 한 번으로 함께 조회:

```sql
select ... from employee e1_0 join department d1_0 on d1_0.id=e1_0.department_id
where e1_0.department_id=? and (e1_0.emp_no like ? or e1_0.name like ? or e1_0.email like ?)
order by e1_0.created_at desc limit ?,?
```

---

## DB에 생긴 테이블·컬럼

| 테이블 | 컬럼 | 제약 |
|---|---|---|
| `department` | id, code, name, created_at, updated_at | code NOT NULL UNIQUE |
| `employee` | id, emp_no, name, email, department_id, status, created_at, updated_at | emp_no UNIQUE, email UNIQUE, department_id NOT NULL FK → department(id) |

`ddl-auto: update`로 앱 실행 시 자동 생성된다. 실제 생성 결과는 `SHOW CREATE TABLE employee`로 확인했다.

---

## 직접 확인하는 방법

### 1. 실행
```bash
docker compose ps          # asset-mysql Up 확인
./gradlew test             # 21개 통과
./gradlew bootRun
```

### 2. http 요청 순서
1. `department.http` 1, 2번 → 부서 2개 등록 (201)
2. `employee.http` 1, 2번 → 직원 2개 등록 (201, status ACTIVE, departmentCode IT01)
3. `employee.http` 3~6번 → 409 DUPLICATE_EMP_NO, 409 DUPLICATE_EMAIL, 400 errors 배열, 404 DEPARTMENT_NOT_FOUND
4. `employee.http` 9~13번 → 목록·필터·검색, 13번은 400 `{"field":"status",...}`
5. `employee.http` 15, 16번 → 퇴사 200(RESIGNED) → 다시 보내면 409 EMPLOYEE_ALREADY_RESIGNED
6. `department.http` 10번 → 409 DEPARTMENT_HAS_EMPLOYEES, 11번 → 204

### 3. DBeaver에서 볼 것
- `employee` 테이블 → Properties의 Foreign Keys에 `department_id → department.id`가 있는지
- 퇴사 처리 후 김철수 행이 **삭제되지 않고** status만 `RESIGNED`인지
- Indexes에 `emp_no`, `email`, `code` UNIQUE 인덱스가 있는지

---

## 에러가 나면 확인할 곳

| 증상 | 확인할 곳 |
|---|---|
| 앱 시작 실패 | IntelliJ 콘솔 — DB 연결, `.env` |
| 테이블이 안 생김 | 콘솔의 `create table department` / `create table employee` SQL |
| 409 DATA_INTEGRITY_VIOLATION | 콘솔의 `DB 제약 위반:` 로그 — 어떤 UNIQUE·FK인지 나온다 |
| DB 상태 확인 | `docker compose logs mysql`, DBeaver |

---

## 남겨 둔 것 (다음 덩이에서)

- 퇴사 시 **사용 중인 자산 검사** → 2단계-2(지급·회수)에서 assignment가 생긴 뒤 추가. 코드에 주석으로 표시해 둠.
- 퇴사 시 사용 중인 라이선스 검사 → 5단계.
- `EMPLOYEE_RESIGNED`(퇴사자에게 지급 거부) → 2단계-2.

## 확인된 사실 (1단계 보고 정정)

1단계 보고에는 enum 컬럼이 VARCHAR라고 적었지만, 실제로는 Hibernate가 MySQL `ENUM` 타입으로 만들었다.
(`asset.status enum('DISPOSED','IN_STOCK',...)`, `employee.status enum('ACTIVE','RESIGNED')`)
값은 문자열로 저장되므로 `EnumType.STRING`의 목적(순서 변경에 안전)은 지켜진다. 다만 enum 값을 추가할 때 DB 컬럼 정의도 바꿔야 한다.

---

## 이해 확인 질문

1. **부서 삭제를 막을 때 왜 ACTIVE 직원만이 아니라 퇴사자까지 세나?** (힌트: employee.department_id는 NOT NULL FK)
2. **퇴사를 DELETE가 아니라 status 변경으로 하는 이유는?** 2단계-2에서 assignment가 employee_id를 가리키게 되면 무슨 일이 생기나?
3. **`@EntityGraph`가 없으면 직원 20명 목록 조회에 SELECT가 몇 번 나갈 수 있나?** 이걸 N+1 문제라고 부르는 이유는?
4. **`?status=RETIRED`가 예전엔 어떤 응답을 냈고, 왜 고쳤나?** 프론트엔드나 운영자 입장에서 에러 형식이 하나여야 하는 이유는?
5. **존재하지 않는 departmentId로 직원을 등록할 때 404로 응답했다.** 400이나 409와 비교해서 어떤 게 맞다고 생각하나?
