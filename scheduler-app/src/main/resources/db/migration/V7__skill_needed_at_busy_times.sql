alter table coverage_rule
    add column skill_id bigint references skill (id);

update skill set label = 'Bakery' where code = 'BAKERY' and label = 'Bakery for tomorrow';
