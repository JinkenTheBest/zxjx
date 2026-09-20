# Docker Deployment

This Compose stack is for deploying the backend runtime and data services:

- MySQL for Yudao business data and project ERP tables
- Redis for cache/session infrastructure
- PostgreSQL + pgvector for AI retrieval storage
- `yudao-server` for the Java backend
- Nginx for `/m/` mobile H5 static files and `/admin-api` reverse proxy

The PC admin frontend is not packaged yet in this repository. `/admin` currently returns a clear 404 placeholder instead of pointing to a non-existent bundle.

## Prerequisites

- Docker Desktop or Docker Engine with Docker Compose v2
- No local Java or Maven is required

## Build Backend Jar

Run from the repository root:

```powershell
docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm maven mvn -pl :yudao-server -am -DskipTests package
```

The backend image expects:

```text
yudao-server/target/yudao-server.jar
```

The Nginx image builds `mobile-h5` inside Docker with `VITE_BASE=/m/` and serves the compiled files under `/m/`.

## Start Services

Run from the repository root:

```powershell
docker compose -f script/docker/docker-compose.yml --env-file script/docker/docker.env up -d --build
```

Or run from `script/docker`:

```powershell
docker compose --env-file docker.env up -d --build
```

## Initialization Scripts

MySQL initialization order:

1. `sql/mysql/ruoyi-vue-pro.sql`
2. `db/schema.sql`
3. `db/seed.sql`

PostgreSQL + pgvector initialization:

1. `db/project_vector_schema.sql`

The project ERP schema authority is `db/schema.sql`. Project module initialization metadata lives in `db/seed.sql`.

## Default Ports

```text
backend:  127.0.0.1:48080
nginx:    127.0.0.1:8080
mysql:    127.0.0.1:3306
redis:    127.0.0.1:6379
pgvector: 127.0.0.1:5432
```

Ports and credentials are configured in `script/docker/docker.env`.

## Useful Commands

Validate Compose config:

```powershell
docker compose -f script/docker/docker-compose.yml --env-file script/docker/docker.env config
```

View backend logs:

```powershell
docker compose -f script/docker/docker-compose.yml --env-file script/docker/docker.env logs -f server
```

Validate Nginx config:

```powershell
docker compose -f script/docker/docker-compose.yml --env-file script/docker/docker.env build nginx
docker run --rm --add-host yudao-server:127.0.0.1 yudao-nginx:latest nginx -t
```

Stop services:

```powershell
docker compose -f script/docker/docker-compose.yml --env-file script/docker/docker.env down
```

Reset deployment data volumes:

```powershell
docker compose -f script/docker/docker-compose.yml --env-file script/docker/docker.env down -v
```
