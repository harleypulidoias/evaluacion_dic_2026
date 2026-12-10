---
id: SPEC-transferencias-interbancarias
estado: borrador
version: "0.2"
fecha: "2026-12-10"
microserviciosImpactados:
  - parte-1-transferencias
  - parte-2-rit-simulada
companions: []
sources:
  - enunciado-candidato.md
  - https://bancolombia.github.io/scaffold-clean-architecture/docs/intro
---

# Especificacion Tecnica: Servicio de transferencias a otros bancos (DS-BE-20261119-ymng)

> Estado: borrador listo para implementacion tras confirmacion del usuario.
> No hay preguntas bloqueantes (seccion 13). No requiere work item.
> Este SPEC es el contrato vigente. `enunciado-candidato.md` es la fuente de
> requisitos del reto; lo marcado "propuesta" no fue confirmado por el usuario.

## 1. Contexto, objetivo y alcance

### Why

Banco Andino de Fomento (ficticio) debe reemplazar su servicio de transferencias
a otros bancos. En el pago de nomina del 2026-10-30 el servicio anterior dejo a
miles de clientes sin transferir durante horas. Una sola cuenta pagadora genero
18.000 ordenes y mantuvo `SELECT ... FOR UPDATE` sobre su fila **mientras llamaba
a la RIT** (`rit POST enviado dentro de tx_abierta=true`). Con ~0,9 s por llamada
solo se completaban ~60 transferencias por minuto, el pool JDBC se agoto
(`activas=50/50`, luego `150/150`) y las demas cuentas fallaron
(`no se obtuvo conexion del pool`). La BD no era el cuello de botella
(`db_cpu_pct=21..24`). El banco responde por cada peso debitado y por cada dato
personal expuesto.

### Capabilities

| ID | Capacidad | Criterio observable de exito |
|---|---|---|
| CAP-01 | Crear una transferencia (`POST /v1/transferencias`) validando datos, cuenta ACTIVA, limite diario y fondos, y debitando valor + GMF | 202 con `id`, `estado`, `valor`, `gmf`, `cuenta_destino` enmascarada, o 422/409 con `codigo` |
| CAP-02 | Consultar una transferencia (`GET /v1/transferencias/{id}`) con estado EN_PROCESO, EXITOSA o RECHAZADA | Estado coherente con los movimientos y la RIT |
| CAP-03 | Consultar saldo (`GET /v1/cuentas/{numero}/saldo`) | `saldo_contable` y `saldo_disponible` segun glosario |
| CAP-04 | Enviar cada transferencia a la RIT sin retener locks de BD y actualizar su estado | EXITOSA con ACEPTADA; RECHAZADA con reverso completo ante RECHAZADA explicita |
| CAP-05 | Idempotencia ante reintentos del canal (misma `Idempotency-Key`) | Un solo debito por solicitud |
| CAP-06 | Recuperacion tras reinicio, fallas y lentitud de la RIT sin perder ni duplicar dinero | Las EN_PROCESO se retoman al arrancar |
| CAP-07 | Aislamiento: el pico de una cuenta pagadora no degrada a las demas | p95 del POST < 800 ms de otras cuentas durante carga de nomina |
| CAP-08 | Proteccion de datos sensibles | Cuenta destino y documento solo con 4 ultimos digitos en logs, errores y respuestas |
| CAP-09 | Simulador RIT (Parte 2) y prueba de contrato consumer/provider | Contrato pasa en ambos proyectos |

### Constraints

- Spring Boot ultima version estable (verificar al implementar) con WebFlux; Gradle; Java 21 o superior (propuesta, verificar JDK instalado).
- Dos proyectos Gradle independientes generados con el plugin del scaffold de Bancolombia (arquitectura hexagonal / Clean Architecture): `parte-1-transferencias` y `parte-2-rit-simulada`.
- Se crean desde cero. Sin dependencias externas: H2 simula la base de datos.
- Principios SOLID; errores de negocio con `BusinessException`.
- Idempotencia persistida en H2; patron **Transact** para compensar.
- Integracion con la RIT por HTTP con `WebClient` + resilience4j. **Sin mensajeria/colas** (DA-01).
- POST responde p95 < 800 ms con la RIT simulada con su latencia real (p50 0,9 s, p99 8,8 s).
- El canal corta a los 5 s y reintenta hasta 2 veces con la misma llave.
- Ningun secreto en el repositorio. Logs estructurados con el id de la transferencia.
- 120 minutos de reto; entrega Git con commits pequenos y descriptivos.

