# Transferencias a otros bancos — DS-BE-20261119-ymng

Repositorio con dos proyectos Gradle independientes (arquitectura limpia, scaffold Bancolombia 5.5.1):

| Carpeta | Qué es | Puerto |
|---|---|---|
| `parte-1-transferencias/` | Servicio de transferencias (Spring Boot 4 + WebFlux + R2DBC/H2) | 8080 |
| `parte-2-rit-simulada/` | RIT simulada (latencia lognormal p50 0,9 s / p99 8,8 s, 1 % 503, cortes) | 8081 |
| `contratos/` | Pacto consumidor–proveedor generado por Pact JVM | — |
| `carga/` | Prueba de carga ligera del escenario de nómina | — |

## Requisitos
- JDK 21 (`JAVA_HOME` apuntando a él). No requiere Gradle instalado (usa wrapper).
- Variable `RIT_API_KEY` (cualquier valor; la misma para ambos servicios). No hay secretos en el repo.

## Ejecutar
```powershell
$env:RIT_API_KEY="clave-local"
cd parte-2-rit-simulada;    .\gradlew.bat bootRun   # terminal 1
cd parte-1-transferencias;  .\gradlew.bat bootRun   # terminal 2
```
mTLS: desactivado por defecto; se activa con el perfil `mtls` y las variables de keystore/truststore (ver DECISIONES D-11).

## Probar (un solo comando)
```powershell
<.\test-all.ps1   # ejecuta: pruebas de parte 1 (genera el pacto) y luego parte 2 (verifica el pacto)>
```

## Endpoints
```bash
curl -X POST localhost:8080/v1/transferencias \
  -H "Idempotency-Key: 3f1c2a4e-1b2c-4d5e-8f90-123456789abc" -H "Content-Type: application/json" \
  -d '{"cuenta_origen":"0457-509981","banco_destino":"0051","tipo_cuenta_destino":"AHORROS","cuenta_destino":"12345678901","documento_beneficiario":"1234567","valor":100000}'
curl localhost:8080/v1/transferencias/{id}
curl localhost:8080/v1/cuentas/0457-509981/saldo
```

## Prueba de carga
```powershell
java carga/CargaNomina.java   # con ambos servicios arriba
```
Resultado medido: ver DECISIONES.md (sección Pruebas) — <p50/p95/p99 pendientes>.