drop table shift_template_requirement;
drop table shift_template;

create table store_day_hours (
    day_of_week integer primary key check (day_of_week between 1 and 7),
    opens_at    time    not null,
    closes_at   time    not null,
    check (closes_at > opens_at)
);

insert into store_day_hours (day_of_week, opens_at, closes_at) values
    (1, '05:30', '21:00'),
    (2, '05:30', '21:00'),
    (3, '05:30', '21:00'),
    (4, '05:30', '21:00'),
    (5, '05:30', '21:00'),
    (6, '06:30', '21:00'),
    (7, '06:30', '21:00');

create table coverage_rule (
    id         bigserial primary key,
    days_mask  integer     not null check (days_mask between 1 and 127),
    start_time time        not null,
    end_time   time        not null,
    min_people integer     not null check (min_people between 1 and 20),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    check (end_time > start_time)
);

alter table store_settings
    drop column store_opens_at,
    drop column store_closes_at,
    add column min_shift_minutes        integer not null default 180 check (min_shift_minutes between 60 and 720),
    add column max_shift_minutes        integer not null default 510 check (max_shift_minutes between 60 and 720),
    add column slot_minutes             integer not null default 30 check (slot_minutes in (15, 30, 60)),
    add column base_min_people          integer not null default 1 check (base_min_people between 0 and 20),
    add column opening_skill_id         bigint references skill (id),
    add column closing_skill_id         bigint references skill (id),
    add column availability_weeks_ahead integer not null default 6 check (availability_weeks_ahead between 1 and 12);

update store_settings
set opening_skill_id = (select id from skill where code = 'OPEN'),
    closing_skill_id = (select id from skill where code = 'CLOSE');

create table schedule_week (
    id                    bigserial primary key,
    week_start            date        not null unique check (extract(isodow from week_start) = 1),
    status                varchar(30) not null check (status in ('COLLECTING_AVAILABILITY', 'DRAFT', 'PUBLISHED')),
    availability_deadline timestamptz not null,
    created_at            timestamptz not null default now()
);

create table week_day_override (
    id        bigserial primary key,
    week_id   bigint       not null references schedule_week (id) on delete cascade,
    day_date  date         not null,
    opens_at  time         not null,
    closes_at time         not null,
    note      varchar(200),
    unique (week_id, day_date),
    check (closes_at > opens_at)
);

create table availability_slot (
    id          bigserial primary key,
    employee_id bigint      not null references employee (id) on delete cascade,
    day_date    date        not null,
    start_time  time        not null,
    end_time    time        not null,
    preferred   boolean     not null default false,
    created_at  timestamptz not null default now(),
    check (end_time > start_time)
);

create index availability_slot_employee_day_idx on availability_slot (employee_id, day_date);
create index availability_slot_day_idx on availability_slot (day_date);

create table availability_week (
    employee_id  bigint      not null references employee (id) on delete cascade,
    week_start   date        not null check (extract(isodow from week_start) = 1),
    submitted_at timestamptz,
    note         varchar(300),
    updated_at   timestamptz not null default now(),
    primary key (employee_id, week_start)
);
