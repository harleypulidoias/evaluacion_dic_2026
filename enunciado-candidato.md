# Prueba técnica — Desarrollador de Software (back-end) — DS-BE-20261119-ymng

## 1. Antes de empezar

- Tienes 120 minutos desde que abres este documento. Registra en DECISIONES.md la hora de inicio, la hora en que terminaste la Parte 1 y la hora de fin.
- Lee todo el enunciado antes de empezar. Las tres partes son obligatorias.
- Tiempo sugerido: Parte 1 30 min · Parte 2 25 min · Parte 3 20 min · DECISIONES.md 12 min.
- Si el tiempo no alcanza, trabaja en este orden: Parte 1, Parte 2, Parte 3. Entrega lo que tengas y explica en DECISIONES.md qué faltó y cómo lo resolverías.
- No se espera: interfaz gráfica; despliegue en la nube; integración con proveedores reales de autenticación; más endpoints, pantallas o entidades de los indicados.
- Si algo es ambiguo, no preguntes: decide, documenta el supuesto en DECISIONES.md y sigue.
- Se valora la solución más adecuada para el contexto descrito: rendimiento, seguridad, mantenibilidad y buenas prácticas. Que funcione no basta.

## 2. Contexto de negocio

Banco Andino de Fomento (entidad ficticia) ofrece transferencias inmediatas a cuentas de otros bancos desde la app y la banca empresarial. Las órdenes salen por la Red Interbancaria de Transferencias (RIT), que opera un tercero. El servicio actual se construyó hace años y, en el último pago de nómina, dejó a miles de clientes sin poder transferir durante horas; el extracto de ese día está en la sección 4.1.

La mayoría de los clientes son personas naturales que hacen pocas transferencias al mes. Además, 340 empresas pagan su nómina desde una cuenta pagadora: el último día hábil del mes, entre las 8:00 y las 8:20, una sola cuenta empresarial puede originar hasta 18.000 transferencias, mientras las demás empresas y las personas siguen transfiriendo.

El área de Cumplimiento recuerda que el banco responde ante el cliente por cada peso debitado y ante la Superintendencia Financiera por cada dato personal expuesto.

## 3. Objetivo

Construir el nuevo servicio de transferencias a otros bancos: valida y debita la cuenta de origen, envía la orden a la RIT y mantiene el estado de cada transferencia, sin perder ni duplicar dinero y sin que el pico de nómina de una empresa afecte a los demás clientes.

## 4. Datos iniciales y glosario

Estos son los únicos insumos de la prueba. No necesitas buscar información externa.

### 4.1 Datos de ejemplo

Valores en pesos colombianos, sin decimales. Fecha actual para tus pruebas: 2026-11-19 (hora de Colombia). Puedes cargar estas tablas como datos semilla.

Cuentas (8 filas)

| id  | numero      | tipo_titular | saldo_contable | valor_en_canje | valor_congelado | exenta_gmf | estado    |
| --- | ----------- | ------------ | -------------- | -------------- | --------------- | ---------- | --------- |
| 1   | 0457-118230 | NATURAL      | 2.450.000      | 0              | 0               | sí         | ACTIVA    |
| 2   | 0457-220914 | NATURAL      | 1.000.000      | 600.000        | 0               | no         | ACTIVA    |
| 3   | 0457-301122 | NATURAL      | 850.000        | 0              | 850.000         | no         | ACTIVA    |
| 4   | 0457-412067 | NATURAL      | 12.300.000     | 0              | 0               | no         | ACTIVA    |
| 5   | 0457-509981 | NATURAL      | 400.000        | 0              | 0               | no         | ACTIVA    |
| 6   | 0457-600045 | NATURAL      | 3.000.000      | 0              | 0               | no         | BLOQUEADA |
| 7   | 0457-900001 | EMPRESARIAL  | 4.800.000.000  | 0              | 0               | no         | ACTIVA    |
| 8   | 0457-900377 | EMPRESARIAL  | 96.500.000     | 15.000.000     | 0               | no         | ACTIVA    |

Movimientos recientes (12 filas; el valor es positivo y el tipo indica el sentido)

