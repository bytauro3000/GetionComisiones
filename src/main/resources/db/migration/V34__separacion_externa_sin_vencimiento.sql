-- Las separaciones externas no tienen vencimiento conocido: la oficina
-- libera el lote desde el plano actualizado.
alter table separacion modify column fecha_vence date null;

-- Normaliza separaciones externas existentes: sin vendedor ni cliente.
update separacion
set id_vendedor_asociado = null,
    cliente_nombres = null,
    cliente_documento = null,
    cliente_telefono = null,
    plazo_dias = case when estado = 'RESERVADA' then null else plazo_dias end,
    fecha_vence = case when estado = 'RESERVADA' then null else fecha_vence end
where ajena = 1;

-- Los lotes reservados por una separación externa quedan marcados como
-- ajenos y sin fecha de vencimiento; se liberan manualmente desde el plano.
update lote l
join separacion_lote sl on sl.id_lote = l.id_lote
join separacion s on s.id_separacion = sl.id_separacion
set l.separacion_ajena = 1,
    l.fecha_vince_separacion = null,
    l.monto_separacion = null,
    l.cliente_separacion = null,
    l.nota_separacion = null
where s.ajena = 1
  and s.estado = 'RESERVADA'
  and l.estado = 'RESERVADO';
