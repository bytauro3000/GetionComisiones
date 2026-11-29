alter table webauthn_challenge
    modify column id_challenge varchar(36) not null;
