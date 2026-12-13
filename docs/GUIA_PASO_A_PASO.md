# Guía paso a paso – CDY2204 Exp. 3 (Sistema de Tickets con colas)

## 0. Arquitectura

```
Postman ──► API Gateway (AWS, JWT authorizer = Azure) ──► EC2 :8080
                                                           ├─ Docker: ticket-service (Spring Boot + Spring Security)
                                                           └─ Docker: RabbitMQ (cola 1 / cola 2)
ticket-service ──► Oracle Cloud ADB (TICKETS, TICKETS_COLA)
ticket-service ──► S3 (archivos de tickets)
```

Flujo de colas:
- `POST /api/tickets` guarda en Oracle y publica en **tickets.queue1**. Si la publicación falla, publica en **tickets.queue2**.
- `POST /api/tickets/queue/consume` lee la cola 1 y guarda en la tabla nueva **TICKETS_COLA**. Si un mensaje no se puede procesar, RabbitMQ lo mueve a la cola 2 (dead-letter).

Roles: `TICKET_DOWNLOADER` → solo `GET /api/tickets/download`. `TICKET_MANAGER` → todos los demás.

---

## 1. Oracle Cloud (Autonomous Database)

Si ya tienes la BD de las sumativas 1 y 2, reutilízala y salta a "Usuario". Si no:

1. cloud.oracle.com → Oracle Database → **Autonomous Database** → Create.
2. Parámetros: Workload **Transaction Processing**, Deployment **Serverless**, **Always Free** activado, versión 19c o 23ai, usuario `ADMIN` + contraseña segura, Network access **Secure access from everywhere** (mTLS).
3. Cuando esté *Available*: **Database connection** → **Download wallet** (tipo Instance wallet, define una contraseña). Descomprime el zip en la carpeta `wallet/` del proyecto.
4. Abre `wallet/tnsnames.ora` y anota un alias (ej. `ticketsdb_high`).
5. Si al conectar falla por la ruta del wallet, edita `wallet/sqlnet.ora` y deja: `WALLET_LOCATION = (SOURCE = (METHOD = file) (METHOD_DATA = (DIRECTORY="/opt/oracle/wallet")))`
6. **Usuario**: Database actions → SQL, como ADMIN:
   ```sql
   CREATE USER TICKETS_APP IDENTIFIED BY "Cambia_Esta_Clave_123";
   GRANT CONNECT, RESOURCE TO TICKETS_APP;
   ALTER USER TICKETS_APP QUOTA UNLIMITED ON DATA;
   ```
7. Tablas: con `DDL_AUTO=update` se crean solas. Si prefieres manual, ejecuta `sql/create_tables.sql` como TICKETS_APP y usa `DDL_AUTO=validate`.

Valores para `.env`:
`ORACLE_URL=jdbc:oracle:thin:@ticketsdb_high?TNS_ADMIN=/opt/oracle/wallet`, `ORACLE_USER=TICKETS_APP`, `ORACLE_PASSWORD=...`

---

## 2. Azure – Microsoft Entra ID (autenticación y roles)

> **Importante:** desde mayo 2025 Microsoft no permite crear tenants **Azure AD B2C nuevos** para clientes nuevos. Consulta a tu docente si exige B2C. Si tu cuenta ya tiene un tenant B2C, usa la sección 2.6. En cualquier otro caso usa Entra ID (2.1–2.5), que soporta los 2 roles de forma nativa y funciona con este código sin cambios.

### 2.1 App del backend (API)
1. portal.azure.com → **Microsoft Entra ID** → App registrations → **New registration**.
   - Name: `ticket-api` · Supported account types: *Single tenant* · Redirect URI: vacío.
2. Anota: **Application (client) ID** y **Directory (tenant) ID**.
3. **Expose an API** → Set (Application ID URI = `api://<client-id>`) → **Add a scope**: nombre `access_as_user`, quién consiente: *Admins and users*, estado *Enabled*.
4. **Manifest** → busca `requestedAccessTokenVersion` (dentro de `api`) o `accessTokenAcceptedVersion` y ponlo en **2** → Save. (Sin esto el token es v1.0 y el issuer/audience no coinciden.)