| id  | cuenta | fecha_hora       | tipo                  | valor     | referencia  |
| --- | ------ | ---------------- | --------------------- | --------- | ----------- |
| 1   | 4      | 2026-11-19 07:40 | DEBITO_TRANSFERENCIA  | 6.000.000 | TRF-001204  |
| 2   | 4      | 2026-11-19 07:40 | DEBITO_GMF            | 24.000    | TRF-001204  |
| 3   | 4      | 2026-11-19 08:05 | DEBITO_TRANSFERENCIA  | 3.000.000 | TRF-001211  |
| 4   | 4      | 2026-11-19 08:05 | DEBITO_GMF            | 12.000    | TRF-001211  |
| 5   | 4      | 2026-11-18 16:22 | DEBITO_TRANSFERENCIA  | 2.000.000 | TRF-001150  |
| 6   | 4      | 2026-11-18 16:22 | DEBITO_GMF            | 8.000     | TRF-001150  |
| 7   | 4      | 2026-11-18 16:40 | REVERSO_TRANSFERENCIA | 2.000.000 | TRF-001150  |
| 8   | 4      | 2026-11-18 16:40 | REVERSO_GMF           | 8.000     | TRF-001150  |
| 9   | 1      | 2026-11-19 07:55 | DEBITO_TRANSFERENCIA  | 150.000   | TRF-001207  |
| 10  | 2      | 2026-11-18 11:03 | CONSIGNACION_CHEQUE   | 600.000   | CHQ-55120   |
| 11  | 7      | 2026-10-30 08:00 | DEBITO_TRANSFERENCIA  | 2.350.000 | TRF-0009100 |
| 12  | 7      | 2026-10-30 08:00 | DEBITO_GMF            | 9.400     | TRF-0009100 |

Extracto del incidente del 2026-10-30 (servicio anterior, 40 líneas)

