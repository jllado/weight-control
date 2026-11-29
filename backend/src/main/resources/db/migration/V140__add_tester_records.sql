create table beta_routines (
    user_id bigint not null,
    routine_key varchar(36) character set ascii collate ascii_bin not null,
    name varchar(100) not null,
    primary key (user_id, routine_key),
    constraint fk_beta_routines_user foreign key (user_id) references users(id) on delete cascade
);

create table beta_routine_changes (
    user_id bigint not null,
    routine_key varchar(36) character set ascii collate ascii_bin not null,
    effective_date date not null,
    frequency varchar(6) not null,
    selected boolean not null,
    primary key (user_id, routine_key, effective_date),
    constraint fk_beta_routine_changes_routine foreign key (user_id, routine_key)
        references beta_routines(user_id, routine_key) on delete cascade
);

create table beta_check_ins (
    user_id bigint not null,
    routine_key varchar(36) character set ascii collate ascii_bin not null,
    record_date date not null,
    frequency varchar(6) not null,
    primary key (user_id, routine_key, record_date),
    constraint fk_beta_check_ins_routine foreign key (user_id, routine_key)
        references beta_routines(user_id, routine_key) on delete cascade
);

create table beta_weights (
    user_id bigint not null,
    record_date date not null,
    weight decimal(6,2) not null,
    body_fat decimal(5,2),
    muscle_mass decimal(6,2),
    primary key (user_id, record_date),
    constraint fk_beta_weights_user foreign key (user_id) references users(id) on delete cascade
);

create table beta_reflections (
    user_id bigint not null,
    record_date date not null,
    journal_text text not null,
    primary key (user_id, record_date),
    constraint fk_beta_reflections_user foreign key (user_id) references users(id) on delete cascade
);
