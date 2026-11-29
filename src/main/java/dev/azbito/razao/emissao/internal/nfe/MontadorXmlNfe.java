package dev.azbito.razao.emissao.internal.nfe;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.function.Function;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.Contribuicao;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.Endereco;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.IbsCbs;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.Item;
import dev.azbito.razao.emissao.internal.nfe.NotaPreparada.Parcela;

/**
 * Escreve o XML da NF-e, leiaute 4.00 com o grupo IBSCBS da reforma tributária (NT 2025.002).
 * A ordem dos elementos segue o XSD oficial; o teste valida o resultado contra ele.
 */
public final class MontadorXmlNfe {

    public static final String NS = "http://www.portalfiscal.inf.br/nfe";
    public static final String VERSAO = "4.00";
    /** Exigido pela SEFAZ no nome do destinatário em homologação (regra 598). */
    static final String NOME_HOMOLOGACAO = "NF-E EMITIDA EM AMBIENTE DE HOMOLOGACAO - SEM VALOR FISCAL";
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx");

    private final String versaoAplicativo;

    public MontadorXmlNfe(String versaoAplicativo) {
        this.versaoAplicativo = versaoAplicativo;
    }

    public Document montar(NotaPreparada n) {
        Document doc = novoDocumento();
        Element nfe = doc.createElementNS(NS, "NFe");
        doc.appendChild(nfe);
        Element inf = el(nfe, "infNFe");
        inf.setAttribute("versao", VERSAO);
        inf.setAttribute("Id", n.chave().id());
        inf.setIdAttribute("Id", true);

        ide(inf, n);
        emitente(inf, n);
        destinatario(inf, n);
        for (Item item : n.itens()) {
            detalhe(inf, item);
        }
        totais(inf, n);
        Element transp = el(inf, "transp");
        el(transp, "modFrete", n.modalidadeFrete());
        Element detPag = el(el(inf, "pag"), "detPag");
        el(detPag, "tPag", n.formaPagamento());
        el(detPag, "vPag", reais(valorNota(n)));
        if (n.informacoesComplementares() != null && !n.informacoesComplementares().isBlank()) {
            el(el(inf, "infAdic"), "infCpl", n.informacoesComplementares().strip());
        }
        return doc;
    }

    private void ide(Element inf, NotaPreparada n) {
        Element ide = el(inf, "ide");
        el(ide, "cUF", n.emitente().endereco().codigoUf());
        el(ide, "cNF", "%08d".formatted(n.codigoNumerico()));
        el(ide, "natOp", n.naturezaOperacao());
        el(ide, "mod", 55);
        el(ide, "serie", n.serie());
        el(ide, "nNF", n.numero());
        el(ide, "dhEmi", DATA_HORA.format(n.emitidaEm()));
        el(ide, "tpNF", 1);
        el(ide, "idDest", n.interestadual() ? 2 : 1);
        el(ide, "cMunFG", n.emitente().endereco().municipioIbge());
        el(ide, "tpImp", 1);
        el(ide, "tpEmis", 1);
        el(ide, "cDV", n.chave().digito());
        el(ide, "tpAmb", n.ambiente().codigo);
        el(ide, "finNFe", n.finalidade());
        el(ide, "indFinal", n.consumidorFinal() ? 1 : 0);
        el(ide, "indPres", n.presenca());
        el(ide, "procEmi", 0);
        el(ide, "verProc", versaoAplicativo);
    }

    private void emitente(Element inf, NotaPreparada n) {
        var e = n.emitente();
        Element emit = el(inf, "emit");
        el(emit, "CNPJ", e.cnpj());
        el(emit, "xNome", e.razaoSocial());
        endereco(el(emit, "enderEmit"), e.endereco());
        el(emit, "IE", e.inscricaoEstadual());
        el(emit, "CRT", 3);
    }

    private void destinatario(Element inf, NotaPreparada n) {
        var d = n.destinatario();
        Element dest = el(inf, "dest");
        if (d.cnpj() != null) {
            el(dest, "CNPJ", d.cnpj());
        } else {
            el(dest, "CPF", d.cpf());
        }
        el(dest, "xNome", n.ambiente() == NotaPreparada.Ambiente.HOMOLOGACAO ? NOME_HOMOLOGACAO : d.nome());
        endereco(el(dest, "enderDest"), d.endereco());
        boolean contribuinte = d.inscricaoEstadual() != null && !d.inscricaoEstadual().isBlank();
        el(dest, "indIEDest", contribuinte ? 1 : 9);
        if (contribuinte) {
            el(dest, "IE", d.inscricaoEstadual());
        }
        if (d.email() != null && !d.email().isBlank()) {
            el(dest, "email", d.email());
        }
    }

