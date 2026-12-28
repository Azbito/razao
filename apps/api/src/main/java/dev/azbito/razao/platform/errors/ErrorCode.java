package dev.azbito.razao.platform.errors;

import org.springframework.http.HttpStatus;

/**
 * Catálogo de erros da API. O código é estável e é o que o cliente deve tratar; a mensagem é
 * traduzida pelo {@code Accept-Language} (i18n/messages*.properties, chave {@code error.<código>}).
 * Prefixos: GER geral, AUT autenticação, EMP empresas, FIS fiscal, CTB contabilidade,
 * APU apuração, ARM armazenamento de imagens, EMI emissão de notas, REC Receita Federal,
 * EQP equipe. Código publicado nunca muda de significado.
 */
public enum ErrorCode {

    // ---- geral
    GER_001("GER-001", HttpStatus.BAD_REQUEST),           // campos inválidos (Bean Validation)
    GER_002("GER-002", HttpStatus.CONFLICT),              // registro duplicado / referência inválida
    GER_003("GER-003", HttpStatus.BAD_REQUEST),           // corpo da requisição ilegível
    GER_004("GER-004", HttpStatus.CONTENT_TOO_LARGE),     // arquivo maior que o permitido
    GER_005("GER-005", HttpStatus.METHOD_NOT_ALLOWED),
    GER_006("GER-006", HttpStatus.UNSUPPORTED_MEDIA_TYPE),
    GER_007("GER-007", HttpStatus.NOT_FOUND),             // rota inexistente
    GER_008("GER-008", HttpStatus.BAD_REQUEST),           // parâmetro ausente ou com tipo errado
    GER_009("GER-009", HttpStatus.BAD_REQUEST),           // Idempotency-Key fora do formato
    GER_010("GER-010", HttpStatus.UNPROCESSABLE_CONTENT), // mesma chave com outro conteúdo
    GER_011("GER-011", HttpStatus.CONFLICT),              // o mesmo pedido ainda está em andamento
    GER_999("GER-999", HttpStatus.INTERNAL_SERVER_ERROR),

    // ---- autenticação e autorização
    AUT_001("AUT-001", HttpStatus.UNAUTHORIZED),
    AUT_002("AUT-002", HttpStatus.FORBIDDEN),
    AUT_003("AUT-003", HttpStatus.FORBIDDEN),             // token sem escritório
    AUT_004("AUT-004", HttpStatus.FORBIDDEN),             // ainda sem função no escritório

    // ---- empresas
    EMP_001("EMP-001", HttpStatus.NOT_FOUND),
    EMP_002("EMP-002", HttpStatus.UNPROCESSABLE_CONTENT), // CNPJ inválido
    EMP_003("EMP-003", HttpStatus.UNPROCESSABLE_CONTENT), // CNPJ já cadastrado
    EMP_004("EMP-004", HttpStatus.NOT_FOUND),             // empresa sem logo
    EMP_005("EMP-005", HttpStatus.UNPROCESSABLE_CONTENT), // arquivo vazio
    EMP_006("EMP-006", HttpStatus.UNPROCESSABLE_CONTENT), // logo acima do tamanho
    EMP_007("EMP-007", HttpStatus.UNPROCESSABLE_CONTENT), // formato de imagem não aceito
    EMP_008("EMP-008", HttpStatus.BAD_REQUEST),           // arquivo ilegível
    EMP_009("EMP-009", HttpStatus.UNPROCESSABLE_CONTENT), // município não é da UF
    EMP_010("EMP-010", HttpStatus.UNPROCESSABLE_CONTENT), // UF inexistente
    EMP_011("EMP-011", HttpStatus.UNPROCESSABLE_CONTENT), // regime diferente do da matriz ou filial

