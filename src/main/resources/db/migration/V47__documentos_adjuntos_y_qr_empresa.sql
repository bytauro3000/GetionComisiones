-- Documentos PDF adjuntos a empresas (vigencia de poderes, ficha RUC)
-- y a proyectos (copia literal, modelo de contrato, plano de vías).
-- Un registro por tipo y entidad: subir de nuevo reemplaza el anterior.
CREATE TABLE documento_adjunto (
    id_documento INT NOT NULL AUTO_INCREMENT,
    id_vendedor INT NOT NULL,
    entidad VARCHAR(20) NOT NULL,
    id_entidad INT NOT NULL,
    tipo VARCHAR(30) NOT NULL,
    nombre_archivo VARCHAR(255) NOT NULL,
    ruta VARCHAR(500) NOT NULL,
    fecha_registro DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id_documento),
    UNIQUE KEY uk_documento_entidad_tipo (id_vendedor, entidad, id_entidad, tipo),
    INDEX idx_documento_tenant (id_vendedor),
    INDEX idx_documento_entidad (entidad, id_entidad)
);

-- Códigos QR de pago (Plin / Yape) de la empresa, compartibles por WhatsApp.
CREATE TABLE empresa_qr (
    id_qr INT NOT NULL AUTO_INCREMENT,
    id_vendedor INT NOT NULL,
    id_empresa INT NOT NULL,
    tipo VARCHAR(20) NOT NULL,
    ruta VARCHAR(500) NOT NULL,
    public_token VARCHAR(36) NOT NULL,
    fecha_registro DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id_qr),
    UNIQUE KEY uk_empresa_qr_tipo (id_vendedor, id_empresa, tipo),
    UNIQUE KEY uk_empresa_qr_token (public_token),
    INDEX idx_empresa_qr_tenant (id_vendedor),
    INDEX idx_empresa_qr_empresa (id_empresa)
);
