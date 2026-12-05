-- Indices para el listado de lotes y la resolucion de vendedores asociados.
CREATE INDEX idx_lote_vendedor_fecha ON lote (id_vendedor, fecha_registro);
CREATE INDEX idx_separacion_vendedor_estado ON separacion (id_vendedor, estado);
CREATE INDEX idx_separacion_lote_separacion ON separacion_lote (id_separacion, id_lote);
