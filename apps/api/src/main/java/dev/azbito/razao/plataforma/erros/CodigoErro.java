package dev.azbito.razao.plataforma.erros;

import org.springframework.http.HttpStatus;

/**
 * Catálogo de erros da API. O código é estável e é o que o cliente deve tratar; a mensagem é
 * traduzida pelo {@code Accept-Language} (i18n/mensagens*.properties, chave {@code erro.<código>}).
 * Prefixos: GER geral, AUT autenticação, EMP empresas, FIS fiscal, CTB contabilidade,
 * APU apuração, ARM armazenamento de imagens, EMI emissão de NF-e. Código publicado nunca muda de significado.
 */
public enum CodigoErro {

    // ---- geral
    GER_001("GER-001", HttpStatus.BAD_REQUEST),           // campos inválidos (Bean Validation)
    GER_002("GER-002", HttpStatus.CONFLICT),              // registro duplicado / referência inválida
    GER_003("GER-003", HttpStatus.BAD_REQUEST),           // corpo da requisição ilegível
    GER_004("GER-004", HttpStatus.CONTENT_TOO_LARGE),     // arquivo maior que o permitido
    GER_005("GER-005", HttpStatus.METHOD_NOT_ALLOWED),
    GER_006("GER-006", HttpStatus.UNSUPPORTED_MEDIA_TYPE),
    GER_007("GER-007", HttpStatus.NOT_FOUND),             // rota inexistente
    GER_008("GER-008", HttpStatus.BAD_REQUEST),           // parâmetro ausente ou com tipo errado
    GER_999("GER-999", HttpStatus.INTERNAL_SERVER_ERROR),

    // ---- autenticação e autorização
    AUT_001("AUT-001", HttpStatus.UNAUTHORIZED),
    AUT_002("AUT-002", HttpStatus.FORBIDDEN),
    AUT_003("AUT-003", HttpStatus.FORBIDDEN),             // token sem escritório

    // ---- empresas
    EMP_001("EMP-001", HttpStatus.NOT_FOUND),
    EMP_002("EMP-002", HttpStatus.UNPROCESSABLE_CONTENT), // CNPJ inválido
    EMP_003("EMP-003", HttpStatus.UNPROCESSABLE_CONTENT), // CNPJ já cadastrado
    EMP_004("EMP-004", HttpStatus.NOT_FOUND),             // empresa sem logo
    EMP_005("EMP-005", HttpStatus.UNPROCESSABLE_CONTENT), // arquivo vazio
    EMP_006("EMP-006", HttpStatus.UNPROCESSABLE_CONTENT), // logo acima do tamanho
    EMP_007("EMP-007", HttpStatus.UNPROCESSABLE_CONTENT), // formato de imagem não aceito
    EMP_008("EMP-008", HttpStatus.BAD_REQUEST),           // arquivo ilegível

    // ---- fiscal
    FIS_001("FIS-001", HttpStatus.NOT_FOUND),
    FIS_002("FIS-002", HttpStatus.UNPROCESSABLE_CONTENT), // rejeitado pela calculadora da Receita
    FIS_003("FIS-003", HttpStatus.SERVICE_UNAVAILABLE),   // calculadora fora do ar
    FIS_004("FIS-004", HttpStatus.UNPROCESSABLE_CONTENT), // NF-e já registrada
    FIS_005("FIS-005", HttpStatus.UNPROCESSABLE_CONTENT), // Simples Nacional não suportado
    FIS_006("FIS-006", HttpStatus.BAD_GATEWAY),           // resposta incompleta da calculadora

    // ---- contabilidade
    CTB_001("CTB-001", HttpStatus.NOT_FOUND),
    CTB_002("CTB-002", HttpStatus.UNPROCESSABLE_CONTENT), // débitos ≠ créditos
    CTB_003("CTB-003", HttpStatus.UNPROCESSABLE_CONTENT), // menos de duas partidas
    CTB_004("CTB-004", HttpStatus.UNPROCESSABLE_CONTENT), // valor negativo
    CTB_005("CTB-005", HttpStatus.UNPROCESSABLE_CONTENT), // falta débito ou crédito
    CTB_006("CTB-006", HttpStatus.UNPROCESSABLE_CONTENT), // estorno de estorno
    CTB_007("CTB-007", HttpStatus.UNPROCESSABLE_CONTENT), // já estornado
    CTB_008("CTB-008", HttpStatus.UNPROCESSABLE_CONTENT), // conta sintética
    CTB_009("CTB-009", HttpStatus.UNPROCESSABLE_CONTENT), // conta inexistente

    // ---- apuração
    APU_001("APU-001", HttpStatus.NOT_FOUND),
    APU_002("APU-002", HttpStatus.UNPROCESSABLE_CONTENT), // competência já fechada
    APU_003("APU-003", HttpStatus.UNPROCESSABLE_CONTENT), // competência anterior aberta

    // ---- armazenamento
    ARM_001("ARM-001", HttpStatus.SERVICE_UNAVAILABLE),

    // ---- emissão de NF-e
    EMI_001("EMI-001", HttpStatus.NOT_FOUND),             // perfil de emissão não encontrado
    EMI_002("EMI-002", HttpStatus.UNPROCESSABLE_CONTENT), // empresa sem configuração de emissão
    EMI_003("EMI-003", HttpStatus.UNPROCESSABLE_CONTENT), // nenhum perfil aplicável
    EMI_004("EMI-004", HttpStatus.UNPROCESSABLE_CONTENT), // rejeitada pela SEFAZ
    EMI_005("EMI-005", HttpStatus.NOT_FOUND),             // nota fiscal não encontrada
    EMI_006("EMI-006", HttpStatus.UNPROCESSABLE_CONTENT), // CPF/CNPJ do destinatário inválido
    EMI_007("EMI-007", HttpStatus.SERVICE_UNAVAILABLE),   // SEFAZ indisponível
    EMI_008("EMI-008", HttpStatus.CONFLICT),              // perfil em uso
    EMI_009("EMI-009", HttpStatus.UNPROCESSABLE_CONTENT), // numeração voltaria para número já usado
    EMI_010("EMI-010", HttpStatus.NOT_FOUND);             // configuração de emissão não cadastrada

    private final String codigo;
    private final HttpStatus status;

    CodigoErro(String codigo, HttpStatus status) {
        this.codigo = codigo;
        this.status = status;
    }

    public String codigo() {
        return codigo;
    }

    public HttpStatus status() {
        return status;
    }

    /** Chave da mensagem em i18n/mensagens*.properties. */
    public String chave() {
        return "erro." + codigo;
    }
}