```text
2026-10-30T07:58:02.114 INFO  transferencias-legacy pool=jdbc activas=6/50 en_espera=0
2026-10-30T08:00:00.507 INFO  banca-empresarial lote_nomina recibido cuenta=0457-900001 ordenes=18000
2026-10-30T08:00:00.912 INFO  transferencias-legacy trf=TRF-0009100 tx_inicio cuenta=0457-900001
2026-10-30T08:00:00.915 DEBUG transferencias-legacy trf=TRF-0009100 SELECT ... FROM cuenta WHERE numero='0457-900001' FOR UPDATE espera_lock_ms=1
2026-10-30T08:00:00.921 DEBUG transferencias-legacy trf=TRF-0009100 rit POST /rit/v2/ordenes enviado documento=1094887123 cuenta_destino=230088715542
2026-10-30T08:00:01.804 DEBUG transferencias-legacy trf=TRF-0009100 rit respuesta=ACEPTADA dur_ms=883
2026-10-30T08:00:01.811 INFO  transferencias-legacy trf=TRF-0009100 commit tiempo_tx_ms=899
2026-10-30T08:00:01.812 INFO  transferencias-legacy trf=TRF-0009101 tx_inicio cuenta=0457-900001
2026-10-30T08:00:02.790 INFO  transferencias-legacy trf=TRF-0009101 commit tiempo_tx_ms=978
2026-10-30T08:01:00.002 INFO  transferencias-legacy pool=jdbc activas=50/50 en_espera=87
2026-10-30T08:01:00.004 INFO  metricas rit_latencia_p50_ms=870 rit_latencia_p99_ms=8650 rit_errores_503_pct=0.9
2026-10-30T08:01:00.006 INFO  metricas db_cpu_pct=21 db_sesiones_bloqueadas=49 db_consulta_mas_lenta_ms=4
2026-10-30T08:01:14.330 WARN  transferencias-legacy trf=TRF-0009163 espera_lock_ms=52018 cuenta=0457-900001
2026-10-30T08:01:31.104 ERROR transferencias-legacy trf=TRF-0009171 ORA-30006: resource busy; acquire with WAIT timeout expired cuenta=0457-900001
2026-10-30T08:02:05.551 ERROR transferencias-legacy trf=TRF-0012044 cuenta=0457-412067 no se obtuvo conexion del pool en 30000 ms
2026-10-30T08:02:09.118 ERROR app-movil canal timeout 5000 ms POST /transferencias reintento=1
2026-10-30T08:02:14.120 ERROR app-movil canal timeout 5000 ms POST /transferencias reintento=2
2026-10-30T08:03:22.402 DEBUG transferencias-legacy trf=TRF-0009188 rit POST enviado dentro de tx_abierta=true
2026-10-30T08:03:31.077 DEBUG transferencias-legacy trf=TRF-0009188 rit respuesta=ACEPTADA dur_ms=8675
2026-10-30T08:03:31.082 INFO  transferencias-legacy trf=TRF-0009188 commit tiempo_tx_ms=8690
2026-10-30T08:05:00.001 INFO  transferencias-legacy pool=jdbc activas=50/50 en_espera=412
2026-10-30T08:05:00.003 INFO  metricas jvm_heap_pct=48 jvm_gc_pausa_max_ms=35 cpu_pod_pct=17
2026-10-30T08:05:00.005 INFO  metricas transferencias_completadas_ultimo_min=61 (todas cuenta=0457-900001)
2026-10-30T08:09:47.660 ERROR transferencias-legacy trf=TRF-0012301 cuenta=0457-220914 no se obtuvo conexion del pool en 30000 ms
2026-10-30T08:12:00.000 INFO  operaciones cambio: pool jdbc 50 -> 150 y 2 -> 6 replicas
2026-10-30T08:14:00.002 INFO  transferencias-legacy pool=jdbc activas=150/150 en_espera=1388
2026-10-30T08:14:00.004 INFO  metricas db_cpu_pct=24 db_sesiones_bloqueadas=149 db_consulta_mas_lenta_ms=5
2026-10-30T08:14:00.006 INFO  metricas transferencias_completadas_ultimo_min=58 (todas cuenta=0457-900001)
2026-10-30T08:20:41.915 WARN  transferencias-legacy trf=TRF-0009602 espera_lock_ms=118440 cuenta=0457-900001
2026-10-30T08:25:00.000 INFO  operaciones cambio: timeout rit 10000 -> 30000 ms
2026-10-30T08:31:00.004 INFO  metricas transferencias_completadas_ultimo_min=55 rit_latencia_p99_ms=8810
2026-10-30T08:44:10.229 ERROR transferencias-legacy trf=TRF-0013877 cuenta=0457-900377 no se obtuvo conexion del pool en 30000 ms
2026-10-30T09:02:00.000 INFO  operaciones cambio: lote_nomina cuenta=0457-900001 suspendido
2026-10-30T09:02:31.550 INFO  transferencias-legacy pool=jdbc activas=19/150 en_espera=0
2026-10-30T09:03:00.004 INFO  metricas transferencias_completadas_ultimo_min=1220 db_sesiones_bloqueadas=0
2026-10-30T09:20:00.000 INFO  operaciones cambio: lote_nomina cuenta=0457-900001 reanudado
2026-10-30T09:21:00.003 INFO  transferencias-legacy pool=jdbc activas=150/150 en_espera=903
2026-10-30T09:21:00.006 INFO  metricas transferencias_completadas_ultimo_min=60 (todas cuenta=0457-900001)
2026-10-30T13:18:40.300 INFO  banca-empresarial lote_nomina cuenta=0457-900001 completado ordenes=18000 duracion=05:18:40
2026-10-30T13:18:40.302 INFO  soporte 6.214 quejas de clientes por transferencias no realizadas entre 08:00 y 13:18
```

### 4.2 Contrato de API o sistema bajo prueba

Servicio a construir (lo consume la app y la banca empresarial)

- POST /v1/transferencias. Encabezado Idempotency-Key (UUID, obligatorio). Cuerpo: cuenta_origen, banco_destino (código de 4 dígitos), tipo_cuenta_destino (AHORROS o CORRIENTE), cuenta_destino, documento_beneficiario, valor. Respuestas: 202 con id, estado, valor, gmf y cuenta_destino enmascarada; 422 con codigo FONDOS_INSUFICIENTES, LIMITE_DIARIO, CUENTA_NO_HABILITADA o DATOS_INVALIDOS; 409 con codigo IDEMPOTENCIA_EN_CONFLICTO.
- GET /v1/transferencias/{id}. Devuelve la transferencia con estado EN_PROCESO, EXITOSA o RECHAZADA.
- GET /v1/cuentas/{numero}/saldo. Devuelve saldo_contable y saldo_disponible.

Red Interbancaria de Transferencias (RIT), sistema externo; simúlala tú

