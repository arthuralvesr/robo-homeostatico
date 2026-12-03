package memoria;

import comum.MarcadoresSomaticos;
import comum.MemoriaSomaticaRemota;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Repositório remoto de marcadores somáticos, persistido em disco (um arquivo .ser por chave).
 *
 * - Leituras vêm de um ConcurrentHashMap em memória (cache), seguro entre threads.
 * - Gravações são synchronized e atômicas: grava num arquivo temporário e depois
 *   renomeia, para que uma queda no meio da escrita não corrompa o aprendizado salvo.
 * - Os objetos guardados nunca são alterados depois de colocados no cache: o RMI
 *   já entrega ao servidor uma cópia desserializada, e cada salvar substitui a entrada.
 */
public class MemoriaSomaticaImpl extends UnicastRemoteObject implements MemoriaSomaticaRemota {

    private static final long serialVersionUID = 1L;
    private static final Pattern CHAVE_VALIDA = Pattern.compile("[A-Za-z0-9_.-]{1,100}");
    private static final String EXTENSAO = ".ser";

    private final File diretorio;
    private final ConcurrentHashMap<String, MarcadoresSomaticos> cache =
            new ConcurrentHashMap<String, MarcadoresSomaticos>();

    public MemoriaSomaticaImpl(File diretorio, int portaObjeto) throws RemoteException {
        super(portaObjeto);
        this.diretorio = diretorio;
        if (!diretorio.isDirectory() && !diretorio.mkdirs()) {
            throw new RemoteException("Não foi possível criar o diretório " + diretorio);
        }
        carregarDoDisco();
    }

    /** Ao iniciar, recupera tudo o que foi salvo em execuções anteriores. */
    private void carregarDoDisco() {
        File[] arquivos = diretorio.listFiles();
        if (arquivos == null) return;
        for (File f : arquivos) {
            String nome = f.getName();
            if (!nome.endsWith(EXTENSAO)) continue;
            String chave = nome.substring(0, nome.length() - EXTENSAO.length());
            try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(f))) {
                cache.put(chave, (MarcadoresSomaticos) in.readObject());
            } catch (IOException | ClassNotFoundException | ClassCastException e) {
                System.out.println("[Memória] Ignorando arquivo inválido " + nome + ": " + e);
            }
        }
        System.out.println("[Memória] " + cache.size() + " conjunto(s) de marcadores carregado(s) de " + diretorio);
    }

    @Override
    public synchronized void salvar(String chave, MarcadoresSomaticos marcadores) throws RemoteException {
        validar(chave);
        if (marcadores == null) throw new RemoteException("Marcadores nulos");
        File destino = new File(diretorio, chave + EXTENSAO);
        File temporario = new File(diretorio, chave + EXTENSAO + ".tmp");
        try {
            try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(temporario))) {
                out.writeObject(marcadores);
            }
            Files.move(temporario.toPath(), destino.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new RemoteException("Falha ao gravar " + destino, e);
        }
        cache.put(chave, marcadores);
        System.out.println("[Memória] salvo '" + chave + "': " + marcadores);
    }

    @Override
    public MarcadoresSomaticos carregar(String chave) throws RemoteException {
        validar(chave);
        MarcadoresSomaticos m = cache.get(chave);
        System.out.println("[Memória] carregar '" + chave + "': " + (m != null ? m : "inexistente"));
        return m;   // null se não existir (contrato)
    }

    @Override
    public List<String> listar() {
        return new ArrayList<String>(new TreeSet<String>(cache.keySet()));
    }

    private static void validar(String chave) throws RemoteException {
        if (chave == null || !CHAVE_VALIDA.matcher(chave).matches()) {
            throw new RemoteException("Chave inválida '" + chave + "' (use letras, dígitos, '_', '.', '-')");
        }
    }
}
