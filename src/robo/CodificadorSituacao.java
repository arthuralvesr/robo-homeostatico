package robo;

import comum.Acao;
import comum.LeituraSensores;

/**
 * Codifica a situação percebida, que é a chave da tabela de marcadores somáticos.
 * Essa escolha decide o que o aprendizado consegue (ou não) levar para outro ambiente.
 *
 *  EGO  (padrão) egocêntrica: para cada direção relativa (F, D, E, A), o que há ali:
 *        '#' obstáculo/borda, 'n' célula livre nova, 'v' célula livre já visitada.
 *        Ex.: "F# Dn Ev A#". No máximo 3^4 = 81 situações. Não depende da posição
 *        no mapa, por isso pode valer em qualquer ambiente 6x6.
 *  SENS  apenas os quatro sensores de obstáculo. Ex.: "F1 D0 E0 A1" (16 situações).
 *        Aprende a evitar colisões, mas não distingue novidade de revisita.
 *  ABS   alocêntrica: posição e orientação absolutas. Ex.: "(2,3)N" (até 144 situações).
 *        Decora o mapa de treino; serve de contraste no teste de generalização.
 */
public class CodificadorSituacao {

    public enum Representacao { EGO, SENS, ABS }

    private static final char[] ROTULOS = { 'F', 'D', 'E', 'A' };

    private final Representacao representacao;

    public CodificadorSituacao(Representacao representacao) {
        this.representacao = representacao;
    }

    public Representacao representacao() {
        return representacao;
    }

    public String codificar(LeituraSensores leitura, MemoriaLocais memoria) {
        switch (representacao) {
            case ABS:
                return "(" + memoria.linha() + "," + memoria.coluna() + ")"
                        + memoria.orientacao().name().charAt(0);
            case SENS: {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < Acao.MOVIMENTOS.length; i++) {
                    if (i > 0) sb.append(' ');
                    sb.append(ROTULOS[i]).append(leitura.obstaculo(Acao.MOVIMENTOS[i]) ? '1' : '0');
                }
                return sb.toString();
            }
            case EGO:
            default: {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < Acao.MOVIMENTOS.length; i++) {
                    Acao rel = Acao.MOVIMENTOS[i];
                    if (i > 0) sb.append(' ');
                    char c;
                    if (leitura.obstaculo(rel)) c = '#';
                    else c = memoria.vizinhoVisitado(rel) ? 'v' : 'n';
                    sb.append(ROTULOS[i]).append(c);
                }
                return sb.toString();
            }
        }
    }
}
