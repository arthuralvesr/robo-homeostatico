#!/usr/bin/env bash
# Teste dos requisitos de sistemas distribuídos (Seção 5.2):
#  - sessões independentes: o robô X roda sozinho e depois junto com o robô Y,
#    com a mesma semente; os resultados de X devem ser idênticos nas duas rodadas;
#  - callback não bloqueante: durante a rodada concorrente há um monitor lento
#    (atraso de 200 ms por evento) e um monitor que é derrubado no meio;
#    o robô não pode ficar mais lento e o monitor morto deve ser removido.
#
# Uso: bash scripts/teste_robustez.sh     (gera logs/robustez_*.log)
set -euo pipefail
cd "$(dirname "$0")/.."
PORTA=${PORTA:-1299}
# Usa o executável real do JDK (no Windows, o "java" do PATH costuma ser um atalho
# do javapath que cria outro processo, e o kill não alcançaria o processo verdadeiro).
JAVA_HOME_REAL=$(java -XshowSettings:properties -version 2>&1 | sed -n 's/^ *java.home = //p' | tr -d '\r')
if command -v cygpath > /dev/null 2>&1; then JAVA_HOME_REAL=$(cygpath -u "$JAVA_HOME_REAL"); fi
JAVA=("$JAVA_HOME_REAL/bin/java" -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -cp bin)

if [ ! -d bin ]; then javac -encoding UTF-8 -d bin $(find src -name '*.java'); fi
mkdir -p logs
PIDS=()
encerrar() { for p in "${PIDS[@]:-}"; do kill "$p" 2>/dev/null || true; done; }
trap encerrar EXIT
esperar() {   # espera o processo anunciar que está pronto: esperar <arquivo> <texto>
  for _ in $(seq 1 120); do grep -q "$2" "$1" 2>/dev/null && return 0; sleep 0.5; done
  echo "Tempo esgotado esperando '$2' em $1"; cat "$1"; exit 1
}

"${JAVA[@]}" ambiente.ServidorAmbiente --porta "$PORTA" --mapa mapas/ambienteA.txt --nome AmbienteA > logs/robustez_ambiente.log 2>&1 &
PIDS+=($!)
esperar logs/robustez_ambiente.log "Registrado como"

echo "== Rodada 1: robô X sozinho, sem monitores"
inicio=$(date +%s%N)
"${JAVA[@]}" robo.Robo --porta "$PORTA" --ambiente AmbienteA --id X --episodios 15 --semente 42 > logs/robustez_X_sozinho.log
fim=$(date +%s%N)
echo "   tempo: $(( (fim - inicio) / 1000000 )) ms"

echo "== Rodada 2: robôs X e Y simultâneos + monitor lento + monitor que cai"
"${JAVA[@]}" monitor.Monitor --porta "$PORTA" --nome AmbienteA --modo resumo --atraso 200 > logs/robustez_monitor_lento.log 2>&1 &
PIDS+=($!)
"${JAVA[@]}" monitor.Monitor --porta "$PORTA" --nome AmbienteA --modo resumo > logs/robustez_monitor_que_cai.log 2>&1 &
MON_CAI=$!
esperar logs/robustez_monitor_lento.log "Registrado no ambiente"
esperar logs/robustez_monitor_que_cai.log "Registrado no ambiente"
inicio=$(date +%s%N)
"${JAVA[@]}" robo.Robo --porta "$PORTA" --ambiente AmbienteA --id X --episodios 15 --semente 42 > logs/robustez_X_concorrente.log &
RX=$!
"${JAVA[@]}" robo.Robo --porta "$PORTA" --ambiente AmbienteA --id Y --episodios 15 --semente 7 > logs/robustez_Y_concorrente.log &
RY=$!
sleep 1
kill -9 "$MON_CAI" 2>/dev/null || kill "$MON_CAI"    # derruba um monitor no meio da execução
wait $RX $RY
fim=$(date +%s%N)
echo "   tempo: $(( (fim - inicio) / 1000000 )) ms"

echo "== Comparação dos episódios do robô X (sozinho x concorrente)"
if diff <(grep -o 'ep[0-9]* passos.*' logs/robustez_X_sozinho.log) \
        <(grep -o 'ep[0-9]* passos.*' logs/robustez_X_concorrente.log) > /dev/null; then
  echo "   IDÊNTICOS: a sessão de Y não interferiu na de X"
else
  echo "   DIFERENTES: verificar isolamento das sessões"
fi
sleep 6   # dá tempo para o servidor detectar o monitor morto (no Windows a recusa de conexão leva ~2 s)
echo "== Log do servidor (monitores):"
grep -E "monitor" logs/robustez_ambiente.log || true
