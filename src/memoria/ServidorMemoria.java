package memoria;

import comum.MemoriaSomaticaRemota;
import comum.RegistroUtil;
import util.Argumentos;

import java.io.File;
import java.rmi.registry.Registry;

/**
 * Processo 4: servidor de memória somática.
 *
 * Uso:
 *   java -cp bin memoria.ServidorMemoria [--dir dados_memoria] [--nome MemoriaSomatica]
 *        [--porta 1099] [--hostname IP] [--porta-objeto 0]
 */
public class ServidorMemoria {

    public static void main(String[] args) throws Exception {
        Argumentos a = new Argumentos(args);
        a.aplicarHostnameRmi();

        String nome = a.texto("nome", MemoriaSomaticaRemota.NOME_PADRAO);
        int porta = a.inteiro("porta", 1099);
        File dir = new File(a.texto("dir", "dados_memoria"));

        MemoriaSomaticaImpl memoria = new MemoriaSomaticaImpl(dir, a.inteiro("porta-objeto", 0));
        Registry registry = RegistroUtil.obterOuCriar(porta);
        registry.rebind(nome, memoria);
        System.out.printf("[Memória] Registrada como '%s' na porta %d (arquivos em %s)%n",
                nome, porta, dir.getAbsolutePath());
        System.out.println("[Memória] Chaves disponíveis: " + memoria.listar());
    }
}
