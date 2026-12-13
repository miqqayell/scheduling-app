alter table store_settings
    add column usual_min_shift_minutes integer not null default 300,
    add column usual_max_shift_minutes integer not null default 420;

update store_settings
set usual_min_shift_minutes = least(greatest(usual_min_shift_minutes, min_shift_minutes), max_shift_minutes),
    usual_max_shift_minutes = least(greatest(usual_max_shift_minutes, min_shift_minutes), max_shift_minutes);

create table availability_reminder (
    id         bigserial primary key,
    week_start date        not null,
    recipients integer     not null,
    sent_at    timestamptz not null
);

create index availability_reminder_week_idx on availability_reminder (week_start, sent_at desc);
