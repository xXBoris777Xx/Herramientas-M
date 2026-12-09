# Herramientas-M2 — finanzas personales

Backend en Kotlin y Spring Boot para una app de control de finanzas personales: cuentas, ingresos/gastos y calendario de pagos, con autenticación JWT y permisos RBAC.

La descripción del sistema, requisitos, arquitectura y estrategias de consulta requeridas en el tema están documentadas en [`docs/arquitectura-y-consultas.md`](docs/arquitectura-y-consultas.md).

## Requisitos

- Java 21
- PostgreSQL 15 o superior
- Maven (o `mvnw.cmd`)

## Configuración local

Crea la base de datos `herramientasm2` en PostgreSQL y define las variables de entorno:

```powershell
$env:DB_USERNAME = "postgres"
$env:DB_PASSWORD = "tu-clave-local"
$key = [byte[]]::new(32)
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($key)
$env:JWT_SECRET_BASE64 = [Convert]::ToBase64String($key)
.\mvnw.cmd spring-boot:run
```

La clave JWT debe ser Base64 y representar como mínimo 32 bytes. Genera una distinta para cada entorno; no la guardes en el repositorio. Flyway crea el esquema al iniciar y Hibernate valida que el esquema y las entidades coincidan. Al iniciar, abre `http://localhost:8080` para usar la interfaz web responsive.

La URL de PostgreSQL para desarrollo local está configurada como `jdbc:postgresql://localhost:5432/herramientasm2` en `application.yaml`; no hace falta agregar `DB_URL` en IntelliJ. Para otro servidor, cambia esa URL en el archivo de configuración.

## Interfaz y API

La interfaz incluye registro/login, resumen mensual, cuentas, calendario de pagos, movimientos y formularios para agregar información. Guarda el token de acceso solo en la sesión actual del navegador.

La API disponible incluye:

- `POST /api/auth/register`: crea una cuenta con rol `USER` y devuelve un JWT.
- `POST /api/auth/login`: valida correo y contraseña y devuelve un JWT.
- `GET /api/auth/me`: devuelve la identidad y autoridades del token; requiere `Authorization: Bearer <token>`.
- `GET /api/admin/access-check`: ejemplo de autorización por permiso `USER:MANAGE` (solo un administrador).
- `POST /api/accounts` y `GET /api/accounts`: crea y consulta cuentas personales.
- `POST /api/transactions`: registra un ingreso o gasto en una cuenta.
- `GET /api/transactions?from=2026-11-01&to=2026-11-30`: consulta movimientos por fechas.
- `GET /api/transactions/search`: filtros opcionales con Specification y paginación.
- `GET /api/transactions/search-by-description?text=internet`: búsqueda derivada limitada a 20 resultados.
- `GET /api/transactions/summary?from=2026-11-01&to=2026-11-30`: resumen JPQL por categoría y tipo.
- `GET /api/transactions/category-spending?from=2026-11-01&to=2026-11-30`: informe SQL nativo de gastos por categoría.
- `POST /api/payments`: agenda un pago único.
- `GET /api/payments?from=2026-11-01&to=2026-11-30`: consulta pagos del calendario.
- `POST /api/payments/{id}/pay`: registra el gasto y marca el pago como realizado, dentro de una transacción de base de datos.
- `GET /api/dashboard?from=2026-11-01&to=2026-11-30`: obtiene cuentas con sus saldos, movimientos y pagos del periodo.

Todos los endpoints de finanzas requieren `Authorization: Bearer <token>`. Cada cuenta pertenece al usuario autenticado; no se puede asociar un movimiento o pago a la cuenta de otra persona. Para cuentas de efectivo/banco/ahorro, ingresos aumentan el saldo y gastos lo reducen; en tarjetas y préstamos, los gastos aumentan el saldo adeudado y los abonos lo reducen. Cada saldo conserva la moneda propia de su cuenta; no se suman monedas diferentes.

Ejemplo de registro:

```json
{
  "email": "persona@example.com",
  "password": "una-clave-segura"
}
```

## RBAC (5 tablas)

1. `users`: cuentas y hash BCrypt de contraseña.
2. `roles`: roles como `USER` y `ADMIN`.
3. `permissions`: permisos como `PROFILE:READ` y `USER:MANAGE`.
4. `user_roles`: relación muchos-a-muchos entre usuarios y roles.
5. `role_permissions`: relación muchos-a-muchos entre roles y permisos.

El usuario nuevo recibe únicamente el rol `USER`. Para asignar un administrador a una cuenta existente, hazlo mediante un procedimiento administrativo controlado en PostgreSQL; no se permite que el registro público elija su propio rol. La migración inicial crea los roles/permisos y otorga `USER:MANAGE` al rol `ADMIN`.

## Modelo de datos

Además de las cinco tablas RBAC, la migración `V2` incorpora:

![Diagrama entidad-relación de las tablas RBAC y finanzas](docs/modelo-er.svg)

- `financial_accounts`: cuentas de efectivo, bancos, ahorros, tarjetas de crédito o préstamos, cada una con su moneda y saldo inicial.
- `financial_transactions`: ingresos y gastos asociados a una cuenta.
- `scheduled_payments`: pagos puntuales pendientes, pagados o cancelados.

Relaciones: `users 1—N financial_accounts`; `financial_accounts 1—N financial_transactions`; `financial_accounts 1—N scheduled_payments`. Marcar un pago como pagado crea el gasto correspondiente y cambia su estado atómicamente; repetir la operación devuelve conflicto para evitar duplicar cargos.

```mermaid
erDiagram
    users ||--o{ user_roles : tiene
    roles ||--o{ user_roles : asignado
    roles ||--o{ role_permissions : permite
    permissions ||--o{ role_permissions : concede
    users ||--o{ financial_accounts : posee
    financial_accounts ||--o{ financial_transactions : registra
    financial_accounts ||--o{ scheduled_payments : programa
```

El calendario implementado maneja pagos de una sola fecha. Las repeticiones automáticas, presupuestos y gráficos no están especificados en las capturas y pueden definirse como siguientes funcionalidades.
