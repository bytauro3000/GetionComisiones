-- Notas de crédito (tipo 07) contra facturas aceptadas.
-- La factura original se conserva y pasa a ANULADA cuando la NC es aceptada.
create table nota_credito (
    id_nota_credito int not null auto_increment primary key,
    id_vendedor int not null,
    id_comprobante_afectado int not null,
    id_api_sunat varchar(40) null,
    serie varchar(20) null,
    correlativo varchar(20) null,
    fecha_emision date not null,
    total decimal(14,2) not null,
    cod_motivo varchar(2) not null,
    des_motivo varchar(250) not null,
    estado varchar(20) not null,
    sunat_codigo varchar(50) null,
    sunat_descripcion varchar(500) null,
    fecha_registro datetime(6) not null,
    index idx_nota_credito_tenant (id_vendedor),
    index idx_nota_credito_afectado (id_vendedor, id_comprobante_afectado)
) engine=InnoDB;

-- Snapshot del precio con IGV de cada línea de la factura, para reconstruir
-- exactamente los ítems de la nota de crédito.
alter table detalle_comprobante add column monto_con_igv decimal(14,2) null;
