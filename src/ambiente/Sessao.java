package ambiente;

import comum.Acao;
import comum.Direcao;
import comum.LeituraSensores;
import comum.Pose;
import comum.RelatorioEpisodio;
import comum.ResultadoAcao;

/**
 * Sessão de UM robô (identificada por idRobo) no servidor de ambiente.
 * Cada sessão tem sua própria cópia das pedras e sua própria pose, de modo que
 * robôs diferentes no mesmo servidor não interferem um no outro.
 *
 * Concorrência: o RMI pode atender chamadas do mesmo robô em threads diferentes,
 * por isso todo acesso ao estado passa por métodos synchronized (monitor do objeto).
 */
final class Sessao {

    /** O servidor encerra o episódio após este número de passos. */
    static final int LIMITE_PASSOS = 400;

    /** Retrato do que aconteceu em executar(), usado para montar o evento do monitor. */
    static final class Desfecho {
        final ResultadoAcao resultado;
        final int episodio;
        final int passo;
        final Pose pose;

        Desfecho(ResultadoAcao resultado, int episodio, int passo, Pose pose) {
            this.resultado = resultado;
            this.episodio = episodio;
            this.passo = passo;
            this.pose = pose;
        }
    }

    private final String idRobo;
    private final Mapa mapa;

    private boolean[][] pedras;
    private boolean[][] visitadas;
    private int linha;
    private int coluna;
    private Direcao orientacao;
    private int episodio;
    private int passos;
    private int colisoes;
    private int pedrasRecolhidas;
    private int celulasVisitadas;
    private boolean ativa;

    Sessao(String idRobo, Mapa mapa) {
        this.idRobo = idRobo;
        this.mapa = mapa;
        reiniciar(0);      // estado válido desde a criação
        ativa = false;
    }

    /** Cria/reinicia o episódio: pedras repostas e robô na pose inicial. Devolve true se havia episódio em andamento. */
    synchronized boolean reiniciar(int numeroEpisodio) {
        boolean interrompido = ativa;
        int n = mapa.dimensao();
        pedras = mapa.copiaPedras();
        visitadas = new boolean[n][n];
        Pose p = mapa.inicio();
        linha = p.linha;
        coluna = p.coluna;
        orientacao = p.orientacao;
        visitadas[linha][coluna] = true;
        celulasVisitadas = 1;
        episodio = numeroEpisodio;
        passos = 0;
        colisoes = 0;
        pedrasRecolhidas = 0;
        ativa = true;
        return interrompido;
    }

    synchronized Pose pose() {
        return new Pose(linha, coluna, orientacao);
    }

    synchronized int episodio() { return episodio; }
    synchronized int passos() { return passos; }

    /** Sensores relativos à orientação atual. Não consome passo. */
    synchronized LeituraSensores ler() {
        return new LeituraSensores(
                obstaculoNa(orientacao),
                obstaculoNa(orientacao.direita()),
                obstaculoNa(orientacao.esquerda()),
                obstaculoNa(orientacao.oposta()),
                pedras[linha][coluna]);
    }

    private boolean obstaculoNa(Direcao d) {
        return mapa.ehObstaculo(linha + d.dLinha, coluna + d.dColuna);
    }

    /** Aplica a ação segundo as regras da Seção 4.2 do enunciado e conta um passo. */
    synchronized Desfecho executar(Acao acao) {
        if (passos >= LIMITE_PASSOS) {
            ResultadoAcao r = new ResultadoAcao(false, false, false, true,
                    "limite de " + LIMITE_PASSOS + " passos já atingido");
            return new Desfecho(r, episodio, passos, pose());
        }
        passos++;
        boolean moveu = false, colidiu = false, recolheu = false;
        String msg;
        if (acao == Acao.RECOLHER) {
            if (pedras[linha][coluna]) {
                pedras[linha][coluna] = false;
                pedrasRecolhidas++;
                recolheu = true;
                msg = "pedra recolhida em (" + linha + "," + coluna + ")";
            } else {
                msg = "RECOLHER sem pedra em (" + linha + "," + coluna + ")";
            }
        } else {
            // Gira para a direção relativa pedida e tenta avançar uma célula.
            orientacao = orientacao.aplicar(acao);
            int nl = linha + orientacao.dLinha;
            int nc = coluna + orientacao.dColuna;
            if (mapa.ehObstaculo(nl, nc)) {
                colidiu = true;
                colisoes++;
                msg = acao + " -> colisão em (" + linha + "," + coluna + ") voltado a " + orientacao;
            } else {
                linha = nl;
                coluna = nc;
                moveu = true;
                if (!visitadas[linha][coluna]) {
                    visitadas[linha][coluna] = true;
                    celulasVisitadas++;
                }
                msg = acao + " -> (" + linha + "," + coluna + ") " + orientacao;
            }
        }
        boolean limite = passos >= LIMITE_PASSOS;
        if (limite) msg += " | limite de passos atingido";
        return new Desfecho(new ResultadoAcao(moveu, colidiu, recolheu, limite, msg), episodio, passos, pose());
    }

    /** Fecha o episódio e devolve as métricas reais (verdade-terreno). */
    synchronized RelatorioEpisodio encerrar() {
        ativa = false;
        return new RelatorioEpisodio(episodio, passos, colisoes, celulasVisitadas,
                mapa.celulasLivres(), pedrasRecolhidas, mapa.totalPedras());
    }

    String idRobo() { return idRobo; }
}
