-- Recibos de separación multi-lote con serie RS-000001.
-- La separación deja de vivir en el lote y pasa a ser un recibo que agrupa
-- uno o varios lotes con un monto único, cliente y fechas.

create table separacion (
    id_separacion integer not null auto_increment,
    id_vendedor integer not null,
    numero varchar(20) not null,
    fecha_separacion date not null,
    fecha_vence date not null,
    cliente_nombres varchar(150),
    cliente_documento varchar(15),
    cliente_telefono varchar(100),
    monto decimal(10,2) not null,
    nota varchar(300),
    ajena bit not null default 0,
    estado enum('RESERVADA','CONVERTIDA','ANULADA') not null,
    id_venta integer null,
    public_token varchar(36),
    fecha_registro datetime(6) not null,
    primary key (id_separacion)
) engine=InnoDB;

create unique index uk_separacion_numero on separacion (id_vendedor, numero);
create unique index uk_separacion_public_token on separacion (public_token);
create index idx_separacion_tenant on separacion (id_vendedor);
create index idx_separacion_venta on separacion (id_venta);

create table separacion_lote (
    id_separacion_lote integer not null auto_increment,
    id_separacion integer not null,
    id_lote integer not null,
    empresa_nombre varchar(150),
    programa varchar(120),
    manzana varchar(20),
    numero varchar(20),
    area_m2 decimal(12,2),
    precio_m2 decimal(14,2),
    precio decimal(14,2) not null,
    inicial decimal(14,2),
    num_cuotas integer,
    primary key (id_separacion_lote)
) engine=InnoDB;

create unique index uk_separacion_lote on separacion_lote (id_separacion, id_lote);
create index idx_separacion_lote_lote on separacion_lote (id_lote);

create table secuencia_separacion (
    id_secuencia_separacion integer not null auto_increment,
    id_vendedor integer not null,
    ultimo_numero integer not null,
    primary key (id_secuencia_separacion)
) engine=InnoDB;

alter table secuencia_separacion
    add constraint uk_secuencia_separacion unique (id_vendedor);

-- Depósito de separación ya pagado, aplicado contra la inicial del contrato.
alter table venta
    add column monto_separacion_aplicado decimal(14,2) null;

-- ── Migrar separaciones existentes (antes eran una por lote) ────────────────
create table _sep_map (
    id_lote integer not null,
    id_vendedor integer not null,
    numero varchar(20) not null,
    primary key (id_lote)
) engine=InnoDB;

insert into _sep_map (id_lote, id_vendedor, numero)
select l.id_lote, l.id_vendedor,
       concat('RS-', lpad(row_number() over (partition by l.id_vendedor order by l.id_lote), 6, '0'))
from lote l
where l.estado = 'RESERVADO' and l.fecha_vence_separacion is not null;

insert into secuencia_separacion (id_vendedor, ultimo_numero)
select id_vendedor, count(*) from _sep_map group by id_vendedor;

insert into separacion (id_vendedor, numero, fecha_separacion, fecha_vence,
                        cliente_nombres, monto, nota, ajena, estado, public_token, fecha_registro)
select m.id_vendedor, m.numero,
       coalesce(date(l.fecha_registro), current_date),
       l.fecha_vence_separacion,
       l.cliente_separacion,
       coalesce(l.monto_separacion, 0),
       l.nota_separacion,
       l.separacion_ajena,
       'RESERVADA',
       uuid(),
       now(6)
from _sep_map m join lote l on l.id_lote = m.id_lote;

insert into separacion_lote (id_separacion, id_lote, empresa_nombre, programa,
                             manzana, numero, area_m2, precio_m2, precio, inicial, num_cuotas)
select s.id_separacion, l.id_lote,
       e.razon_social, l.proyecto, l.manzana, l.numero,
       l.area_m2, l.precio_m2, l.precio, l.inicial, l.num_cuotas
from _sep_map m
join lote l on l.id_lote = m.id_lote
join separacion s on s.id_vendedor = m.id_vendedor and s.numero = m.numero
left join empresa e on e.id_empresa = l.id_empresa;

drop table _sep_map;
