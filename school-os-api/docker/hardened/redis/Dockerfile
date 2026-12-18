# syntax=docker/dockerfile:1
#
# Hardened Redis image (Debian-based).
# The official redis:8.6-trixie image provides the upstream entrypoint/cmd and
# /data layout; we preserve them. We apply Debian security upgrades as root,
# smoke-test the binaries, then return to the upstream redis user.

ARG REDIS_IMAGE=redis:8.6.10-trixie@sha256:4c41cbb77010dfba6ef03ec6c76c031f898cc4e619c9223860deb1ccf8a13728

FROM ${REDIS_IMAGE}

USER root
# Apply Debian security upgrades. Smoke-test Redis.
RUN set -eux; \
    apt-get update; \
    apt-get upgrade -y --no-install-recommends; \
    rm -rf /var/lib/apt/lists/*; \
    redis-server --version; \
    redis-cli --version
USER redis
