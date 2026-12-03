#!/usr/bin/env bash
# Protocolo experimental completo (Seção 8 do enunciado), em uma única máquina.
#
#  1. compila o projeto;
#  2. sobe os processos: ServidorMemoria, ServidorAmbiente A, B e C, e um Monitor;
#  3. TREINO: 30 episódios no ambiente A, para cada representação da situação
#     (EGO, SENS, ABS) e cada semente; salva os marcadores no ServidorMemoria;
#  4. GENERALIZAÇÃO: em B e C, robô ingênuo x robô que carrega os marcadores de A
#     (mesma semente nos dois, comparação pareada), 10 episódios cada;
#  5. agrega os CSVs (média e desvio por episódio) e gera os gráficos SVG.
#
# Uso (na raiz do projeto, em Git Bash/Linux/macOS):
#   bash scripts/experimentos.sh
# Variáveis opcionais: PORTA (padrão 1099), SEMENTES (padrão "1 2 3 4 5 6 7 8 9 10"),
#                      EPISODIOS (padrão 30), EPISODIOS_TESTE (padrão 10)
set -euo pipefail
cd "$(dirname "$0")/.."

PORTA=${PORTA:-1099}
SEMENTES=${SEMENTES:-"1 2 3 4 5 6 7 8 9 10"}
EPISODIOS=${EPISODIOS:-30}
EPISODIOS_TESTE=${EPISODIOS_TESTE:-10}
REPRESENTACOES="EGO SENS ABS"
# Usa o executável real do JDK (no Windows, o "java" do PATH costuma ser um atalho
# do javapath que cria outro processo, e o kill não alcançaria o processo verdadeiro).
JAVA_HOME_REAL=$(java -XshowSettings:properties -version 2>&1 | sed -n 's/^ *java.home = //p' | tr -d '\r')
if command -v cygpath > /dev/null 2>&1; then JAVA_HOME_REAL=$(cygpath -u "$JAVA_HOME_REAL"); fi
JAVA=("$JAVA_HOME_REAL/bin/java" -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -cp bin)
R=resultados

echo "== Compilando"
rm -rf bin
javac -encoding UTF-8 -d bin $(find src -name '*.java')

rm -rf "$R" logs
mkdir -p "$R"/treino "$R"/generalizacao "$R"/marcadores "$R"/resumos "$R"/graficos logs

PIDS=()
encerrar() {
  for p in "${PIDS[@]:-}"; do kill "$p" 2>/dev/null || true; done
}
trap encerrar EXIT
esperar() {   # espera o processo anunciar que está pronto: esperar <arquivo> <texto>
  for _ in $(seq 1 120); do grep -q "$2" "$1" 2>/dev/null && return 0; sleep 0.5; done
  echo "Tempo esgotado esperando '$2' em $1"; cat "$1"; exit 1
}

echo "== Subindo servidores na porta $PORTA"
"${JAVA[@]}" memoria.ServidorMemoria --porta "$PORTA" --dir dados_memoria > logs/memoria.log 2>&1 &
PIDS+=($!)
esperar logs/memoria.log "Registrada como"   # o primeiro processo cria o RMI Registry
for m in A B C; do
  "${JAVA[@]}" ambiente.ServidorAmbiente --porta "$PORTA" --mapa mapas/ambiente$m.txt --nome Ambiente$m > logs/ambiente$m.log 2>&1 &
  PIDS+=($!)
done
for m in A B C; do esperar logs/ambiente$m.log "Registrado como"; done
"${JAVA[@]}" monitor.Monitor --porta "$PORTA" --nome AmbienteA,AmbienteB,AmbienteC --modo emocoes > logs/monitor.log 2>&1 &
PIDS+=($!)
esperar logs/monitor.log "Registrado no ambiente 'AmbienteC'"

echo "== Treino no ambiente A ($EPISODIOS episódios por semente)"
for rep in $REPRESENTACOES; do
  for s in $SEMENTES; do
    "${JAVA[@]}" robo.Robo --porta "$PORTA" --ambiente AmbienteA --id treino_${rep}_s$s --episodios "$EPISODIOS" \
      --semente "$s" --representacao "$rep" --condicao treino --salvar A_${rep}_s$s \
      --csv "$R"/treino/A_${rep}_s$s.csv --marcadores-csv "$R"/marcadores/A_${rep}_s$s.csv \
      > logs/robo_treino_${rep}_s$s.log 2>&1
    tail -n 1 logs/robo_treino_${rep}_s$s.log
  done
done

echo "== Generalização: ingênuo x carregado (marcadores de A), $EPISODIOS_TESTE episódios"
for amb in B C; do
  for rep in $REPRESENTACOES; do
    for s in $SEMENTES; do
      "${JAVA[@]}" robo.Robo --porta "$PORTA" --ambiente Ambiente$amb --id ing_${amb}_${rep}_s$s --episodios "$EPISODIOS_TESTE" \
        --semente "$s" --representacao "$rep" --condicao ingenuo \
        --csv "$R"/generalizacao/${amb}_${rep}_ingenuo_s$s.csv > logs/robo_${amb}_${rep}_ingenuo_s$s.log 2>&1
      "${JAVA[@]}" robo.Robo --porta "$PORTA" --ambiente Ambiente$amb --id car_${amb}_${rep}_s$s --episodios "$EPISODIOS_TESTE" \
        --semente "$s" --carregar A_${rep}_s$s --condicao carregado \
        --csv "$R"/generalizacao/${amb}_${rep}_carregado_s$s.csv > logs/robo_${amb}_${rep}_carregado_s$s.log 2>&1
    done
  done
done

sleep 2   # deixa o monitor terminar de imprimir

echo "== Agregando"
{
  for rep in $REPRESENTACOES; do
    echo; echo "### Treino em A - $rep"
    "${JAVA[@]}" analise.Agregador "$R"/resumos/treino_A_$rep.csv "$R"/treino/A_${rep}_s*.csv
  done
  for amb in B C; do
    for rep in $REPRESENTACOES; do
      for cond in ingenuo carregado; do
        echo; echo "### Ambiente $amb - $rep - $cond"
        "${JAVA[@]}" analise.Agregador "$R"/resumos/${amb}_${rep}_$cond.csv "$R"/generalizacao/${amb}_${rep}_${cond}_s*.csv
      done
    done
  done
} | tee "$R"/resumo_console.txt

echo "== Gráficos"
for met in colisoes passos cobertura revisitas pedras bem_estar_medio; do
  "${JAVA[@]}" analise.GraficoSvg "$R"/graficos/treino_A_$met.svg "$met" "Treino no ambiente A: {metrica} por episódio" \
    EGO="$R"/resumos/treino_A_EGO.csv SENS="$R"/resumos/treino_A_SENS.csv ABS="$R"/resumos/treino_A_ABS.csv
done
for amb in B C; do
  for rep in $REPRESENTACOES; do
    for met in colisoes passos cobertura; do
      "${JAVA[@]}" analise.GraficoSvg "$R"/graficos/${amb}_${rep}_$met.svg "$met" "Ambiente $amb ($rep): {metrica}, ingênuo x carregado de A" \
        "ingênuo"="$R"/resumos/${amb}_${rep}_ingenuo.csv "carregado de A"="$R"/resumos/${amb}_${rep}_carregado.csv
    done
  done
done

echo "== Pronto. CSVs em $R/, gráficos em $R/graficos/, logs em logs/"
