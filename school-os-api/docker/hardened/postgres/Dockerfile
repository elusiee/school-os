# syntax=docker/dockerfile:1
#
# Hardened PostgreSQL 18 image.
# The official postgres:18-alpine3.23 image already ships brotli-libs 1.2.1-r0
# and libcurl 8.23.0-r0 (the fixes for CVE-2026-111497 / CVE-2026-92392), but
# pins libxml2 2.13.9-r1, which CVE-2026-11979 and friends mark as vulnerable.
# We upgrade libxml2 to the fixed 2.13.9-r2 from the same Alpine repository.
# The only remaining fixable findings are the Go standard-library CVEs in the
# bundled gosu 1.20 binary (built with Go 1.24.6). We rebuild ONLY that binary
# with a patched Go toolchain and copy it over the official one. The upstream
# entrypoint, PGDATA layout, VOLUME, STOPSIGNAL, CMD and init scripts are untouched.

ARG POSTGRES_IMAGE=postgres:18-alpine3.23@sha256:339a86bf416979bb4d3d2e30a1f9e096e7302564faff4151b804cf53463059d5
ARG GO_VERSION=1.27.4
ARG GOSU_COMMIT=29b939aa5bd4dc588af765b8248f6e39150d2565
# SHA-256 of https://github.com/tianon/gosu/archive/29b939aa5bd4dc588af765b8248f6e39150d2565.tar.gz
ARG GOSU_SHA256=2b70da8a5480fafedc16bb1fc91b572f064d03df736cbd91a616af2f1b66ab51

FROM --platform=$BUILDPLATFORM golang:${GO_VERSION}-alpine3.23 AS gosu-build
ARG TARGETOS
ARG TARGETARCH
ARG GOSU_COMMIT
ARG GOSU_SHA256
RUN apk add --no-cache ca-certificates tar wget
WORKDIR /src
RUN wget -qO /tmp/gosu.tgz "https://github.com/tianon/gosu/archive/${GOSU_COMMIT}.tar.gz" \
 && printf '%s  /tmp/gosu.tgz\n' "$GOSU_SHA256" | sha256sum -c - \
 && tar -xzf /tmp/gosu.tgz -C /src --strip-components=1 \
 && rm /tmp/gosu.tgz
# Keep Go build info intact; Trivy reads it to identify the toolchain version.
# Record it in the final image as build evidence for the patched gosu binary.
RUN set -eu; \
    CGO_ENABLED=0 GOOS="$TARGETOS" GOARCH="$TARGETARCH" go build -trimpath -o /gosu .; \
    go version -m /gosu > /gosu-buildinfo.txt; \
    cat /gosu-buildinfo.txt

FROM ${POSTGRES_IMAGE}
COPY --from=gosu-build /gosu /usr/local/bin/gosu
COPY --from=gosu-build /gosu-buildinfo.txt /usr/local/share/gosu-buildinfo.txt

# Defensive: keeps Alpine packages patched if the base digest is bumped to a
# different snapshot or new Alpine CVEs are published. Also smoke-test gosu so
# a broken rebuild fails the build instead of deploy.
RUN set -eux; \
    apk upgrade --no-cache brotli-libs busybox busybox-binsh libcrypto3 libcurl libssl3 libxml2 ssl_client; \
    chmod 0755 /usr/local/bin/gosu; \
    /usr/local/bin/gosu --version; \
    /usr/local/bin/gosu nobody true

HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 CMD pg_isready -U postgres || exit 1

USER postgres
