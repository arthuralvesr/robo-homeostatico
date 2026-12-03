package monitor;

import comum.EventoRobo;
import comum.MonitorRemoto;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Objeto remoto do monitor: o servidor de ambiente chama notificar() a cada evento (callback).
 *
 * Toda a saída é textual (eventos e tabelas de números). Três modos:
 *  - COMPLETO: imprime todos os eventos, inclusive o estado interno de cada passo;
 *  - EMOCOES : imprime início/fim, colisões, pedras e apenas as MUDANÇAS de emoção;
 *  - RESUMO  : imprime só o fim de cada episódio, com a tabela de emoções.
 *
 * notificar() é synchronized porque vários servidores (ou várias threads do mesmo
 * servidor) podem chamar o monitor ao mesmo tempo.
 */
public class MonitorImpl implements MonitorRemoto {

    public enum Modo { COMPLETO, EMOCOES, RESUMO }

    /** Contagens de um episódio de um robô, para a tabela final. */
    private static final class Estatistica {
        final Map<String, Integer> emocoes = new LinkedHashMap<String, Integer>();
        String ultimaEmocao;
        int colisoes;
        int pedras;
        double somaBemEstar;
        int estados;
    }

    private static final String[] ORDEM_EMOCOES = { "MEDO", "ANGUSTIA", "ALEGRIA", "TEDIO", "CALMA" };

    private final Modo modo;
    private final String filtroRobo;
    private final long atrasoMs;
    private final Map<String, Estatistica> estatisticas = new HashMap<String, Estatistica>();
    private long eventosRecebidos;

    /** @param atrasoMs atraso artificial por evento, para simular um monitor lento em testes */
    public MonitorImpl(Modo modo, String filtroRobo, long atrasoMs) {
        this.modo = modo;
        this.filtroRobo = filtroRobo;
        this.atrasoMs = atrasoMs;
    }

    @Override
    public synchronized void notificar(EventoRobo e) {
        if (filtroRobo != null && !filtroRobo.equals(e.idRobo)) return;
        eventosRecebidos++;
        if (atrasoMs > 0) {
            try { Thread.sleep(atrasoMs); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
        }
        String chave = e.idRobo + "|" + e.ambiente;
        Estatistica est = estatisticas.get(chave);

        switch (e.tipo) {
            case INICIO_EPISODIO:
                est = new Estatistica();
                estatisticas.put(chave, est);
                if (modo != Modo.RESUMO) System.out.println(e);
                break;
            case ESTADO:
                if (est == null) { est = new Estatistica(); estatisticas.put(chave, est); }
                String emo = e.estado != null ? e.estado.emocao : "?";
                Integer c = est.emocoes.get(emo);
                est.emocoes.put(emo, c == null ? 1 : c + 1);
                if (e.estado != null) { est.somaBemEstar += e.estado.bemEstar; est.estados++; }
                boolean mudou = !emo.equals(est.ultimaEmocao);
                est.ultimaEmocao = emo;
                if (modo == Modo.COMPLETO || (modo == Modo.EMOCOES && mudou)) {
                    System.out.println(prefixo(e) + (mudou ? "SENTIMENTO -> " : "estado      ") + e.estado);
                }
                break;
            case COLISAO:
                if (est != null) est.colisoes++;
                if (modo != Modo.RESUMO) System.out.println(e);
                break;
            case PEDRA:
                if (est != null && !e.descricao.startsWith("RECOLHER sem")) est.pedras++;
                if (modo != Modo.RESUMO) System.out.println(e);
                break;
            case MOVIMENTO:
                if (modo == Modo.COMPLETO) System.out.println(e);
                break;
            case FIM_EPISODIO:
                System.out.println(e);
                if (est != null) imprimirTabela(e, est);
                estatisticas.remove(chave);
                break;
            default:
                System.out.println(e);
        }
    }

    private static String prefixo(EventoRobo e) {
        return String.format("[%s|%s|ep%02d|p%03d] ", e.idRobo, e.ambiente, e.episodio, e.passo);
    }

    /** Tabela de números: distribuição das emoções sentidas no episódio. */
    private static void imprimirTabela(EventoRobo e, Estatistica est) {
        int total = 0;
        for (int v : est.emocoes.values()) total += v;
        StringBuilder cab = new StringBuilder("    emoção    ");
        StringBuilder qtd = new StringBuilder("    passos    ");
        StringBuilder pct = new StringBuilder("    %         ");
        for (String nome : ORDEM_EMOCOES) {
            Integer v = est.emocoes.get(nome);
            int n = v == null ? 0 : v;
            cab.append(String.format("%9s", nome));
            qtd.append(String.format("%9d", n));
            pct.append(String.format(Locale.US, "%9.1f", total == 0 ? 0.0 : 100.0 * n / total));
        }
        System.out.println(cab);
        System.out.println(qtd);
        System.out.println(pct);
        System.out.printf(Locale.US, "    bem-estar médio %.3f | colisões %d | pedras %d%n",
                est.estados == 0 ? 0.0 : est.somaBemEstar / est.estados, est.colisoes, est.pedras);
    }

    public synchronized long eventosRecebidos() {
        return eventosRecebidos;
    }
}