### Non-goals

- Interfaz grafica, despliegue en nube, proveedores de autenticacion reales, endpoints o entidades adicionales.
- Control del tope mensual de la exencion GMF.
- Oracle real (H2 con `MODE=Oracle`; justificar en DECISIONES.md).
- Mensajeria (Kafka/Artemis). Descartada por el usuario en favor de HTTP.
- Implementar `GET /v1/cuentas/{numero}/transferencias` (solo se documenta en GUIA-EXTENSION.md).

### Success signal

Con la nomina simulada (una cuenta empresarial emitiendo ordenes concurrentes
mientras otras cuentas operan) el POST de las demas cuentas mantiene p95 < 800 ms,
no hay doble debito con reintentos ni con reinicio, y un rechazo de la RIT deja
la cuenta como antes (reverso completo). Todo se prueba con un comando.

## 2. Estado actual verificado

- El directorio del reto solo contiene `enunciado-candidato.md`; no hay codigo existente. Todo se crea desde cero. (Verificado.)
- Datos semilla: tablas de la seccion 4.1 del enunciado (8 cuentas, 12 movimientos).
- Causa raiz del incidente (evidencia en el extracto del enunciado): lock de fila retenido durante la llamada a la RIT; el throughput queda limitado a `1 / latencia_RIT`; escalar pool y replicas no ayudo (`150/150`, `completadas_ultimo_min=58`). Hipotesis descartadas para INCIDENTE.md: CPU/BD (21-24 %), heap/GC (`heap 48 %`, `gc_max 35 ms`), CPU del pod (17 %), pool pequeno (subirlo no mejoro).

## 3. Decisiones de arquitectura

