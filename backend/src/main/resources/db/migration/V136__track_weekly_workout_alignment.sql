alter table workout_assessments
    add column weekly_alignment boolean not null default false,
    add column generated_goal boolean not null default false;
