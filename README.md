# Ticket Service - CDY2204 Exp. 3

Backend de gestión de tickets de eventos con autenticación Azure, colas RabbitMQ,
Oracle y S3, desplegado en AWS (EC2 + API Gateway).

## Arquitectura
Postman → API Gateway (JWT authorizer) → EC2 (Docker) → Oracle / RabbitMQ / S3

## Roles
- TICKET_OPERATOR: todos los endpoints excepto la descarga
- TICKET_DOWNLOADER: solo GET /api/tickets/download

## Endpoints
| Método | Ruta | Descripción |
|---|---|---|
| POST | /api/tickets | Generar ticket (cola 1, o cola 2 si falla) |
| POST | /api/tickets/{id}/upload | Subir ticket a S3 |
| GET | /api/tickets/download?userId= o ?eventId= | Descargar tickets (ZIP) |
| PUT | /api/tickets/{id} | Modificar ticket |
| DELETE | /api/tickets/{id} | Eliminar ticket |
| GET | /api/tickets/stats/{eventId} | Ventas y reservas por evento |
| POST | /api/tickets/queue/consume | Consumir cola 1 y guardar en Oracle |
| GET | /api/tickets/queue/status | Mensajes pendientes por cola |

## Ejecución
1. Copiar `.env.example` a `.env` y completar los valores.
2. `docker compose up -d --build`
3. Probar `http://localhost:8080/actuator/health`
