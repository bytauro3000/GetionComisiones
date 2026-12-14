-- Estado para separaciones cuyo plazo venció y cuyos lotes fueron liberados.
alter table separacion
    modify column estado enum('RESERVADA','CONVERTIDA','ANULADA','VENCIDA') not null;
