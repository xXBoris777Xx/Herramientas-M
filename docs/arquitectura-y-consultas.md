# Documentación del proyecto NEKO

## Descripción del sistema

Aplicación web de finanzas personales inspirada en las funciones visibles de NEKO: cada usuario administra cuentas y registra ingresos y gastos por categoría; también agenda pagos con fecha de vencimiento y consulta saldos y actividad por período. El sistema requiere inicio de sesión y limita los datos financieros al usuario autenticado. No se conecta a bancos.

NEKO es la referencia temática del ejercicio; esta documentación describe la aplicación académica Herramientas-M2 y no afirma conocer la implementación interna de NEKO.

## Requerimientos

### Funcionales

1. Registrar usuarios e iniciar sesión con correo y contraseña; emitir JWT para las solicitudes autenticadas.
2. Asignar permisos mediante RBAC: usuarios, roles, permisos y sus relaciones.
3. Crear cuentas de efectivo, bancos, ahorros, tarjetas de crédito o préstamos, indicando moneda y saldo inicial.
4. Registrar ingresos y gastos por cuenta, categoría, descripción y fecha.
5. Agendar pagos; al marcarlos pagados, crear el gasto y cambiar el estado atómicamente, sin duplicar el movimiento si se repite la acción.
6. Consultar movimientos con filtros, resúmenes por categoría y los gastos agrupados por categoría.
7. Asegurar que un usuario consulte o modifique únicamente sus cuentas y datos financieros.

### No funcionales

- Backend en Kotlin y Spring Boot; base de datos PostgreSQL.
- Persistencia con Spring Data JPA y esquema versionado mediante Flyway.
- Contraseñas almacenadas con BCrypt; JWT firmado con una clave configurada fuera del código.
- Validación de solicitudes, límites de paginación y consultas parametrizadas.
- Operaciones críticas ejecutadas dentro de transacciones de base de datos.

## Estructura de la base de datos

Flyway aplica las migraciones `V1`, `V2` y `V3` en `src/main/resources/db/migration`.

| Tabla | Propósito y relaciones |
|---|---|
| `users` | Usuario, correo único y hash de contraseña. |
| `roles` | Roles RBAC, por ejemplo `USER` y `ADMIN`. |
| `permissions` | Permisos RBAC, por ejemplo `PROFILE:READ` y `USER:MANAGE`. |
| `user_roles` | Tabla puente entre usuarios y roles; PK compuesta (`user_id`, `role_id`). |
| `role_permissions` | Tabla puente entre roles y permisos; PK compuesta (`role_id`, `permission_id`). |
| `financial_accounts` | Cuenta del usuario, tipo, moneda y saldo inicial. |
| `financial_transactions` | Ingreso o gasto de una cuenta, con importe, categoría, descripción y fecha. |
| `scheduled_payments` | Pago de una cuenta con importe, vencimiento y estado. |

Relaciones principales: `users 1:N financial_accounts`; `users N:M roles` mediante `user_roles`; `roles N:M permissions` mediante `role_permissions`; `financial_accounts 1:N financial_transactions`; `financial_accounts 1:N scheduled_payments`.

## Arquitectura elegida

Se utiliza una arquitectura por capas y paquetes de dominio:

- **Presentación:** controladores REST (`auth`, `finance`, `user`) reciben solicitudes y devuelven DTOs.
- **Aplicación:** servicios validan reglas de negocio y delimitan transacciones con `@Transactional`.
- **Persistencia:** repositorios Spring Data JPA encapsulan consultas derivadas, JPQL, SQL nativo y `Specification`.
- **Modelo:** entidades JPA representan las tablas; Flyway administra el esquema y Hibernate lo valida con `ddl-auto: validate`.
- **Seguridad:** Spring Security autentica las credenciales; JWT stateless protege la API y las autoridades vienen del RBAC.
- **Cliente:** interfaz web estática en `src/main/resources/static`, que consume los endpoints REST.

Flujo: navegador → controlador REST → servicio → repositorio JPA → PostgreSQL. Las respuestas usan DTOs/proyecciones en vez de serializar entidades JPA.

## Estrategias de consulta Spring Data JPA

### Consulta derivada

En `FinancialTransactionRepository`:

