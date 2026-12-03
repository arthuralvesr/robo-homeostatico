package util;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Leitura simples de parâmetros de linha de comando no formato
 * {@code --chave valor}, {@code --chave=valor} ou {@code --opcao} (sem valor).
 * Usado por todos os processos para que host, porta, nomes e idRobo
 * possam ser trocados sem recompilar.
 */
public final class Argumentos {

    private final Map<String, String> valores = new HashMap<String, String>();
    private final Set<String> opcoes = new HashSet<String>();

    public Argumentos(String[] args) {
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if (!a.startsWith("--")) {
                throw new IllegalArgumentException("Argumento inesperado: " + a + " (use --chave valor)");
            }
            String chave = a.substring(2);
            int igual = chave.indexOf('=');
            if (igual >= 0) {
                valores.put(chave.substring(0, igual), chave.substring(igual + 1));
            } else if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                valores.put(chave, args[++i]);
            } else {
                opcoes.add(chave);
            }
        }
    }

    public boolean tem(String chave) {
        return valores.containsKey(chave) || opcoes.contains(chave);
    }

    public boolean opcao(String chave) {
        return opcoes.contains(chave) || "true".equalsIgnoreCase(valores.get(chave));
    }

    public String texto(String chave, String padrao) {
        String v = valores.get(chave);
        return v != null ? v : padrao;
    }

    public int inteiro(String chave, int padrao) {
        String v = valores.get(chave);
        return v != null ? Integer.parseInt(v.trim()) : padrao;
    }

    public long longo(String chave, long padrao) {
        String v = valores.get(chave);
        return v != null ? Long.parseLong(v.trim()) : padrao;
    }

    /** Aplica -Djava.rmi.server.hostname quando o parâmetro --hostname é informado. */
    public void aplicarHostnameRmi() {
        String h = valores.get("hostname");
        if (h != null) {
            System.setProperty("java.rmi.server.hostname", h);
        }
    }
}
