package robo;

import comum.Acao;
import comum.Direcao;
import comum.LeituraSensores;
import comum.Pose;
import comum.ResultadoAcao;

import java.util.ArrayDeque;

/**
 * Memória de locais do robô (base do self autobiográfico) e odometria.
 *
 * O robô não conhece o mapa: conhece apenas a pose inicial e a dimensão da matriz.
 * A partir daí ele mesmo calcula sua posição (odometria) a cada ação e anota:
 *  - as células por onde já passou (visitadas);
 *  - o que os sensores revelaram das vizinhanças (LIVRE ou OBSTACULO).
 *
 * É reiniciada a cada episódio (os marcadores somáticos, não).
 */
public class MemoriaLocais {

    public enum Celula { DESCONHECIDA, LIVRE, OBSTACULO }

    private final int dimensao;
    private Celula[][] conhecimento;
    private boolean[][] visitada;
    private int linha;
    private int coluna;
    private Direcao orientacao;
    private int celulasVisitadas;
    private int revisitas;

    public MemoriaLocais(int dimensao) {
        this.dimensao = dimensao;
    }

    public void reiniciar(Pose inicial) {
        conhecimento = new Celula[dimensao][dimensao];
        for (Celula[] l : conhecimento) java.util.Arrays.fill(l, Celula.DESCONHECIDA);
        visitada = new boolean[dimensao][dimensao];
        linha = inicial.linha;
        coluna = inicial.coluna;
        orientacao = inicial.orientacao;
        conhecimento[linha][coluna] = Celula.LIVRE;
        visitada[linha][coluna] = true;
        celulasVisitadas = 1;
        revisitas = 0;
    }

    /** Anota o que os sensores revelam das quatro células vizinhas. */
    public void perceber(LeituraSensores leitura) {
        for (Acao rel : Acao.MOVIMENTOS) {
            Direcao d = orientacao.aplicar(rel);
            int l = linha + d.dLinha, c = coluna + d.dColuna;
            if (dentro(l, c)) {
                conhecimento[l][c] = leitura.obstaculo(rel) ? Celula.OBSTACULO : Celula.LIVRE;
            }
        }
    }

    /**
     * Odometria: aplica à pose estimada o efeito da ação.
     * Ações de movimento sempre giram; só avançam se o ambiente informar que moveu.
     * @return true se o robô entrou em uma célula ainda não visitada neste episódio
     */
    public boolean registrarAcao(Acao acao, ResultadoAcao resultado) {
        if (!acao.ehMovimento()) return false;
        orientacao = orientacao.aplicar(acao);
        if (resultado.colidiu) {
            int l = linha + orientacao.dLinha, c = coluna + orientacao.dColuna;
            if (dentro(l, c)) conhecimento[l][c] = Celula.OBSTACULO;
        }
        if (!resultado.moveu) return false;
        linha += orientacao.dLinha;
        coluna += orientacao.dColuna;
        conhecimento[linha][coluna] = Celula.LIVRE;
        if (visitada[linha][coluna]) {
            revisitas++;
            return false;
        }
        visitada[linha][coluna] = true;
        celulasVisitadas++;
        return true;
    }

    /** A célula vizinha na direção relativa já foi visitada? (false se fora da matriz) */
    public boolean vizinhoVisitado(Acao relativa) {
        Direcao d = orientacao.aplicar(relativa);
        int l = linha + d.dLinha, c = coluna + d.dColuna;
        return dentro(l, c) && visitada[l][c];
    }

    /** Há algum vizinho livre ainda não visitado? */
    public boolean existeVizinhoNovo() {
        for (Acao rel : Acao.MOVIMENTOS) {
            Direcao d = orientacao.aplicar(rel);
            int l = linha + d.dLinha, c = coluna + d.dColuna;
            if (dentro(l, c) && conhecimento[l][c] == Celula.LIVRE && !visitada[l][c]) return true;
        }
        return false;
    }

    /**
     * Deliberação (self autobiográfico): busca em largura, pelas células sabidamente
     * livres, até a célula livre e não visitada mais próxima.
     * @return a ação relativa do primeiro passo do caminho, ou null se não houver alvo
     */
    public Acao rotaParaNaoVisitada() {
        int[][] primeiroPasso = new int[dimensao][dimensao];   // direção (ordinal+1) do 1º passo
        ArrayDeque<int[]> fila = new ArrayDeque<int[]>();
        boolean[][] vista = new boolean[dimensao][dimensao];
        vista[linha][coluna] = true;
        fila.add(new int[] { linha, coluna });
        while (!fila.isEmpty()) {
            int[] atual = fila.poll();
            for (Direcao d : Direcao.values()) {
                int l = atual[0] + d.dLinha, c = atual[1] + d.dColuna;
                if (!dentro(l, c) || vista[l][c] || conhecimento[l][c] != Celula.LIVRE) continue;
                vista[l][c] = true;
                primeiroPasso[l][c] = (atual[0] == linha && atual[1] == coluna)
                        ? d.ordinal() + 1 : primeiroPasso[atual[0]][atual[1]];
                if (!visitada[l][c]) {
                    return orientacao.relativaPara(Direcao.values()[primeiroPasso[l][c] - 1]);
                }
                fila.add(new int[] { l, c });
            }
        }
        return null;
    }

    /**
     * Fronteira vazia: toda célula sabidamente livre já foi visitada. Como os sensores
     * revelam os quatro vizinhos de cada célula visitada, isso significa que toda a
     * região alcançável foi percorrida.
     */
    public boolean explorouTudo() {
        for (int l = 0; l < dimensao; l++)
            for (int c = 0; c < dimensao; c++)
                if (conhecimento[l][c] == Celula.LIVRE && !visitada[l][c]) return false;
        return true;
    }

    private boolean dentro(int l, int c) {
        return l >= 0 && c >= 0 && l < dimensao && c < dimensao;
    }

    public int linha() { return linha; }
    public int coluna() { return coluna; }
    public Direcao orientacao() { return orientacao; }
    public int celulasVisitadas() { return celulasVisitadas; }
    public int revisitas() { return revisitas; }
}
