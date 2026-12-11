#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../backend"
export U2NET_HOME="$(pwd)/../.local/models"
export OMP_NUM_THREADS=2
mkdir -p "$U2NET_HOME"
uv sync --frozen
exec .venv/bin/uvicorn app.main:app --host 0.0.0.0 --port 8000
