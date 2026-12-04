#!/usr/bin/env bash
#
# Запуск сервиса одной командой:
#   ./run.sh
#   ./run.sh ollama
#   ./run.sh <КЛЮЧ_GIGACHAT>
#   PORT=8090 ./run.sh
#   PROFILE=demo PORT=8090 ./run.sh
#
# ollama — локальный Ollama вместо mock. Модель задаётся OLLAMA_MODEL
# (по умолчанию qwen2.5:7b), адрес — OLLAMA_BASE_URL, таймаут проверки
# демо-мероприятий — OLLAMA_SEED_TIMEOUT (по умолчанию 180s).
#
# <КЛЮЧ_GIGACHAT> — ключ авторизации из GigaChat Studio (Base64 от
# client_id:client_secret). Включает LLM-агента GigaChat вместо mock.
# Учтите: аргументы командной строки видны в истории shell и в ps.
#
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROFILE="${PROFILE:-demo}"
START_PORT="${PORT:-8080}"
PORT_WAS_SET="${PORT:-}"
GIGACHAT_KEY="${1:-}"
GIGACHAT_SCOPE="${GIGACHAT_SCOPE:-GIGACHAT_API_PERS}"
GIGACHAT_MODEL="${GIGACHAT_MODEL:-GigaChat}"
OLLAMA_BASE_URL="${OLLAMA_BASE_URL:-http://localhost:11434}"
OLLAMA_MODEL="${OLLAMA_MODEL:-qwen2.5:7b}"
OLLAMA_SEED_TIMEOUT="${OLLAMA_SEED_TIMEOUT:-180s}"

if [ "$#" -gt 1 ]; then
    echo "Ожидается не больше одного аргумента: ollama или ключ GigaChat." >&2
    echo "Использование: ./run.sh [ollama|КЛЮЧ_GIGACHAT]" >&2
    exit 1
fi

AGENT_ARGS=""
if [ "$GIGACHAT_KEY" = "ollama" ]; then
    OLLAMA_BASE_URL="${OLLAMA_BASE_URL%/}"
    OLLAMA_TAGS="$(curl -sf -m 3 "$OLLAMA_BASE_URL/api/tags" || true)"
    if [ -z "$OLLAMA_TAGS" ]; then
        echo "Ollama недоступен по адресу $OLLAMA_BASE_URL." >&2
        echo "Запустите Ollama и повторите: ollama serve" >&2
        exit 1
    fi
    if ! printf '%s' "$OLLAMA_TAGS" | tr -d ' ' | grep -Fq "\"name\":\"$OLLAMA_MODEL\""; then
        echo "Модель $OLLAMA_MODEL не найдена в Ollama." >&2
        echo "Установите её: ollama pull $OLLAMA_MODEL" >&2
        exit 1
    fi

    AGENT_ARGS=" --moderation.agent.provider=ollama"
    AGENT_ARGS+=" --moderation.agent.ollama.base-url=$OLLAMA_BASE_URL"
    AGENT_ARGS+=" --moderation.agent.ollama.model=$OLLAMA_MODEL"
    # Реальная модель проверяет демо-мероприятия дольше mock.
    AGENT_ARGS+=" --moderation.demo.seed-timeout=$OLLAMA_SEED_TIMEOUT"
    echo "LLM: Ollama ($OLLAMA_MODEL, $OLLAMA_BASE_URL)"
elif [ -n "$GIGACHAT_KEY" ]; then
    DECODED_KEY="$(printf '%s' "$GIGACHAT_KEY" | base64 --decode 2>/dev/null \
        || printf '%s' "$GIGACHAT_KEY" | base64 -D 2>/dev/null \
        || true)"
    CLIENT_ID="${DECODED_KEY%%:*}"
    CLIENT_SECRET="${DECODED_KEY#*:}"
    if [ -z "$DECODED_KEY" ] || [ "$DECODED_KEY" = "$CLIENT_ID" ] \
            || [ -z "$CLIENT_ID" ] || [ -z "$CLIENT_SECRET" ] \
            || [[ "$CLIENT_ID$CLIENT_SECRET" =~ [[:space:]] ]]; then
        echo "Не удалось разобрать ключ: ожидается Base64 от client_id:client_secret." >&2
        echo "Ключ авторизации можно скопировать в GigaChat Studio." >&2
        exit 1
    fi

    AGENT_ARGS=" --moderation.agent.provider=gigachat"
    AGENT_ARGS+=" --moderation.agent.gigachat.client-id=$CLIENT_ID"
    AGENT_ARGS+=" --moderation.agent.gigachat.client-secret=$CLIENT_SECRET"
    AGENT_ARGS+=" --moderation.agent.gigachat.scope=$GIGACHAT_SCOPE"
    AGENT_ARGS+=" --moderation.agent.gigachat.model=$GIGACHAT_MODEL"
    echo "LLM: GigaChat ($GIGACHAT_MODEL, $GIGACHAT_SCOPE)"
else
    echo "LLM: mock (ни ollama, ни ключ GigaChat не переданы)"
fi

port_is_free() {
    ! lsof -nP -iTCP:"$1" -sTCP:LISTEN >/dev/null 2>&1
}

PORT="$START_PORT"
if ! port_is_free "$PORT"; then
    if [ -n "$PORT_WAS_SET" ]; then
        echo "Порт $PORT занят. Освободите его или укажите другой: PORT=<порт> ./run.sh" >&2
        exit 1
    fi
    FOUND=""
    for candidate in $(seq "$START_PORT" $((START_PORT + 9))); do
        if port_is_free "$candidate"; then
            FOUND="$candidate"
            break
        fi
    done
    if [ -z "$FOUND" ]; then
        echo "Не нашёл свободный порт в диапазоне $START_PORT-$((START_PORT + 9)). Укажите его вручную: PORT=<порт> ./run.sh" >&2
        exit 1
    fi
    echo "Порт $START_PORT занят, использую $FOUND." >&2
    PORT="$FOUND"
fi

echo "Портал:   http://localhost:$PORT/"
echo "Сервис:   http://localhost:$PORT/thanks.html"
echo "Swagger:  http://localhost:$PORT/swagger-ui.html"
echo

cd "$ROOT_DIR/backend"
exec ./gradlew bootRun --args="--spring.profiles.active=$PROFILE --server.port=$PORT$AGENT_ARGS"