    private void endereco(Element pai, Endereco e) {
        el(pai, "xLgr", e.logradouro());
        el(pai, "nro", e.numero());
        if (e.complemento() != null && !e.complemento().isBlank()) {
            el(pai, "xCpl", e.complemento());
        }
        el(pai, "xBairro", e.bairro());
        el(pai, "cMun", e.municipioIbge());
        el(pai, "xMun", e.municipio());
        el(pai, "UF", e.uf());
        el(pai, "CEP", e.cep());
        el(pai, "cPais", 1058);
        el(pai, "xPais", "BRASIL");
    }

    private void detalhe(Element inf, Item item) {
        Element det = el(inf, "det");
        det.setAttribute("nItem", String.valueOf(item.numero()));

        Element prod = el(det, "prod");
        el(prod, "cProd", item.codigo());
        el(prod, "cEAN", "SEM GTIN");
        el(prod, "xProd", item.descricao());
        el(prod, "NCM", item.ncm());
        el(prod, "CFOP", item.cfop());
        el(prod, "uCom", item.unidade());
        el(prod, "qCom", quantidade(item.quantidade()));
        el(prod, "vUnCom", unitario(item.valorUnitario()));
        el(prod, "vProd", reais(item.valor()));
        el(prod, "cEANTrib", "SEM GTIN");
        el(prod, "uTrib", item.unidade());
        el(prod, "qTrib", quantidade(item.quantidade()));
        el(prod, "vUnTrib", unitario(item.valorUnitario()));
        el(prod, "indTot", 1);

        Element imposto = el(det, "imposto");
        icms(el(imposto, "ICMS"), item.icms());
        contribuicao(el(imposto, "PIS"), "PIS", item.pis());
        contribuicao(el(imposto, "COFINS"), "COFINS", item.cofins());
        ibsCbs(el(imposto, "IBSCBS"), item.ibsCbs());
    }

    private void icms(Element icms, NotaPreparada.Icms i) {
        if ("00".equals(i.cst())) {
            Element g = el(icms, "ICMS00");
            el(g, "orig", i.origem());
            el(g, "CST", "00");
            el(g, "modBC", 3);
            el(g, "vBC", reais(i.base()));
            el(g, "pICMS", aliquota(i.aliquota()));
            el(g, "vICMS", reais(i.valor()));
        } else {
            // 40 isenta, 41 não tributada, 50 suspensão: mesmo grupo
            Element g = el(icms, "ICMS40");
            el(g, "orig", i.origem());
            el(g, "CST", i.cst());
        }
    }

    private void contribuicao(Element pai, String tributo, Contribuicao c) {
        if (c.tributada()) {
            Element g = el(pai, tributo + "Aliq");
            el(g, "CST", c.cst());
            el(g, "vBC", reais(c.base()));
            el(g, "p" + tributo, aliquota(c.aliquota()));
            el(g, "v" + tributo, reais(c.valor()));
        } else {
            el(el(pai, tributo + "NT"), "CST", c.cst());
        }
    }

    private void ibsCbs(Element pai, IbsCbs t) {
        el(pai, "CST", t.cst());
        el(pai, "cClassTrib", t.cClassTrib());
        if (t.base() == null || t.base().signum() == 0) {
            return; // imunidade, isenção etc.: sem grupo de valores
        }
        Element g = el(pai, "gIBSCBS");
        el(g, "vBC", reais(t.base()));
        parcela(el(g, "gIBSUF"), "IBSUF", t.ibsUf());
        parcela(el(g, "gIBSMun"), "IBSMun", t.ibsMunicipio());
        el(g, "vIBS", reais(t.ibsUf().valor().add(t.ibsMunicipio().valor())));
        parcela(el(g, "gCBS"), "CBS", t.cbs());
    }

    private void parcela(Element g, String sufixo, Parcela p) {
        el(g, "p" + sufixo, aliquota(p.aliquota()));
        if (p.reducao() != null && p.reducao().signum() > 0) {
            Element red = el(g, "gRed");
            el(red, "pRedAliq", aliquota(p.reducao()));
            el(red, "pAliqEfet", aliquota(p.aliquotaEfetiva()));
        }
        el(g, "v" + sufixo, reais(p.valor()));
    }