| ID | Decision vigente | Justificacion y alternativa descartada | Estado |
|---|---|---|---|
| DA-01 | Parte 1 = servicio de transferencias; Parte 2 = RIT simulada. Se comunican por HTTP con WebClient + resilience4j. | La RIT del enunciado es HTTP (mTLS, 503, cortes). Se descarto la cola: resilience4j perderia sentido y se alejaria del contrato evaluado. | Confirmada por usuario |
| DA-02 | H2 en modo archivo (`jdbc:h2:file`, `MODE=Oracle`) en Parte 1; `mem` en tests. Acceso reactivo con R2DBC (propuesta). | `mem` pierde EN_PROCESO e idempotencia al reiniciar. JDBC bloqueante en WebFlux descartado salvo `boundedElastic`. | Confirmada (modo); R2DBC propuesta |
| DA-03 | Transaccion corta: UPDATE condicional atomico de saldo + debito + GMF + transferencia + llave de idempotencia + orden de despacho (outbox). La RIT nunca se llama dentro de una transaccion. | Previene la causa raiz. Descartados: `SELECT FOR UPDATE` prolongado y bloqueo optimista con reintentos (alta contencion en la cuenta pagadora). | Confirmada por usuario |
| DA-04 | POST responde 202 `EN_PROCESO` tras el debito. Dispatcher asincrono con reparto equitativo por cuenta y Bulkhead/CircuitBreaker/Retry/TimeLimiter de resilience4j. | La RIT tiene p50 0,9 s y el POST debe tener p95 < 800 ms: no puede esperarla. Descartada cola FIFO global (la nomina retrasaria a otras cuentas). | Confirmada por usuario |
| DA-05 | Debito inmediato (`DEBITO_TRANSFERENCIA` + `DEBITO_GMF`). Reverso idempotente (`REVERSO_*`, unico por `(transferencia_id, tipo)`) solo con evidencia definitiva de la RIT: RECHAZADA explicita, o GET 404 concluyente segun DA-06. Nunca por timeout, 503 o corte. | Debitar tras ACEPTADA (propuesta del usuario) permite sobregiro y que el banco pague sin cobrar. Retencion (hold) descartada por desviar el modelo de movimientos. | Confirmada por usuario |
| DA-06 | Resultado ambiguo (503, timeout, corte): se reintenta `POST` con la misma `referencia_origen`; cualquier 200 es definitivo (la RIT es idempotente 72 h). Sin congelar la cuenta (control por transferencia). Al llegar a `rit.limite-reenvio` (default 48 h, siempre < 72 h) se dejan de enviar POST y, pasados > 60 s del ultimo POST, se consulta `GET /rit/v2/ordenes/{ref}`: 200 = aplicar estado; 404 = reverso seguro (la orden no existe y no se reenviara nunca) y RECHAZADA con motivo `NO_REGISTRADA_EN_RIT`; sin respuesta = `requiere_revision_manual=true`, sigue EN_PROCESO y se alerta. | Sin riesgo financiero mientras la RIT cumpla su contrato (idempotencia 72 h, visibilidad <= 60 s). Riesgo residual operativo: dinero retenido si la RIT no responde. Descartados: debitar solo tras ACEPTADA (sobregiro), reserva de fondos (desvia el enunciado), congelar cuenta (bloquea nomina), reverso por tiempo (duplica dinero). | Confirmada por usuario (Q-01 resuelta) |
| DA-07 | Idempotencia en H2: misma llave + mismo hash de cuerpo devuelve la respuesta guardada; cuerpo distinto = 409. Retencion 3 min (configurable). | Ventana alineada al ciclo de reintentos del canal (5 s x 3). Riesgo: un reintento mas tardio genera otro debito (RIESGOS.md). | Confirmada por usuario |
| DA-08 | `BusinessException(codigo, httpStatus, mensaje)` mapeada por un `@RestControllerAdvice`/`WebExceptionHandler`. | Un solo punto de traduccion; evita `catch` dispersos. | Confirmada por usuario |
| DA-09 | Patron Transact: pasos con `execute` y `compensate`, coordinador en el dominio. | Compensa explicitamente reverso de transferencia y GMF y cierre de estado; no reemplaza la atomicidad local de DA-03. | Confirmada por usuario |
| DA-10 | Contrato RIT con Pact JVM. El consumer test de Parte 1 genera el pacto en `contratos/` (carpeta raiz); el provider verification de Parte 2 lo reproduce contra la RIT simulada levantada en puerto aleatorio, con estados de provider (orden existente, rechazo, api key invalida). | Verifica ambos lados con un unico contrato versionado. Descartados: solo WireMock (stubs manuales que pueden desalinearse) y Spring Cloud Contract (centrado en el provider y mas pesado para dos proyectos independientes). | Confirmada por usuario (Q-02 resuelta) |
| DA-11 | `X-Api-Key` implementada en ambos lados (valor por variable de entorno). mTLS configurable por propiedades (`rit.mtls.enabled`, keystore/truststore y claves por variables de entorno), apagado por defecto; sin certificados en el repositorio. | Cumple "ningun secreto en el repositorio" sin consumir tiempo del reto en PKI. Descartado: generar certificados con script y perfil `mtls` activo. | Confirmada por usuario (Q-05 resuelta) |

## 4. Casos de uso y reglas de negocio

### 4.1 Reglas (precedencia de validacion del POST)

| Orden | Regla | Resultado |
|---|---|---|
| 1 | `Idempotency-Key` presente y UUID valido | si no: 422 `DATOS_INVALIDOS` |
| 2 | Cuerpo valido: `cuenta_origen` no vacia; `banco_destino` `^\d{4}$`; `tipo_cuenta_destino` AHORROS/CORRIENTE; `cuenta_destino` `^\d{8,20}$`; `documento_beneficiario` `^\d{5,15}$`; `valor` entero > 0 (propuesta de formatos) | si no: 422 `DATOS_INVALIDOS` |
| 3 | Llave ya vista: mismo hash = respuesta guardada; hash distinto = 409 `IDEMPOTENCIA_EN_CONFLICTO` | sin nuevo debito |
| 4 | Cuenta origen existe y estado ACTIVA | si no: 422 `CUENTA_NO_HABILITADA` (incluye inexistente; Q-04 resuelta) |
| 5 | Limite diario (solo NATURAL): `transferido_dia + valor <= 10.000.000` en dia America/Bogota; el GMF no cuenta | 422 `LIMITE_DIARIO` |
| 6 | Fondos: `valor + gmf <= saldo_disponible` | 422 `FONDOS_INSUFICIENTES` |

