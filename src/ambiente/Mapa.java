package ambiente;

import comum.AmbienteRemoto;
import comum.Direcao;
import comum.Pose;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Mapa real do ambiente (verdade-terreno), lido de arquivo texto.
 * É imutável: cada sessão de robô faz a sua própria cópia das pedras.
 *
 * Símbolos: '.' livre, '#' obstáculo, 'P' pedra, 'R' posição inicial voltada ao norte.
 * Como extensão opcional, '^', '>', 'v' e '<' marcam a posição inicial já com
 * orientação NORTE, LESTE, SUL e OESTE. Linhas iniciadas por "//" são comentários.
 * Somente o servidor de ambiente lê este arquivo; o robô nunca tem acesso a ele.
 */
public final class Mapa {

    private final String nome;
    private final int dimensao;
    private final boolean[][] obstaculo;
    private final boolean[][] pedra;
    private final Pose inicio;

    private Mapa(String nome, boolean[][] obstaculo, boolean[][] pedra, Pose inicio) {
        this.nome = nome;
        this.dimensao = obstaculo.length;
        this.obstaculo = obstaculo;
        this.pedra = pedra;
        this.inicio = inicio;
    }

    public static Mapa carregar(String caminho, String nome) throws IOException {
        File arquivo = new File(caminho);
        List<String> linhas = Files.readAllLines(arquivo.toPath(), StandardCharsets.UTF_8);
        int n = AmbienteRemoto.DIMENSAO;
        List<String> grade = new ArrayList<String>();
        for (String bruta : linhas) {
            String l = bruta.trim();
            if (l.isEmpty() || l.startsWith("//")) continue;
            grade.add(l.replaceAll("\\s+", ""));
        }
        if (grade.size() != n) {
            throw new IOException("O mapa deve ter " + n + " linhas; encontradas " + grade.size());
        }
        boolean[][] obst = new boolean[n][n];
        boolean[][] pedras = new boolean[n][n];
        Pose inicio = null;
        for (int i = 0; i < n; i++) {
            String linha = grade.get(i);
            if (linha.length() != n) {
                throw new IOException("Linha " + i + " do mapa deve ter " + n + " células: " + linha);
            }
            for (int j = 0; j < n; j++) {
                char c = linha.charAt(j);
                Direcao orientacaoInicial = null;
                switch (c) {
                    case '.': break;
                    case '#': obst[i][j] = true; break;
                    case 'P': pedras[i][j] = true; break;
                    case 'R': case '^': orientacaoInicial = Direcao.NORTE; break;
                    case '>': orientacaoInicial = Direcao.LESTE; break;
                    case 'v': orientacaoInicial = Direcao.SUL; break;
                    case '<': orientacaoInicial = Direcao.OESTE; break;
                    default: throw new IOException("Símbolo desconhecido '" + c + "' em (" + i + "," + j + ")");
                }
                if (orientacaoInicial != null) {
                    if (inicio != null) throw new IOException("Mais de uma posição inicial no mapa");
                    inicio = new Pose(i, j, orientacaoInicial);
                }
            }
        }
        if (inicio == null) throw new IOException("O mapa não define a posição inicial (R)");
        if (nome == null || nome.isEmpty()) nome = nomePadrao(arquivo.getName());
        return new Mapa(nome, obst, pedras, inicio);
    }

    /** "ambienteA.txt" -> "A". */
    private static String nomePadrao(String arquivo) {
        String s = arquivo.replaceFirst("\\.[^.]*$", "");
        if (s.toLowerCase().startsWith("ambiente") && s.length() > "ambiente".length()) {
            s = s.substring("ambiente".length());
        }
        return s;
    }

    public String nome() { return nome; }
    public int dimensao() { return dimensao; }
    public Pose inicio() { return inicio; }

    /** Bordas da matriz se comportam como obstáculos. */
    public boolean ehObstaculo(int linha, int coluna) {
        return linha < 0 || coluna < 0 || linha >= dimensao || coluna >= dimensao || obstaculo[linha][coluna];
    }

    public boolean[][] copiaPedras() {
        boolean[][] c = new boolean[dimensao][];
        for (int i = 0; i < dimensao; i++) c[i] = pedra[i].clone();
        return c;
    }

    public int celulasLivres() {
        int livres = 0;
        for (int i = 0; i < dimensao; i++)
            for (int j = 0; j < dimensao; j++)
                if (!obstaculo[i][j]) livres++;
        return livres;
    }

    public int obstaculos() {
        return dimensao * dimensao - celulasLivres();
    }

    public int totalPedras() {
        int t = 0;
        for (boolean[] linha : pedra) for (boolean p : linha) if (p) t++;
        return t;
    }
}
