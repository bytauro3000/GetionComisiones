create table if not exists lote_backup_inicial_20261130 as
select id_lote, id_vendedor, proyecto, manzana, numero, precio, inicial, saldo
from lote
where coalesce(inicial, 0) >= 250
  and (
    upper(proyecto) like '%VILLA FAMILIA%'
    or upper(proyecto) like '%PRUDENCIA%'
  );

update lote
set saldo = greatest(precio - greatest(coalesce(inicial, 0) - 250, 0), 0),
    inicial = greatest(coalesce(inicial, 0) - 250, 0)
where coalesce(inicial, 0) >= 250
  and (
    upper(proyecto) like '%VILLA FAMILIA%'
    or upper(proyecto) like '%PRUDENCIA%'
  );
