# FastOrder API - Sistema de Delivery Backend

API RESTful desarrollada para la gestión de servicios de delivery, control de inventario de comercios, generación de pedidos en tiempo real y asignación de repartidores con seguridad basada en roles y tokens JWT.

## Tecnologías Utilizadas

- **Lenguaje:** Java 21
- **Framework Principal:** Spring Boot 3.2.2
- **Seguridad:** Spring Security con autenticación Stateless mediante JWT (io.jsonwebtoken)
- **Persistencia:** Spring Data JPA / Hibernate 6.4
- **Base de Datos:** MySQL Server 8.0
- **Gestor de Dependencias:** Apache Maven
- **Utilidades:** Lombok

## Requisitos Previos

- Java Development Kit (JDK) 21 instalado y configurado en el PATH.
- MySQL Server 8.0 en ejecución en el puerto 3306.
- Git instalado (opcional, para ejecución de scripts bash).

## Configuración de Base de Datos y Secretos

La aplicación **no incluye credenciales ni secretos por defecto**. Antes de iniciar debes definir estas variables de entorno:

| Variable | Obligatoria | Descripción |
|---|---|---|
| `DB_URL` | No | URL JDBC. Por defecto apunta a `jdbc:mysql://localhost:3306/delivery_in5am`. |
| `DB_USERNAME` | Sí | Usuario de MySQL. |
| `DB_PASSWORD` | Sí | Contraseña de MySQL. |
| `JWT_SECRET` | Sí | Secreto aleatorio de al menos 32 bytes. Sin él la aplicación no arranca. |
| `JWT_EXPIRATION_MS` | No | Duración del token en milisegundos. Por defecto `86400000` (24 horas). |
| `PORT` | No | Puerto HTTP. Por defecto `8080`. |
| `SPRING_PROFILES_ACTIVE` | No | Usa `dev` únicamente para cargar datos de prueba locales. |

Genera un secreto JWT seguro con:

```bash
openssl rand -base64 48
```

### Windows PowerShell

```powershell
$env:DB_USERNAME="tu_usuario"
$env:DB_PASSWORD="tu_password"
$env:JWT_SECRET="<secreto_generado>"
.\mvnw.cmd spring-boot:run
```

### Linux / macOS / Git Bash

```bash
export DB_USERNAME="tu_usuario"
export DB_PASSWORD="tu_password"
export JWT_SECRET="$(openssl rand -base64 48)"
./mvnw spring-boot:run
```

## Datos de Prueba (solo desarrollo)

Por defecto `spring.sql.init.mode=never`, por lo que **no se cargan usuarios, comercios ni productos de ejemplo**. Para cargar el archivo `src/main/resources/data-dev.sql`:

```powershell
$env:SPRING_PROFILES_ACTIVE="dev"
.\mvnw.cmd spring-boot:run
```

Las cuentas semilla de ese archivo son solo para desarrollo local. No las uses en producción, no publiques sus contraseñas y rótalas o elimínalas antes de desplegar. En un entorno real, crea usuarios con el endpoint de registro y provisiona el administrador por un mecanismo seguro.

## Pasos para Ejecutar el Proyecto

### 1. Clonar o descargar el repositorio

Abrir la terminal en la carpeta raíz del proyecto.

### 2. Compilar y ejecutar las pruebas

En Windows (PowerShell / CMD):

```cmd
.\mvnw.cmd clean test
```

En Linux / macOS / Git Bash:

```bash
./mvnw clean test
```

Las pruebas incluyen casos unitarios y pruebas de concurrencia con H2 que verifican que no se venda stock de más y que una cancelación concurrente restaure el inventario una sola vez.

### 3. Iniciar la aplicación

Con las variables de entorno definidas:

```powershell
.\mvnw.cmd spring-boot:run
```

El servidor estará listo cuando en la consola se muestre el mensaje `Started DeliveryApplication`.

## Autenticación y Roles de Usuario

La seguridad de la API requiere un encabezado HTTP de autorización para los endpoints protegidos:

```text
Authorization: Bearer <TOKEN_JWT>
```

Roles disponibles:

1. **Administrador (`ADMIN`)**
   - Registro de comercios y creación de productos.

2. **Repartidor (`REPARTIDOR`)**
   - Visualización de pedidos disponibles y actualización del estado de entrega.

3. **Cliente (`CLIENTE`)**
   - Consulta de comercios, catálogo de productos, creación de pedidos y cancelación.

Los usuarios de ejemplo solo existen si activas el perfil `dev`.

## Endpoints Principales

### Autenticación (/api/v1/auth)

- `POST /api/v1/auth/register` - Registro público de clientes.
- `POST /api/v1/auth/login` - Autenticación y generación de token JWT.

### Comercios y Productos (/api/v1/comercios)

- `GET /api/v1/comercios` - Listar comercios activos (filtro opcional por `categoria`).
- `POST /api/v1/comercios` - Crear nuevo comercio (Solo ADMIN).
- `GET /api/v1/comercios/{id}/productos` - Consultar productos de un comercio.
- `POST /api/v1/comercios/{id}/productos` - Agregar producto a un comercio (Solo ADMIN).

### Pedidos (/api/v1/pedidos)

- `POST /api/v1/pedidos` - Crear pedido con cálculo automático de envío Q20.00 y descuento atómico de stock (Solo CLIENTE).
- `GET /api/v1/pedidos/mis-pedidos` - Historial de pedidos del cliente autenticado (Solo CLIENTE).
- `GET /api/v1/pedidos/disponibles` - Listar pedidos pendientes de entrega (REPARTIDOR / ADMIN).
- `PATCH /api/v1/pedidos/{id}/estado` - Cambiar estado de envío del pedido (REPARTIDOR / ADMIN).
- `PATCH /api/v1/pedidos/{id}/cancelar` - Cancelar pedido en estado PENDIENTE y restaurar stock una sola vez (CLIENTE / ADMIN).

> La cancelación debe realizarse por `/cancelar`. El cambio de estado genérico ya no permite pasar a `CANCELADO`, para evitar cancelar un pedido sin devolver el inventario.

## Pruebas de Integración con Scripts

Los scripts requieren que la aplicación esté corriendo y que las contraseñas se pasen por variables de entorno. No contienen credenciales hardcodeadas.

### test-fastorder.sh

```bash
export ADMIN_PASSWORD="<password_admin>"
export REPARTIDOR_PASSWORD="<password_repartidor>"
export TEST_CLIENT_PASSWORD="<password_cliente_prueba>"
./test-fastorder.sh
```

### test-api3.sh

```bash
export ADMIN_PASS="<password_admin>"
export CLIENTE_PASS="<password_cliente>"
./test-api3.sh
```

## Seguridad e Historial de Git

Los secretos y credenciales fueron retirados del código actual. Sin embargo, si el repositorio estuvo expuesto, los valores antiguos deben considerarse comprometidos:

- Rota la contraseña del usuario de MySQL.
- Genera un nuevo `JWT_SECRET` (esto invalida todos los tokens emitidos).
- Revisa `SECURITY.md` para ver los commits afectados y el procedimiento de purga del historial.
