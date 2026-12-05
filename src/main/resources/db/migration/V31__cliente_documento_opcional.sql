-- El número de documento del cliente pasa a ser opcional.
alter table cliente modify column num_documento varchar(15) null;