```kotlin
findTop20ByAccount_Owner_EmailIgnoreCaseAndDescriptionContainingIgnoreCaseOrderByDateDescIdDesc(
    email: String,
    description: String
)
```

Spring Data deriva el `WHERE` por usuario y texto de descripción y ordena por fecha e identificador descendentes. El prefijo `Top20` limita resultados. Se expone mediante `GET /api/transactions/search-by-description?text=internet`. Es adecuada para una búsqueda sencilla y fija, sin filtros arbitrarios.

### JPQL con agregación y proyección

`summarizeByCategoryAndType` agrupa transacciones por categoría y tipo, suma importes y cuenta movimientos. Usa entidades/propiedades JPA y devuelve `TransactionSummaryProjection`, no entidades completas. Se expone en `GET /api/transactions/summary?from=2026-12-01&to=2026-12-31`.

### SQL nativo con proyección

`findExpenseTotalsByCategoryNative` une las tablas físicas, filtra los gastos del usuario y período, y agrega por categoría. Devuelve `CategorySpendingProjection`. Se expone en `GET /api/transactions/category-spending?from=2026-12-01&to=2026-12-31`. Usa `ILIKE`, operador de PostgreSQL para comparar texto sin distinguir mayúsculas; por eso esta consulta depende del dialecto PostgreSQL y habría que adaptar esa condición al cambiar de motor. También depende de los nombres físicos de tabla y columna.

### Specification para filtros opcionales

`TransactionSpecifications.search` compone predicados solo para filtros presentes: tipo, categoría parcial, rango de fechas, rango de importe y cuenta. Siempre incluye el correo del usuario autenticado. La API `GET /api/transactions/search` añade paginación (`page`, `size`, máximo 100) y orden estable. Se elige `Specification` porque el conjunto de filtros es opcional y variable; evita crear un método derivado por cada combinación.

Ejemplo:

```text
GET /api/transactions/search?type=EXPENSE&category=comida&from=2026-12-01&to=2026-12-31&minAmount=5&maxAmount=100&page=0&size=20
```

### N+1 y estrategia de carga

Al cargar una lista de movimientos o pagos, acceder después a la cuenta `LAZY` de cada elemento podría ejecutar una consulta adicional por fila (N+1). Los métodos de lectura de movimientos y pagos llevan `@EntityGraph(attributePaths = ["account"])`, para cargar la relación de cuenta con la consulta del listado. Para saldos, `summarizeBalanceChangesByAccount` agrega ingresos y gastos por todos los IDs de cuenta en una única consulta; el servicio indexa esa proyección y calcula el saldo en memoria, en lugar de lanzar una suma SQL por cada cuenta. `spring.jpa.open-in-view` permanece desactivado; la conversión a DTO ocurre dentro de la transacción del servicio.

Para observar y discutir las consultas SQL en desarrollo puede habilitarse temporalmente `spring.jpa.show-sql=true` o el nivel `org.hibernate.SQL=DEBUG`; no se recomienda dejar parámetros SQL sensibles registrados en producción.

## Endpoints de consultas

| Método | Endpoint | Estrategia |
|---|---|---|
| GET | `/api/transactions/search-by-description?text=...` | Consulta derivada, máximo 20. |
| GET | `/api/transactions/summary?from=...&to=...` | JPQL, `GROUP BY`, suma, conteo y proyección. |
| GET | `/api/transactions/category-spending?from=...&to=...` | SQL nativo, `GROUP BY` y proyección de gastos. |
| GET | `/api/transactions/search?...` | `Specification`, filtros opcionales y paginación. |
| GET | `/api/transactions?from=...&to=...` | Consulta derivada por propietario y rango de fechas. |

Todos requieren el JWT de la sesión. El propietario no se recibe como parámetro del cliente: se obtiene de la identidad autenticada.

## Verificación

Las pruebas de integración usan una base H2 temporal en modo PostgreSQL y validan las migraciones, autenticación, permisos, aislamiento de datos, movimientos y pagos. También cubren las cuatro rutas de consulta, sus proyecciones y filtros. Para la entrega final conviene ejecutar las migraciones además contra PostgreSQL local, el motor objetivo del proyecto.