    // ---- fiscal
    FIS_001("FIS-001", HttpStatus.NOT_FOUND),
    FIS_002("FIS-002", HttpStatus.UNPROCESSABLE_CONTENT), // rejeitado pela calculadora da Receita
    FIS_003("FIS-003", HttpStatus.SERVICE_UNAVAILABLE),   // calculadora fora do ar
    FIS_004("FIS-004", HttpStatus.UNPROCESSABLE_CONTENT), // NF-e já registrada
    FIS_005("FIS-005", HttpStatus.UNPROCESSABLE_CONTENT), // Simples Nacional não suportado (deixou de ocorrer)
    FIS_006("FIS-006", HttpStatus.BAD_GATEWAY),           // resposta incompleta da calculadora
    FIS_007("FIS-007", HttpStatus.UNPROCESSABLE_CONTENT), // chave de acesso inválida
    FIS_008("FIS-008", HttpStatus.UNPROCESSABLE_CONTENT), // chave não bate com os dados informados
    FIS_009("FIS-009", HttpStatus.UNPROCESSABLE_CONTENT), // emissão no futuro
    FIS_010("FIS-010", HttpStatus.UNPROCESSABLE_CONTENT), // sem alíquota publicada para a data
    FIS_011("FIS-011", HttpStatus.UNPROCESSABLE_CONTENT), // compra sem fornecedor
    FIS_012("FIS-012", HttpStatus.UNPROCESSABLE_CONTENT), // mesmo número já registrado
    FIS_013("FIS-013", HttpStatus.UNPROCESSABLE_CONTENT), // documento já cancelado
    FIS_014("FIS-014", HttpStatus.UNPROCESSABLE_CONTENT), // nota emitida aqui se cancela na SEFAZ
    FIS_015("FIS-015", HttpStatus.UNPROCESSABLE_CONTENT), // documento sem crédito a confirmar
    FIS_016("FIS-016", HttpStatus.UNPROCESSABLE_CONTENT), // mês do crédito antes da compra
    FIS_017("FIS-017", HttpStatus.UNPROCESSABLE_CONTENT), // tributos maiores que o valor do item
    FIS_018("FIS-018", HttpStatus.UNPROCESSABLE_CONTENT), // CPF ou CNPJ da outra parte inválido
    FIS_019("FIS-019", HttpStatus.UNPROCESSABLE_CONTENT), // Simples sem alíquota efetiva do mês
    FIS_020("FIS-020", HttpStatus.UNPROCESSABLE_CONTENT), // alíquota do Simples em empresa do regime regular
    FIS_021("FIS-021", HttpStatus.UNPROCESSABLE_CONTENT), // arquivo não é XML de nota fiscal
    FIS_022("FIS-022", HttpStatus.UNPROCESSABLE_CONTENT), // nota de homologação
    FIS_023("FIS-023", HttpStatus.UNPROCESSABLE_CONTENT), // XML sem a autorização da SEFAZ
    FIS_024("FIS-024", HttpStatus.UNPROCESSABLE_CONTENT), // XML alterado depois de assinado
    FIS_025("FIS-025", HttpStatus.UNPROCESSABLE_CONTENT), // devolução, ajuste e outros tipos não atendidos
    FIS_026("FIS-026", HttpStatus.UNPROCESSABLE_CONTENT), // nota de outra empresa
    FIS_027("FIS-027", HttpStatus.UNPROCESSABLE_CONTENT), // cancelamento de nota não registrada
    FIS_028("FIS-028", HttpStatus.UNPROCESSABLE_CONTENT), // arquivos demais ou grandes demais
    FIS_029("FIS-029", HttpStatus.NOT_FOUND),             // documento sem XML guardado
    FIS_030("FIS-030", HttpStatus.UNPROCESSABLE_CONTENT), // competência depois da emissão, ou em nota que não é de serviço
    FIS_031("FIS-031", HttpStatus.UNPROCESSABLE_CONTENT), // retenções maiores que a nota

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
    CTB_010("CTB-010", HttpStatus.UNPROCESSABLE_CONTENT), // lançamento de documento: cancelar o documento
    CTB_011("CTB-011", HttpStatus.UNPROCESSABLE_CONTENT), // lançamento de fechamento: reabrir o mês
    CTB_012("CTB-012", HttpStatus.UNPROCESSABLE_CONTENT), // estorno antes do original
    CTB_013("CTB-013", HttpStatus.UNPROCESSABLE_CONTENT), // lançamento de crédito: desfazer a confirmação
    CTB_014("CTB-014", HttpStatus.UNPROCESSABLE_CONTENT), // data no futuro

