package robo;

import comum.RelatorioEpisodio;

import java.util.EnumMap;

/**
 * Resultado de um episódio: métricas reais do servidor (RelatorioEpisodio)
 * somadas ao que só o robô conhece (corpo final, emoções, camadas de decisão).
 */
public class ResultadoEpisodio {

    public enum Motivo { COBERTURA_COMPLETA, ENERGIA_ESGOTADA, LIMITE_PASSOS }

    public RelatorioEpisodio relatorio;
    public Motivo motivo;
    public int revisitas;
    public double energiaFinal;
    public double integridadeFinal;
    public double tedioFinal;
    public double recompensaTotal;
    public double somaBemEstar;
    public int passosRobo;
    public final EnumMap<Emocao, Integer> emocoes = new EnumMap<Emocao, Integer>(Emocao.class);
    public final EnumMap<Cerebro.Camada, Integer> camadas = new EnumMap<Cerebro.Camada, Integer>(Cerebro.Camada.class);
    public int situacoesConhecidas;

    public ResultadoEpisodio() {
        for (Emocao e : Emocao.values()) emocoes.put(e, 0);
        for (Cerebro.Camada c : Cerebro.Camada.values()) camadas.put(c, 0);
    }

    void contar(Emocao e) { emocoes.put(e, emocoes.get(e) + 1); }
    void contar(Cerebro.Camada c) { camadas.put(c, camadas.get(c) + 1); }

    public double bemEstarMedio() {
        return passosRobo == 0 ? 0 : somaBemEstar / passosRobo;
    }

    @Override
    public String toString() {
        return String.format(java.util.Locale.US,
                "%s | revisitas=%d E=%.0f I=%.0f T=%.0f motivo=%s | medo=%d angústia=%d alegria=%d tédio=%d calma=%d",
                relatorio, revisitas, energiaFinal, integridadeFinal, tedioFinal, motivo,
                emocoes.get(Emocao.MEDO), emocoes.get(Emocao.ANGUSTIA), emocoes.get(Emocao.ALEGRIA),
                emocoes.get(Emocao.TEDIO), emocoes.get(Emocao.CALMA));
    }
}
