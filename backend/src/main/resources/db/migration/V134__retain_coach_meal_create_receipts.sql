create table coach_meal_create_receipts (
    id bigint not null auto_increment primary key,
    user_id bigint not null,
    request_key varchar(36) not null,
    request_fingerprint varchar(64) not null,
    meal_id bigint null,
    constraint uq_coach_meal_create_owner_key unique (user_id, request_key),
    constraint fk_coach_meal_receipt_owner foreign key (user_id) references users(id) on delete cascade,
    constraint fk_coach_meal_receipt_meal foreign key (meal_id) references meals(id) on delete set null
);
