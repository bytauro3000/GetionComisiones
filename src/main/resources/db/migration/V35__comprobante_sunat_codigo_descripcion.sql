-- Respuesta de SUNAT/SUNAT-API para mostrar el motivo real de rechazo en la app.
alter table comprobante add column sunat_codigo varchar(50) null;
alter table comprobante add column sunat_descripcion varchar(500) null;
