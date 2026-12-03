package robo;

import comum.AmbienteRemoto;
import comum.MarcadoresSomaticos;
import comum.MemoriaSomaticaRemota;
import util.Argumentos;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.Random;

/**
 * Processo 2: robô (cliente RMI do ambiente e do servidor de memória).
 *
 * Uso:
 *   java -cp bin robo.Robo --host localhost --porta 1099 --ambiente Ambiente --id robo1
 *        [--episodios 30] [--semente 1] [--representacao EGO|SENS|ABS]
 *        [--carregar CHAVE] [--salvar CHAVE]
 *        [--memoria-host H] [--memoria-porta P] [--memoria-nome MemoriaSomatica]
 *        [--csv arquivo.csv] [--condicao rotulo] [--marcadores-csv arquivo.csv]
 *        [--mostrar-marcadores] [--verboso] [--atraso ms] [--hostname IP]
 *
 * Exemplo (treino em A e salvamento do aprendizado):
 *   java -cp bin robo.Robo --ambiente AmbienteA --id r1 --episodios 30 --semente 1 --salvar A_EGO_s1 --csv resultados/treino.csv
 * Exemplo (primeiro episódio em outro ambiente, com o aprendizado de A):
 *   java -cp bin robo.Robo --ambiente AmbienteB --id r1 --episodios 1 --carregar A_EGO_s1
 */
public class Robo {

    public static void main(String[] args) throws Exception {
        Argumentos a = new Argumentos(args);
        a.aplicarHostnameRmi();

        String host = a.texto("host", "localhost");
        int porta = a.inteiro("porta", 1099);
        String nomeAmbiente = a.texto("ambiente", AmbienteRemoto.NOME_PADRAO);
        String idRobo = a.texto("id", "robo1");
        int episodios = a.inteiro("episodios", 30);
        long semente = a.longo("semente", System.nanoTime());
        CodificadorSituacao.Representacao rep =
                CodificadorSituacao.Representacao.valueOf(a.texto("representacao", "EGO").toUpperCase());
        String chaveCarregar = a.texto("carregar", null);
        String chaveSalvar = a.texto("salvar", null);
        boolean verboso = a.opcao("verboso");

        // ---- Conexão com o ambiente (lookup no Registry) ----
        Registry registro = LocateRegistry.getRegistry(host, porta);
        AmbienteRemoto ambiente = (AmbienteRemoto) registro.lookup(nomeAmbiente);
        String nomeMapa = ambiente.nome();
        System.out.printf("[Robô %s] Conectado ao ambiente '%s' (mapa %s) em %s:%d%n",
                idRobo, nomeAmbiente, nomeMapa, host, porta);

        // ---- Servidor de memória: só é contatado se for carregar ou salvar ----
        MemoriaSomaticaRemota memoria = null;
        if (chaveCarregar != null || chaveSalvar != null) {
            String mh = a.texto("memoria-host", host);
            int mp = a.inteiro("memoria-porta", porta);
            String mn = a.texto("memoria-nome", MemoriaSomaticaRemota.NOME_PADRAO);
            memoria = (MemoriaSomaticaRemota) LocateRegistry.getRegistry(mh, mp).lookup(mn);
            System.out.printf("[Robô %s] Conectado à memória somática '%s' em %s:%d (chaves: %s)%n",
                    idRobo, mn, mh, mp, memoria.listar());
        }

        MarcadoresSomaticos marcadores = null;
        String condicao = a.texto("condicao", "ingenuo");
        if (chaveCarregar != null) {
            marcadores = memoria.carregar(chaveCarregar);
            if (marcadores == null) {
                System.out.printf("[Robô %s] AVISO: chave '%s' não existe; começando ingênuo%n", idRobo, chaveCarregar);
            } else {
                condicao = a.texto("condicao", "carregado");
                System.out.printf("[Robô %s] Marcadores carregados: %s%n", idRobo, marcadores);
                try {
                    rep = CodificadorSituacao.Representacao.valueOf(marcadores.representacao);
                } catch (IllegalArgumentException e) {
                    System.out.printf("[Robô %s] AVISO: representação '%s' desconhecida; usando %s%n",
                            idRobo, marcadores.representacao, rep);
                }
            }
        }
        if (marcadores == null) {
            marcadores = new MarcadoresSomaticos(rep.name());
            marcadores.ambienteOrigem = nomeMapa;
        } else if (!marcadores.ambienteOrigem.equals(nomeMapa) && !marcadores.ambienteOrigem.endsWith("+" + nomeMapa)) {
            marcadores.ambienteOrigem = marcadores.ambienteOrigem + "+" + nomeMapa;
        }

        CodificadorSituacao codificador = new CodificadorSituacao(rep);
        Cerebro cerebro = new Cerebro(marcadores, new Random(semente));
        Agente agente = new Agente(idRobo, ambiente, codificador, cerebro, verboso, a.longo("atraso", 0));
        System.out.printf("[Robô %s] Representação %s | semente %d | %d episódio(s)%n",
                idRobo, rep, semente, episodios);

        // ---- Episódios ----
        RegistroCsv csv = a.tem("csv") ? new RegistroCsv(a.texto("csv", null)) : null;
        try {
            for (int ep = 1; ep <= episodios; ep++) {
                ResultadoEpisodio r = agente.executarEpisodio(ep);
                marcadores.episodiosTreino++;
                System.out.printf("[Robô %s] %s%n", idRobo, r);
                if (csv != null) csv.registrar(semente, rep.name(), nomeMapa, condicao, r);
            }
        } finally {
            if (csv != null) csv.close();
        }

        if (a.opcao("mostrar-marcadores")) RegistroCsv.imprimirMarcadores(marcadores);
        if (a.tem("marcadores-csv")) RegistroCsv.exportarMarcadores(marcadores, a.texto("marcadores-csv", null));

        if (chaveSalvar != null) {
            memoria.salvar(chaveSalvar, marcadores);
            System.out.printf("[Robô %s] Marcadores salvos como '%s': %s%n", idRobo, chaveSalvar, marcadores);
        }
        System.exit(0);
    }
}