### 2.2 Crear los 2 roles
En `ticket-api` → **App roles** → Create app role (dos veces):

| Display name | Allowed member types | Value | Description |
|---|---|---|---|
| Ticket Manager | Users/Groups **+ Applications** | `TICKET_MANAGER` | Usa todos los endpoints menos descarga |
| Ticket Downloader | Users/Groups **+ Applications** | `TICKET_DOWNLOADER` | Solo descarga de tickets |

### 2.3 Usuarios y asignación de roles
1. Entra ID → Users → New user: crea `manager01` y `downloader01` (anota contraseñas).
2. Entra ID → **Enterprise applications** → `ticket-api` → **Users and groups** → Add user/group → asigna `manager01` ↔ *Ticket Manager* y `downloader01` ↔ *Ticket Downloader*.

### 2.4 App cliente (para Postman)
1. New registration: `ticket-postman` · Single tenant · Redirect URI (tipo **Web**): `https://oauth.pstmn.io/v1/callback`.
2. **Certificates & secrets** → New client secret → copia el **Value** (solo se ve una vez).
3. **API permissions** → Add a permission → My APIs → `ticket-api` → Delegated → `access_as_user` → **Grant admin consent**.

### 2.5 Obtener tokens en Postman
Authorization → Type **OAuth 2.0** → Grant type **Authorization Code**:
- Auth URL: `https://login.microsoftonline.com/<TENANT_ID>/oauth2/v2.0/authorize`
- Access Token URL: `https://login.microsoftonline.com/<TENANT_ID>/oauth2/v2.0/token`
- Client ID / Secret: los de `ticket-postman`
- Scope: `api://<API_CLIENT_ID>/access_as_user`
- Callback URL: `https://oauth.pstmn.io/v1/callback` (marca *Authorize using browser*)

Inicia sesión como `manager01` → copia el token a la variable `tokenManager`. Repite con `downloader01` → `tokenDownloader`.

Verifica el token en https://jwt.ms: debe mostrar `"roles": ["TICKET_MANAGER"]`, y **copia exacto** `iss` y `aud`.

Valores para `.env`:
```
JWT_ISSUER=https://login.microsoftonline.com/<TENANT_ID>/v2.0       (igual al "iss" del token)
JWT_JWK_SET_URI=https://login.microsoftonline.com/<TENANT_ID>/discovery/v2.0/keys
JWT_AUDIENCE=<API_CLIENT_ID>                                         (igual al "aud")
JWT_ROLES_CLAIM=roles
```

### 2.6 Alternativa: Azure AD B2C (solo si ya tienes tenant B2C)
B2C no tiene "app roles". Usa un atributo personalizado:
1. B2C → User attributes → Add `Role` (String).
2. User flows → *Sign up and sign in* (`B2C_1_signupsignin`) → Application claims: marca `Role`. Crea 2 usuarios con Role = `TICKET_MANAGER` / `TICKET_DOWNLOADER`.
3. Registra la app API y la app cliente como en 2.1/2.4 (el scope se llama igual).
4. `.env`: `JWT_ROLES_CLAIM=extension_Role`, `JWT_ISSUER=<iss exacto de jwt.ms>` (suele ser `https://<tenant>.b2clogin.com/<tenantId>/v2.0/`), `JWT_JWK_SET_URI=https://<tenant>.b2clogin.com/<tenant>.onmicrosoft.com/B2C_1_signupsignin/discovery/v2.0/keys`, `JWT_AUDIENCE=<API_CLIENT_ID>`.
5. Ojo: el *JWT authorizer* de API Gateway puede no descubrir el issuer de B2C. Si falla, consulta con tu docente (alternativa: Lambda authorizer).

---

## 3. AWS (AWS Academy Learner Lab, región us-east-1)

### 3.1 Bucket S3
S3 → Create bucket: nombre único (ej. `tickets-tunombre-2026`), región us-east-1, **Block all public access = activado**, versioning desactivado, cifrado SSE-S3 por defecto. Ponlo en `S3_BUCKET`.

### 3.2 Security Group
EC2 → Security Groups → Create `sg-tickets`:

