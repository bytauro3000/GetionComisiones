create table if not exists lote_backup_inicial_20261130 (
    id_lote integer not null,
    id_vendedor integer not null,
    proyecto varchar(120) not null,
    manzana varchar(10) not null,
    numero varchar(10) not null,
    precio decimal(14,2) not null,
    inicial decimal(14,2),
    saldo decimal(14,2),
    primary key (id_lote)
);

insert into lote_backup_inicial_20261130
    (id_lote, id_vendedor, proyecto, manzana, numero, precio, inicial, saldo)
select l.id_lote, l.id_vendedor, l.proyecto, l.manzana, l.numero,
       l.precio, l.inicial, l.saldo
from lote l
where coalesce(l.inicial, 0) >= 250
  and (
    upper(l.proyecto) like '%VILLA FAMILIA%'
    or upper(l.proyecto) like '%PRUDENCIA%'
  )
  and not exists (
    select 1
    from lote_backup_inicial_20261130 b
    where b.id_lote = l.id_lote
  );

update lote l
join lote_backup_inicial_20261130 b on b.id_lote = l.id_lote
set l.saldo = greatest(l.precio - greatest(coalesce(b.inicial, 0) - 250, 0), 0),
    l.inicial = greatest(coalesce(b.inicial, 0) - 250, 0)
where coalesce(b.inicial, 0) >= 250
  and l.inicial = b.inicial;
