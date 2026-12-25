-- 1~5단계에서 만든 테이블 전체. 운영 DB는 이 파일로 만들고, 이후 변경은 V2__설명.sql처럼 새 파일로 추가한다.
-- 한 번 적용된 파일은 고치지 않는다. Flyway가 내용이 바뀐 것을 감지해 앱 시작을 막는다.

create table department (
    id         bigint       not null auto_increment,
    code       varchar(20)  not null,
    name       varchar(50)  not null,
    created_at datetime(6)  not null,
    updated_at datetime(6)  not null,
    primary key (id),
    constraint uk_department_code unique (code)
);

create table employee (
    id            bigint       not null auto_increment,
    emp_no        varchar(20)  not null,
    name          varchar(50)  not null,
    email         varchar(100) not null,
    department_id bigint       not null,
    status        enum ('ACTIVE','RESIGNED') not null,
    created_at    datetime(6)  not null,
    updated_at    datetime(6)  not null,
    primary key (id),
    constraint uk_employee_emp_no unique (emp_no),
    constraint uk_employee_email unique (email),
    constraint fk_employee_department foreign key (department_id) references department (id)
);

create table user_account (
    id            bigint       not null auto_increment,
    login_id      varchar(50)  not null,
    password_hash varchar(100) not null,
    role          enum ('ADMIN','USER') not null,
    employee_id   bigint,
    enabled       bit(1)       not null,
    created_at    datetime(6)  not null,
    updated_at    datetime(6)  not null,
    primary key (id),
    constraint uk_user_account_login_id unique (login_id),
    constraint uk_user_account_employee unique (employee_id),
    constraint fk_user_account_employee foreign key (employee_id) references employee (id)
);

create table asset (
    id                bigint       not null auto_increment,
    version           bigint       not null,
    asset_tag         varchar(30)  not null,
    serial_no         varchar(100),
    category          enum ('DESKTOP','ETC','LAPTOP','MONITOR','PERIPHERAL') not null,
    manufacturer      varchar(50),
    model_name        varchar(100) not null,
    purchase_date     date,
    purchase_price    decimal(12, 0),
    warranty_end_date date,
    status            enum ('DISPOSED','IN_STOCK','IN_USE','LOST','REPAIR') not null,
    location          varchar(100),
    memo              varchar(500),
    created_at        datetime(6)  not null,
    updated_at        datetime(6)  not null,
    primary key (id),
    constraint uk_asset_asset_tag unique (asset_tag),
    constraint uk_asset_serial_no unique (serial_no)
);

create table assignment (
    id          bigint      not null auto_increment,
    asset_id    bigint      not null,
    employee_id bigint      not null,
    assigned_by bigint,
    assigned_at datetime(6) not null,
    returned_at datetime(6),
    note        varchar(500),
    primary key (id),
    constraint fk_assignment_asset foreign key (asset_id) references asset (id),
    constraint fk_assignment_employee foreign key (employee_id) references employee (id),
    constraint fk_assignment_assigned_by foreign key (assigned_by) references user_account (id)
);

create table software_license (
    id            bigint       not null auto_increment,
    name          varchar(100) not null,
    vendor        varchar(100),
    license_type  enum ('PER_DEVICE','PER_USER') not null,
    total_seats   integer      not null,
    purchase_date date,
    expires_at    date,
    cost          decimal(12, 0),
    license_key   varchar(200),
    created_at    datetime(6)  not null,
    updated_at    datetime(6)  not null,
    primary key (id),
    constraint ck_software_license_total_seats check (total_seats > 0)
);

create table license_allocation (
    id           bigint      not null auto_increment,
    license_id   bigint      not null,
    asset_id     bigint,
    employee_id  bigint,
    allocated_at datetime(6) not null,
    revoked_at   datetime(6),
    primary key (id),
    constraint fk_license_allocation_license foreign key (license_id) references software_license (id),
    constraint fk_license_allocation_asset foreign key (asset_id) references asset (id),
    constraint fk_license_allocation_employee foreign key (employee_id) references employee (id),
    constraint ck_license_allocation_target check ((asset_id is null) <> (employee_id is null))
);