    private void totais(Element inf, NotaPreparada n) {
        Element total = el(inf, "total");
        Element icmsTot = el(total, "ICMSTot");
        el(icmsTot, "vBC", soma(n, i -> "00".equals(i.icms().cst()) ? i.icms().base() : null));
        el(icmsTot, "vICMS", soma(n, i -> i.icms().valor()));
        for (String zero : new String[] {"vICMSDeson", "vFCP", "vBCST", "vST", "vFCPST", "vFCPSTRet"}) {
            el(icmsTot, zero, "0.00");
        }
        el(icmsTot, "vProd", soma(n, Item::valor));
        for (String zero : new String[] {"vFrete", "vSeg", "vDesc", "vII", "vIPI", "vIPIDevol"}) {
            el(icmsTot, zero, "0.00");
        }
        el(icmsTot, "vPIS", soma(n, i -> i.pis().valor()));
        el(icmsTot, "vCOFINS", soma(n, i -> i.cofins().valor()));
        el(icmsTot, "vOutro", "0.00");
        el(icmsTot, "vNF", reais(valorNota(n)));

        Element tot = el(total, "IBSCBSTot");
        el(tot, "vBCIBSCBS", soma(n, i -> i.ibsCbs().base()));
        Element gIbs = el(tot, "gIBS");
        Element gUf = el(gIbs, "gIBSUF");
        el(gUf, "vDif", "0.00");
        el(gUf, "vDevTrib", "0.00");
        el(gUf, "vIBSUF", soma(n, i -> valor(i.ibsCbs().ibsUf())));
        Element gMun = el(gIbs, "gIBSMun");
        el(gMun, "vDif", "0.00");
        el(gMun, "vDevTrib", "0.00");
        el(gMun, "vIBSMun", soma(n, i -> valor(i.ibsCbs().ibsMunicipio())));
        el(gIbs, "vIBS", soma(n, i -> add(valor(i.ibsCbs().ibsUf()), valor(i.ibsCbs().ibsMunicipio()))));
        el(gIbs, "vCredPres", "0.00");
        el(gIbs, "vCredPresCondSus", "0.00");
        Element gCbs = el(tot, "gCBS");
        el(gCbs, "vDif", "0.00");
        el(gCbs, "vDevTrib", "0.00");
        el(gCbs, "vCBS", soma(n, i -> valor(i.ibsCbs().cbs())));
        el(gCbs, "vCredPres", "0.00");
        el(gCbs, "vCredPresCondSus", "0.00");
    }

    /**
     * Valor da nota. Sem IPI, ST, frete ou desconto, é a soma dos produtos. CBS e IBS são "por fora"
     * e em 2026 têm caráter informativo, então não entram no vNF.
     */
    public static BigDecimal valorNota(NotaPreparada n) {
        return n.itens().stream().map(Item::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal valor(Parcela p) {
        return p == null ? null : p.valor();
    }

    private static BigDecimal add(BigDecimal a, BigDecimal b) {
        return (a == null ? BigDecimal.ZERO : a).add(b == null ? BigDecimal.ZERO : b);
    }

    private static String soma(NotaPreparada n, Function<Item, BigDecimal> campo) {
        return reais(n.itens().stream().map(campo).map(v -> v == null ? BigDecimal.ZERO : v)
            .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    static String reais(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    static String aliquota(BigDecimal v) {
        BigDecimal s = v.stripTrailingZeros();
        int escala = Math.clamp(s.scale(), 2, 4);
        return v.setScale(escala, RoundingMode.HALF_UP).toPlainString();
    }

    static String quantidade(BigDecimal v) {
        return v.setScale(4, RoundingMode.HALF_UP).toPlainString();
    }

    static String unitario(BigDecimal v) {
        BigDecimal s = v.stripTrailingZeros();
        int escala = Math.clamp(s.scale(), 2, 10);
        return v.setScale(escala, RoundingMode.HALF_UP).toPlainString();
    }

    private static Element el(Element pai, String nome) {
        Element e = pai.getOwnerDocument().createElementNS(NS, nome);
        pai.appendChild(e);
        return e;
    }

    private static Element el(Element pai, String nome, Object texto) {
        Element e = el(pai, nome);
        e.setTextContent(String.valueOf(texto));
        return e;
    }

    static Document novoDocumento() {
        try {
            var f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            return f.newDocumentBuilder().newDocument();
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException(e);
        }
    }
}
