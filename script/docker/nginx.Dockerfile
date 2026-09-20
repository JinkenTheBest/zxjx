FROM node:20-alpine AS pc-admin-builder

WORKDIR /app

RUN corepack enable && corepack prepare pnpm@10.12.1 --activate

COPY yudao-ui/yudao-ui-admin-vue3/package.json yudao-ui/yudao-ui-admin-vue3/pnpm-lock.yaml ./
RUN pnpm install --frozen-lockfile

COPY yudao-ui/yudao-ui-admin-vue3 ./

ARG VITE_BASE_PATH=/admin/
ARG VITE_BASE_URL=
ARG VITE_API_URL=/admin-api
ARG VITE_OUT_DIR=dist
ENV VITE_BASE_PATH=${VITE_BASE_PATH}
ENV VITE_BASE_URL=${VITE_BASE_URL}
ENV VITE_API_URL=${VITE_API_URL}
ENV VITE_OUT_DIR=${VITE_OUT_DIR}

RUN pnpm build:prod

FROM node:20-alpine AS mobile-h5-builder

WORKDIR /app

COPY mobile-h5/package.json mobile-h5/package-lock.json ./
RUN npm ci

COPY mobile-h5/index.html mobile-h5/tsconfig.json mobile-h5/vite.config.ts ./
COPY mobile-h5/src ./src

ARG VITE_BASE=/m/
ARG VITE_API_BASE_URL=/admin-api
ENV VITE_BASE=${VITE_BASE}
ENV VITE_API_BASE_URL=${VITE_API_BASE_URL}

RUN npm run build

FROM nginx:1.27-alpine

COPY script/docker/nginx.conf /etc/nginx/nginx.conf
COPY --from=pc-admin-builder /app/dist /usr/share/nginx/html/admin
COPY --from=mobile-h5-builder /app/dist /usr/share/nginx/html/mobile-h5