- GMF = `valor * 0,004` redondeado HALF_UP a pesos; 0 si `exenta_gmf`. Lo paga el titular de origen.
- `saldo_disponible = saldo_contable - valor_en_canje - valor_congelado`.
- Reglas 4-6 se evaluan en el UPDATE condicional atomico (DA-03); si afecta 0 filas, una lectura **no bloqueante** diagnostica el codigo segun el orden anterior.
- Reverso total: devuelve `valor` y `gmf`; resta `valor` de `transferido_dia`.
- Estados: `EN_PROCESO -> EXITOSA | RECHAZADA` (terminales). Ningun otro cambio.
- El reloj es inyectable (`Clock`); en tests fijo en 2026-11-19 America/Bogota.

### 4.2 Casos de uso

| Caso | Condicion | Resultado |
|---|---|---|
| CU-01 | Crear transferencia valida | 202 EN_PROCESO; debito + GMF registrados; orden de despacho creada |
| CU-02 | Reintento con misma llave y cuerpo | Misma respuesta; sin movimientos nuevos |
| CU-03 | Misma llave, cuerpo distinto | 409 `IDEMPOTENCIA_EN_CONFLICTO` |
| CU-04 | Consultar transferencia | Estado actual; 404 `TRANSFERENCIA_NO_ENCONTRADA` si no existe |
| CU-05 | Consultar saldo | `saldo_contable`, `saldo_disponible`; 404 `CUENTA_NO_ENCONTRADA` |
| CU-06 | RIT ACEPTADA | EXITOSA |
| CU-07 | RIT RECHAZADA | Transact: `REVERSO_TRANSFERENCIA` + `REVERSO_GMF` (idempotentes) + RECHAZADA |
| CU-08 | RIT 503/timeout/corte | Sigue EN_PROCESO; reintento con backoff (DA-06) |
| CU-09 | Reinicio del servicio | Al arrancar se reclaman ordenes vencidas/pendientes y se retoman |

## 5. Contratos y modelo de datos

### 5.1 APIs

**POST /v1/transferencias** (Parte 1). Header `Idempotency-Key: <UUID>`.

```json
{
  "cuenta_origen": "0457-412067",
  "banco_destino": "0102",
  "tipo_cuenta_destino": "AHORROS",
  "cuenta_destino": "230088715542",
  "documento_beneficiario": "1094887123",
  "valor": 1000000
}
```

202:

```json
{ "id": "TRF-0100001", "estado": "EN_PROCESO", "valor": 1000000, "gmf": 4000, "cuenta_destino": "****5542" }
```

Error (422/409): `{ "codigo": "FONDOS_INSUFICIENTES", "mensaje": "...", "transferencia_id": null }`.
Los mensajes nunca incluyen cuenta destino ni documento completos.

**GET /v1/transferencias/{id}**: `id`, `estado`, `valor`, `gmf`, `cuenta_destino` enmascarada, `documento_beneficiario` enmascarado (`****7123`), `motivo` opcional.

**GET /v1/cuentas/{numero}/saldo**: `{ "saldo_contable": 12300000, "saldo_disponible": 12300000 }`.

**RIT (Parte 2, simulada)**:

| Metodo | Ruta | Comportamiento |
|---|---|---|
| POST | `/rit/v2/ordenes` | Cuerpo: `referencia_origen` (max 20), `banco_destino`, `tipo_cuenta`, `cuenta_destino`, `documento_beneficiario`, `valor`. 200 `{referencia_rit, estado: ACEPTADA\|RECHAZADA, motivo}`. Repetida en 72 h: devuelve el resultado original. ~1 % responde 503; a veces corta la conexion despues de registrar. Latencia p50 0,9 s / p99 8,8 s (configurable y con semilla para tests) |
| GET | `/rit/v2/ordenes/{referencia_origen}` | 200 con estado, o 404; una orden recien recibida puede tardar hasta 60 s en aparecer |
| Auth | mTLS + `X-Api-Key` | `X-Api-Key` ausente/invalido: 401. mTLS configurable por propiedades, apagado por defecto (DA-11) |

