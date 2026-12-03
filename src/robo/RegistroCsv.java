package robo;

import java.io.Closeable;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import comum.MarcadoresSomaticos;

/**
 * Gravação dos resultados em CSV (separador vírgula, ponto decimal).
 * As métricas de passos, colisões, cobertura e pedras vêm do servidor (encerrarEpisodio).
 */
public class RegistroCsv implements Closeable {

    public static final String CABECALHO =
            "semente,representacao,ambiente,condicao,episodio,passos,colisoes,cobertura,celulas_visitadas,"
          + "celulas_livres,pedras,pedras_total,revisitas,energia_final,integridade_final,tedio_final,"
          + "motivo,recompensa_total,bem_estar_medio,medo,angustia,alegria,tedio,calma,"
          + "reflexos,deliberacoes,escolhas_marcador,situacoes_conhecidas";

    private final PrintWriter saida;

    public RegistroCsv(String caminho) throws IOException {
        File f = new File(caminho);
        if (f.getParentFile() != null) f.getParentFile().mkdirs();
        saida = new PrintWriter(new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8));
        saida.println(CABECALHO);
    }

    public void registrar(long semente, String representacao, String ambiente, String condicao,
                          ResultadoEpisodio r) {
        saida.println(String.format(Locale.US,
                "%d,%s,%s,%s,%d,%d,%d,%.2f,%d,%d,%d,%d,%d,%.0f,%.0f,%.0f,%s,%.4f,%.4f,%d,%d,%d,%d,%d,%d,%d,%d,%d",
                semente, representacao, ambiente, condicao, r.relatorio.episodio, r.relatorio.passos,
                r.relatorio.colisoes, r.relatorio.cobertura(), r.relatorio.celulasVisitadas,
                r.relatorio.celulasLivres, r.relatorio.pedrasRecolhidas, r.relatorio.pedrasTotal,
                r.revisitas, r.energiaFinal, r.integridadeFinal, r.tedioFinal, r.motivo,
                r.recompensaTotal, r.bemEstarMedio(),
                r.emocoes.get(Emocao.MEDO), r.emocoes.get(Emocao.ANGUSTIA), r.emocoes.get(Emocao.ALEGRIA),
                r.emocoes.get(Emocao.TEDIO), r.emocoes.get(Emocao.CALMA),
                r.camadas.get(Cerebro.Camada.REFLEXO), r.camadas.get(Cerebro.Camada.DELIBERACAO),
                r.camadas.get(Cerebro.Camada.MARCADOR), r.situacoesConhecidas));
        saida.flush();
    }

    @Override
    public void close() {
        saida.close();
    }

    /** Exporta a tabela de marcadores (situação -> valor de cada ação) para CSV. */
    public static void exportarMarcadores(MarcadoresSomaticos m, String caminho) throws IOException {
        File f = new File(caminho);
        if (f.getParentFile() != null) f.getParentFile().mkdirs();
        List<String> chaves = new ArrayList<String>(m.tabela.keySet());
        Collections.sort(chaves);
        try (PrintWriter out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8))) {
            out.println("situacao,FRENTE,DIREITA,ESQUERDA,TRAS");
            for (String s : chaves) {
                double[] v = m.tabela.get(s);
                out.println(String.format(Locale.US, "\"%s\",%.4f,%.4f,%.4f,%.4f", s, v[0], v[1], v[2], v[3]));
            }
        }
    }

    /** Imprime a tabela de marcadores como tabela de números. */
    public static void imprimirMarcadores(MarcadoresSomaticos m) {
        List<String> chaves = new ArrayList<String>(m.tabela.keySet());
        Collections.sort(chaves);
        System.out.println(m);
        System.out.printf("  %-14s %8s %8s %8s %8s%n", "situação", "FRENTE", "DIREITA", "ESQUERDA", "TRAS");
        for (String s : chaves) {
            double[] v = m.tabela.get(s);
            System.out.printf(Locale.US, "  %-14s %8.3f %8.3f %8.3f %8.3f%n", s, v[0], v[1], v[2], v[3]);
        }
    }

}
