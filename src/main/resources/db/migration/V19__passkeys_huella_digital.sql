
alter table usuario
    add column webauthn_user_handle varchar(64) null;

update usuario
set webauthn_user_handle = sha2(concat(uuid(), '-', id_usuario), 256)
where webauthn_user_handle is null;

create unique index uk_usuario_webauthn_handle
    on usuario (webauthn_user_handle);

create table webauthn_credential (
    id_webauthn_credential bigint not null auto_increment,
    id_usuario integer not null,
    credential_id varchar(1024) not null,
    credential_id_hash char(64) not null,
    public_key_cose varchar(4096) not null,
    signature_count bigint not null default 0,
    transports varchar(255),
    aaguid varchar(64),
    backup_eligible bit,
    backup_state bit,
    nickname varchar(80),
    created_at datetime(6) not null,
    last_used_at datetime(6),
    revoked bit not null default 0,
    primary key (id_webauthn_credential),
    unique key uk_webauthn_credential_hash (credential_id_hash),
    key idx_webauthn_credential_usuario (id_usuario),
    constraint fk_webauthn_credential_usuario
        foreign key (id_usuario) references usuario (id_usuario)
        on delete cascade
) engine=InnoDB;

create table webauthn_challenge (
    id_challenge char(36) not null,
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
