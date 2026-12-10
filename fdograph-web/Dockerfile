# Built from fdograph-web/ as the context:
#   docker build --build-arg FDOGRAPH_BASE_PATH=/fdograph -t fdograph-web fdograph-web
#
# FDOGRAPH_API_URL and FDOGRAPH_BASE_PATH are read at build time (Next.js inlines them), so changing either one means
# building the image again.

FROM node:24-alpine AS build
WORKDIR /app
ARG FDOGRAPH_API_URL=http://fdograph-api:8080
ARG FDOGRAPH_BASE_PATH=
ENV FDOGRAPH_API_URL=$FDOGRAPH_API_URL \
    FDOGRAPH_BASE_PATH=$FDOGRAPH_BASE_PATH \
    NEXT_TELEMETRY_DISABLED=1
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build \
 && mkdir -p public

FROM node:24-alpine
WORKDIR /app
ENV NODE_ENV=production \
    NEXT_TELEMETRY_DISABLED=1 \
    PORT=3000 \
    HOSTNAME=0.0.0.0
COPY --from=build --chown=node:node /app/.next/standalone ./
COPY --from=build --chown=node:node /app/.next/static ./.next/static
COPY --from=build --chown=node:node /app/public ./public
USER node
EXPOSE 3000
CMD ["node", "server.js"]
