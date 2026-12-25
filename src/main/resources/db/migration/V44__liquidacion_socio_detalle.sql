-- Detalle de los pagos de comisión incluidos en cada liquidación a socio.
-- Permite seleccionar qué lotes/pagos cobrados se liquidan y cuáles quedan pendientes.
create table liquidacion_socio_detalle (
    id_detalle int auto_increment primary key,
    id_vendedor int not null,
    id_liquidacion int not null,
    id_socio int not null,
    id_pago int not null,
    id_comision int not null,
    id_lote int null,
    programa varchar(120) null,
    manzana varchar(10) null,
    numero varchar(10) null,
    tipo_pago varchar(20) null,
    numero_cuota int null,
    fecha_pago date null,
    monto_bruto decimal(14,2) not null,
    fecha_registro datetime not null default current_timestamp,
    index idx_liq_detalle_tenant (id_vendedor, id_socio),
    index idx_liq_detalle_liquidacion (id_liquidacion, id_vendedor),
    index idx_liq_detalle_pago (id_pago, id_vendedor)
);
