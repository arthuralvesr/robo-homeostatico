package robo;

/**
 * Avalia a emoção a partir do estado do corpo e do acontecimento recente
 * (self central: "bati e doeu"). Chamado após cada ação, em ordem de prioridade.
 */
public class SistemaEmocional {

    public static final double LIMIAR_INTEGRIDADE = 60.0;
    public static final double LIMIAR_ENERGIA = 25.0;
    public static final double LIMIAR_ALEGRIA = 0.15;
    public static final double LIMIAR_TEDIO = 50.0;

    /**
     * @param corpo       estado do corpo depois da ação
     * @param colidiu     se a ação acabou de causar colisão
     * @param recompensa  redução do impulso no passo (r = D_antes - D_depois)
     */
    public Emocao avaliar(Corpo corpo, boolean colidiu, double recompensa) {
        if (colidiu || corpo.integridade() < LIMIAR_INTEGRIDADE) return Emocao.MEDO;
        if (corpo.energia() < LIMIAR_ENERGIA) return Emocao.ANGUSTIA;
        if (recompensa > LIMIAR_ALEGRIA) return Emocao.ALEGRIA;
        if (corpo.tedio() >= LIMIAR_TEDIO) return Emocao.TEDIO;
        return Emocao.CALMA;
    }
}
