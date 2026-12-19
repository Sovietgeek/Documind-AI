#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
vm() {
  docker compose -p documind-vm --env-file .env.vm.local \
    -f compose.demo.yaml -f compose.staging.yaml -f compose.vm.yaml "$@"
}
case "${1:-check}" in
  check)
    vm config --quiet
    vm run --rm --no-deps gateway caddy validate --config /etc/caddy/Caddyfile
    ;;
  start)
    test -f target/documind-0.0.1-SNAPSHOT.jar || { echo "Build the application JAR first."; exit 1; }
    vm config --quiet
    vm up -d --wait ollama
    vm exec -T ollama ollama pull llama3.2:3b
    vm exec -T ollama ollama pull nomic-embed-text
    vm up -d --build --wait
    ;;
  status) vm ps ;;
  stop) vm stop ;;
  *) echo "Usage: sh deploy/vm.sh [check|start|status|stop]"; exit 2 ;;
esac
