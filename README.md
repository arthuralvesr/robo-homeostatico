# Robô Homeostático Distribuído com Java RMI

Aplicação distribuída em que um robô móvel aprende a percorrer um ambiente 6×6 e a recolher
pedras guiado pela teoria da homeostase de António Damásio (variáveis do corpo, emoções e
marcadores somáticos). A comunicação entre os processos é feita exclusivamente com Java RMI.

- **JDK:** compatível com Java 8 ou superior (apenas a biblioteca padrão). Testado com JDK 21.0.8.
- **Pacote `comum`:** idêntico ao fornecido no kit (contrato RMI), sem nenhuma alteração.

## Estrutura

```
src/
  comum/      contrato RMI fornecido (não alterado)
  ambiente/   Processo 1 - ServidorAmbiente, AmbienteImpl, Sessao, Mapa, NotificadorMonitores
  robo/       Processo 2 - Robo (main), Agente, Corpo, Emocao, SistemaEmocional,
              MemoriaLocais, CodificadorSituacao, Cerebro, ResultadoEpisodio, RegistroCsv
  monitor/    Processo 3 - Monitor (main), MonitorImpl (objeto de callback)
  memoria/    Processo 4 - ServidorMemoria (main), MemoriaSomaticaImpl
  util/       Argumentos (leitura de parâmetros de linha de comando)
  analise/    Agregador (médias por episódio), GraficoSvg (gráficos), VerificacaoModelo
mapas/        ambienteA.txt (treino), ambienteB.txt e ambienteC.txt (generalização)
scripts/      experimentos.sh (protocolo completo), teste_robustez.sh (sessões e callback)
resultados/   CSVs dos experimentos, resumos, marcadores exportados e gráficos SVG
dados_memoria/ marcadores aprendidos no treino (arquivos .ser do ServidorMemoria)
logs/         saídas dos processos (criada ao executar os scripts)
```

## Compilação

Na raiz do projeto (Git Bash, Linux ou macOS):

```bash
javac -encoding UTF-8 -d bin $(find src -name '*.java')
```

No PowerShell do Windows, uma alternativa equivalente:

```powershell
javac -encoding UTF-8 -d bin (Get-ChildItem -Recurse src -Filter *.java).FullName
```

## Ordem de inicialização dos processos

Cada processo é uma JVM separada e pode rodar em uma máquina diferente. O primeiro servidor a
subir cria o RMI Registry na porta informada; os demais reutilizam o existente
(`RegistroUtil.obterOuCriar`).

| # | Processo | Comando de exemplo |
|---|----------|--------------------|
| 1 | ServidorMemoria | `java -cp bin memoria.ServidorMemoria --porta 1099 --dir dados_memoria` |
| 2 | ServidorAmbiente | `java -cp bin ambiente.ServidorAmbiente --porta 1099 --mapa mapas/ambienteA.txt --nome Ambiente` |
| 3 | Monitor | `java -cp bin monitor.Monitor --host localhost --porta 1099 --nome Ambiente --modo emocoes` |
| 4 | Robô | `java -cp bin robo.Robo --host localhost --porta 1099 --ambiente Ambiente --id robo1 --episodios 30 --semente 1 --salvar A_EGO_s1 --csv resultados/treino.csv` |

O servidor de memória só é necessário quando o robô usa `--salvar` ou `--carregar`.
O monitor pode ser iniciado e encerrado a qualquer momento, sem afetar o robô.

Para levar o aprendizado a outro ambiente (ex.: ambiente B registrado como `AmbienteB`):

```bash
java -cp bin ambiente.ServidorAmbiente --mapa mapas/ambienteB.txt --nome AmbienteB
java -cp bin robo.Robo --ambiente AmbienteB --id robo2 --episodios 1 --semente 1 --carregar A_EGO_s1
```

### Em máquinas diferentes

Todo processo que **exporta** objetos remotos deve informar o IP da própria máquina, com
`-Djava.rmi.server.hostname=<IP>` ou com o parâmetro equivalente `--hostname <IP>`:

```bash
# máquina 192.168.0.10: ambiente
java -cp bin ambiente.ServidorAmbiente --hostname 192.168.0.10 --mapa mapas/ambienteA.txt
# máquina 192.168.0.20: monitor (recebe callbacks, por isso também precisa do próprio IP)
java -cp bin monitor.Monitor --hostname 192.168.0.20 --host 192.168.0.10 --nome Ambiente
# máquina 192.168.0.30: memória e robô
java -cp bin memoria.ServidorMemoria --hostname 192.168.0.30
java -cp bin robo.Robo --host 192.168.0.10 --ambiente Ambiente --id grupo --memoria-host 192.168.0.30 --carregar A_EGO_s1
```

Se houver firewall, é possível fixar as portas dos objetos exportados com `--porta-objeto`
(servidores) e `--porta-callback` (monitor), além da porta 1099 do Registry.

### Dia do laboratório (servidor do professor)

O robô não depende de nada do servidor do grupo: basta apontar para o host do professor.

```bash
java -cp bin memoria.ServidorMemoria --dir dados_memoria          # contém os marcadores do treino
java -cp bin robo.Robo --host <IP_PROFESSOR> --ambiente Ambiente --id <grupo>_ingenuo --episodios 1 --semente 1 --csv resultados/lab_ingenuo.csv
java -cp bin robo.Robo --host <IP_PROFESSOR> --ambiente Ambiente --id <grupo>_treinado --episodios 1 --semente 1 --carregar A_EGO_s1 --memoria-host localhost --csv resultados/lab_carregado.csv
```

## Parâmetros

