create table skill (
    id         bigserial primary key,
    code       varchar(40)  not null unique,
    label      varchar(80)  not null,
    letter     varchar(2)   not null,
    created_at timestamptz  not null default now()
);

insert into skill (code, label, letter) values
    ('OPEN', 'Open the store', 'O'),
    ('CLOSE', 'Close the store', 'C'),
    ('CASH_COUNT', 'Count the cash', '$'),
    ('BAKERY', 'Bakery for tomorrow', 'B');

create table employee (
    id                   bigserial primary key,
    first_name           varchar(80)  not null,
    last_name            varchar(80)  not null,
    email                varchar(254) not null,
    password_hash        varchar(100),
    role                 varchar(20)  not null check (role in ('ADMIN', 'SENIOR_STUDENT', 'STUDENT')),
    active               boolean      not null default true,
    max_minutes_per_week integer check (max_minutes_per_week >= 0),
    min_minutes_per_week integer check (min_minutes_per_week >= 0),
    core_staff           boolean      not null default false,
    privacy_accepted_at  timestamptz,
    created_at           timestamptz  not null default now(),
    deactivated_at       timestamptz
);

create unique index employee_email_uk on employee (lower(email));

create table employee_skill (
    employee_id bigint not null references employee (id) on delete cascade,
    skill_id    bigint not null references skill (id),
    primary key (employee_id, skill_id)
);

create table auth_token (
    id          bigserial primary key,
    employee_id bigint      not null references employee (id) on delete cascade,
    token_hash  varchar(64) not null unique,
    type        varchar(20) not null check (type in ('INVITE', 'PASSWORD_RESET')),
    created_at  timestamptz not null default now(),
    expires_at  timestamptz not null,
    used_at     timestamptz
);

create index auth_token_employee_idx on auth_token (employee_id, type);

create table audit_log (
    id           bigserial primary key,
    occurred_at  timestamptz  not null default now(),
    actor_id     bigint,
    actor_name   varchar(170) not null,
    action       varchar(60)  not null,
    target_type  varchar(40),
    target_id    varchar(60),
    target_label varchar(200),
    before_state jsonb,
    after_state  jsonb
);

create index audit_log_occurred_idx on audit_log (occurred_at desc);
create index audit_log_action_idx on audit_log (action);

create function audit_log_is_append_only() returns trigger
    language plpgsql as
$$
begin
    raise exception 'audit_log is append-only';
end;
$$;

create trigger audit_log_no_update_or_delete
    before update or delete on audit_log
    for each row execute function audit_log_is_append_only();

create trigger audit_log_no_truncate
    before truncate on audit_log
    for each statement execute function audit_log_is_append_only();

create table store_settings (
    id                               smallint primary key default 1 check (id = 1),
    default_max_minutes_per_week     integer     not null default 1200,
    max_minutes_per_day              integer     not null default 540,
    max_shifts_per_day               integer     not null default 2,
    min_rest_minutes                 integer     not null default 660,
    max_consecutive_days             integer     not null default 5,
    solver_time_limit_seconds        integer     not null default 20,
    hours_warning_minutes            integer     not null default 1080,
    store_opens_at                   time        not null default '07:00',
    store_closes_at                  time        not null default '22:00',
    reminder_hours_before            varchar(40) not null default '48,24',
    weight_min_hours_shortfall       integer     not null default 10,
    weight_fairness_deviation        integer     not null default 2,
    weight_preferred_slot            integer     not null default 1,
    retention_days                   integer     not null default 365,
    updated_at                       timestamptz not null default now()
);

insert into store_settings (id) values (1);
