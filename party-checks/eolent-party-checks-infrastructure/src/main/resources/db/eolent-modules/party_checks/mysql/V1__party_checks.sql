-- The table of the Party checks module (hub docs/erd/party-checks.md). Tenant-scoped: every row carries its tenant. The
-- company is named by its id only: modules do not join (hub ADR 0009).
create table partychecks_check (
    id binary(16) not null primary key,
    tenant_id binary(16) not null,
    company_id binary(16) not null,
    provider varchar(10) not null,
    number varchar(50) null,
    checked_at datetime(6) not null,
    result varchar(12) not null,
    register_name varchar(500) null,
    register_address varchar(1000) null,
    error varchar(200) null,
    created_at datetime(6) not null,
    constraint ck_partychecks_check_provider check (provider in ('vies', 'ares')),
    constraint ck_partychecks_check_result check (result in ('valid', 'invalid', 'unavailable'))
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_0900_bin;
create index ix_partychecks_check_company on partychecks_check (tenant_id, company_id, provider, checked_at);
create index ix_partychecks_check_result on partychecks_check (tenant_id, result, checked_at);
