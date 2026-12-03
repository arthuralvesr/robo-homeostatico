package ambiente;

import comum.AmbienteRemoto;
import comum.RegistroUtil;
import util.Argumentos;

import java.rmi.registry.Registry;

/**
 * Processo 1: servidor de ambiente.
 *
 * Uso:
 *   java -cp bin ambiente.ServidorAmbiente --mapa mapas/ambienteA.txt
 *        [--nome Ambiente] [--porta 1099] [--hostname IP] [--porta-objeto 0] [--verboso]
 *
 * --nome permite subir vários ambientes no mesmo Registry (ex.: AmbienteA e AmbienteB).
 * --hostname equivale a -Djava.rmi.server.hostname=IP (necessário entre máquinas).
 */
public class ServidorAmbiente {

    public static void main(String[] args) throws Exception {
        Argumentos a = new Argumentos(args);
        a.aplicarHostnameRmi();
        // Tempo máximo de espera em chamadas de callback para um monitor travado.
        System.setProperty("sun.rmi.transport.tcp.responseTimeout", a.texto("timeout-callback", "5000"));

        String arquivo = a.texto("mapa", "mapas/ambienteA.txt");
        String nomeRegistro = a.texto("nome", AmbienteRemoto.NOME_PADRAO);
        int porta = a.inteiro("porta", 1099);
        int portaObjeto = a.inteiro("porta-objeto", 0);

        Mapa mapa = Mapa.carregar(arquivo, a.texto("nome-mapa", null));
        AmbienteImpl ambiente = new AmbienteImpl(mapa, portaObjeto, a.opcao("verboso"));

        final Registry registry = RegistroUtil.obterOuCriar(porta);
        registry.rebind(nomeRegistro, ambiente);

        // Apenas números: o enunciado proíbe desenhar a matriz na tela.
        System.out.printf("[Ambiente] Mapa '%s' (%s): %dx%d, %d obstáculos, %d células livres, %d pedras, início %s%n",
                mapa.nome(), arquivo, mapa.dimensao(), mapa.dimensao(), mapa.obstaculos(),
                mapa.celulasLivres(), mapa.totalPedras(), mapa.inicio());
        System.out.printf("[Ambiente] Registrado como '%s' na porta %d. Aguardando robôs e monitores...%n",
                nomeRegistro, porta);

        final String nomeFinal = nomeRegistro;
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    registry.unbind(nomeFinal);
                } catch (Exception ignorado) {
                    // registry pode já ter caído junto com o processo
                }
            }
        }));
        // O objeto exportado mantém a JVM viva; não é preciso laço infinito.
    }
}
