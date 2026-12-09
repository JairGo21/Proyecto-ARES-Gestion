-- CU-08-HU-01. Anulacion de movimientos de inventario.
-- El movimiento original NO se elimina: queda marcado como anulado, con motivo, fecha y responsable.
ALTER TABLE movimiento_inventario ADD COLUMN anulado BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE movimiento_inventario ADD COLUMN motivo_anulacion VARCHAR(255);
ALTER TABLE movimiento_inventario ADD COLUMN fecha_anulacion TIMESTAMP;
ALTER TABLE movimiento_inventario ADD COLUMN usuario_anulacion_id BIGINT;

ALTER TABLE movimiento_inventario ADD CONSTRAINT fk_movimiento_usuario_anulacion
    FOREIGN KEY (usuario_anulacion_id) REFERENCES usuario (id);

-- Coherencia: vigente => los tres campos de anulacion vacios; anulado => los tres llenos.
ALTER TABLE movimiento_inventario ADD CONSTRAINT ck_movimiento_anulacion CHECK (
    (anulado = FALSE AND motivo_anulacion IS NULL AND fecha_anulacion IS NULL
        AND usuario_anulacion_id IS NULL)
    OR
    (anulado = TRUE AND motivo_anulacion IS NOT NULL AND fecha_anulacion IS NOT NULL
        AND usuario_anulacion_id IS NOT NULL)
);
