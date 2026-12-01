-- Plazo (días) y moneda del monto de separación.
-- El vendedor jefe no se guarda como responsable: si estaba asignado a sí
-- mismo, se deja en null = "Otro vendedor".
alter table separacion add column plazo_dias integer null;
alter table separacion add column moneda varchar(3) not null default 'USD';

update separacion
set id_vendedor_asociado = null
where id_vendedor_asociado = id_vendedor;
