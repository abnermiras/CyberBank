#!/bin/sh
set -eu

umask 077
CREDENCIAL=/run/segredos/cloudflare.ini
printf 'dns_cloudflare_api_token = %s\n' "$CLOUDFLARE_API_TOKEN" > "$CREDENCIAL"

emitir() {
    certbot certonly \
        --non-interactive \
        --agree-tos \
        --register-unsafely-without-email \
        --dns-cloudflare \
        --dns-cloudflare-credentials "$CREDENCIAL" \
        --dns-cloudflare-propagation-seconds 30 \
        --cert-name "$DOMINIO_DO_CERTIFICADO" \
        -d "$DOMINIO_DO_CERTIFICADO" \
        -d "*.$DOMINIO_DO_CERTIFICADO" \
        "$@"
}

case "${1:-renovar}" in
    testar)
        emitir --dry-run
        ;;
    emitir)
        emitir
        ;;
    renovar)
        while :; do
            certbot renew --non-interactive || echo "RENOVACAO FALHOU: o certificado vence se isto se repetir"
            sleep 43200
        done
        ;;
    *)
        echo "uso: certbot.sh [testar|emitir|renovar]" >&2
        exit 2
        ;;
esac
