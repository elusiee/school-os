# syntax=docker/dockerfile:1
#
# Hardened PostgreSQL 18 image (Debian-based).
# The official postgres:18-bookworm image provides the upstream entrypoint,
# PGDATA layout, VOLUME, STOPSIGNAL, CMD and init scripts; we preserve them.
# We rebuild gosu (static Go binary) with a patched Go toolchain and apply
# Debian security upgrades. The gosu binary is built in an Alpine Go builder
# stage and copied into the final Debian image.

ARG POSTGRES_IMAGE=postgres:18.3-bookworm@sha256:80630f83606d8db77d30b3851b16a9f78be2d0d4dda6f7b82a1fdca5ebe3acba
ARG GO_VERSION=1.27.5
ARG GOSU_COMMIT=29b939aa5bd4dc588af765b8248f6e39150d2565
# SHA-256 of https://github.com/tianon/gosu/archive/29b939aa5bd4dc588af765b8248f6e39150d2565.tar.gz
ARG GOSU_SHA256=2b70da8a5480fafedc16bb1fc91b572f064d03df736cbd91a616af2f1b66ab51

FROM --platform=$BUILDPLATFORM golang:${GO_VERSION}-alpine3.24 AS gosu-build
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

# Apply Debian security upgrades. Smoke-test gosu and print/validate the
# PostgreSQL major version so a broken rebuild fails the build instead of deploy.
RUN set -eux; \
    apt-get update; \
    apt-get upgrade -y --no-install-recommends; \
    rm -rf /var/lib/apt/lists/*; \
    chmod 0755 /usr/local/bin/gosu; \
    /usr/local/bin/gosu --version; \
    /usr/local/bin/gosu nobody true; \
    postgres --version; \
    postgres --version | grep -Eq '^postgres \(PostgreSQL\) 18([. ]|$$)'

HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 CMD pg_isready -U postgres || exit 1

USER postgres
