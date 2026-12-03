package robo;

import comum.Acao;
import comum.EstadoInterno;
import comum.ResultadoAcao;

/**
 * Corpo homeostático do robô (o "proto-self" de Damásio): três variáveis com
 * ponto de ajuste e faixa [0, 100], alteradas pelas consequências das ações.
 *
 *   Variável      Ponto de ajuste   Eventos
 *   Energia E     100               -1 por ação; -1 extra na colisão; +15 ao recolher pedra
 *   Integridade I 100               -25 na colisão; +2 a cada passo sem colisão
 *   Tédio T       0                 -30 ao entrar em célula nova; +10 ao entrar em célula já visitada
 *
 * O impulso D mede a distância à homeostase; o bem-estar é -D e a recompensa
 * de um passo é a redução do impulso (r = D_antes - D_depois). Ou seja, a
 * recompensa vem do próprio corpo, e não de uma pontuação externa.
 */
public class Corpo {

    public static final double MINIMO = 0.0;
    public static final double MAXIMO = 100.0;

    public static final double AJUSTE_ENERGIA = 100.0;
    public static final double AJUSTE_INTEGRIDADE = 100.0;
    public static final double AJUSTE_TEDIO = 0.0;

    /** Pesos do impulso: a integridade pesa mais porque o dano físico ameaça a sobrevivência. */
    public static final double PESO_ENERGIA = 1.0;
    public static final double PESO_INTEGRIDADE = 1.5;
    public static final double PESO_TEDIO = 1.0;

    public static final double CUSTO_ACAO = 1.0;
    public static final double CUSTO_EXTRA_COLISAO = 1.0;
    public static final double GANHO_PEDRA = 15.0;
    public static final double DANO_COLISAO = 25.0;
    public static final double RECUPERACAO_INTEGRIDADE = 2.0;
    public static final double ALIVIO_NOVIDADE = 30.0;
    public static final double TEDIO_REVISITA = 10.0;

    private double energia;
    private double integridade;
    private double tedio;

    public Corpo() {
        reiniciar();
    }

    /** Início de episódio: corpo em homeostase. */
    public void reiniciar() {
        energia = AJUSTE_ENERGIA;
        integridade = AJUSTE_INTEGRIDADE;
        tedio = AJUSTE_TEDIO;
    }

    /** Define o estado diretamente (usado na verificação do exemplo numérico). */
    public void definir(double energia, double integridade, double tedio) {
        this.energia = limitar(energia);
        this.integridade = limitar(integridade);
        this.tedio = limitar(tedio);
    }

    /**
     * Impulso: D = wE (100-E)/100 + wI (100-I)/100 + wT T/100.
     * Zero significa homeostase perfeita.
     */
    public double impulso() {
        return PESO_ENERGIA * (AJUSTE_ENERGIA - energia) / MAXIMO
             + PESO_INTEGRIDADE * (AJUSTE_INTEGRIDADE - integridade) / MAXIMO
             + PESO_TEDIO * (tedio - AJUSTE_TEDIO) / MAXIMO;
    }

    public double bemEstar() {
        return -impulso();
    }

    /**
     * O corpo "sente" as consequências da ação executada no ambiente.
     * @param celulaNova true se o robô entrou numa célula que a memória ainda não tinha visitado
     */
    public void sentir(Acao acao, ResultadoAcao resultado, boolean celulaNova) {
        energia -= CUSTO_ACAO;
        if (resultado.colidiu) {
            energia -= CUSTO_EXTRA_COLISAO;
            integridade -= DANO_COLISAO;
        } else {
            integridade += RECUPERACAO_INTEGRIDADE;
        }
        if (resultado.pedraRecolhida) {
            energia += GANHO_PEDRA;          // a pedra funciona como alimento
        }
        if (resultado.moveu) {
            tedio += celulaNova ? -ALIVIO_NOVIDADE : TEDIO_REVISITA;
        }
        energia = limitar(energia);
        integridade = limitar(integridade);
        tedio = limitar(tedio);
    }

    public boolean exausto() {
        return energia <= MINIMO;
    }

    public double energia() { return energia; }
    public double integridade() { return integridade; }
    public double tedio() { return tedio; }

    /** Copia as variáveis para o objeto publicado aos monitores. */
    public void preencher(EstadoInterno estado) {
        estado.variaveis.put("E", energia);
        estado.variaveis.put("I", integridade);
        estado.variaveis.put("T", tedio);
        estado.bemEstar = bemEstar();
    }

    private static double limitar(double v) {
        return Math.max(MINIMO, Math.min(MAXIMO, v));
    }
}
