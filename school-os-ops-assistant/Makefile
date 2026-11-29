.PHONY: fmt vet build build-prod test test-measure measure

fmt:
	go fmt ./...

vet:
	go vet ./...

build:
	go build ./...

# Production tag enables the real whatsmeow transport.
build-prod:
	go build -tags whatsapp_whatsmeow ./...

# Full test run is intentionally Stage 3; the target exists for that stage.
test:
	go test ./...

test-measure:
	go test ./internal/measure -v

measure:
	go test ./internal/measure -run TestLocalResourceSample -v
	go test ./internal/measure -run '^$$' -bench BenchmarkRedactionWorkload -benchmem
