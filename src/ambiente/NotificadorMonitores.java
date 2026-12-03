package ambiente;

import comum.EventoRobo;
import comum.MonitorRemoto;

import java.rmi.RemoteException;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Entrega de eventos aos monitores por callback RMI, SEM bloquear o robô.
 *
 * Cada monitor registrado ganha um "canal": uma fila limitada atendida por uma
 * única thread própria. Assim:
 *  - executar() apenas enfileira o evento e retorna imediatamente;
 *  - a ordem dos eventos é preservada para cada monitor (uma thread por canal);
 *  - um monitor lento só atrasa o próprio canal; se a fila encher, os eventos
 *    mais antigos daquele monitor são descartados;
 *  - um monitor que caiu (RemoteException) é removido da lista.
 *
 * A lista de monitores é um ConcurrentHashMap, seguro entre as threads do RMI.
 */
final class NotificadorMonitores {

    private static final int CAPACIDADE_FILA = 5000;

    private final ConcurrentHashMap<MonitorRemoto, Canal> canais = new ConcurrentHashMap<MonitorRemoto, Canal>();
    private final AtomicInteger contadorCanais = new AtomicInteger();

    void registrar(MonitorRemoto monitor) {
        if (monitor == null) return;
        if (canais.containsKey(monitor)) return;
        Canal novo = new Canal(monitor, contadorCanais.incrementAndGet());
        Canal anterior = canais.putIfAbsent(monitor, novo);
        if (anterior != null) {
            novo.fechar();
        } else {
            log("monitor #" + novo.numero + " registrado (" + canais.size() + " ativo(s))");
        }
    }

    void remover(MonitorRemoto monitor) {
        if (monitor == null) return;
        Canal c = canais.remove(monitor);
        if (c != null) {
            c.fechar();
            log("monitor #" + c.numero + " removido (" + canais.size() + " ativo(s))");
        }
    }

    /** Enfileira o evento para todos os monitores. Nunca bloqueia. */
    void publicar(EventoRobo evento) {
        for (Canal c : canais.values()) {
            c.enviar(evento);
        }
    }

    int quantidade() {
        return canais.size();
    }

    private static void log(String msg) {
        System.out.println("[Ambiente] " + msg);
    }

    /** Fila + thread dedicada a um único monitor. */
    private final class Canal {
        final MonitorRemoto monitor;
        final int numero;
        final ThreadPoolExecutor executor;
        final AtomicInteger descartados = new AtomicInteger();
        volatile boolean fechado;

        Canal(MonitorRemoto monitor, final int numero) {
            this.monitor = monitor;
            this.numero = numero;
            ThreadFactory fabrica = new ThreadFactory() {
                @Override
                public Thread newThread(Runnable r) {
                    Thread t = new Thread(r, "callback-monitor-" + numero);
                    t.setDaemon(true);
                    return t;
                }
            };
            // Política "descarta o mais antigo": a fila nunca cresce sem limite.
            this.executor = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
                    new ArrayBlockingQueue<Runnable>(CAPACIDADE_FILA), fabrica,
                    new ThreadPoolExecutor.DiscardOldestPolicy() {
                        @Override
                        public void rejectedExecution(Runnable r, ThreadPoolExecutor e) {
                            int d = descartados.incrementAndGet();
                            if (d == 1 || d % 1000 == 0) {
                                log("monitor #" + Canal.this.numero + " lento: " + d + " evento(s) descartado(s)");
                            }
                            super.rejectedExecution(r, e);
                        }
                    });
        }

        void enviar(final EventoRobo evento) {
            if (fechado) return;
            try {
                executor.execute(new Runnable() {
                    @Override
                    public void run() {
                        entregar(evento);
                    }
                });
            } catch (RejectedExecutionException jaFechado) {
                // canal encerrado entre a verificação e o envio: ignora
            }
        }

        private void entregar(EventoRobo evento) {
            if (fechado) return;
            try {
                monitor.notificar(evento);            // chamada remota (callback)
            } catch (RemoteException e) {
                log("monitor #" + numero + " inacessível (" + e.getClass().getSimpleName() + "); removendo");
                remover(monitor);
            } catch (RuntimeException e) {
                log("monitor #" + numero + " lançou " + e + "; evento ignorado");
            }
        }

        void fechar() {
            fechado = true;
            executor.shutdownNow();
        }
    }
}
