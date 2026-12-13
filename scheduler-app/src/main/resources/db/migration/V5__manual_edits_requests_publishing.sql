alter table schedule_week
    add column published_at timestamptz;

alter table shift_assignment
    add column changed_after_publish boolean not null default false;

create table shift_removal (
    id          bigserial primary key,
    week_id     bigint      not null references schedule_week (id) on delete cascade,
    employee_id bigint      not null references employee (id) on delete cascade,
    day_date    date        not null,
    created_at  timestamptz not null default now(),
    unique (week_id, employee_id, day_date)
);

create table shift_request (
    id           bigserial primary key,
    week_id      bigint      not null references schedule_week (id) on delete cascade,
    employee_id  bigint      not null references employee (id) on delete cascade,
    day_date     date        not null,
    start_time   time        not null,
    end_time     time        not null,
    status       varchar(10) not null check (status in ('PENDING', 'ACCEPTED', 'DECLINED')),
    requested_by bigint,
    created_at   timestamptz not null default now(),
    responded_at timestamptz,
    check (end_time > start_time)
);

create unique index shift_request_one_pending_uk on shift_request (week_id, employee_id, day_date) where status = 'PENDING';
create index shift_request_employee_idx on shift_request (employee_id, created_at desc);

alter table audit_log
    add column week_start date;

create index audit_log_week_idx on audit_log (week_start);
