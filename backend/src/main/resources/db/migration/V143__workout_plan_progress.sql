alter table workout_plans
    add column milestone_goal varchar(255),
    add column milestone_goal_start date,
    add column milestone_plan_start date,
    add column milestone_planned_finish date,
    add column milestone_target_weeks int,
    add column archived_progress_json longtext;