Disparadores deterministas del simulador para pruebas (propuesta): `banco_destino=9999` => RECHAZADA (`BANCO_NO_DISPONIBLE`); `cuenta_destino` terminada en `0503` => 503; terminada en `0999` => registra y corta conexion; terminada en `0777` => latencia alta.

### 5.2 Persistencia (Parte 1, H2 `MODE=Oracle`)

| Tabla | Columnas clave |
|---|---|
| `cuenta` | `id`, `numero` (unico), `tipo_titular`, `saldo_contable`, `valor_en_canje`, `valor_congelado`, `exenta_gmf`, `estado`, `transferido_dia`, `fecha_transferido_dia` |
| `movimiento` | `id`, `cuenta_id`, `fecha_hora`, `tipo` (`DEBITO_TRANSFERENCIA`, `DEBITO_GMF`, `REVERSO_TRANSFERENCIA`, `REVERSO_GMF`, `CONSIGNACION_CHEQUE`), `valor` > 0, `referencia`, `transferencia_id` nullable. Unico `(transferencia_id, tipo)` |
| `transferencia` | `id`/`referencia_origen` (max 20, `TRF-` + secuencia), `cuenta_origen_id`, `banco_destino`, `tipo_cuenta_destino`, `cuenta_destino`, `documento_beneficiario`, `valor`, `gmf`, `estado`, `motivo`, `referencia_rit`, `created_at`, `updated_at` |
| `idempotencia` | `llave` (PK UUID), `hash_cuerpo`, `transferencia_id` nullable, `http_status`, `respuesta`, `created_at`, `expira_en` |
| `orden_rit` | `transferencia_id` (PK), `cuenta_id`, `estado` (PENDIENTE, EN_VUELO, VERIFICANDO, COMPLETADA, REVISION_MANUAL), `intentos`, `primer_envio`, `ultimo_post`, `proximo_intento`, `lease_hasta`, `ultimo_error` |

- Datos sensibles (cuenta destino, documento) se persisten completos (necesarios para la RIT) y se enmascaran en toda salida. Cifrado en reposo queda como riesgo documentado.
- Semilla: cuentas y movimientos de 4.1. `transferido_dia` semilla (2026-11-19): cuenta 4 = 9.000.000; cuenta 1 = 150.000. Transferencias derivadas de movimientos: TRF-001204, TRF-001211, TRF-001207 (EXITOSA), TRF-001150 (RECHAZADA, reversada), TRF-0009100 (EXITOSA).
- Invariante: `saldo_contable` actual = semilla + suma firmada de movimientos posteriores.

## 6. Diseno por microservicio y capa

Scaffold Bancolombia (verificar tareas del plugin `co.com.bancolombia.cleanArchitecture` al generar). Paquete base propuesto `co.com.bancoandino`.

| Microservicio | Capa | Componentes |
|---|---|---|
| parte-1 | `domain/model` | `Cuenta`, `Movimiento`, `Transferencia`, `EstadoTransferencia`, `BusinessException`, `Transact`/`TransactStep`, puertos: `CuentaGateway`, `TransferenciaGateway`, `IdempotenciaGateway`, `OrdenRitGateway`, `RitGateway`, `ClockPort` |
| parte-1 | `domain/usecase` | `CrearTransferenciaUseCase`, `ConsultarTransferenciaUseCase`, `ConsultarSaldoUseCase`, `DespacharOrdenRitUseCase`, `ReconciliarOrdenesUseCase` |
| parte-1 | `infrastructure/entry-points` | WebFlux handlers/routers, DTOs, `GlobalExceptionHandler`, filtro de logging con MDC `transferenciaId` |
| parte-1 | `infrastructure/driven-adapters` | `r2dbc-h2` (repositorios, UPDATE atomico), `rit-client` (WebClient + resilience4j), enmascarado |
| parte-1 | `applications/app-service` | Configuracion de beans, `application.yml`, properties de resilience4j, scheduler del dispatcher/reconciliador |
| parte-2 | hexagonal ligera | entry-point WebFlux de `/rit/v2/ordenes`, caso de uso de registro idempotente, simulador de latencia/fallas (`FaultInjector` con semilla), repositorio H2 `mem` |

