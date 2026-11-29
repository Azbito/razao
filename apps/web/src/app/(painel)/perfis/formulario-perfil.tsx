"use client";

import { useActionState, useState } from "react";
import { salvarPerfil } from "./acoes";
import { BotaoEnviar, ResultadoAcao } from "@/components/formulario";
import { AreaTexto, Campo, Cartao, Entrada, Selecao } from "@/components/ui";
import type { Esquemas } from "@/lib/api/client";

type Perfil = Esquemas["DadosPerfil"];

const SEM_INCIDENCIA = ["04", "05", "06", "07", "08", "09"];

export function FormularioPerfil({ id, atual }: { id: string | null; atual?: Perfil }) {
  const [estado, acao] = useActionState(salvarPerfil.bind(null, id), null);
  const [icmsCst, setIcmsCst] = useState(atual?.icms.cst ?? "00");
  const [pisCst, setPisCst] = useState(atual?.pis.cst ?? "01");
  const [cofinsCst, setCofinsCst] = useState(atual?.cofins.cst ?? "01");
  const erros = estado && !estado.ok ? estado.campos : undefined;

  return (
    <form action={acao} className="space-y-6">
      {/* Campos que a tela não mostra: mantêm o valor atual (ou o padrão) ao salvar. */}
      <input type="hidden" name="finalidade" value={atual?.finalidade ?? 1} />
      <input type="hidden" name="origemMercadoria" value={atual?.origemMercadoria ?? 0} />
      <Cartao titulo="Operação">
        <div className="grid gap-4 sm:grid-cols-6">
          <Campo rotulo="Nome do perfil" erro={erros?.nome} className="sm:col-span-4">
            <Entrada name="nome" required maxLength={100} defaultValue={atual?.nome} placeholder="Venda de mercadoria – Lucro Presumido SP" />
          </Campo>
          <label className="flex items-center gap-2 self-end pb-2 text-sm sm:col-span-2">
            <input type="checkbox" name="padraoDoEscritorio" defaultChecked={atual?.padraoDoEscritorio} className="size-4 accent-emerald-700" />
            Padrão do escritório
          </label>
          <Campo rotulo="Natureza da operação" erro={erros?.naturezaOperacao} className="sm:col-span-2">
            <Entrada name="naturezaOperacao" required maxLength={60} defaultValue={atual?.naturezaOperacao ?? "Venda de mercadoria"} />
          </Campo>
          <Campo rotulo="CFOP dentro do estado" erro={erros?.cfopInterno} ajuda="Começa com 5">
            <Entrada name="cfopInterno" required pattern="5\d{3}" defaultValue={atual?.cfopInterno ?? "5102"} />
          </Campo>
          <Campo rotulo="CFOP interestadual" erro={erros?.cfopInterestadual} ajuda="Começa com 6">
            <Entrada name="cfopInterestadual" required pattern="6\d{3}" defaultValue={atual?.cfopInterestadual ?? "6102"} />
          </Campo>
          <Campo rotulo="Unidade padrão">
            <Entrada name="unidadePadrao" maxLength={6} defaultValue={atual?.unidadePadrao ?? "UN"} />
          </Campo>
          <label className="flex items-center gap-2 self-end pb-2 text-sm">
            <input type="checkbox" name="consumidorFinal" defaultChecked={atual?.consumidorFinal} className="size-4 accent-emerald-700" />
            Consumidor final
          </label>
          <Campo rotulo="Presença do comprador" className="sm:col-span-2">
            <Selecao name="presenca" defaultValue={atual?.presenca ?? "9"}>
              <option value="1">Presencial</option>
              <option value="2">Internet</option>
              <option value="3">Teleatendimento</option>
              <option value="9">Outros / não presencial</option>
              <option value="0">Não se aplica</option>
            </Selecao>
          </Campo>
          <Campo rotulo="Frete" className="sm:col-span-2">
            <Selecao name="modalidadeFrete" defaultValue={atual?.modalidadeFrete ?? "9"}>
              <option value="9">Sem frete</option>
              <option value="0">Por conta do emitente</option>
              <option value="1">Por conta do destinatário</option>
              <option value="2">Por conta de terceiros</option>
            </Selecao>
          </Campo>
          <Campo rotulo="Forma de pagamento" className="sm:col-span-2">
            <Selecao name="formaPagamento" defaultValue={atual?.formaPagamento ?? "15"}>
              <option value="15">Boleto</option>
              <option value="17">PIX</option>
              <option value="01">Dinheiro</option>
              <option value="03">Cartão de crédito</option>
              <option value="04">Cartão de débito</option>
              <option value="90">Sem pagamento</option>
            </Selecao>
          </Campo>
        </div>
      </Cartao>

      <Cartao titulo="Tributos atuais">
        <div className="grid gap-4 sm:grid-cols-6">
          <Campo rotulo="ICMS – CST" className="sm:col-span-2">
            <Selecao name="icmsCst" value={icmsCst} onChange={(e) => setIcmsCst(e.target.value as typeof icmsCst)}>
              <option value="00">00 – tributada integralmente</option>
              <option value="40">40 – isenta</option>
              <option value="41">41 – não tributada</option>
              <option value="50">50 – suspensão</option>
            </Selecao>
          </Campo>
          <Campo rotulo="Alíquota interna (%)" erro={erros?.["icms.aliquotasInformadas"]} className="sm:col-span-2">
            <Entrada name="icmsAliquotaInterna" inputMode="decimal" disabled={icmsCst !== "00"} required={icmsCst === "00"} defaultValue={atual?.icms.aliquotaInterna ?? 18} />
          </Campo>
          <Campo rotulo="Alíquota interestadual (%)" className="sm:col-span-2">
            <Entrada name="icmsAliquotaInterestadual" inputMode="decimal" disabled={icmsCst !== "00"} required={icmsCst === "00"} defaultValue={atual?.icms.aliquotaInterestadual ?? 12} />
          </Campo>
          <Contribuicao nome="PIS" prefixo="pis" cst={pisCst} setCst={setPisCst} aliquota={atual?.pis.aliquota ?? 0.65} />
          <Contribuicao nome="COFINS" prefixo="cofins" cst={cofinsCst} setCst={setCofinsCst} aliquota={atual?.cofins.aliquota ?? 3} />
        </div>
      </Cartao>

      <Cartao titulo="Reforma tributária (IBS/CBS)">
        <div className="grid gap-4 sm:grid-cols-6">
          <Campo rotulo="CST" erro={erros?.["ibsCbs.cst"]} ajuda="000 = tributação integral" className="sm:col-span-2">
            <Entrada name="ibsCbsCst" pattern="\d{3}" defaultValue={atual?.ibsCbs?.cst ?? "000"} />
          </Campo>
          <Campo rotulo="cClassTrib" erro={erros?.["ibsCbs.cClassTrib"]} ajuda="Classificação tributária da Receita" className="sm:col-span-2">
            <Entrada name="cClassTrib" pattern="\d{6}" defaultValue={atual?.ibsCbs?.cClassTrib ?? "000001"} />
          </Campo>
          <p className="self-end pb-2 text-xs text-stone-500 sm:col-span-2">As alíquotas de CBS e IBS vêm da calculadora oficial, na hora da emissão.</p>
          <Campo rotulo="Informações complementares" ajuda="Vai em toda nota deste perfil" className="sm:col-span-6">
            <AreaTexto name="informacoesComplementares" maxLength={2000} defaultValue={atual?.informacoesComplementares} />
          </Campo>
        </div>
      </Cartao>

      <ResultadoAcao estado={estado} />
      <BotaoEnviar pendente="Salvando…">{id ? "Salvar alterações" : "Criar perfil"}</BotaoEnviar>
    </form>
  );
}

