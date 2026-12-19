-- Al aceptarse una nota de crédito, los pagos de la factura anulada quedan
-- liberados para poder incluirlos en una nueva factura, conservando el historial.
alter table comprobante_pago add column liberado boolean not null default false;

update comprobante_pago cp
join nota_credito nc
  on nc.id_comprobante_afectado = cp.id_comprobante
 and nc.id_vendedor = cp.id_vendedor
set cp.liberado = true
where nc.estado = 'ACEPTADO';