- **Transact**: `Transact.of(steps...).run(ctx)` ejecuta pasos en orden; ante fallo ejecuta `compensate` en orden inverso. Para el rechazo: pasos `ReversarTransferencia`, `ReversarGmf`, `CerrarComoRechazada`; cada compensacion es idempotente por la restriccion unica.
- **Dispatcher**: toma ordenes con `lease` (UPDATE ... WHERE estado=PENDIENTE y `proximo_intento<=now` -> EN_VUELO con `lease_hasta`), con tope de concurrencia por cuenta y Bulkhead global. Un lease vencido se reclama (recuperacion tras reinicio).
- **resilience4j** (valores configurables, sin SLAs inventados): TimeLimiter > p99 de 8,8 s (inicial ~10 s), Retry con backoff exponencial + jitter solo para 503/errores de conexion (nunca 4xx), CircuitBreaker, Bulkhead. Tras agotar un ciclo se reprograma `proximo_intento`.
- SOLID: casos de uso dependen de puertos (DIP); una responsabilidad por clase (SRP); coordinador Transact abierto a nuevos pasos (OCP).

## 7. Flujo completo

```mermaid
sequenceDiagram
    participant C as Canal
    participant API as Parte 1 API
    participant DB as H2
    participant D as Dispatcher
    participant R as RIT (Parte 2)
    C->>API: POST /v1/transferencias + Idempotency-Key
    API->>DB: TX corta: llave + UPDATE saldo + movimientos + transferencia + orden_rit
    DB-->>API: ok (o 0 filas => 422)
    API-->>C: 202 EN_PROCESO
    D->>DB: reclama orden (lease, equidad por cuenta)
    D->>R: POST /rit/v2/ordenes (referencia_origen) [fuera de TX]
    alt ACEPTADA
        D->>DB: transferencia EXITOSA
    else RECHAZADA
        D->>DB: Transact: reverso valor + reverso GMF + RECHAZADA
    else 503 / timeout / corte
        D->>DB: reprograma proximo_intento (sigue EN_PROCESO)
        D->>R: GET /ordenes/{ref} y/o POST idempotente
    end
```

## 8. Resiliencia y manejo de errores

| Escenario | Comportamiento | Codigo / estado | Efectos |
|---|---|---|---|
| Datos invalidos / llave invalida | Rechazo sin efectos | 422 `DATOS_INVALIDOS` | Log sin datos sensibles |
| Cuenta no habilitada / limite / fondos | Rechazo sin debito; respuesta guardada para la llave | 422 | Sin movimientos |
| Llave repetida, mismo cuerpo | Respuesta guardada | igual al original | Sin movimientos |
| Llave repetida, cuerpo distinto | Conflicto | 409 `IDEMPOTENCIA_EN_CONFLICTO` | Sin movimientos |
| Llaves concurrentes iguales | Unico en `idempotencia`; la perdedora lee la guardada | igual al original | Un solo debito |
| RIT 503 / timeout / corte | Retry con backoff; GET + POST idempotente; no se reversa | EN_PROCESO | Metricas y log por `transferencia_id` |
| RIT RECHAZADA | Transact con reverso total | RECHAZADA | `REVERSO_*` unicos |
| GET 404 < 60 s | No concluyente; reintentar luego | EN_PROCESO | - |
| Circuito abierto | No se llama a la RIT; la orden espera | EN_PROCESO | Alerta por breaker abierto |
| Crash en medio del despacho | Lease vence y la orden se reclama; el POST con misma `referencia_origen` no duplica | EN_PROCESO | Sin doble envio logico |
| Crash entre debito y registro | Imposible: misma transaccion (DA-03) | - | "Ningun debito sin transferencia" |
| Pasado `rit.limite-reenvio` (48 h) | Se dejan de enviar POST; GET > 60 s despues del ultimo POST | 200: estado de la RIT; 404: RECHAZADA `NO_REGISTRADA_EN_RIT` + reverso; sin respuesta: EN_PROCESO | Sin respuesta: `requiere_revision_manual=true` + alerta |

## 9. Seguridad y observabilidad