- POST /rit/v2/ordenes. Cuerpo: referencia_origen (máximo 20 caracteres, única por banco), banco_destino, tipo_cuenta, cuenta_destino, documento_beneficiario, valor. Responde 200 con referencia_rit, estado (ACEPTADA o RECHAZADA) y motivo.
- Latencia observada: p50 0,9 s, p99 8,8 s. Cerca del 1 % de las llamadas responde 503. A veces la conexión se corta después de que la RIT ya registró la orden.
- Si recibe una referencia_origen que ya registró en las últimas 72 horas, no crea otra orden: devuelve el resultado de la original.
- GET /rit/v2/ordenes/{referencia_origen}. Responde 200 con el estado, o 404 si no tiene la orden. Una orden recién recibida puede tardar hasta 60 segundos en aparecer en esta consulta.
- Autenticación: certificado de cliente (mTLS) y encabezado X-Api-Key.

### 4.3 Glosario del dominio

- Saldo contable: suma de todos los movimientos de la cuenta.
- Valor en canje: cheques consignados que aún no ha pagado el banco librador; están en el saldo contable pero no se pueden usar.
- Valor congelado: valor retenido por orden judicial (embargo) o por el banco; no se puede usar.
- Saldo disponible: saldo contable menos valor en canje menos valor congelado. Es lo único que el cliente puede mover.
- GMF (gravamen a los movimientos financieros, el 4 por mil): impuesto del 0,4 % sobre el valor de cada débito. Se cobra en el mismo momento como un movimiento aparte (DEBITO_GMF) y lo paga el titular de la cuenta de origen, salvo que la cuenta esté marcada como exenta. En esta prueba no se controla el tope mensual de la exención.
- Límite diario: valor máximo que una cuenta de persona natural puede transferir a otros bancos en un día: 10.000.000. Las cuentas empresariales no tienen límite en esta prueba.
- Reverso: devolución a la cuenta de origen de lo debitado por una transferencia que no se completó.
- Cuenta pagadora: cuenta empresarial desde la que una empresa paga su nómina.
- referencia_origen: identificador que el banco asigna a cada orden enviada a la RIT.


## 5. Lo que debes resolver

### 5.1 Parte 1: Servicio y modelo de datos (30 min)

Construir desde cero el servicio con los 3 endpoints y las 3 entidades descritos, con sus reglas de negocio y pruebas unitarias.

Usa las tablas de 4.1 como semilla de Cuenta y Movimiento; las transferencias existentes se derivan de los movimientos. Al crear una transferencia, el servicio valida los datos, verifica que la cuenta de origen esté ACTIVA, aplica el límite diario, responde FONDOS_INSUFICIENTES cuando la cuenta no cubre el débito y registra los movimientos del débito. La consulta de saldo responde con los valores del glosario. Las pruebas unitarias usan casos tomados de 4.1.

Entregables de esta parte: código del servicio, pruebas unitarias, README.md.

### 5.2 Parte 2: Integración resiliente y seguridad (25 min)

Integrar el servicio con el sistema externo descrito (que puede fallar o responder lento), garantizar idempotencia, proteger los datos sensibles y agregar una prueba de contrato.

Envía cada transferencia a la RIT según su contrato en 4.2 y actualiza su estado a EXITOSA o RECHAZADA; una transferencia rechazada se reversa completa. El servicio debe soportar los reintentos del canal, las fallas y la lentitud de la RIT y el reinicio del propio servicio, sin perder ni duplicar dinero. Protege los datos sensibles descritos en la sección 6 y escribe la prueba de contrato contra la RIT simulada.

Entregables de esta parte: código de la integración, prueba de contrato.

### 5.3 Parte 3: Diagnóstico, riesgos y extensión (20 min)

Analizar el incidente descrito con sus logs y métricas, llegar a la causa raíz y reflejar la prevención en tu solución; registrar los riesgos técnicos, medir el endpoint más exigido y dejar una guía para que un desarrollador junior extienda el servicio.

El extracto del incidente está en 4.1. En INCIDENTE.md registra las hipótesis que descartaste y con qué evidencia, la causa raíz y en qué parte de tu solución queda prevenido. En RIESGOS.md registra los riesgos técnicos de tu solución. Mide el endpoint más exigido en el escenario del pago de nómina y deja el resultado y el comando para repetirlo. En GUIA-EXTENSION.md explica a un desarrollador que recién llega al equipo cómo agregar GET /v1/cuentas/{numero}/transferencias (paginado) sin romper lo que construiste.

Entregables de esta parte: INCIDENTE.md, RIESGOS.md, GUIA-EXTENSION.md.


## 6. Requisitos no funcionales y restricciones

