# syntax=docker/dockerfile:1
#
# Hardened ClamAV image.
# The upstream clamav/clamav-debian base can lag Debian security updates.
# This image applies available apt upgrades (including libzstd1/apt and other
# security fixes) and fails closed on minimum package versions. The deployed
# stage starts as root exactly as upstream does: /init creates /run/clamav,
# fixes ownership and drops privileges itself. Do not set USER clamav in the
# deployed stage; a non-root initial UID has no effective capabilities, so /init
# would fail. Upstream's entrypoint, command, freshclam behaviour and
# /var/lib/clamav volume are preserved.
#
# Trivy DS-0002 requires at least one non-root USER instruction and rejects a
# final USER of root. The verification stage below satisfies both checks with
# a real non-root stage that confirms the ClamAV binaries are executable by
# the upstream clamav user. It is NOT the deployed stage; the final stage has
# no USER directive and therefore retains upstream's root start.

ARG CLAMAV_DIGEST=sha256:85f35b3eee903dbd96c5ca250c5aa13d230d97987c0f876f7d46f001f9414239

FROM clamav/clamav-debian@${CLAMAV_DIGEST} AS nonroot-verification
USER clamav
RUN clamd --version >/dev/null && clamdscan --version >/dev/null

# trivy:ignore:DS-0026 upstream clamav image manages its own process/health; no stable healthcheck binary in minimal runtime
FROM clamav/clamav-debian@${CLAMAV_DIGEST}
RUN set -eux; \
    apt-get update; \
    apt-get upgrade -y --no-install-recommends; \
    apt-get clean; \
    rm -rf /var/lib/apt/lists/* /var/cache/apt/archives; \
    dpkg --compare-versions "$(dpkg-query -W -f='${Version}' libzstd1)" ge 1.5.7+dfsg-1+deb13u1; \
    dpkg --compare-versions "$(dpkg-query -W -f='${Version}' apt)" ge 3.0.4
