-- La proforma puede emitirse sin datos del cliente (campos opcionales).
alter table proforma modify column id_cliente integer null;