- Enmascarado `****` + 4 ultimos digitos (cuenta destino y documento) mediante una unica utilidad usada en DTOs de salida, mensajes de error y logs. Nunca se registran cuerpos completos de request.
- Logs JSON (p. ej. `logstash-logback-encoder`) con MDC `transferenciaId` y `referenciaOrigen`.
- `X-Api-Key` y claves/certificados mTLS solo por variables de entorno o propiedades externas; ningun valor real en el repositorio (los tests usan valores sinteticos inyectados).
- Metricas (Micrometer): ordenes pendientes por cuenta, latencia RIT, estado de breaker/bulkhead, reversos.
- Sin autenticacion de canal (fuera de alcance).

## 10. Criterios de aceptacion y plan de pruebas

Fecha de pruebas 2026-11-19 (America/Bogota); montos de 4.1.

| ID | Regla | Dado | Cuando | Entonces | Nivel |
|---|---|---|---|---|---|
| CA-01 | CU-01/GMF | Cuenta 4, no exenta | POST valor 1.000.000 | 202; gmf 4.000; saldo_contable baja 1.004.000 | Unit + integracion |
| CA-02 | GMF exenta | Cuenta 1 | POST valor 100.000 | gmf 0 | Unit |
| CA-03 | CUENTA_NO_HABILITADA | Cuenta 6 BLOQUEADA | POST | 422 | Unit |
| CA-04 | LIMITE_DIARIO | Cuenta 4 con 9.000.000 hoy | POST 1.500.000 | 422 `LIMITE_DIARIO` | Unit |
| CA-05 | Empresarial sin limite | Cuenta 7 | POST 500.000.000 | 202 | Unit |
| CA-06 | FONDOS_INSUFICIENTES | Cuenta 2 (disponible 400.000) | POST 399.000 (con GMF 1.596 > 400.000) | 422 | Unit |
| CA-07 | Disponible | Cuentas 2, 3, 8 | GET saldo | 400.000 / 0 / 81.500.000 | Unit |
| CA-08 | Idempotencia | Mismo key + cuerpo | POST x3 | Un debito; misma respuesta | Integracion |
| CA-09 | Conflicto | Mismo key, valor distinto | POST | 409 | Integracion |
| CA-10 | Concurrencia | 50 POST con key distinta sobre saldo para 10 | Concurrentes | Exactamente 10 aceptados; saldo nunca negativo | Integracion |
| CA-11 | RECHAZADA | RIT devuelve RECHAZADA | Despacho | Reversos de valor y GMF una sola vez; RECHAZADA; saldo original | Integracion |
| CA-12 | Ambiguo | RIT corta tras registrar | Despacho + reintento | Sin duplicar orden ni reversar; termina EXITOSA | Integracion con simulador |
| CA-13 | Reinicio | Orden EN_VUELO con lease vencido | Arranque | Se reclama y completa; un solo debito | Integracion |
| CA-14 | Atomicidad | Fallo simulado tras debito dentro de la TX | - | No quedan movimientos huerfanos | Integracion |
| CA-15 | Enmascarado | Cualquier salida | POST/GET/logs/errores | Solo 4 ultimos digitos | Unit + integracion |
| CA-16 | Contrato RIT | Pacto vigente | Consumer (Parte 1) y provider (Parte 2) | Ambos pasan | Contract |
| CA-17 | Aislamiento | Cuenta pagadora con carga alta | Mientras otras cuentas hacen POST | p95 de otras cuentas < 800 ms con RIT simulada real | Carga |
| CA-18 | Simulador | Parte 2 | Pruebas propias | Idempotencia 72 h, 404 < 60 s, X-Api-Key, 503, corte | Unit/integracion |
| CA-19 | DA-06 404 concluyente | Orden sin respuesta pasado `limite-reenvio`; GET 404 > 60 s tras ultimo POST | Reconciliacion | RECHAZADA `NO_REGISTRADA_EN_RIT`; reverso una vez; no se envian mas POST | Integracion (reloj fijo) |
| CA-20 | DA-06 revision manual | Igual, pero GET sin respuesta | Reconciliacion | Sigue EN_PROCESO; `REVISION_MANUAL`; sin reverso | Integracion (reloj fijo) |

