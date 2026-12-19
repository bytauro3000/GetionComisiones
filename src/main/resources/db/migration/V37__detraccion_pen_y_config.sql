-- La detracción se declara en soles (PEN) y se calcula con TC venta SBS.
-- Se conserva monto_detraccion en USD para la liquidación interna existente.
alter table comprobante add column monto_detraccion_pen decimal(14,2) null;
alter table comprobante add column tipo_cambio_venta decimal(10,4) null;

-- Comisión mercantil (Cat. 54: 024) al 10%; umbral en soles (S/ 700).
update integracion_sunat
set cod_bien_detraccion = '024'
where cod_bien_detraccion = '037';

update integracion_sunat
set umbral_detraccion = 700.00
where umbral_detraccion = 190.00;
