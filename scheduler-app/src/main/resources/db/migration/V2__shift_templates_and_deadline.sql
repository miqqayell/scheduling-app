create table shift_template (
    id         bigserial primary key,
    name       varchar(60) not null,
    days_mask  integer     not null check (days_mask between 1 and 127),
    start_time time        not null,
    end_time   time        not null check (end_time <> start_time),
    min_staff  integer     not null check (min_staff >= 0),
    max_staff  integer     not null check (max_staff >= 1 and max_staff >= min_staff),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table shift_template_requirement (
    template_id bigint  not null references shift_template (id) on delete cascade,
    skill_id    bigint  not null references skill (id),
    min_count   integer not null check (min_count >= 1),
    primary key (template_id, skill_id)
);

alter table store_settings
    add column availability_deadline_day  integer not null default 3 check (availability_deadline_day between 1 and 7),
    add column availability_deadline_time time    not null default '20:00';

alter table skill add column short_label varchar(30);
update skill set short_label = 'Open' where code = 'OPEN';
update skill set short_label = 'Close' where code = 'CLOSE';
update skill set short_label = 'Cash' where code = 'CASH_COUNT';
update skill set short_label = 'Bakery' where code = 'BAKERY';
update skill set short_label = left(label, 30) where short_label is null;
alter table skill alter column short_label set not null;
