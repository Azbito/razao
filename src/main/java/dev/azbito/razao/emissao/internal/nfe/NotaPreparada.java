package dev.azbito.razao.emissao.internal.nfe;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Tudo o que vai no XML, já resolvido (perfil aplicado, tributos calculados). O montador do XML não
 * decide nada: só escreve.
 */
public record NotaPreparada(
    ChaveDeAcesso chave,
    int codigoNumerico,
    int serie,
    int numero,
    String naturezaOperacao,
    OffsetDateTime emitidaEm,
    Ambiente ambiente,
    int finalidade,
    boolean consumidorFinal,
    int presenca,
    Emitente emitente,
    Destinatario destinatario,
    List<Item> itens,
    int modalidadeFrete,
    String formaPagamento,
    String informacoesComplementares) {

    public enum Ambiente {
        PRODUCAO(1), HOMOLOGACAO(2);

        public final int codigo;

        Ambiente(int codigo) {
            this.codigo = codigo;
        }
    }

    public boolean interestadual() {
        return !emitente.endereco().uf().equals(destinatario.endereco().uf());
    }

    public record Endereco(String logradouro, String numero, String complemento, String bairro, int municipioIbge,
                           String municipio, String uf, String cep) {

        public int codigoUf() {
            return municipioIbge / 100_000;
        }
    }

    /** CRT 3 (regime normal): o Simples Nacional não emite por aqui. */
    public record Emitente(String cnpj, String razaoSocial, Endereco endereco, String inscricaoEstadual) {
    }

    /** {@code cnpj} ou {@code cpf}. Sem inscrição estadual o destinatário é tratado como não contribuinte. */
    public record Destinatario(String cnpj, String cpf, String nome, Endereco endereco, String inscricaoEstadual,
                               String email) {
    }

    public record Item(
        int numero,
        String codigo,
        String descricao,
        String ncm,
        String cfop,
        String unidade,
        BigDecimal quantidade,
        BigDecimal valorUnitario,
        BigDecimal valor,
        Icms icms,
        Contribuicao pis,
        Contribuicao cofins,
        IbsCbs ibsCbs) {
    }

    /** {@code aliquota}/{@code valor} nulos para CST sem destaque (40, 41, 50). */
    public record Icms(int origem, String cst, BigDecimal base, BigDecimal aliquota, BigDecimal valor) {
    }

    /** PIS ou COFINS. CST 01/02 tributado pela alíquota; 04 a 09 sem incidência. */
    public record Contribuicao(String cst, BigDecimal base, BigDecimal aliquota, BigDecimal valor) {

        public boolean tributada() {
            return "01".equals(cst) || "02".equals(cst);
        }
    }

    /** Grupo IBSCBS (NT 2025.002). Sem base de cálculo, só CST e cClassTrib vão para o XML. */
    public record IbsCbs(String cst, String cClassTrib, BigDecimal base, Parcela ibsUf, Parcela ibsMunicipio, Parcela cbs) {
    }

    /**
     * @param aliquota          alíquota nominal
     * @param reducao           percentual de redução (gRed), nulo se não houver
     * @param aliquotaEfetiva   já com a redução
     */
    public record Parcela(BigDecimal aliquota, BigDecimal reducao, BigDecimal aliquotaEfetiva, BigDecimal valor) {
    }
}
