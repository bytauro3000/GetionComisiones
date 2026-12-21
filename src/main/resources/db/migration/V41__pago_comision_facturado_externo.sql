-- Marca de pago ya facturado fuera del sistema (p. ej. en SUNAT SOL).
-- Esos pagos siguen existiendo en comisiones, pero no aparecen para facturar.
alter table pago_comision add column facturado_externo boolean not null default false;
