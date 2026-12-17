# syntax=docker/dockerfile:1
#
# Hardened Redis image.
# The pinned upstream redis:alpine image (Alpine 3.23.8) ships busybox/ssl_client
# 1.37.0-r30 and libcrypto3/libssl3 3.5.9-r0 with HIGH CVEs fixed in Alpine.
# We upgrade only those packages as root, smoke-test the binaries, then return
# to the upstream redis user. Upstream entrypoint/cmd and /data layout are
# preserved.
#
# Base (pinned, linux/arm64): redis@sha256:95f35d033e2a07b986450bd9c6191fd5ca04adf3a9ff1ba815f087059ee120c8

ARG REDIS_IMAGE=redis@sha256:95f35d033e2a07b986450bd9c6191fd5ca04adf3a9ff1ba815f087059ee120c8

FROM ${REDIS_IMAGE}

USER root
# Defensive: upgrade all installed Alpine packages to pick up security fixes,
# then pull busybox fixes from v3.24 main because v3.23 main does not yet ship
# busybox 1.37.0-r32 (CVE-2026-38754). Smoke-test Redis.
RUN set -eux; \
    apk upgrade --no-cache; \
    apk upgrade --no-cache --repository=https://dl-cdn.alpinelinux.org/alpine/v3.24/main busybox busybox-binsh ssl_client; \
    redis-server --version; \
    redis-cli --version
USER redis
