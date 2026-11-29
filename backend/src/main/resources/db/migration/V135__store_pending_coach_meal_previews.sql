alter table coach_meal_create_receipts add column preview_confirmation boolean not null default false;

create table coach_meal_drafts (
    id varchar(36) not null primary key,
    user_id bigint not null,
    expires_at timestamp(6) not null,
    payload longtext not null,
    constraint fk_coach_meal_draft_owner foreign key (user_id) references users(id) on delete cascade,
    index ix_coach_meal_draft_expiry (expires_at)
);
