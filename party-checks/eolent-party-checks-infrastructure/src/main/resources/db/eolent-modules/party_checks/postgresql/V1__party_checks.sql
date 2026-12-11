-- The table of the Party checks module (hub docs/erd/party-checks.md). Tenant-scoped: every row carries its tenant. The
-- company is named by its id only: modules do not join (hub ADR 0009).
create table partychecks_check (
    id uuid not null primary key,
    tenant_id uuid not null,
    company_id uuid not null,
    provider varchar(10) not null,
    number varchar(50) null,
    checked_at timestamp(6) with time zone not null,
    result varchar(12) not null,
    register_name varchar(500) null,
    register_address varchar(1000) null,
    error varchar(200) null,
    created_at timestamp(6) with time zone not null,
    constraint ck_partychecks_check_provider check (provider in ('vies', 'ares')),
    constraint ck_partychecks_check_result check (result in ('valid', 'invalid', 'unavailable'))
);
create index ix_partychecks_check_company on partychecks_check (tenant_id, company_id, provider, checked_at);
create index ix_partychecks_check_result on partychecks_check (tenant_id, result, checked_at);