function Contribuicao({
  nome,
  prefixo,
  cst,
  setCst,
  aliquota,
}: {
  nome: string;
  prefixo: string;
  cst: string;
  setCst: (v: Esquemas["Contribuicao"]["cst"]) => void;
  aliquota: number;
}) {
  const semIncidencia = SEM_INCIDENCIA.includes(cst);
  return (
    <>
      <Campo rotulo={`${nome} – CST`} className="sm:col-span-2">
        <Selecao name={`${prefixo}Cst`} value={cst} onChange={(e) => setCst(e.target.value as Esquemas["Contribuicao"]["cst"])}>
          <option value="01">01 – alíquota básica</option>
          <option value="02">02 – alíquota diferenciada</option>
          <option value="04">04 – monofásica (revenda a zero)</option>
          <option value="06">06 – alíquota zero</option>
          <option value="07">07 – isenta</option>
          <option value="08">08 – sem incidência</option>
          <option value="09">09 – suspensão</option>
        </Selecao>
      </Campo>
      <Campo rotulo={`${nome} (%)`} className="sm:col-span-1">
        <Entrada name={`${prefixo}Aliquota`} inputMode="decimal" disabled={semIncidencia} required={!semIncidencia} defaultValue={aliquota} />
      </Campo>
    </>
  );
}
