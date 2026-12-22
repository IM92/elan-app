# Packs the pages that npm run build has made, with the web server that also passes /api on to the backend.
FROM caddy:2-alpine
COPY Caddyfile /etc/caddy/Caddyfile
COPY dist /srv
