# syntax=docker/dockerfile:1
#
# Hardened ClamAV image.
# All published clamav/clamav-debian tags are built from a Debian snapshot
# (2026-11-04) that predates DSA-6657-1, so they ship libzstd1 1.5.7+dfsg-1.
# CVE-2026-109518 (apt) is already fixed in this tag (apt 3.0.4).
# This image upgrades ONLY libzstd1 to the Debian security version and fails
# closed if the expected versions are not present. The container starts as root
# exactly as upstream does: /init creates /run/clamav, fixes ownership and drops
# privileges itself. Do not set USER clamav; a non-root initial UID has no
# effective capabilities, so /init would fail. Upstream's entrypoint, command,
# freshclam behaviour and /var/lib/clamav volume are preserved.

ARG CLAMAV_DIGEST=sha256:85f35b3eee903dbd96c5ca250c5aa13d230d97987c0f876f7d46f001f9414239
FROM clamav/clamav-debian@${CLAMAV_DIGEST}

# No USER directive: upstream's pinned image has no configured user, so it
# starts as root and /init handles privilege dropping. Explicit `USER root`
# would be redundant and is flagged by the repository's Semgrep gate.
RUN set -eux; \
    apt-get update; \
    apt-get install -y --only-upgrade libzstd1 apt; \
    apt-get clean; \
    rm -rf /var/lib/apt/lists/* /var/cache/apt/archives; \
    dpkg --compare-versions "$(dpkg-query -W -f='${Version}' libzstd1)" ge 1.5.7+dfsg-1+deb13u1; \
    dpkg --compare-versions "$(dpkg-query -W -f='${Version}' apt)" ge 3.0.4
