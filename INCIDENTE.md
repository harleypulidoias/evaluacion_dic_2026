# Incidente 2026-10-30 — pago de nómina cuenta 0457-900001

## Hipótesis descartadas
| Hipótesis | Evidencia que la descarta |
|---|---|
| Base de datos saturada | `db_cpu_pct=21/24`, `db_consulta_mas_lenta_ms=4/5` |
| Recursos de la aplicación (heap, GC, CPU) | `jvm_heap_pct=48`, `gc_pausa_max_ms=35`, `cpu_pod_pct=17` |
| Pool de conexiones pequeño | Pasar de 50 a 150 conexiones y 6 réplicas no subió el throughput (58/min); solo aumentaron `db_sesiones_bloqueadas=149` y `en_espera=1388` |
| RIT caída | `rit_errores_503_pct=0.9` (normal); responde ACEPTADA |
| Timeout RIT demasiado corto | Subirlo de 10 a 30 s no mejoró (55/min) y alarga los bloqueos |

## Causa raíz
Cada transferencia tomaba `SELECT ... FOR UPDATE` sobre la cuenta pagadora y **llamaba a la RIT con la transacción abierta** (`tx_abierta=true`, `tiempo_tx_ms ≈ dur_ms` de la RIT: 899 vs 883, 8690 vs 8675). Las 18.000 órdenes quedaron serializadas sobre una fila a ~1 por segundo (~60/min). Las sesiones en espera del lock agotaron el pool compartido, así que cuentas ajenas (0457-412067, 0457-220914, 0457-900377) no obtenían conexión. Prueba: al suspender el lote, el throughput subió a 1.220/min con 0 sesiones bloqueadas, y al reanudarlo volvió a 60/min.

Hallazgo secundario: el log expuso documento y cuenta destino completos (incumple la sección 6).

## Prevención en la solución
- D-03: débito con UPDATE condicional atómico en una transacción de milisegundos; la RIT nunca se llama con transacción ni lock abiertos.
- D-04: POST responde 202. El despachador reparte de forma justa por cuenta, con tope por cuenta y bulkhead global, para que una cuenta pagadora no acapare la capacidad.
- D-12: enmascaramiento en logs.