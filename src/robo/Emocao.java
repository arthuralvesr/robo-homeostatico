package robo;

/**
 * Emoções do robô: programas de ação disparados pelo estado do corpo.
 * Cada emoção altera o comportamento de duas formas:
 *
 *  1. temperatura (tau) da escolha softmax: quanto menor, mais o robô segue os
 *     marcadores somáticos com rigor; quanto maior, mais ele varia/arrisca;
 *  2. intensidade da marca (taxa de aprendizado alfa): emoções intensas (medo e
 *     alegria) gravam o marcador com mais força do que estados neutros, como na
 *     ideia de que experiências emocionalmente marcantes são mais lembradas.
 *
 * Além disso, TEDIO e ANGUSTIA motivam a busca deliberada na memória de locais
 * (o tédio busca novidade; a angústia por falta de energia busca território
 * ainda não explorado, onde pode haver "alimento").
 *
 *   Emoção     Disparo (ordem de prioridade)   tau    alfa   busca deliberada
 *   MEDO       colidiu agora ou I < 60         0,05   0,7    não
 *   ANGUSTIA   E < 25                          0,05   0,5    sim
 *   ALEGRIA    r > 0,15                        0,10   0,7    não
 *   TEDIO      T >= 50                         0,30   0,5    sim
 *   CALMA      nenhuma das anteriores          0,10   0,5    não
 */
public enum Emocao {

    MEDO(0.05, 0.7, false),
    ANGUSTIA(0.05, 0.5, true),
    ALEGRIA(0.10, 0.7, false),
    TEDIO(0.30, 0.5, true),
    CALMA(0.10, 0.5, false);

    /** Temperatura da escolha softmax. */
    public final double temperatura;
    /** Taxa de aprendizado aplicada ao marcador do passo em que a emoção foi sentida. */
    public final double taxaAprendizado;
    /** Se true, autoriza a camada de deliberação (busca em largura na memória de locais). */
    public final boolean motivaBusca;

    Emocao(double temperatura, double taxaAprendizado, boolean motivaBusca) {
        this.temperatura = temperatura;
        this.taxaAprendizado = taxaAprendizado;
        this.motivaBusca = motivaBusca;
    }
}
