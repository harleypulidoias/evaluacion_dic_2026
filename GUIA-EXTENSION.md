# Cómo agregar GET /v1/cuentas/{numero}/transferencias (paginado)

1. **Dominio (`domain/model`)**: crea `Pagina<T>` (items, pagina, tamano, total) y agrega a `TransferenciaRepository`:
   `Mono<Pagina<Transferencia>> buscarPorCuenta(String numero, int pagina, int tamano)`. Sin dependencias de Spring.
2. **Caso de uso (`domain/usecase`)**: `ListarTransferenciasCuentaUseCase` (el nombre debe terminar en `UseCase` para que `UseCasesConfig` lo registre). Valida `tamano` (1..100) y `pagina >= 0`; lanza `BusinessException(DATOS_INVALIDOS)`; cuenta inexistente → `CUENTA_NO_ENCONTRADA`.
3. **Adaptador (`r2dbc-h2`)**: implementa la consulta con `ORDER BY fecha_creacion DESC, id DESC OFFSET :o ROWS FETCH NEXT :n ROWS ONLY`. Agrega un índice `(cuenta_id, fecha_creacion)` en `schema.sql` con `CREATE INDEX IF NOT EXISTS`. No uses transacciones ni locks: es solo lectura.
4. **Entry point (`reactive-web`)**: agrega la ruta en `RouterRest` y el método en el handler. El DTO de respuesta debe usar `Enmascarador` para cuenta y documento. Los errores salen por el manejador global; no lo dupliques.
5. **Pruebas**: unitaria del caso de uso con mocks, integración con datos de 4.1 (cuenta 0457-412067), caso de paginación vacía y verificación de enmascaramiento.
6. **No romper**: no modifiques los contratos existentes ni el pacto de `contratos/`; ejecuta el comando de pruebas del README antes del PR. Registra la decisión en DECISIONES.md.