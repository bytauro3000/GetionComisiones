-- Tipo de cambio (S/ por US$) usado para mostrar el equivalente en soles en la
-- proforma. Se guarda como snapshot para que el PDF no cambie con el tiempo.
alter table proforma add column tipo_cambio decimal(10,4) null;
