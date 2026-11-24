
#!/usr/bin/env bash

set -Eeuo pipefail

# Resolve the directory containing this script.
SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

# Resolve Python 3.
resolve_python() {
    if command -v python3 >/dev/null 2>&1; then
        command -v python3
    elif command -v python >/dev/null 2>&1; then
        command -v python
    else
        echo "ERROR: Python 3 is required but was not found on PATH." >&2
        echo "Install it with: sudo apt update && sudo apt install -y python3" >&2
        exit 1
    fi
}

PYTHON="$(resolve_python)"

# Default command to scan when no arguments are supplied.
if [[ $# -eq 0 ]]; then
    set -- scan
fi

COMMAND="$1"

case "$COMMAND" in
    discover|doctor|scan|--help|-h)
        ;;
    *)
        echo "ERROR: First argument must be 'discover', 'doctor' or 'scan'." >&2
        echo "Examples:" >&2
        echo "  ./run-scan.sh doctor" >&2
        echo "  ./run-scan.sh discover" >&2
        echo "  ./run-scan.sh scan" >&2
        exit 1
        ;;
esac

CONFIG="$SCRIPT_DIR/zap-scan.config.json"
EXAMPLE="$SCRIPT_DIR/zap-scan.config.example.json"

# Initialize configuration when needed.
if [[ "$COMMAND" == "scan" || "$COMMAND" == "doctor" ]]; then
    if [[ ! -f "$CONFIG" ]]; then
        if [[ ! -f "$EXAMPLE" ]]; then
            echo "ERROR: Configuration example not found: $EXAMPLE" >&2
            exit 1
        fi

        cp -- "$EXAMPLE" "$CONFIG"

        echo "Created zap-scan.config.json from the example."
        echo "Edit it and set tenant.password (plus admin.password if you enable admin scanning), then re-run."

        if [[ "$COMMAND" == "scan" ]]; then
            exit 1
        fi
    fi
fi

# Execute the Python scanner and preserve its exit code.
exec "$PYTHON" "$SCRIPT_DIR/zap_scan.py" "$@"