    // ---- apuração
    APU_001("APU-001", HttpStatus.NOT_FOUND),
    APU_002("APU-002", HttpStatus.UNPROCESSABLE_CONTENT), // competência já fechada
    APU_003("APU-003", HttpStatus.UNPROCESSABLE_CONTENT), // competência anterior aberta
    APU_004("APU-004", HttpStatus.UNPROCESSABLE_CONTENT), // mês fechado não recebe registro
    APU_005("APU-005", HttpStatus.UNPROCESSABLE_CONTENT), // mês ainda não terminou
    APU_006("APU-006", HttpStatus.UNPROCESSABLE_CONTENT), // só o último mês fechado reabre
    APU_007("APU-007", HttpStatus.UNPROCESSABLE_CONTENT), // mês não está fechado
    APU_008("APU-008", HttpStatus.UNPROCESSABLE_CONTENT), // nota aguardando a SEFAZ
    APU_009("APU-009", HttpStatus.UNPROCESSABLE_CONTENT), // Simples sem alíquota efetiva

    // ---- armazenamento
    ARM_001("ARM-001", HttpStatus.SERVICE_UNAVAILABLE),

    // ---- emissão de NF-e
    EMI_001("EMI-001", HttpStatus.NOT_FOUND),             // perfil de emissão não encontrado
    EMI_002("EMI-002", HttpStatus.UNPROCESSABLE_CONTENT), // empresa sem configuração de emissão
    EMI_003("EMI-003", HttpStatus.UNPROCESSABLE_CONTENT), // nenhum perfil aplicável
    EMI_004("EMI-004", HttpStatus.UNPROCESSABLE_CONTENT), // rejeitada pela SEFAZ
    EMI_005("EMI-005", HttpStatus.NOT_FOUND),             // nota fiscal não encontrada
    EMI_006("EMI-006", HttpStatus.UNPROCESSABLE_CONTENT), // CPF/CNPJ do destinatário inválido
    EMI_008("EMI-008", HttpStatus.CONFLICT),              // perfil em uso
    EMI_009("EMI-009", HttpStatus.UNPROCESSABLE_CONTENT), // numeração voltaria para número já usado
    EMI_010("EMI-010", HttpStatus.NOT_FOUND),             // configuração de emissão não cadastrada
    EMI_011("EMI-011", HttpStatus.UNPROCESSABLE_CONTENT), // XML fora do leiaute oficial
    EMI_012("EMI-012", HttpStatus.UNPROCESSABLE_CONTENT), // situação da nota não permite
    EMI_013("EMI-013", HttpStatus.UNPROCESSABLE_CONTENT), // evento recusado pela SEFAZ
    EMI_014("EMI-014", HttpStatus.UNPROCESSABLE_CONTENT), // empresa sem certificado digital
    EMI_015("EMI-015", HttpStatus.UNPROCESSABLE_CONTENT), // certificado ou senha inválidos
    EMI_016("EMI-016", HttpStatus.UNPROCESSABLE_CONTENT), // certificado de outra empresa
    EMI_017("EMI-017", HttpStatus.UNPROCESSABLE_CONTENT), // certificado vencido
    EMI_018("EMI-018", HttpStatus.UNPROCESSABLE_CONTENT), // perfil não serve para o regime da empresa
    EMI_019("EMI-019", HttpStatus.UNPROCESSABLE_CONTENT), // item com valor zero
    EMI_020("EMI-020", HttpStatus.UNPROCESSABLE_CONTENT), // número já registrado como venda
    EMI_021("EMI-021", HttpStatus.UNPROCESSABLE_CONTENT), // limite de cartas de correção
    EMI_022("EMI-022", HttpStatus.NOT_FOUND),             // certificado não cadastrado

