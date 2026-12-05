-- Los enlaces publicos del plano vencen a las 05:00 America/Lima.
-- Los tokens existentes quedan sin fecha; al solicitar el enlace se genera uno nuevo.
ALTER TABLE proyecto
    ADD COLUMN plano_public_expira DATETIME(6) NULL;
