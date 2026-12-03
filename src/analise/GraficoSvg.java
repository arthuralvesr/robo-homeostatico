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

/**
 * Gera gráficos de linha em SVG (somente biblioteca padrão), a partir dos CSVs
 * de resumo produzidos pelo Agregador: média por episódio e faixa de ±1 desvio-padrão.
 * Os arquivos SVG podem ser abertos no navegador ou inseridos no relatório.
 *
 * Uso:
 *   java -cp bin analise.GraficoSvg <saida.svg> <metrica> "<título>" <rótulo>=<resumo.csv> [...]
 * No título, "{metrica}" é trocado pelo nome legível da métrica.
 * Ex.:
 *   java -cp bin analise.GraficoSvg colisoes.svg colisoes "Colisões por episódio" EGO=resumo_EGO.csv ABS=resumo_ABS.csv
 */
public class GraficoSvg {

    private static final String[] CORES = { "#2563eb", "#dc2626", "#16a34a", "#9333ea", "#ea580c", "#0891b2" };
    private static final int LARGURA = 720, ALTURA = 400;
    private static final int ME = 70, MD = 20, MT = 50, MB = 60;   // margens

    static final class Serie {
        final String rotulo;
        final double[] x, media, dp;
        Serie(String rotulo, double[] x, double[] media, double[] dp) {
            this.rotulo = rotulo; this.x = x; this.media = media; this.dp = dp;
        }
    }

    public static void main(String[] args) throws IOException {
        if (args.length < 4) {
            System.err.println("Uso: java -cp bin analise.GraficoSvg <saida.svg> <metrica> <titulo> <rotulo>=<resumo.csv> [...]");
            System.exit(1);
        }
        String metrica = args[1];
        List<Serie> series = new ArrayList<Serie>();
        for (int i = 3; i < args.length; i++) {
            int eq = args[i].indexOf('=');
            series.add(ler(args[i].substring(0, eq), args[i].substring(eq + 1), metrica));
        }
        String titulo = args[2].replace("{metrica}", rotuloEixo(metrica));
        escrever(args[0], titulo, "episódio", rotuloEixo(metrica), series);
        System.out.println("Gráfico gerado: " + args[0]);
    }

    static String rotuloEixo(String m) {
        if (m.equals("cobertura")) return "cobertura (%)";
        if (m.equals("colisoes")) return "colisões";
        if (m.equals("energia_final")) return "energia final";
        if (m.equals("bem_estar_medio")) return "bem-estar médio";
        if (m.equals("revisitas")) return "revisitas";
        return m.replace('_', ' ');
    }

    static Serie ler(String rotulo, String arquivo, String metrica) throws IOException {
        List<String> linhas = Files.readAllLines(new File(arquivo).toPath(), StandardCharsets.UTF_8);
        List<String> cab = Arrays.asList(linhas.get(0).split(","));
        int ce = cab.indexOf("episodio"), cm = cab.indexOf(metrica + "_media"), cd = cab.indexOf(metrica + "_dp");
        if (cm < 0) throw new IOException("Métrica '" + metrica + "' não encontrada em " + arquivo);
        int n = linhas.size() - 1;
        double[] x = new double[n], m = new double[n], d = new double[n];
        for (int i = 0; i < n; i++) {
            String[] c = linhas.get(i + 1).split(",");
            x[i] = Double.parseDouble(c[ce]);
            m[i] = Double.parseDouble(c[cm]);
            d[i] = Double.parseDouble(c[cd]);
        }
        return new Serie(rotulo, x, m, d);
    }

