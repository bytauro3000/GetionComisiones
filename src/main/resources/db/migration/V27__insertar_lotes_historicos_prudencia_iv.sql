-- Inserta los lotes historicos de Prudencia IV como VENDIDO.
-- Los 6 lotes disponibles ya registrados (F-13, F-14, F-15, F-16, F-18, F-19)
-- no se tocan. Los demas quedan sin precio/inicial/cuotas porque son historicos.
-- Esperado: 305 lotes insertados (311 del JSON - 6 registrados).

INSERT INTO lote (
    id_empresa, id_vendedor, manzana, numero, precio, proyecto, id_proyecto,
    descripcion, inicial, num_cuotas, precio_m2, saldo, area_m2,
    fecha_registro, estado, separacion_ajena
)
SELECT
    p.id_empresa, p.id_vendedor, v.manzana, v.numero,
    0.00, p.nombre, p.id_proyecto,
    'Lote histórico vendido',
    0.00, 0, 0.00, 0.00, v.area_m2,
    NOW(6), 'VENDIDO', 0
FROM proyecto p
CROSS JOIN (
    SELECT 'A' AS manzana, '1' AS numero, 103.12 AS area_m2
    UNION ALL
    SELECT 'A' AS manzana, '2' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'A' AS manzana, '3' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'A' AS manzana, '4' AS numero, 92.00 AS area_m2
    UNION ALL
    SELECT 'B' AS manzana, '1' AS numero, 139.12 AS area_m2
    UNION ALL
    SELECT 'B' AS manzana, '2' AS numero, 105.00 AS area_m2
    UNION ALL
    SELECT 'B' AS manzana, '3' AS numero, 105.00 AS area_m2
    UNION ALL
    SELECT 'B' AS manzana, '4' AS numero, 105.00 AS area_m2
    UNION ALL
    SELECT 'B' AS manzana, '5' AS numero, 105.00 AS area_m2
    UNION ALL
    SELECT 'B' AS manzana, '6' AS numero, 105.00 AS area_m2
    UNION ALL
    SELECT 'B' AS manzana, '7' AS numero, 105.00 AS area_m2
    UNION ALL
    SELECT 'B' AS manzana, '8' AS numero, 134.09 AS area_m2
    UNION ALL
    SELECT 'B' AS manzana, '9' AS numero, 96.32 AS area_m2
    UNION ALL
    SELECT 'B' AS manzana, '10' AS numero, 104.12 AS area_m2
    UNION ALL
    SELECT 'B' AS manzana, '11' AS numero, 91.65 AS area_m2
    UNION ALL
    SELECT 'B' AS manzana, '12' AS numero, 91.78 AS area_m2
    UNION ALL
    SELECT 'B' AS manzana, '13' AS numero, 94.32 AS area_m2
    UNION ALL
    SELECT 'B' AS manzana, '14' AS numero, 99.00 AS area_m2
    UNION ALL
    SELECT 'B' AS manzana, '15' AS numero, 103.68 AS area_m2
    UNION ALL
    SELECT 'B' AS manzana, '16' AS numero, 103.35 AS area_m2
    UNION ALL
    SELECT 'B' AS manzana, '17' AS numero, 99.37 AS area_m2
    UNION ALL
    SELECT 'B' AS manzana, '18' AS numero, 94.76 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '1' AS numero, 127.10 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '2' AS numero, 95.40 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '3' AS numero, 95.40 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '4' AS numero, 95.40 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '5' AS numero, 127.20 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '6' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '7' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '8' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '9' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '10' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '11' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '12' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '13' AS numero, 115.87 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '14' AS numero, 141.69 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '15' AS numero, 98.51 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '16' AS numero, 96.01 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '17' AS numero, 94.65 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '18' AS numero, 95.22 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '19' AS numero, 100.17 AS area_m2
    UNION ALL
    SELECT 'C' AS manzana, '20' AS numero, 126.79 AS area_m2
    UNION ALL
    SELECT 'D' AS manzana, '1' AS numero, 106.43 AS area_m2
    UNION ALL
    SELECT 'D' AS manzana, '2' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'D' AS manzana, '3' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'D' AS manzana, '4' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'D' AS manzana, '5' AS numero, 120.00 AS area_m2
    UNION ALL
    SELECT 'D' AS manzana, '6' AS numero, 120.00 AS area_m2
    UNION ALL
    SELECT 'D' AS manzana, '7' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'D' AS manzana, '8' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'D' AS manzana, '9' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'D' AS manzana, '10' AS numero, 114.82 AS area_m2
    UNION ALL
    SELECT 'E' AS manzana, '1' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'E' AS manzana, '2' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'E' AS manzana, '3' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'E' AS manzana, '4' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'E' AS manzana, '5' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'E' AS manzana, '6' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'E' AS manzana, '7' AS numero, 105.00 AS area_m2
    UNION ALL
    SELECT 'E' AS manzana, '8' AS numero, 105.00 AS area_m2
    UNION ALL
    SELECT 'E' AS manzana, '9' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'E' AS manzana, '10' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'E' AS manzana, '11' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'E' AS manzana, '12' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'E' AS manzana, '13' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'E' AS manzana, '14' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '1' AS numero, 175.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '2' AS numero, 175.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '3' AS numero, 175.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '4' AS numero, 175.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '5' AS numero, 175.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '6' AS numero, 175.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '7' AS numero, 175.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '8' AS numero, 174.90 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '9' AS numero, 174.69 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '10' AS numero, 174.49 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '11' AS numero, 174.29 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '12' AS numero, 174.08 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '17' AS numero, 173.07 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '20' AS numero, 176.31 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '21' AS numero, 114.19 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '22' AS numero, 113.53 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '23' AS numero, 164.10 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '24' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '25' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '26' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '27' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '28' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '29' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '30' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '31' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '32' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '33' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '34' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '35' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '36' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '37' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '38' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '39' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '40' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '41' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '42' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '43' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '44' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'F' AS manzana, '45' AS numero, 105.00 AS area_m2
    UNION ALL
    SELECT 'G' AS manzana, '1' AS numero, 199.65 AS area_m2
    UNION ALL
    SELECT 'G' AS manzana, '2' AS numero, 175.00 AS area_m2
    UNION ALL
    SELECT 'G' AS manzana, '3' AS numero, 175.00 AS area_m2
    UNION ALL
    SELECT 'G' AS manzana, '4' AS numero, 175.00 AS area_m2
    UNION ALL
    SELECT 'G' AS manzana, '5' AS numero, 175.00 AS area_m2
    UNION ALL
    SELECT 'G' AS manzana, '6' AS numero, 175.00 AS area_m2
    UNION ALL
    SELECT 'G' AS manzana, '7' AS numero, 99.00 AS area_m2
    UNION ALL
    SELECT 'G' AS manzana, '8' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'G' AS manzana, '9' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'G' AS manzana, '10' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'G' AS manzana, '11' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'G' AS manzana, '12' AS numero, 116.50 AS area_m2
    UNION ALL
    SELECT 'H' AS manzana, '1' AS numero, 304.33 AS area_m2
    UNION ALL
    SELECT 'H' AS manzana, '2' AS numero, 94.50 AS area_m2
    UNION ALL
    SELECT 'H' AS manzana, '3' AS numero, 102.00 AS area_m2
    UNION ALL
    SELECT 'H' AS manzana, '4' AS numero, 90.57 AS area_m2
    UNION ALL
    SELECT 'H' AS manzana, '5' AS numero, 154.00 AS area_m2
    UNION ALL
    SELECT 'H' AS manzana, '6' AS numero, 154.00 AS area_m2
    UNION ALL
    SELECT 'H' AS manzana, '7' AS numero, 154.00 AS area_m2
    UNION ALL
    SELECT 'H' AS manzana, '8' AS numero, 154.00 AS area_m2
    UNION ALL
    SELECT 'H' AS manzana, '9' AS numero, 119.90 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '1' AS numero, 93.05 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '2' AS numero, 90.17 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '3' AS numero, 98.19 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '4' AS numero, 94.65 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '5' AS numero, 98.54 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '6' AS numero, 108.52 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '7' AS numero, 90.28 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '8' AS numero, 91.44 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '9' AS numero, 109.80 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '10' AS numero, 95.96 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '11' AS numero, 175.80 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '12' AS numero, 160.00 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '13' AS numero, 160.00 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '14' AS numero, 154.00 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '15' AS numero, 154.00 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '16' AS numero, 154.00 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '17' AS numero, 154.00 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '18' AS numero, 154.00 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '19' AS numero, 154.00 AS area_m2
    UNION ALL
    SELECT 'I' AS manzana, '20' AS numero, 96.00 AS area_m2
    UNION ALL
    SELECT 'J' AS manzana, '1' AS numero, 92.79 AS area_m2
    UNION ALL
    SELECT 'J' AS manzana, '2' AS numero, 92.35 AS area_m2
    UNION ALL
    SELECT 'J' AS manzana, '3' AS numero, 131.20 AS area_m2
    UNION ALL
    SELECT 'J' AS manzana, '4' AS numero, 96.69 AS area_m2
    UNION ALL
    SELECT 'J' AS manzana, '5' AS numero, 97.23 AS area_m2
    UNION ALL
    SELECT 'J' AS manzana, '6' AS numero, 118.60 AS area_m2
    UNION ALL
    SELECT 'J' AS manzana, '7' AS numero, 92.46 AS area_m2
    UNION ALL
    SELECT 'J' AS manzana, '8' AS numero, 92.46 AS area_m2
    UNION ALL
    SELECT 'K' AS manzana, '1' AS numero, 92.43 AS area_m2
    UNION ALL
    SELECT 'K' AS manzana, '2' AS numero, 92.04 AS area_m2
    UNION ALL
    SELECT 'K' AS manzana, '3' AS numero, 91.61 AS area_m2
    UNION ALL
    SELECT 'K' AS manzana, '4' AS numero, 91.00 AS area_m2
    UNION ALL
    SELECT 'K' AS manzana, '5' AS numero, 91.00 AS area_m2
    UNION ALL
    SELECT 'K' AS manzana, '6' AS numero, 91.00 AS area_m2
    UNION ALL
    SELECT 'K' AS manzana, '7' AS numero, 0.00 AS area_m2
    UNION ALL
    SELECT 'L' AS manzana, '1C' AS numero, 103.04 AS area_m2
    UNION ALL
    SELECT 'L' AS manzana, '1B' AS numero, 104.03 AS area_m2
    UNION ALL
    SELECT 'L' AS manzana, '1A' AS numero, 103.18 AS area_m2
    UNION ALL
    SELECT 'L' AS manzana, '2' AS numero, 91.79 AS area_m2
    UNION ALL
    SELECT 'L' AS manzana, '3' AS numero, 92.26 AS area_m2
    UNION ALL
    SELECT 'L' AS manzana, '4' AS numero, 92.73 AS area_m2
    UNION ALL
    SELECT 'L' AS manzana, '5' AS numero, 92.78 AS area_m2
    UNION ALL
    SELECT 'L' AS manzana, '6' AS numero, 92.14 AS area_m2
    UNION ALL
    SELECT 'L' AS manzana, '7' AS numero, 92.32 AS area_m2
    UNION ALL
    SELECT 'L' AS manzana, '8' AS numero, 93.61 AS area_m2
    UNION ALL
    SELECT 'L' AS manzana, '9' AS numero, 96.44 AS area_m2
    UNION ALL
    SELECT 'L' AS manzana, '10' AS numero, 97.78 AS area_m2
    UNION ALL
    SELECT 'L' AS manzana, '11' AS numero, 98.32 AS area_m2
    UNION ALL
    SELECT 'L' AS manzana, '12' AS numero, 114.10 AS area_m2
    UNION ALL
    SELECT 'M' AS manzana, '1' AS numero, 96.97 AS area_m2
    UNION ALL
    SELECT 'M' AS manzana, '2' AS numero, 94.33 AS area_m2
    UNION ALL
    SELECT 'M' AS manzana, '3' AS numero, 93.40 AS area_m2
    UNION ALL
    SELECT 'M' AS manzana, '4' AS numero, 92.76 AS area_m2
    UNION ALL
    SELECT 'M' AS manzana, '5' AS numero, 93.04 AS area_m2
    UNION ALL
    SELECT 'M' AS manzana, '6' AS numero, 93.50 AS area_m2
    UNION ALL
    SELECT 'M' AS manzana, '7' AS numero, 95.16 AS area_m2
    UNION ALL
    SELECT 'M' AS manzana, '8' AS numero, 96.17 AS area_m2
    UNION ALL
    SELECT 'M' AS manzana, '9' AS numero, 95.33 AS area_m2
    UNION ALL
    SELECT 'M' AS manzana, '10' AS numero, 95.54 AS area_m2
    UNION ALL
    SELECT 'M' AS manzana, '11' AS numero, 96.80 AS area_m2
    UNION ALL
    SELECT 'M' AS manzana, '12' AS numero, 97.12 AS area_m2
    UNION ALL
    SELECT 'M' AS manzana, '13' AS numero, 93.81 AS area_m2
    UNION ALL
    SELECT 'M' AS manzana, '14' AS numero, 107.01 AS area_m2
    UNION ALL
    SELECT 'M' AS manzana, '15' AS numero, 109.70 AS area_m2
    UNION ALL
    SELECT 'M' AS manzana, '16' AS numero, 115.66 AS area_m2
    UNION ALL
    SELECT 'M' AS manzana, '17' AS numero, 130.66 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '1' AS numero, 111.17 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '2' AS numero, 93.75 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '3' AS numero, 93.75 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '4' AS numero, 93.75 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '5' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '6' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '7' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '8' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '9' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '10' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '11' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '12' AS numero, 100.81 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '13' AS numero, 100.94 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '14' AS numero, 101.07 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '15' AS numero, 100.10 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '16' AS numero, 95.53 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '17' AS numero, 94.79 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '18' AS numero, 94.05 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '19' AS numero, 93.31 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '20' AS numero, 92.57 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '21' AS numero, 91.83 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '22' AS numero, 91.10 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '23' AS numero, 94.11 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '24' AS numero, 93.31 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '25' AS numero, 92.50 AS area_m2
    UNION ALL
    SELECT 'N' AS manzana, '26' AS numero, 126.21 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '1' AS numero, 90.89 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '2' AS numero, 104.18 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '3' AS numero, 108.77 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '4' AS numero, 113.36 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '5' AS numero, 117.96 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '6' AS numero, 130.88 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '7' AS numero, 136.11 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '8' AS numero, 141.33 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '9' AS numero, 146.56 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '10' AS numero, 151.78 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '11' AS numero, 157.01 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '12' AS numero, 159.51 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '13' AS numero, 98.06 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '14' AS numero, 98.28 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '15' AS numero, 96.00 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '16' AS numero, 96.00 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '17' AS numero, 96.00 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '18' AS numero, 96.00 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '19' AS numero, 96.00 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '20' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '21' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '22' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '23' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'O' AS manzana, '24' AS numero, 99.70 AS area_m2
    UNION ALL
    SELECT 'P' AS manzana, '1' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'P' AS manzana, '2' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'P' AS manzana, '3' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'P' AS manzana, '4' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'P' AS manzana, '5' AS numero, 103.20 AS area_m2
    UNION ALL
    SELECT 'P' AS manzana, '6' AS numero, 112.94 AS area_m2
    UNION ALL
    SELECT 'P' AS manzana, '7' AS numero, 108.81 AS area_m2
    UNION ALL
    SELECT 'P' AS manzana, '8' AS numero, 116.74 AS area_m2
    UNION ALL
    SELECT 'P' AS manzana, '9' AS numero, 103.20 AS area_m2
    UNION ALL
    SELECT 'P' AS manzana, '10' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'P' AS manzana, '11' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'P' AS manzana, '12' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'P' AS manzana, '13' AS numero, 90.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '1' AS numero, 113.62 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '2' AS numero, 96.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '3' AS numero, 96.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '4' AS numero, 96.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '5' AS numero, 96.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '6' AS numero, 96.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '7' AS numero, 96.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '8' AS numero, 96.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '9' AS numero, 96.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '10' AS numero, 96.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '11' AS numero, 96.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '12' AS numero, 130.88 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '13' AS numero, 110.99 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '14' AS numero, 123.54 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '15' AS numero, 93.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '16' AS numero, 93.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '17' AS numero, 93.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '18' AS numero, 93.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '19' AS numero, 93.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '20' AS numero, 93.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '21' AS numero, 93.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '22' AS numero, 93.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '23' AS numero, 93.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '24' AS numero, 93.00 AS area_m2
    UNION ALL
    SELECT 'Q' AS manzana, '25' AS numero, 140.81 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '1' AS numero, 100.64 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '2' AS numero, 96.00 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '3' AS numero, 117.00 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '4' AS numero, 117.00 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '5' AS numero, 117.00 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '6' AS numero, 117.00 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '7' AS numero, 117.00 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '8' AS numero, 117.00 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '9' AS numero, 117.00 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '10' AS numero, 143.94 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '11' AS numero, 108.20 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '12' AS numero, 113.30 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '13' AS numero, 118.24 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '14' AS numero, 123.18 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '15' AS numero, 128.13 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '16' AS numero, 133.07 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '17' AS numero, 138.01 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '18' AS numero, 142.95 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '19' AS numero, 147.89 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '20' AS numero, 94.79 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '21' AS numero, 94.04 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '22' AS numero, 102.58 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '23' AS numero, 112.96 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '24' AS numero, 107.92 AS area_m2
    UNION ALL
    SELECT 'R' AS manzana, '25' AS numero, 105.88 AS area_m2
) v
WHERE p.id_proyecto = 30010
  AND p.id_empresa = 2
  AND p.id_vendedor = 5
  AND p.nombre = 'RESIDENCIAL PRUDENCIA ETAPA 4'
  AND NOT EXISTS (
      SELECT 1
      FROM lote l
      WHERE l.id_vendedor = p.id_vendedor
        AND l.id_empresa = p.id_empresa
        AND l.proyecto = p.nombre
        AND l.manzana = v.manzana
        AND l.numero = v.numero
  );