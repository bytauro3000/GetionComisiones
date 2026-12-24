-- Enlace de la separación con un cliente registrado y control de clientes
-- creados desde separaciones para archivarlos cuando queden huérfanos.
alter table separacion add column id_cliente int null;
create index idx_separacion_cliente on separacion (id_vendedor, id_cliente);

alter table cliente add column creado_en_separacion boolean not null default false;
alter table cliente add column archivado boolean not null default false;
