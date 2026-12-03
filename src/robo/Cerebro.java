package robo;

import comum.Acao;
import comum.LeituraSensores;
import comum.MarcadoresSomaticos;

import java.util.Random;

/**
 * Cérebro do robô: decisão em três camadas e aprendizado dos marcadores somáticos.
 *
 * Decisão:
 *  1. Reflexo (inato): sensor de barriga P ativo -> RECOLHER.
 *  2. Deliberação (self autobiográfico): se a emoção motiva busca (tédio/angústia)
 *     e não há vizinho livre novo, segue a rota da memória de locais até a célula
 *     livre não visitada mais próxima.
 *  3. Marcadores somáticos: escolhe entre FRENTE, DIREITA, ESQUERDA e TRAS com
 *     probabilidade proporcional a exp(M(s,a)/tau) (softmax), com tau dado pela emoção.
 *
 * Aprendizado (hipótese do marcador somático), por diferença temporal:
 *     M(s,a) <- M(s,a) + alfa [ r + gama max_a' M(s',a') - M(s,a) ]
 * em que r é a variação do bem-estar do corpo. Nenhuma regra do tipo "não avance
 * contra obstáculos" é programada: ela surge porque colidir piora o corpo.
 */
public class Cerebro {

    public static final double GAMA = 0.9;

    public enum Camada { REFLEXO, DELIBERACAO, MARCADOR }

    /** Ação escolhida e a camada que a escolheu. */
    public static final class Decisao {
        public final Acao acao;
        public final Camada camada;

        Decisao(Acao acao, Camada camada) {
            this.acao = acao;
            this.camada = camada;
        }
    }

    private final MarcadoresSomaticos marcadores;
    private final Random aleatorio;

    public Cerebro(MarcadoresSomaticos marcadores, Random aleatorio) {
        this.marcadores = marcadores;
        this.aleatorio = aleatorio;
    }

    public MarcadoresSomaticos marcadores() {
        return marcadores;
    }

    public Decisao decidir(String situacao, LeituraSensores leitura, MemoriaLocais memoria, Emocao emocao) {
        // 1. Reflexo inato
        if (leitura.pedra) {
            return new Decisao(Acao.RECOLHER, Camada.REFLEXO);
        }
        // 2. Deliberação guiada pela memória de locais
        if (emocao.motivaBusca && !memoria.existeVizinhoNovo()) {
            Acao rota = memoria.rotaParaNaoVisitada();
            if (rota != null) return new Decisao(rota, Camada.DELIBERACAO);
        }
        // 3. Marcadores somáticos enviesando a escolha
        double[] p = probabilidades(marcadores.valores(situacao), emocao.temperatura);
        double sorteio = aleatorio.nextDouble();
        double acumulado = 0;
        for (int i = 0; i < p.length; i++) {
            acumulado += p[i];
            if (sorteio < acumulado) return new Decisao(Acao.MOVIMENTOS[i], Camada.MARCADOR);
        }
        return new Decisao(Acao.MOVIMENTOS[p.length - 1], Camada.MARCADOR);
    }

    /**
     * Atualiza o marcador do par (situação, ação) com a recompensa sentida pelo corpo.
     * @param terminal se o episódio terminou após a ação (sem valor futuro)
     * @param alfa     taxa de aprendizado (modulada pela emoção sentida)
     */
    public void aprender(String situacao, Acao acao, double recompensa, String proxima,
                         boolean terminal, double alfa) {
        if (!acao.ehMovimento()) return;    // RECOLHER é reflexo, não tem marcador
        double[] m = marcadores.valores(situacao);
        int i = acao.ordinal();             // FRENTE..TRAS coincidem com Acao.MOVIMENTOS
        double futuro = terminal ? 0.0 : GAMA * marcadores.melhorValor(proxima);
        m[i] += alfa * (recompensa + futuro - m[i]);
    }

    /** Softmax numericamente estável: P(a) = exp(M(a)/tau) / soma. */
    public static double[] probabilidades(double[] valores, double tau) {
        double max = Double.NEGATIVE_INFINITY;
        for (double v : valores) max = Math.max(max, v);
        double[] p = new double[valores.length];
        double soma = 0;
        for (int i = 0; i < valores.length; i++) {
            p[i] = Math.exp((valores[i] - max) / tau);
            soma += p[i];
        }
        for (int i = 0; i < p.length; i++) p[i] /= soma;
        return p;
    }
}
