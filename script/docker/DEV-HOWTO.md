# Docker Development Environment

This repository does not require local Java or Maven. Use Docker Compose for MySQL, Redis, PostgreSQL + pgvector, and Maven commands.

## Start Databases

```powershell
docker compose -f script/docker/docker-compose.dev.yml up -d mysql redis pgvector
```

MySQL initializes the Yudao base schema first, then the project ERP schema from `db/schema.sql`, then project metadata from `db/seed.sql`. PostgreSQL initializes pgvector tables from `db/project_vector_schema.sql`.

## Run Maven In Docker

```powershell
docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm maven mvn -pl :yudao-server -am -DskipTests compile
```

To build with extra modules, add them to the root `pom.xml` first, then run the same Maven command.

To package the backend jar for deployment Compose:

```powershell
docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm maven mvn -pl :yudao-server -am -DskipTests package
```

## Build Mobile H5 For Nginx

The deployment Nginx image builds `mobile-h5` in Docker. For a local build with the same `/m/` base path:

```powershell
$env:VITE_BASE='/m/'
$env:VITE_API_BASE_URL='/admin-api'
npm --prefix mobile-h5 run build
Remove-Item Env:VITE_BASE
Remove-Item Env:VITE_API_BASE_URL
```

## Connection Defaults

MySQL:

```text
host: 127.0.0.1
port: 3306
database: ruoyi-vue-pro
username: root
password: 123456
```

Redis:

```text
host: 127.0.0.1
port: 6379
```

PostgreSQL + pgvector:

```text
host: 127.0.0.1
port: 5432
database: yudao_vector
username: yudao
password: 123456
```

## Reset Data Volumes

This removes local development database data:

```powershell
docker compose -f script/docker/docker-compose.dev.yml down -v
```
