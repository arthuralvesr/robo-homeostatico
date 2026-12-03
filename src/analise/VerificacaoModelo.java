package analise;

import comum.Acao;
import comum.MarcadoresSomaticos;
import comum.ResultadoAcao;
import robo.Cerebro;
import robo.Corpo;
import robo.Emocao;
import robo.SistemaEmocional;

import java.util.Locale;

/**
 * Reproduz, com as próprias classes do robô, o exemplo numérico da Seção 7.4 do
 * enunciado e os exercícios de preparação 2 e 5. Serve como teste do modelo
 * (não usa RMI). Uso: java -cp bin analise.VerificacaoModelo
 */
public class VerificacaoModelo {

    public static void main(String[] args) {
        Locale.setDefault(Locale.US);
        SistemaEmocional se = new SistemaEmocional();

        System.out.println("== Exemplo 7.4: E=80, I=100, T=40 ==");
        String[] nomes = { "célula nova", "célula visitada", "colisão" };
        ResultadoAcao[] res = {
            new ResultadoAcao(true, false, false, false, ""),
            new ResultadoAcao(true, false, false, false, ""),
            new ResultadoAcao(false, true, false, false, "")
        };
        boolean[] nova = { true, false, false };
        double rColisao = 0;
        for (int i = 0; i < 3; i++) {
            Corpo c = new Corpo();
            c.definir(80, 100, 40);
            double antes = c.impulso();
            c.sentir(Acao.FRENTE, res[i], nova[i]);
            double r = antes - c.impulso();
            Emocao e = se.avaliar(c, res[i].colidiu, r);
            System.out.printf("  %-16s D_antes=%.3f  corpo E=%.0f I=%.0f T=%.0f  D_depois=%.3f  r=%+.3f  emoção=%s%n",
                    nomes[i], antes, c.energia(), c.integridade(), c.tedio(), c.impulso(), r, e);
            if (i == 2) rColisao = r;
        }

        MarcadoresSomaticos m = new MarcadoresSomaticos("EGO");
        Cerebro cerebro = new Cerebro(m, new java.util.Random(0));
        cerebro.aprender("s", Acao.FRENTE, rColisao, "s2", false, 0.5);
        System.out.printf("  Atualização TD (alfa=0,5): M(s,FRENTE) = %.4f (esperado -0,1975)%n", m.valores("s")[0]);

        System.out.println("\n== Exercício 2: RECOLHER com E=70, I=90, T=20 ==");
        Corpo c = new Corpo();
        c.definir(70, 90, 20);
        double antes = c.impulso();
        c.sentir(Acao.RECOLHER, new ResultadoAcao(false, false, true, false, ""), false);
        System.out.printf("  D_antes=%.3f  corpo E=%.0f I=%.0f T=%.0f  D_depois=%.3f  r=%+.3f%n",
                antes, c.energia(), c.integridade(), c.tedio(), c.impulso(), antes - c.impulso());

        System.out.println("\n== Softmax (Seção 7.4 e exercício 5): M = (0,003; 0,435; 0,007; 0,039) ==");
        double[] valores = { 0.003, 0.435, 0.007, 0.039 };
        System.out.printf("  %-9s %5s %10s %10s %10s %10s%n", "emoção", "tau", "FRENTE", "DIREITA", "ESQUERDA", "TRAS");
        for (Emocao e : new Emocao[] { Emocao.CALMA, Emocao.TEDIO, Emocao.MEDO }) {
            double[] p = Cerebro.probabilidades(valores, e.temperatura);
            System.out.printf("  %-9s %5.2f %10.3f %10.3f %10.3f %10.3f%n", e, e.temperatura, p[0], p[1], p[2], p[3]);
        }
    }
}
