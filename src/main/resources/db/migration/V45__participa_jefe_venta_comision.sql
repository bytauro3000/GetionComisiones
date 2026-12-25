-- Caso excepcional: la comisión se reparte solo entre vendedores asociados,
-- dejando al jefe fuera (0%). Por defecto el jefe participa.
alter table venta add column participa_jefe boolean not null default true;
alter table comision add column participa_jefe boolean not null default true;
