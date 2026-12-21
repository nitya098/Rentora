# syntax=docker/dockerfile:1

# ---- Dependencies ----
FROM node:22-alpine AS deps
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci

# ---- Build ----
FROM node:22-alpine AS build
WORKDIR /app
ARG NEXT_PUBLIC_API_URL=http://localhost:8081
ENV NEXT_PUBLIC_API_URL=$NEXT_PUBLIC_API_URL
ENV NEXT_TELEMETRY_DISABLED=1
COPY --from=deps /app/node_modules ./node_modules
COPY . .
RUN npm run build

# ---- Runtime: only the standalone server, static assets and public files ----
FROM node:22-alpine
WORKDIR /app
ENV NODE_ENV=production NEXT_TELEMETRY_DISABLED=1 PORT=3000 HOSTNAME=0.0.0.0
RUN addgroup -S rentora && adduser -S rentora -G rentora
COPY --from=build --chown=rentora:rentora /app/.next/standalone ./
COPY --from=build --chown=rentora:rentora /app/.next/static ./.next/static
COPY --from=build --chown=rentora:rentora /app/public ./public
USER rentora
EXPOSE 3000
CMD ["node", "server.js"]
