package analise;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

/**
 * Junta os CSVs de várias sementes e calcula, para cada episódio, a média e o
 * desvio-padrão das métricas. Também imprime uma tabela de números no console.
 *
 * Uso:
 *   java -cp bin analise.Agregador <saida.csv> <entrada1.csv> [entrada2.csv ...]
 */
public class Agregador {

    /** Métricas agregadas (colunas numéricas do CSV do robô). */
    static final String[] METRICAS = {
        "passos", "colisoes", "cobertura", "pedras", "revisitas", "energia_final", "integridade_final",
        "recompensa_total", "bem_estar_medio", "medo", "angustia", "alegria", "tedio", "calma",
        "deliberacoes", "escolhas_marcador", "situacoes_conhecidas"
    };

    public static void main(String[] args) throws IOException {
        if (args.length < 2) {
            System.err.println("Uso: java -cp bin analise.Agregador <saida.csv> <entrada1.csv> [entrada2.csv ...]");
            System.exit(1);
        }
        String saida = args[0];
        // episódio -> métrica -> valores (um por semente)
        TreeMap<Integer, List<double[]>> porEpisodio = new TreeMap<Integer, List<double[]>>();
        TreeMap<Integer, int[]> coberturaCompleta = new TreeMap<Integer, int[]>();

        for (int k = 1; k < args.length; k++) {
            List<String> linhas = Files.readAllLines(new File(args[k]).toPath(), StandardCharsets.UTF_8);
            if (linhas.isEmpty()) continue;
            List<String> cab = Arrays.asList(linhas.get(0).split(","));
            int colEp = cab.indexOf("episodio");
            int colMotivo = cab.indexOf("motivo");
            int[] cols = new int[METRICAS.length];
            for (int m = 0; m < METRICAS.length; m++) {
                cols[m] = cab.indexOf(METRICAS[m]);
                if (cols[m] < 0) throw new IOException("Coluna " + METRICAS[m] + " ausente em " + args[k]);
            }
            for (int i = 1; i < linhas.size(); i++) {
                if (linhas.get(i).trim().isEmpty()) continue;
                String[] c = linhas.get(i).split(",");
                int ep = Integer.parseInt(c[colEp]);
                double[] v = new double[METRICAS.length];
                for (int m = 0; m < METRICAS.length; m++) v[m] = Double.parseDouble(c[cols[m]]);
                List<double[]> lista = porEpisodio.get(ep);
                if (lista == null) { lista = new ArrayList<double[]>(); porEpisodio.put(ep, lista); }
                lista.add(v);
                int[] cc = coberturaCompleta.get(ep);
                if (cc == null) { cc = new int[1]; coberturaCompleta.put(ep, cc); }
                if ("COBERTURA_COMPLETA".equals(c[colMotivo])) cc[0]++;
            }
        }

        File f = new File(saida);
        if (f.getParentFile() != null) f.getParentFile().mkdirs();
        try (PrintWriter out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8))) {
            StringBuilder cab = new StringBuilder("episodio,n,pct_cobertura_completa");
            for (String m : METRICAS) cab.append(',').append(m).append("_media,").append(m).append("_dp");
            out.println(cab);
            for (Integer ep : porEpisodio.keySet()) {
                List<double[]> lista = porEpisodio.get(ep);
                StringBuilder sb = new StringBuilder();
                sb.append(ep).append(',').append(lista.size()).append(',')
                  .append(fmt(100.0 * coberturaCompleta.get(ep)[0] / lista.size()));
                for (int m = 0; m < METRICAS.length; m++) {
                    double[] e = estatistica(lista, m);
                    sb.append(',').append(fmt(e[0])).append(',').append(fmt(e[1]));
                }
                out.println(sb);
            }
        }

        // Tabela resumida no console
        System.out.println("Resumo de " + (args.length - 1) + " arquivo(s) -> " + saida);
        System.out.printf("%4s %3s %16s %14s %16s %12s %14s %14s %8s%n",
                "ep", "n", "passos", "colisões", "cobertura(%)", "pedras", "revisitas", "energia", "%compl.");
        for (Integer ep : porEpisodio.keySet()) {
            List<double[]> l = porEpisodio.get(ep);
            System.out.printf(Locale.US, "%4d %3d %16s %14s %16s %12s %14s %14s %8.0f%n", ep, l.size(),
                    ms(l, 0), ms(l, 1), ms(l, 2), ms(l, 3), ms(l, 4), ms(l, 5),
                    100.0 * coberturaCompleta.get(ep)[0] / l.size());
        }
    }

    /** {média, desvio-padrão amostral} da métrica m. */
    static double[] estatistica(List<double[]> lista, int m) {
        double soma = 0;
        for (double[] v : lista) soma += v[m];
        double media = soma / lista.size();
        double q = 0;
        for (double[] v : lista) q += (v[m] - media) * (v[m] - media);
        double dp = lista.size() > 1 ? Math.sqrt(q / (lista.size() - 1)) : 0;
        return new double[] { media, dp };
    }

    private static String ms(List<double[]> l, int m) {
        double[] e = estatistica(l, m);
        return String.format(Locale.US, "%.1f ± %.1f", e[0], e[1]);
    }

    private static String fmt(double v) {
        return String.format(Locale.US, "%.4f", v);
    }
}
