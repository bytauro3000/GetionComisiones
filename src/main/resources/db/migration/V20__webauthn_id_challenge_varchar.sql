drop table if exists webauthn_challenge;

create table webauthn_challenge (
    id_challenge varchar(36) not null,
    challenge varchar(256) not null,
    tipo varchar(30) not null,
    id_usuario integer null,
    request_json longtext not null,
    expires_at datetime(6) not null,
    used bit not null default 0,
    created_at datetime(6) not null,
    primary key (id_challenge),
    key idx_webauthn_challenge_expira (expires_at),
    key idx_webauthn_challenge_usuario (id_usuario),
    constraint fk_webauthn_challenge_usuario
        foreign key (id_usuario) references usuario (id_usuario)
        on delete cascade
) engine=InnoDB;
