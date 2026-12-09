# Tiza IA

Plataforma de consultas jurídicas para el ámbito educativo. Proyecto final de Programación Web I.

## Contenido

| Carpeta | Contenido |
|---|---|
| `tiza-ia/` | Aplicación (Java 25, Spring Boot, Thymeleaf), pruebas automáticas y colección de Postman |
| `documentos/` | Caso de negocio Lean, autenticación y protección de la información, control de acceso y matriz de permisos, propuesta de pasarela de pago y manual de usuario |
| `.github/` | Flujo de integración continua que ejecuta las pruebas |

## Manual de usuario

`documentos/Manual_de_usuario_Tiza_IA.html` se abre con doble clic en cualquier navegador y funciona sin conexión. La misma guía está dentro de la aplicación, en «Plan y ajustes» → «Guía de uso».

## Requisitos

- JDK 25.
- Conexión a internet en la primera ejecución (Maven descarga las dependencias).

## Ejecución local

En PowerShell, desde la carpeta `tiza-ia`. La variable `JAVA_HOME` debe apuntar al JDK 25.

Sin Auth0 configurado, se puede entrar con el acceso de pruebas, que no valida la contraseña y es solo para uso local:

```powershell
$env:TIZA_AUTH0_LOGIN_DE_PRUEBAS = "true"
```

Para tener una cuenta administradora, indique su correo antes del primer ingreso:

```powershell
$env:TIZA_ADMIN_CORREOS = "admin@ejemplo.invalid"
```

Arrancar la aplicación:

```powershell
.\mvnw.cmd spring-boot:run
```

Abrir <http://localhost:8080>.

## Pruebas

Usan una IA y un Auth0 simulados, por lo que no requieren claves. Desde la carpeta `tiza-ia`, las pruebas unitarias y de integración:

```powershell
.\mvnw.cmd test
```

Las pruebas de extremo a extremo usan un navegador real mediante Playwright (en el primer uso puede descargarlo):

```powershell
.\mvnw.cmd test "-Dgroups=e2e" "-Dgrupos.excluidos=ninguno"
```

Se omiten las que dependen de herramientas externas: la verificación de estilos con el CLI de Tailwind y las pruebas sobre PostgreSQL (requieren `TIZA_PG_URL`).

## Configuración

Los secretos se entregan únicamente por variables de entorno y no forman parte del código.

| Variable | Uso |
|---|---|
| `TIZA_IA_PROVEEDOR` | `simulado` (por defecto, respuestas de ejemplo) o `gemini` |
| `GEMINI_API_KEY`, `GEMINI_MODELO` | Clave y modelo cuando el proveedor es `gemini` |
| `AUTH0_DOMINIO`, `AUTH0_CLIENT_ID`, `AUTH0_CLIENT_SECRET` | Inicio de sesión con Auth0; al definirlas se desactiva el acceso de pruebas |
| `TIZA_CLAVE_CIFRADO` | Clave de al menos 32 caracteres para cifrar las conversaciones; sin ella se guardan sin cifrar |
| `TIZA_BD_URL`, `TIZA_BD_USUARIO`, `TIZA_BD_CLAVE` | Base de datos PostgreSQL; sin ellas se usa H2 en la carpeta `datos/` |
