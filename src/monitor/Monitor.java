package monitor;

import comum.AmbienteRemoto;
import comum.MonitorRemoto;
import util.Argumentos;

import java.rmi.NoSuchObjectException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.ArrayList;
import java.util.List;

/**
 * Processo 3: monitor. É ao mesmo tempo CLIENTE (faz lookup do ambiente e chama
 * registrarMonitor) e SERVIDOR (exporta um MonitorRemoto que o ambiente invoca).
 *
 * Uso:
 *   java -cp bin monitor.Monitor [--host localhost] [--porta 1099] [--nome Ambiente[,AmbienteB...]]
 *        [--modo completo|emocoes|resumo] [--robo idRobo] [--hostname IP] [--porta-callback 0]
 *        [--atraso ms]   (simula um monitor lento, para testar o callback não bloqueante)
 *
 * --nome aceita uma lista separada por vírgulas para acompanhar vários ambientes.
 * --hostname deve ser o IP desta máquina quando o ambiente estiver em outra máquina,
 * pois é para esse endereço que o servidor fará o callback.
 */
public class Monitor {

    public static void main(String[] args) throws Exception {
        Argumentos a = new Argumentos(args);
        a.aplicarHostnameRmi();

        String host = a.texto("host", "localhost");
        int porta = a.inteiro("porta", 1099);
        String[] nomes = a.texto("nome", AmbienteRemoto.NOME_PADRAO).split(",");
        MonitorImpl.Modo modo = MonitorImpl.Modo.valueOf(a.texto("modo", "emocoes").toUpperCase());
        String filtro = a.texto("robo", null);

        final MonitorImpl monitor = new MonitorImpl(modo, filtro, a.longo("atraso", 0));
        // Exporta ANTES de se registrar: só assim o servidor consegue chamá-lo.
        final MonitorRemoto stub = (MonitorRemoto) UnicastRemoteObject.exportObject(monitor,
                a.inteiro("porta-callback", 0));

        Registry registry = LocateRegistry.getRegistry(host, porta);
        final List<AmbienteRemoto> ambientes = new ArrayList<AmbienteRemoto>();
        for (String nome : nomes) {
            AmbienteRemoto amb = (AmbienteRemoto) registry.lookup(nome.trim());
            amb.registrarMonitor(stub);
            ambientes.add(amb);
            System.out.println("[Monitor] Registrado no ambiente '" + nome.trim() + "' (mapa " + amb.nome()
                    + ") em " + host + ":" + porta + " | modo " + modo
                    + (filtro != null ? " | robô " + filtro : ""));
        }

        // Ao encerrar (Ctrl+C), sai da lista de callbacks e desexporta o objeto.
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                for (AmbienteRemoto amb : ambientes) {
                    try {
                        amb.removerMonitor(stub);
                    } catch (Exception ignorado) {
                        // ambiente pode já estar fora do ar
                    }
                }
                try {
                    UnicastRemoteObject.unexportObject(monitor, true);
                } catch (NoSuchObjectException ignorado) {
                    // já desexportado
                }
                System.out.println("[Monitor] Encerrado após " + monitor.eventosRecebidos() + " evento(s).");
            }
        }));
        // O objeto exportado mantém a JVM viva aguardando callbacks.
    }
}
