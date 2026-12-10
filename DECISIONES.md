# Registro de decisiones — DS-BE-20261119-ymng
Inicio: <hora> · Fin de la Parte 1: <hora> · Fin: <hora>

## Supuestos
| # | Supuesto | Por qué lo asumí | Qué cambiaría si es falso |
|---|---|---|---|
| S-01 | "Hoy" = 2026-11-19 America/Bogota (reloj con desfase configurable) | El enunciado fija la fecha de prueba | Se usa el reloj real |
| S-02 | El límite diario cuenta solo `valor`, no el GMF | El glosario habla de "valor a transferir" | Se suma gmf en la condición del UPDATE |
| S-03 | GMF = redondeo HALF_UP de valor × 0,004 | Pesos sin decimales | Cambia una función pura |
| S-04 | Cuenta inexistente → 422 CUENTA_NO_HABILITADA | No revelar existencia de cuentas | 404 |
| S-05 | La RIT respeta su contrato de 72 h de idempotencia | Lo declara 4.2 | Ver RIESGOS R-01 |
| S-06 | Retención de idempotencia del canal: 3 min (configurable) | El canal reintenta 2 veces a 5 s | Se amplía la propiedad |

## Decisiones
### D-01 Dos proyectos y comunicación HTTP
- **Tema:** arquitectura
- **Alternativas:** monolito con RIT embebida (simple, pero no prueba red real); mensajería (desacopla, pero agrega infraestructura fuera de alcance).
- **Decisión:** dos servicios Spring Boot; WebClient + resilience4j.
- **Por qué:** medir latencia real de la RIT y tener prueba de contrato entre procesos.
- **Dónde se ve:** `parte-1-transferencias/`, `parte-2-rit-simulada/`.

### D-02 H2 (modo Oracle) con R2DBC
- **Tema:** datos
- **Alternativas:** PostgreSQL en contenedor (realista, requiere infraestructura); JDBC + boundedElastic (bloqueante).
- **Decisión:** H2 en archivo `MODE=Oracle`, `LOCK_TIMEOUT`; memoria en pruebas.
- **Por qué:** solo se entrega código; el banco usa Oracle.

### D-03 Transacción corta + outbox (causa raíz del incidente)
- **Alternativas:** `SELECT FOR UPDATE` + llamada RIT dentro de la transacción (el diseño del incidente); débito optimista con versión.
- **Decisión:** idempotencia + UPDATE condicional atómico + movimientos + transferencia + `orden_rit` en una transacción de milisegundos; la RIT nunca se llama con transacción abierta.

### D-04 POST asíncrono (202) con despachador justo por cuenta
- **Por qué:** RIT p50 0,9 s / p99 8,8 s vs. p95 < 800 ms exigido; 18.000 órdenes de una cuenta no deben acaparar la capacidad.
- **Decisión:** reparto ROW_NUMBER por cuenta, tope por cuenta y bulkhead global, lease para recuperar tras reinicio.

### D-05 Débito inmediato y reverso solo ante rechazo definitivo
- **Alternativas:** débito tras ACEPTADA (sobregiro); retención (se aparta del enunciado); congelar cuenta (bloquea nómina); reverso por timeout (duplica dinero).
- **Decisión:** reverso idempotente solo con RECHAZADA o 404 concluyente; nunca por timeout/503/corte.

### D-06 Resolución de resultados ambiguos
- Reenvío con la misma `referencia_origen`; a las 48 h se deja de reenviar; GET pasados 60 s; 404 → reverso; sin respuesta → REVISION_MANUAL + alerta.

### D-07 Idempotencia del canal en H2
- Misma clave + mismo hash → mismo resultado (incluidos 422); hash distinto → 409.

### D-08 BusinessException con código y mapeo central a HTTP
### D-09 Patrón Transact (saga) para compensar el débito
### D-10 Pact JVM consumidor/proveedor (`contratos/`)
- **Alternativas:** WireMock (simula pero no verifica al proveedor); solo pruebas de integración.
### D-11 X-Api-Key por variable de entorno; mTLS configurable, desactivado por defecto
### D-12 Enmascaramiento (`****` + 4 últimos) en respuestas, errores y logs; logs estructurados con `transferenciaId`

(Cada entrada debe completarse con los campos Contexto / Consecuencias / Dónde se ve.)

## Pruebas: qué probé, qué no y por qué
- Unitarias con casos de 4.1, integración (H2 mem + MockWebServer), concurrencia (50 POST sobre cuenta 5 → exactamente 10 aceptadas), contrato Pact.
- Carga: <resultado y comando>.
- No probado: <p. ej. mTLS de extremo a extremo, volumen completo de 18.000>.

## Lo que dejé fuera y por qué
- Tope mensual de exención GMF (el enunciado lo excluye); paginación; métricas/alertas reales.

## Si tuviera más tiempo
- Oracle/Testcontainers, alertas reales para REVISION_MANUAL, carga completa de 18.000.