| Processo | Parâmetro | Padrão | Descrição |
|----------|-----------|--------|-----------|
| todos | `--porta` | 1099 | porta do RMI Registry |
| todos | `--hostname` | — | IP anunciado nos stubs (`java.rmi.server.hostname`) |
| ServidorAmbiente | `--mapa` | `mapas/ambienteA.txt` | arquivo do mapa |
| ServidorAmbiente | `--nome` | `Ambiente` | nome no Registry (permite vários ambientes) |
| ServidorAmbiente | `--verboso` | — | imprime todos os eventos no servidor |
| ServidorMemoria | `--dir` / `--nome` | `dados_memoria` / `MemoriaSomatica` | pasta dos arquivos `.ser` e nome no Registry |
| Monitor | `--host` / `--nome` | `localhost` / `Ambiente` | onde está o ambiente; `--nome` aceita lista: `AmbienteA,AmbienteB` |
| Monitor | `--modo` | `emocoes` | `completo` (todos os eventos), `emocoes` (mudanças de emoção, colisões, pedras), `resumo` (fim de episódio) |
| Monitor | `--robo` | — | acompanha apenas um idRobo |
| Monitor | `--atraso` | 0 | atraso artificial por evento (simula monitor lento) |
| Robô | `--host` / `--ambiente` / `--id` | `localhost` / `Ambiente` / `robo1` | servidor, nome do ambiente e idRobo |
| Robô | `--episodios` / `--semente` | 30 / aleatória | quantidade de episódios e semente do gerador aleatório |
| Robô | `--representacao` | `EGO` | codificação da situação: `EGO`, `SENS` ou `ABS` |
| Robô | `--carregar` / `--salvar` | — | chave dos marcadores no ServidorMemoria |
| Robô | `--memoria-host` / `--memoria-porta` / `--memoria-nome` | mesmos do ambiente / `MemoriaSomatica` | localização do ServidorMemoria |
| Robô | `--csv` / `--condicao` | — / `ingenuo` ou `carregado` | arquivo de resultados por episódio e rótulo da condição |
| Robô | `--marcadores-csv` / `--mostrar-marcadores` | — | exporta / imprime a tabela de marcadores ao final |
| Robô | `--verboso` / `--atraso` | — / 0 | imprime cada passo / pausa (ms) entre passos, útil para demonstração |

## Experimentos

```bash
bash scripts/experimentos.sh      # ~3 min: compila, sobe os 4 processos, treina e testa
bash scripts/teste_robustez.sh    # sessões independentes, monitor lento e monitor que cai
java -cp bin analise.VerificacaoModelo   # reproduz o exemplo numérico da Seção 7.4
```

O script de experimentos executa, para cada representação (`EGO`, `SENS`, `ABS`) e para 10
sementes, 30 episódios de treino no ambiente A, salvando os marcadores no ServidorMemoria.
Em seguida, nos ambientes B e C, compara o robô ingênuo com o que carrega os marcadores de A
(mesma semente nos dois, 10 episódios cada). Saídas:

- `resultados/treino/A_<REP>_s<N>.csv` e `resultados/generalizacao/<AMB>_<REP>_<condicao>_s<N>.csv`:
  um episódio por linha (episódio, passos, colisões, cobertura, pedras, revisitas, energia final,
  motivo de término e contagem de emoções). Passos, colisões, cobertura e pedras vêm de
  `encerrarEpisodio` (verdade do servidor).
- `resultados/resumos/*.csv`: média e desvio-padrão por episódio entre as sementes;
  `resultados/resumo_console.txt`: as mesmas tabelas em texto.
- `resultados/marcadores/A_<REP>_s<N>.csv`: tabela de marcadores aprendida em A.
- `resultados/graficos/*.svg`: curvas por episódio (abrem no navegador).
- `logs/monitor.log`: eventos recebidos por callback, com as mudanças de emoção.

## Modelo do robô (resumo)

- **Corpo:** energia E, integridade I e tédio T (faixa 0 a 100; pontos de ajuste 100, 100 e 0).
  Impulso `D = 1,0(100-E)/100 + 1,5(100-I)/100 + 1,0 T/100`; bem-estar = -D;
  recompensa `r = D_antes - D_depois` (vem do corpo, não de pontuação externa).
- **Emoções** (avaliadas após cada ação, nesta prioridade): MEDO, ANGÚSTIA, ALEGRIA, TÉDIO e CALMA.
  Cada uma define a temperatura da escolha softmax e a intensidade da marca (taxa de
  aprendizado); TÉDIO e ANGÚSTIA também ativam a busca deliberada na memória de locais.
- **Decisão em camadas:** reflexo (RECOLHER se há pedra) → deliberação (busca em largura até a
  célula livre não visitada mais próxima) → marcadores somáticos (softmax sobre M(s,a)).
- **Aprendizado:** `M(s,a) ← M(s,a) + α[r + 0,9·max M(s',a') - M(s,a)]`.
- **Situação (chave dos marcadores):** representação egocêntrica `EGO`, por exemplo `F# Dn Ev A#`
  (obstáculo, livre nova ou livre visitada em cada direção relativa). `SENS` e `ABS` existem para
  comparação no teste de generalização.

Nenhuma regra do tipo "não avance contra obstáculos" está programada: o robô aprende a evitar
colisões porque elas pioram a integridade e a energia do corpo. O robô não lê o arquivo do mapa;
tudo o que ele sabe do mundo chega por `iniciarEpisodio`, `lerSensores` e `executar`.

Mais detalhes, números dos experimentos e a correspondência entre a teoria e o código estão
no relatório (`Relatorio_Robo_Homeostatico.pdf`).
