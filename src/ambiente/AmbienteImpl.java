package ambiente;

import comum.Acao;
import comum.AmbienteRemoto;
import comum.EstadoInterno;
import comum.EventoRobo;
import comum.LeituraSensores;
import comum.MonitorRemoto;
import comum.Pose;
import comum.RelatorioEpisodio;
import comum.ResultadoAcao;

import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Objeto remoto que implementa o contrato AmbienteRemoto.
 *
 * - Sessões: uma por idRobo, guardadas em ConcurrentHashMap (acesso seguro entre
 *   as threads que o RMI cria para atender as chamadas).
 * - Callback: cada evento é repassado aos monitores pelo NotificadorMonitores,
 *   que enfileira e entrega em segundo plano (não bloqueia o robô).
 */
public class AmbienteImpl extends UnicastRemoteObject implements AmbienteRemoto {

    private static final long serialVersionUID = 1L;

    private final Mapa mapa;
    private final ConcurrentHashMap<String, Sessao> sessoes = new ConcurrentHashMap<String, Sessao>();
    private final NotificadorMonitores notificador = new NotificadorMonitores();
    private final boolean verboso;

    public AmbienteImpl(Mapa mapa, int portaObjeto, boolean verboso) throws RemoteException {
        super(portaObjeto);
        this.mapa = mapa;
        this.verboso = verboso;
    }

    @Override
    public String nome() {
        return mapa.nome();
    }

    @Override
    public Pose iniciarEpisodio(String idRobo, int episodio) throws RemoteException {
        validarId(idRobo);
        Sessao s = sessoes.get(idRobo);
        if (s == null) {
            Sessao nova = new Sessao(idRobo, mapa);
            s = sessoes.putIfAbsent(idRobo, nova);
            if (s == null) {
                s = nova;
                log("nova sessão '" + idRobo + "' (" + sessoes.size() + " sessão(ões))");
            }
        }
        boolean interrompido = s.reiniciar(episodio);
        if (interrompido) {
            // Proteção mínima para o caso de dois processos usarem o mesmo idRobo.
            log("AVISO: sessão '" + idRobo + "' reiniciada com episódio ainda aberto"
                    + " (idRobo duplicado ou robô que caiu)");
        }
        Pose p = s.pose();
        publicar(idRobo, episodio, 0, EventoRobo.Tipo.INICIO_EPISODIO, "início em " + p, null);
        return p;
    }

    @Override
    public LeituraSensores lerSensores(String idRobo) throws RemoteException {
        return sessao(idRobo).ler();
    }

    @Override
    public ResultadoAcao executar(String idRobo, Acao acao) throws RemoteException {
        if (acao == null) throw new RemoteException("Ação nula");
        Sessao s = sessao(idRobo);
        Sessao.Desfecho d = s.executar(acao);
        ResultadoAcao r = d.resultado;
        EventoRobo.Tipo tipo;
        if (r.colidiu) tipo = EventoRobo.Tipo.COLISAO;
        else if (acao == Acao.RECOLHER) tipo = EventoRobo.Tipo.PEDRA;
        else tipo = EventoRobo.Tipo.MOVIMENTO;
        publicar(idRobo, d.episodio, d.passo, tipo, r.mensagem, null);
        return r;
    }

    @Override
    public void publicarEstado(String idRobo, EstadoInterno estado) throws RemoteException {
        Sessao s = sessao(idRobo);
        publicar(idRobo, s.episodio(), s.passos(), EventoRobo.Tipo.ESTADO, "estado interno", estado);
    }

    @Override
    public RelatorioEpisodio encerrarEpisodio(String idRobo) throws RemoteException {
        Sessao s = sessao(idRobo);
        RelatorioEpisodio rel = s.encerrar();
        publicar(idRobo, rel.episodio, rel.passos, EventoRobo.Tipo.FIM_EPISODIO, rel.toString(), null);
        log("[" + idRobo + "] " + rel);
        return rel;
    }

    @Override
    public void registrarMonitor(MonitorRemoto monitor) {
        notificador.registrar(monitor);
    }

    @Override
    public void removerMonitor(MonitorRemoto monitor) {
        notificador.remover(monitor);
    }

    // ------------------------------------------------------------------ auxiliares

    private Sessao sessao(String idRobo) throws RemoteException {
        validarId(idRobo);
        Sessao s = sessoes.get(idRobo);
        if (s == null) {
            throw new RemoteException("Sessão '" + idRobo + "' inexistente: chame iniciarEpisodio antes");
        }
        return s;
    }

    private static void validarId(String idRobo) throws RemoteException {
        if (idRobo == null || idRobo.trim().isEmpty()) {
            throw new RemoteException("idRobo não pode ser vazio");
        }
    }

    private void publicar(String idRobo, int episodio, int passo, EventoRobo.Tipo tipo,
                          String descricao, EstadoInterno estado) {
        EventoRobo ev = new EventoRobo(idRobo, mapa.nome(), episodio, passo, tipo, descricao, estado);
        if (verboso) System.out.println(ev);
        notificador.publicar(ev);
    }

    private static void log(String msg) {
        System.out.println("[Ambiente] " + msg);
    }
}
