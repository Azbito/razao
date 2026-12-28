# syntax=docker/dockerfile:1.7
# Contexto: a raiz do repositório, por causa do pnpm-lock.yaml e do workspace.
#   docker build -f apps/web/Dockerfile -t razao/web:dev .
# ---------------------------------------------------------------- build
FROM node:24-alpine AS build
ENV NEXT_TELEMETRY_DISABLED=1 COREPACK_ENABLE_DOWNLOAD_PROMPT=0
WORKDIR /src
RUN corepack enable
COPY package.json pnpm-workspace.yaml pnpm-lock.yaml ./
COPY apps/web/package.json apps/web/
RUN --mount=type=cache,target=/root/.local/share/pnpm/store pnpm install --frozen-lockfile
COPY apps/web/ apps/web/
RUN pnpm --filter web build

# ---------------------------------------------------------------- runtime
FROM node:24-alpine
RUN addgroup -S -g 10001 razao && adduser -S -u 10001 -G razao razao
WORKDIR /app
ENV NODE_ENV=production NEXT_TELEMETRY_DISABLED=1 HOSTNAME=0.0.0.0 PORT=3000
# O modo standalone leva só o que o servidor usa. Os arquivos estáticos ele não copia sozinho.
COPY --from=build /src/apps/web/.next/standalone/ ./
COPY --from=build /src/apps/web/.next/static/ apps/web/.next/static/
RUN mkdir -p apps/web/.next/cache && chown 10001:10001 apps/web/.next/cache
USER 10001
EXPOSE 3000
CMD ["node", "apps/web/server.js"]
