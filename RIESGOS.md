# Riesgos técnicos
| # | Riesgo | Prob. | Impacto | Mitigación |
|---|---|---|---|---|
| R-01 | RIT no honra su idempotencia de 72 h → orden duplicada | Baja | Alto | Misma `referencia_origen` siempre; se deja de reenviar a las 48 h; conciliación |
| R-02 | Resultado ambiguo sin resolver (sin respuesta al GET) | Baja | Alto | Estado REVISION_MANUAL + alerta; dinero queda debitado, no duplicado |
| R-03 | Hot row de la cuenta pagadora bajo concurrencia | Media | Medio | UPDATE atómico corto, `LOCK_TIMEOUT`; medido en carga |
| R-04 | Cola de órdenes crece si la RIT degrada | Media | Medio | CircuitBreaker, backoff, bulkhead; el POST no depende de la RIT |
| R-05 | H2 no se comporta igual que Oracle | Media | Medio | `MODE=Oracle`; validar con Oracle/Testcontainers |
| R-06 | Reinicio con órdenes EN_VUELO | Media | Bajo | Lease vencido se reclama; reenvío idempotente |
| R-07 | Retención de idempotencia de 3 min insuficiente para otros canales | Baja | Medio | Propiedad configurable |
| R-08 | Fuga de datos sensibles en logs nuevos | Media | Alto | `Enmascarador` y `toString` enmascarado; revisión en PR |
| R-09 | mTLS desactivado por defecto en un ambiente real | Baja | Alto | Perfil `mtls` obligatorio fuera de local |