- Rendimiento: tarea `./gradlew cargaTest` (propuesta) sobre `POST /v1/transferencias` (endpoint mas exigido: 18.000 en 20 min = 15 rps de promedio desde una sola cuenta). Resultado y comando se registran en INCIDENTE.md/RIESGOS.md. Volumen y duracion de la version ligera por definir; umbral p95 = 800 ms (del enunciado).
- Comando unico documentado en README.md (propuesta): `./gradlew test` en cada proyecto y un script raiz que ejecute ambos.

## 11. Compatibilidad y plan de release

- Servicio nuevo: sin consumidores previos que romper. Contratos `/v1` fijos segun enunciado.
- Despliegue local con `./gradlew bootRun`; Parte 2 se levanta primero (puerto configurable). No hay despliegue en nube.
- Rollback: solo codigo; el archivo H2 se conserva (los movimientos son inmutables; los reversos son nuevos movimientos).
- Reinicio: el archivo H2 y el scheduler garantizan recuperacion (CA-13).

## 12. Inventario de cambios (todo se crea)

| Accion | Ruta propuesta | Cambio |
|---|---|---|
| Crear | `README.md` | Instalar, ejecutar, probar, comando unico |
| Crear | `DECISIONES.md` | Supuestos y decisiones D-xx con alternativas; horas de inicio/Parte 1/fin |
| Crear | `INCIDENTE.md` | Hipotesis descartadas, causa raiz, donde queda prevenido |
| Crear | `RIESGOS.md` | Riesgo, probabilidad, impacto, mitigacion |
| Crear | `GUIA-EXTENSION.md` | Como agregar `GET /v1/cuentas/{numero}/transferencias` paginado |
| Crear | `contratos/` | Pacto consumer/provider de la RIT |
| Crear | `parte-1-transferencias/` | Proyecto Gradle del scaffold con `build.gradle`, `src/main`, `src/test` |
| Crear | `parte-2-rit-simulada/` | Proyecto Gradle del simulador RIT y provider verification |
| Crear | `.gitignore` | Excluir `build/`, `data/` (archivo H2) y secretos |

## 13. Supuestos y preguntas abiertas

### Supuestos

- GMF HALF_UP a pesos; limite diario solo sobre el valor; dia calendario America/Bogota.
- Formatos de `cuenta_destino` (8-20 digitos) y `documento_beneficiario` (5-15 digitos) y valores numericos de resilience4j son parametros iniciales, no SLAs.
- Retencion de idempotencia 3 min por decision del usuario (el enunciado sugiere reintentos en segundos).
- Las horas de inicio/fin las registra el candidato en DECISIONES.md.

### Preguntas abiertas

Ninguna. Todas las preguntas del grill-me estan resueltas.

### Preguntas resueltas

| ID | Pregunta | Resolucion |
|---|---|---|
| Q-01 | Cierre de una transferencia con resultado incierto | DA-06: reenvio idempotente hasta `rit.limite-reenvio` (48 h) y luego GET concluyente; 404 = reverso seguro; sin respuesta = revision manual |
| Q-02 | Herramienta de prueba de contrato | DA-10: Pact JVM |
| Q-03 | Versiones y R2DBC-H2 | Confirmado: verificar versiones al generar; si R2DBC-H2 en modo archivo/Oracle falla, usar JDBC + `boundedElastic` y registrarlo en DECISIONES.md |
| Q-04 | Cuenta origen inexistente | Confirmado: 422 `CUENTA_NO_HABILITADA` (no revela si la cuenta existe) |
| Q-05 | Alcance de mTLS | DA-11: configurable, apagado por defecto, sin certificados en el repo |

## 14. Referencias y revisiones

- `enunciado-candidato.md` (secciones 2-11).
- Scaffold: https://bancolombia.github.io/scaffold-clean-architecture/docs/intro (no verificado en detalle; tareas del plugin por confirmar).
- Sin work item (no aplica por solicitud del usuario).

| Version | Fecha | Cambio |
|---|---|---|
| 0.1 | 2026-12-10 | Creacion tras grill-me (DA-01 a DA-10) |
| 0.2 | 2026-12-10 | Q-01 a Q-05 resueltas: DA-05/DA-06 (cierre seguro de incertidumbre, sin reverso por tiempo), DA-10 (Pact), DA-11 (X-Api-Key + mTLS configurable); CA-19/CA-20 nuevos |
