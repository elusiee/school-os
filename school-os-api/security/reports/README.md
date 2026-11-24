# Security Scan Evidence

CI uploads SARIF and scanner reports here as workflow artifacts. Reports must be generated from the current commit, retain tool versions and exit status, redact secrets, and distinguish scanner failure from a clean result. No scan result is claimed until the corresponding workflow job actually completes.
