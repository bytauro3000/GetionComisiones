alter table webauthn_credential
    modify column credential_id_hash varchar(64) not null;