    // ---- emissão de NFS-e
    NFS_001("NFS-001", HttpStatus.NOT_FOUND),             // NFS-e não encontrada
    NFS_002("NFS-002", HttpStatus.UNPROCESSABLE_CONTENT), // empresa sem os dados de NFS-e
    NFS_003("NFS-003", HttpStatus.NOT_FOUND),             // dados de NFS-e não cadastrados
    NFS_004("NFS-004", HttpStatus.NOT_FOUND),             // serviço não encontrado
    NFS_005("NFS-005", HttpStatus.UNPROCESSABLE_CONTENT), // recusada pelo sistema nacional
    NFS_006("NFS-006", HttpStatus.UNPROCESSABLE_CONTENT), // cancelamento recusado
    NFS_007("NFS-007", HttpStatus.UNPROCESSABLE_CONTENT), // situação da nota não permite cancelar
    NFS_008("NFS-008", HttpStatus.UNPROCESSABLE_CONTENT), // código fora das listas nacionais
    NFS_009("NFS-009", HttpStatus.UNPROCESSABLE_CONTENT), // serviço que pede dados de obra, evento ou imóvel
    NFS_010("NFS-010", HttpStatus.UNPROCESSABLE_CONTENT), // cliente é a própria empresa
    NFS_011("NFS-011", HttpStatus.UNPROCESSABLE_CONTENT), // serviço prestado no futuro
    NFS_012("NFS-012", HttpStatus.UNPROCESSABLE_CONTENT), // desconto e retenções maiores que o serviço
    NFS_013("NFS-013", HttpStatus.UNPROCESSABLE_CONTENT), // MEI não tem ISS retido
    NFS_014("NFS-014", HttpStatus.UNPROCESSABLE_CONTENT), // número de declaração já usado
    NFS_015("NFS-015", HttpStatus.UNPROCESSABLE_CONTENT), // serviço sem a atividade do Simples
    NFS_016("NFS-016", HttpStatus.UNPROCESSABLE_CONTENT), // PDF de nota sem autorização
    NFS_017("NFS-017", HttpStatus.CONFLICT),              // já existe serviço com este nome

    // ---- Receita Federal (apuração assistida)
    REC_001("REC-001", HttpStatus.NOT_FOUND),             // credencial não cadastrada
    REC_002("REC-002", HttpStatus.UNPROCESSABLE_CONTENT), // credencial recusada
    REC_003("REC-003", HttpStatus.SERVICE_UNAVAILABLE),   // Receita sem resposta
    REC_004("REC-004", HttpStatus.UNPROCESSABLE_CONTENT), // cota de consultas do dia
    REC_005("REC-005", HttpStatus.UNPROCESSABLE_CONTENT), // cota de acessos da hora
    REC_006("REC-006", HttpStatus.UNPROCESSABLE_CONTENT), // mês sem DARF
    REC_007("REC-007", HttpStatus.UNPROCESSABLE_CONTENT), // credencial removida com o pedido em andamento

    // ---- equipe
    EQP_001("EQP-001", HttpStatus.NOT_FOUND),             // pessoa não encontrada
    EQP_002("EQP-002", HttpStatus.NOT_FOUND),             // função não encontrada
    EQP_003("EQP-003", HttpStatus.CONFLICT),              // já existe função com este nome
    EQP_004("EQP-004", HttpStatus.CONFLICT),              // função com gente nela
    EQP_005("EQP-005", HttpStatus.UNPROCESSABLE_CONTENT), // mudar o próprio acesso
    EQP_006("EQP-006", HttpStatus.UNPROCESSABLE_CONTENT); // empresa desconhecida

    private final String code;
    private final HttpStatus status;

    ErrorCode(String code, HttpStatus status) {
        this.code = code;
        this.status = status;
    }

    public String code() {
        return code;
    }

    public HttpStatus status() {
        return status;
    }

    /** Chave da mensagem em i18n/messages*.properties. */
    public String key() {
        return "error." + code;
    }
}