    static void escrever(String arquivo, String titulo, String rotX, String rotY, List<Serie> series) throws IOException {
        double xmin = Double.MAX_VALUE, xmax = -Double.MAX_VALUE, ymin = 0, ymax = -Double.MAX_VALUE;
        boolean naoNegativa = true;
        for (Serie s : series) {
            for (int i = 0; i < s.x.length; i++) {
                xmin = Math.min(xmin, s.x[i]);
                xmax = Math.max(xmax, s.x[i]);
                ymax = Math.max(ymax, s.media[i] + s.dp[i]);
                ymin = Math.min(ymin, s.media[i] - s.dp[i]);
                if (s.media[i] < 0) naoNegativa = false;
            }
        }
        if (naoNegativa) ymin = 0;                       // contagens e percentuais não ficam negativos
        if (rotY.endsWith("(%)")) ymax = Math.min(ymax, 100);
        if (xmax == xmin) xmax = xmin + 1;
        double passoY = passoBonito((ymax - ymin) / 6);
        ymax = Math.ceil(ymax / passoY - 1e-9) * passoY;
        ymin = Math.floor(ymin / passoY + 1e-9) * passoY;
        if (ymax == ymin) ymax = ymin + passoY;

        StringBuilder svg = new StringBuilder();
        svg.append(String.format("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"%d\" height=\"%d\" viewBox=\"0 0 %d %d\" font-family=\"Helvetica, Arial, sans-serif\">%n",
                LARGURA, ALTURA, LARGURA, ALTURA));
        svg.append("<rect width=\"100%\" height=\"100%\" fill=\"white\"/>\n");
        svg.append(String.format("<text x=\"%d\" y=\"28\" font-size=\"17\" font-weight=\"bold\" fill=\"#111\">%s</text>%n", ME, esc(titulo)));

        // grade e eixo Y
        for (double y = ymin; y <= ymax + 1e-9; y += passoY) {
            double py = py(y, ymin, ymax);
            svg.append(String.format(Locale.US, "<line x1=\"%d\" x2=\"%d\" y1=\"%.1f\" y2=\"%.1f\" stroke=\"#e5e7eb\"/>%n", ME, LARGURA - MD, py, py));
            svg.append(String.format(Locale.US, "<text x=\"%d\" y=\"%.1f\" font-size=\"11\" text-anchor=\"end\" fill=\"#555\">%s</text>%n",
                    ME - 6, py + 4, rotuloNumero(y)));
        }
        // eixo X
        int passoX = (int) Math.max(1, passoBonito((xmax - xmin) / 8));
        for (int x = (int) xmin; x <= xmax; x++) {
            if (x % passoX != 0 && x != (int) xmin) continue;
            double px = px(x, xmin, xmax);
            svg.append(String.format(Locale.US, "<text x=\"%.1f\" y=\"%d\" font-size=\"11\" text-anchor=\"middle\" fill=\"#555\">%d</text>%n",
                    px, ALTURA - MB + 18, x));
        }
        svg.append(String.format("<line x1=\"%d\" x2=\"%d\" y1=\"%d\" y2=\"%d\" stroke=\"#333\"/>%n", ME, LARGURA - MD, ALTURA - MB, ALTURA - MB));
        svg.append(String.format("<line x1=\"%d\" x2=\"%d\" y1=\"%d\" y2=\"%d\" stroke=\"#333\"/>%n", ME, ME, MT, ALTURA - MB));
        svg.append(String.format("<text x=\"%d\" y=\"%d\" font-size=\"12\" text-anchor=\"middle\" fill=\"#333\">%s</text>%n",
                (ME + LARGURA - MD) / 2, ALTURA - 18, esc(rotX)));
        svg.append(String.format("<text x=\"16\" y=\"%d\" font-size=\"12\" text-anchor=\"middle\" fill=\"#333\" transform=\"rotate(-90 16 %d)\">%s</text>%n",
                (MT + ALTURA - MB) / 2, (MT + ALTURA - MB) / 2, esc(rotY)));

        // séries: faixa de ±1 dp e linha da média
        for (int k = 0; k < series.size(); k++) {
            Serie s = series.get(k);
            String cor = CORES[k % CORES.length];
            StringBuilder faixa = new StringBuilder();
            for (int i = 0; i < s.x.length; i++)
                faixa.append(String.format(Locale.US, "%.1f,%.1f ", px(s.x[i], xmin, xmax), py(s.media[i] + s.dp[i], ymin, ymax)));
            for (int i = s.x.length - 1; i >= 0; i--)
                faixa.append(String.format(Locale.US, "%.1f,%.1f ", px(s.x[i], xmin, xmax), py(Math.max(ymin, s.media[i] - s.dp[i]), ymin, ymax)));
            svg.append(String.format("<polygon points=\"%s\" fill=\"%s\" fill-opacity=\"0.12\" stroke=\"none\"/>%n", faixa.toString().trim(), cor));
            StringBuilder linha = new StringBuilder();
            for (int i = 0; i < s.x.length; i++)
                linha.append(String.format(Locale.US, "%.1f,%.1f ", px(s.x[i], xmin, xmax), py(s.media[i], ymin, ymax)));
            svg.append(String.format("<polyline points=\"%s\" fill=\"none\" stroke=\"%s\" stroke-width=\"2.2\"/>%n", linha.toString().trim(), cor));
            if (s.x.length <= 40) {
                for (int i = 0; i < s.x.length; i++)
                    svg.append(String.format(Locale.US, "<circle cx=\"%.1f\" cy=\"%.1f\" r=\"2.6\" fill=\"%s\"/>%n",
                            px(s.x[i], xmin, xmax), py(s.media[i], ymin, ymax), cor));
            }
            // legenda
            int lx = LARGURA - MD - 210, ly = MT + 4 + k * 18;
            svg.append(String.format("<rect x=\"%d\" y=\"%d\" width=\"14\" height=\"4\" fill=\"%s\"/>%n", lx, ly, cor));
            svg.append(String.format("<text x=\"%d\" y=\"%d\" font-size=\"12\" fill=\"#222\">%s</text>%n", lx + 20, ly + 6, esc(s.rotulo)));
        }
        svg.append(String.format("<text x=\"%d\" y=\"%d\" font-size=\"10\" fill=\"#777\">linha: média entre sementes; faixa: ±1 desvio-padrão</text>%n",
                ME, MT - 8));
        svg.append("</svg>\n");

        File f = new File(arquivo);
        if (f.getParentFile() != null) f.getParentFile().mkdirs();
        try (PrintWriter out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8))) {
            out.print(svg);
        }
    }

    private static double px(double x, double xmin, double xmax) {
        return ME + (x - xmin) / (xmax - xmin) * (LARGURA - ME - MD);
    }

    private static double py(double y, double ymin, double ymax) {
        return ALTURA - MB - (y - ymin) / (ymax - ymin) * (ALTURA - MT - MB);
    }

    private static double passoBonito(double bruto) {
        if (bruto <= 0) return 1;
        double e = Math.pow(10, Math.floor(Math.log10(bruto)));
        double f = bruto / e;
        double b = f <= 1 ? 1 : f <= 2 ? 2 : f <= 5 ? 5 : 10;
        return b * e;
    }

    private static String rotuloNumero(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-9) return String.valueOf((long) Math.rint(v));
        return String.format(Locale.US, "%.2f", v);
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
