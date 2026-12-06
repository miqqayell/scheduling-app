create table solver_run (
    id          bigserial primary key,
    week_id     bigint      not null references schedule_week (id) on delete cascade,
    status      varchar(20) not null check (status in ('RUNNING', 'OPTIMAL', 'FEASIBLE', 'INFEASIBLE', 'TIMEOUT', 'ERROR')),
    started_at  timestamptz not null,
    finished_at timestamptz,
    duration_ms bigint,
    objective   bigint,
    started_by  bigint,
    input_json  text,
    diagnostics jsonb,
    gaps        jsonb
);

create index solver_run_week_idx on solver_run (week_id, started_at desc);

create table shift_assignment (
    id            bigserial primary key,
    week_id       bigint      not null references schedule_week (id) on delete cascade,
    employee_id   bigint      not null references employee (id),
    day_date      date        not null,
    start_time    time        not null,
    end_time      time        not null,
    source        varchar(10) not null check (source in ('SOLVER', 'MANUAL')),
    locked        boolean     not null default false,
    solver_run_id bigint references solver_run (id) on delete set null,
    created_at    timestamptz not null default now(),
    check (end_time > start_time)
);

create index shift_assignment_week_idx on shift_assignment (week_id, day_date);
create index shift_assignment_employee_idx on shift_assignment (employee_id, day_date);
