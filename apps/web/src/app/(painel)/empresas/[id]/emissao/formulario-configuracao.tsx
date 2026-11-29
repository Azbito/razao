"use client";

import { useActionState } from "react";
import { salvarConfiguracao } from "./acoes";
import { BotaoEnviar, ResultadoAcao } from "@/components/formulario";
import { Campo, Cartao, Entrada, Selecao } from "@/components/ui";
import type { Esquemas } from "@/lib/api/client";

type Props = {
  empresaId: string;
  atual: Esquemas["DadosConfiguracao"] | null;
  perfis: { id: string; nome: string; padrao: boolean }[];
  somenteLeitura: boolean;
};

export function FormularioConfiguracao({ empresaId, atual, perfis, somenteLeitura }: Props) {
  const [estado, acao] = useActionState(salvarConfiguracao.bind(null, empresaId), null);
  const erros = estado && !estado.ok ? estado.campos : undefined;
  const padrao = perfis.find((p) => p.padrao);

  return (
    <form action={acao} className="space-y-6">
      <fieldset disabled={somenteLeitura} className="space-y-6">
        <Cartao titulo="Emitente">
          <div className="grid gap-4 sm:grid-cols-6">
            <Campo rotulo="Inscrição estadual" erro={erros?.inscricaoEstadual} ajuda="Só números, ou ISENTO" className="sm:col-span-2">
              <Entrada name="inscricaoEstadual" required defaultValue={atual?.inscricaoEstadual} />
            </Campo>
            <Campo rotulo="Logradouro" erro={erros?.["endereco.logradouro"]} className="sm:col-span-3">
              <Entrada name="logradouro" required defaultValue={atual?.endereco.logradouro} />
            </Campo>
            <Campo rotulo="Número" erro={erros?.["endereco.numero"]}>
              <Entrada name="numero" required defaultValue={atual?.endereco.numero} />
            </Campo>
            <Campo rotulo="Complemento" className="sm:col-span-2">
              <Entrada name="complemento" defaultValue={atual?.endereco.complemento ?? ""} />
            </Campo>
            <Campo rotulo="Bairro" erro={erros?.["endereco.bairro"]} className="sm:col-span-2">
              <Entrada name="bairro" required defaultValue={atual?.endereco.bairro} />
            </Campo>
            <Campo rotulo="Município" erro={erros?.["endereco.municipio"]} ajuda="UF e código IBGE vêm do cadastro" className="sm:col-span-2">
              <Entrada name="municipio" required defaultValue={atual?.endereco.municipio} />
            </Campo>
            <Campo rotulo="CEP" erro={erros?.["endereco.cep"]} className="sm:col-span-2">
              <Entrada name="cep" required inputMode="numeric" defaultValue={atual?.endereco.cep} />
            </Campo>
          </div>
        </Cartao>

        <Cartao titulo="Numeração e perfil">
          <div className="grid gap-4 sm:grid-cols-6">
            <Campo rotulo="Série" erro={erros?.serie}>
              <Entrada name="serie" type="number" min={0} max={999} defaultValue={atual?.serie ?? 1} />
            </Campo>
            <Campo rotulo="Próximo número" erro={erros?.proximoNumero} ajuda="Só ao migrar de outro emissor" className="sm:col-span-2">
              <Entrada name="proximoNumero" type="number" min={1} placeholder={String(atual?.proximoNumero ?? 1)} />
            </Campo>
            <Campo rotulo="Ambiente" className="sm:col-span-3">
              <Selecao name="ambiente" defaultValue={atual?.ambiente ?? "HOMOLOGACAO"}>
                <option value="HOMOLOGACAO">Homologação (sem valor fiscal)</option>
                <option value="PRODUCAO">Produção</option>
              </Selecao>
            </Campo>
            <Campo rotulo="Perfil de emissão da empresa" className="sm:col-span-6">
              <Selecao name="perfilPadraoId" defaultValue={atual?.perfilPadraoId ?? ""}>
                <option value="">{padrao ? `Padrão do escritório (${padrao.nome})` : "Padrão do escritório (nenhum definido)"}</option>
                {perfis.map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.nome}
                  </option>
                ))}
              </Selecao>
            </Campo>
          </div>
        </Cartao>
      </fieldset>

      <ResultadoAcao estado={estado} />
      {!somenteLeitura && <BotaoEnviar pendente="Salvando…">Salvar configuração</BotaoEnviar>}
    </form>
  );
}