- POST /v1/transferencias responde en menos de 800 ms en el percentil 95, medido con la RIT simulada con su latencia real.
- El canal corta la llamada a los 5 segundos y la reintenta hasta 2 veces con la misma Idempotency-Key.
- Pico de nómina: 18.000 transferencias en 20 minutos desde una misma cuenta pagadora, mientras las demás cuentas siguen operando con normalidad.
- Ninguna solicitud genera dos débitos, y ningún débito queda sin su transferencia registrada.
- El número de cuenta destino y el documento del beneficiario solo se muestran con sus 4 últimos dígitos en logs, errores y respuestas. Ningún secreto va en el repositorio.
- Persistencia relacional. El banco usa Oracle; para la prueba puedes usar cualquier motor relacional y justificar la elección.
- Logs estructurados con el id de la transferencia.

## 7. Verificación y calidad

Tu entrega debe incluir pruebas automatizadas que se ejecuten con un solo comando documentado en el README, y al menos una verificación no funcional: una prueba de carga ligera o un presupuesto de rendimiento medido sobre el endpoint más exigido. Indica en DECISIONES.md qué probaste, qué no y por qué.

## 8. Registro de decisiones

DECISIONES.md es obligatorio y se evalúa tanto como la solución. Registra cada decisión que tomes, no solo las grandes: tecnología, arquitectura, patrones, diseño, datos, seguridad, rendimiento, pruebas y lo que decidiste no hacer. Para cada una explica qué alternativas consideraste y por qué elegiste la tuya en este contexto. En la sustentación tendrás que defender cada decisión registrada.

```markdown
# Registro de decisiones — DS-BE-20261119-ymng
Inicio: <hora> · Fin de la Parte 1: <hora> · Fin: <hora>

## Supuestos
| # | Supuesto | Por qué lo asumí | Qué cambiaría si es falso |
|---|---|---|---|

## Decisiones
### D-01 <Título corto>
- **Tema:** stack | arquitectura | patrón | diseño | datos | seguridad | rendimiento | pruebas | operación | proceso | otro
- **Contexto:** qué problema o restricción obliga a decidir.
- **Alternativas consideradas:** al menos dos, con pros y contras en este contexto.
- **Decisión:** qué elegí.
- **Por qué:** la razón determinante, con datos del enunciado si aplica.
- **Consecuencias y trade-offs:** qué gano, qué sacrifico, qué deuda acepto.
- **Dónde se ve:** archivo, componente, commit o artefacto.

(Una entrada por cada decisión: no solo las grandes. Incluye lo que decidiste no hacer.)

## Lo que dejé fuera y por qué

## Si tuviera más tiempo
```

## 9. Uso de IA

Puedes usar asistentes de IA durante la prueba. No necesitas entregar tus conversaciones con la IA.
Ten presente que la evaluación no termina con la entrega. En una sustentación de 30 minutos, sin asistencia de IA, tendrás que:
- explicar tu solución de memoria y recorrerla sin ayuda;
- defender cada decisión de DECISIONES.md y las alternativas que descartaste;
- adaptar tu solución en vivo a un cambio que se te planteará;
- responder por cualquier parte de lo que entregaste.

Lo que no puedas explicar o defender en la sustentación no cuenta como evidencia, aunque esté en la entrega. Usa la IA como apoyo, pero toma tú cada decisión y asegúrate de entender todo lo que entregas.

## 10. Criterio de completitud

Tu prueba está completa cuando se cumple todo lo siguiente:
- Parte 1: Los 3 endpoints responden según las reglas de negocio y sus pruebas unitarias pasan con un solo comando.
- Parte 2: La integración maneja fallas y reintentos sin duplicar operaciones, los datos sensibles están protegidos y la prueba de contrato pasa.
- Parte 3: INCIDENTE.md tiene causa raíz con evidencia, RIESGOS.md tiene probabilidad, impacto y mitigación, y GUIA-EXTENSION.md permite agregar un endpoint sin ayuda.
- DECISIONES.md registra cada decisión con sus alternativas y las tres horas.

Una parte incompleta se evalúa por lo que muestra; lo que no alcanzaste a hacer se explorará en la sustentación.

## 11. Entrega

Entrega un repositorio Git con commits pequeños y descriptivos (la historia de commits se revisa) y un README con los comandos para instalar, ejecutar y probar.

Archivos obligatorios:
- `README.md`
- `DECISIONES.md`
- `INCIDENTE.md`
- `RIESGOS.md`
- `GUIA-EXTENSION.md`
