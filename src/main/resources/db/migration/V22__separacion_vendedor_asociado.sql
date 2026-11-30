-- Vendedor (asociado) al que se atribuye una separación.
-- null = separación registrada por el vendedor jefe.
alter table separacion
    add column id_vendedor_asociado integer null;

create index idx_separacion_asociado on separacion (id_vendedor_asociado);
