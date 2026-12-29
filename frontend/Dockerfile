FROM node:20-alpine AS builder
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM nginx:1.27-alpine AS runtime
COPY --from=builder /app/dist/client/browser /usr/share/nginx/html
RUN printf 'server {\n  listen 8080;\n  server_tokens off;\n  gzip on;\n  gzip_vary on;\n  gzip_min_length 1024;\n  gzip_types text/plain text/css application/javascript application/json image/svg+xml;\n  root /usr/share/nginx/html;\n  index index.html;\n  location = /index.html { add_header Cache-Control "no-cache, no-store, must-revalidate"; }\n  location / { try_files $uri $uri/ /index.html; }\n  location ~* \\.(js|css|png|jpg|jpeg|svg|webp|woff2?)$ { expires 1y; add_header Cache-Control "public, immutable"; }\n}\n' > /etc/nginx/conf.d/default.conf \
    && nginx -t \
    && chown -R nginx:nginx /usr/share/nginx/html /var/cache/nginx /var/log/nginx /etc/nginx/conf.d \
    && sed -i 's,/run/nginx.pid,/tmp/nginx.pid,g' /etc/nginx/nginx.conf

USER nginx
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
    CMD wget -qO- http://127.0.0.1:8080/ >/dev/null || exit 1

CMD ["nginx", "-g", "daemon off;"]
