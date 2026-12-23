-- Forma de pago CHEQUE y registro del PDF de facturas emitidas en SUNAT SOL.
alter table pago_comision
    modify column forma_pago enum('DEPOSITO','EFECTIVO','OTRO','PLIN','TRANSFERENCIA','YAPE','CHEQUE') null;

alter table pago_comision
    add column id_factura_externa int null;

create table factura_externa (
    id_factura_externa int not null auto_increment primary key,
    id_vendedor int not null,
    id_comision int null,
    nombre_archivo varchar(255) not null,
    contenido_base64 longtext not null,
    fecha_registro datetime(6) not null,
    index idx_factura_externa_tenant (id_vendedor),
    index idx_factura_externa_comision (id_vendedor, id_comision)
) engine=InnoDB;