| Tipo | Puerto | Origen |
|---|---|---|
| SSH | 22 | Tu IP |
| Custom TCP | 8080 | 0.0.0.0/0 (API Gateway no tiene IP fija) |
| Custom TCP | 15672 | Tu IP (panel RabbitMQ, solo para la demo) |

No abras el 5672.

### 3.3 Instancia EC2
- AMI **Amazon Linux 2023**, tipo **t3.small** (2 GB; t2.micro se queda corta con Spring + RabbitMQ), disco 20 GB gp3.
- Key pair: crea `vockey` o uno propio y descarga el `.pem`.
- Security group: `sg-tickets`. Network: subred pública con **Auto-assign public IP = Enable**.
- **Advanced details → IAM instance profile = `LabInstanceProfile`** (da acceso a S3 sin claves).
- **Advanced details → Metadata version = V2 required, Metadata response hop limit = 2** (para que Docker lea las credenciales).
- Asigna una **Elastic IP** (EC2 → Elastic IPs → Allocate → Associate), porque en Learner Lab la IP pública cambia al detener/iniciar.

### 3.4 Preparar EC2
```bash
ssh -i tu-llave.pem ec2-user@<ELASTIC_IP>
sudo dnf update -y && sudo dnf install -y docker git
sudo systemctl enable --now docker
sudo usermod -aG docker ec2-user
sudo mkdir -p /usr/local/lib/docker/cli-plugins
sudo curl -SL https://github.com/docker/compose/releases/latest/download/docker-compose-linux-x86_64 -o /usr/local/lib/docker/cli-plugins/docker-compose
sudo chmod +x /usr/local/lib/docker/cli-plugins/docker-compose
exit    # vuelve a entrar para que aplique el grupo docker
```

### 3.5 Desplegar
```bash
git clone https://github.com/<tu-usuario>/<tu-repo>.git && cd <tu-repo>
cp .env.example .env && nano .env          # completa valores (NO definas AWS_ACCESS_KEY_*)
# desde tu PC, sube el wallet:
#   scp -i tu-llave.pem -r wallet ec2-user@<ELASTIC_IP>:~/<tu-repo>/wallet
docker compose up -d --build
docker compose logs -f ticket-service       # espera "Started TicketServiceApplication"
curl http://localhost:8080/actuator/health  # {"status":"UP"}
```

### 3.6 API Gateway (HTTP API con JWT authorizer)
1. API Gateway → Create API → **HTTP API** → Build. Nombre `tickets-api`.
2. **Integrations**: Add integration → *HTTP* → URL endpoint `http://<ELASTIC_IP>:8080` (método ANY).
3. **Routes** – crea una por endpoint (requisito: todos registrados), cada una con la integración anterior:

| Método | Ruta |
|---|---|
| POST | `/api/tickets` |
| POST | `/api/tickets/{id}/upload` |
| GET | `/api/tickets/download` |
| PUT | `/api/tickets/{id}` |
| DELETE | `/api/tickets/{id}` |
| GET | `/api/tickets/stats/{eventId}` |
| POST | `/api/tickets/queue/consume` |
| GET | `/api/tickets/queue/status` |

   Para que pase la ruta completa, en la integración usa la URL con la ruta (ej. `http://<IP>:8080/api/tickets/{id}/upload`) o crea una integración por ruta.
4. **Authorization** → Manage authorizers → Create → tipo **JWT**:
   - Identity source: `$request.header.Authorization`
   - Issuer URL: el `iss` del token (`https://login.microsoftonline.com/<TENANT_ID>/v2.0`)
   - Audience: `<API_CLIENT_ID>`
   Luego **Attach** el authorizer a cada ruta.
5. Stage `$default` con auto-deploy. Copia la **Invoke URL** (`https://xxxx.execute-api.us-east-1.amazonaws.com`) y úsala como `baseUrl` en Postman.

El header `Authorization` se reenvía al backend, así que Spring Security valida el token y los roles otra vez (doble seguridad). API Gateway valida el token; **los roles los controla el backend**.

---

## 4. Ejecución local (antes de subir a EC2)

