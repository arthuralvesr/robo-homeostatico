package robo;

import comum.Acao;
import comum.AmbienteRemoto;
import comum.EstadoInterno;
import comum.LeituraSensores;
import comum.Pose;
import comum.ResultadoAcao;

import java.rmi.RemoteException;

/**
 * O robô homeostático: junta corpo, sistema emocional, memória de locais e cérebro,
 * e executa o ciclo de cada passo contra o ambiente remoto:
 *
 *   1. PERCEBER  lerSensores() e atualizar a memória de locais
 *   2. DECIDIR   reflexo / deliberação / marcadores (modulado pela emoção vigente)
 *   3. AGIR      executar(acao) no servidor de ambiente
 *   4. SENTIR    o corpo muda; calcula recompensa e nova emoção
 *   5. APRENDER  atualiza o marcador somático do par (situação, ação)
 *
 * Toda informação sobre o mundo chega SOMENTE pelos métodos do contrato.
 */
public class Agente {

    /** Salvaguarda local caso o servidor não sinalize o limite. */
    private static final int LIMITE_PASSOS = 400;

    private final String idRobo;
    private final AmbienteRemoto ambiente;
    private final Corpo corpo = new Corpo();
    private final SistemaEmocional sistemaEmocional = new SistemaEmocional();
    private final MemoriaLocais memoria = new MemoriaLocais(AmbienteRemoto.DIMENSAO);
    private final CodificadorSituacao codificador;
    private final Cerebro cerebro;
    private final boolean verboso;
    private final long atrasoMs;

    public Agente(String idRobo, AmbienteRemoto ambiente, CodificadorSituacao codificador,
                  Cerebro cerebro, boolean verboso, long atrasoMs) {
        this.idRobo = idRobo;
        this.ambiente = ambiente;
        this.codificador = codificador;
        this.cerebro = cerebro;
        this.verboso = verboso;
        this.atrasoMs = atrasoMs;
    }

    public ResultadoEpisodio executarEpisodio(int episodio) throws RemoteException {
        ResultadoEpisodio res = new ResultadoEpisodio();

        Pose inicial = ambiente.iniciarEpisodio(idRobo, episodio);
        corpo.reiniciar();
        memoria.reiniciar(inicial);       // memória de locais é por episódio
        Emocao emocao = Emocao.CALMA;
        publicar(emocao, 0.0);

        LeituraSensores leitura = ambiente.lerSensores(idRobo);
        memoria.perceber(leitura);
        String situacao = codificador.codificar(leitura, memoria);

        int passos = 0;
        while (true) {
            if (corpo.exausto()) { res.motivo = ResultadoEpisodio.Motivo.ENERGIA_ESGOTADA; break; }
            if (memoria.explorouTudo() && !leitura.pedra) {
                res.motivo = ResultadoEpisodio.Motivo.COBERTURA_COMPLETA; break;
            }
            if (passos >= LIMITE_PASSOS) { res.motivo = ResultadoEpisodio.Motivo.LIMITE_PASSOS; break; }

            // 2. DECIDIR (a emoção do passo anterior modula a decisão)
            Cerebro.Decisao decisao = cerebro.decidir(situacao, leitura, memoria, emocao);
            Acao acao = decisao.acao;
            res.contar(decisao.camada);

            // 3. AGIR
            double impulsoAntes = corpo.impulso();
            ResultadoAcao resultado = ambiente.executar(idRobo, acao);
            passos++;

            // 4. SENTIR
            boolean celulaNova = memoria.registrarAcao(acao, resultado);
            corpo.sentir(acao, resultado, celulaNova);
            double recompensa = impulsoAntes - corpo.impulso();
            emocao = sistemaEmocional.avaliar(corpo, resultado.colidiu, recompensa);
            res.contar(emocao);
            res.recompensaTotal += recompensa;
            res.somaBemEstar += corpo.bemEstar();

            // 1. PERCEBER (início do próximo ciclo, necessário para o valor futuro)
            leitura = ambiente.lerSensores(idRobo);
            memoria.perceber(leitura);
            String proxima = codificador.codificar(leitura, memoria);

            boolean terminal = corpo.exausto() || resultado.limiteAtingido
                    || (memoria.explorouTudo() && !leitura.pedra);

            // 5. APRENDER
            cerebro.aprender(situacao, acao, recompensa, proxima, terminal, emocao.taxaAprendizado);

            if (verboso) {
                System.out.printf(java.util.Locale.US,
                        "  p%03d %-8s %-11s s=[%s] -> %s | E=%.0f I=%.0f T=%.0f r=%+.3f %s%n",
                        passos, acao, decisao.camada, situacao, resultado.mensagem,
                        corpo.energia(), corpo.integridade(), corpo.tedio(), recompensa, emocao);
            }
            publicar(emocao, recompensa);
            situacao = proxima;

            if (resultado.limiteAtingido) { res.motivo = ResultadoEpisodio.Motivo.LIMITE_PASSOS; break; }
            pausar();
        }

        res.relatorio = ambiente.encerrarEpisodio(idRobo);
        res.passosRobo = passos;
        res.revisitas = memoria.revisitas();
        res.energiaFinal = corpo.energia();
        res.integridadeFinal = corpo.integridade();
        res.tedioFinal = corpo.tedio();
        res.situacoesConhecidas = cerebro.marcadores().tabela.size();
        return res;
    }

    /** Publica o estado interno (proto-self) para os monitores, via servidor de ambiente. */
    private void publicar(Emocao emocao, double recompensa) throws RemoteException {
        EstadoInterno estado = new EstadoInterno();
        corpo.preencher(estado);           // E, I, T e bem-estar (= -impulso)
        estado.emocao = emocao.name();
        estado.recompensa = recompensa;
        ambiente.publicarEstado(idRobo, estado);
    }

    private void pausar() {
        if (atrasoMs <= 0) return;
        try {
            Thread.sleep(atrasoMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