Requisitos: JDK 17, Maven, Docker Desktop.
```bash
cp .env.example .env     # completa; local necesita además AWS_ACCESS_KEY_ID / SECRET / SESSION_TOKEN (Learner Lab → AWS Details)
# descomenta esas 3 variables en .env
docker compose up -d --build
```
Panel RabbitMQ: http://localhost:15672 (guest/guest) → Queues: `tickets.queue1` y `tickets.queue2`.
Prueba en Postman con `baseUrl = http://localhost:8080`.
Para depurar sin Docker: `docker compose up -d rabbitmq` y `mvn spring-boot:run` con las variables exportadas.

> Requisito del caso: al probar el sistema final, cambia `baseUrl` a la URL de API Gateway / EC2.

---

## 5. Pruebas en Postman (evidencia)

Importa `postman/ticket-service.postman_collection.json`, define `tokenManager` y `tokenDownloader`. Orden sugerido:

1. **01** Generar ticket → `queue: tickets.queue1`.
2. **02** Generar con `X-Simulate-Queue-Failure: true` → `queue: tickets.queue2`.
3. **06** Estado de colas → muestra 1 mensaje en cola 1 y 1 en cola 2 (también en el panel RabbitMQ).
4. **07** Consumir cola 1 → `processed: 1`; verifica en Oracle: `SELECT * FROM TICKETS_COLA;`
5. **03** Subir a S3 → revisa el objeto en la consola S3.
6. **08/09** Descargar (token DOWNLOADER) → baja un ZIP.
7. **04** Modificar, **05** Estadísticas, **10** Eliminar.
8. **T1** sin token → 401 · **T2** DOWNLOADER en gestión → 403 · **T3** MANAGER en descarga → 403.

Para la documentación Word: captura cada pantalla de las secciones 2 y 3 (registro de apps, roles, asignación, routes, authorizer, invoke URL) y las respuestas de Postman.

---

## 6. Guion de la presentación (5–10 min)
1. (1 min) Arquitectura y repo en GitHub.
2. (1 min) Azure: app, roles y usuarios asignados; token en jwt.ms mostrando `roles`.
3. (1 min) AWS: EC2 corriendo `docker ps`, bucket S3, API Gateway con routes + authorizer.
4. (4 min) Postman contra la URL de API Gateway: flujo de la sección 5.
5. (1 min) Panel RabbitMQ (cola 1 y 2) y tabla `TICKETS_COLA` en Oracle.
6. (1 min) Cierre: seguridad (401/403) y conclusiones.

---

## 7. Problemas frecuentes

| Síntoma | Causa / solución |
|---|---|
| 401 en todas las llamadas | `iss` o `aud` del `.env` no coinciden con el token (revísalo en jwt.ms). Confirma token v2 (paso 2.1.4). |
| 403 con token válido | El token no trae el claim de roles: usuario sin rol asignado en *Enterprise applications* o `JWT_ROLES_CLAIM` incorrecto. |
| `ORA-12506/…` o error de wallet | Revisa `TNS_ADMIN`, alias de `tnsnames.ora` y `sqlnet.ora` (paso 1.5). |
| `Unable to load credentials` en EC2 | Falta `LabInstanceProfile` o hop limit = 2. |
| S3 `ExpiredToken` (local) | Las credenciales de Learner Lab expiran: copia unas nuevas en `.env`. |
| API Gateway 5xx / timeout | Security group sin puerto 8080, IP de EC2 cambió (usa Elastic IP) o contenedor caído. |
| `Connection refused` a RabbitMQ | En Docker `RABBIT_HOST` debe ser `rabbitmq`; localmente `localhost`. |
| Learner Lab apagó todo | Al reiniciar el lab, inicia EC2, verifica Elastic IP y ejecuta `docker compose up -d`. |

## 8. Checklist de entrega
- [ ] Repositorio GitHub (sin `.env` ni `wallet/`)
- [ ] ZIP/RAR con Word: pasos de API Gateway (AWS Academy) + Azure + evidencias Postman
- [ ] Links del repo y de la grabación Teams en el AVA
- [ ] Grabación de 5–10 min con ambos integrantes
