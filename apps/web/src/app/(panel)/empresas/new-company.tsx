"use client";

import { useActionState, useState } from "react";
import { cadastrarEmpresa } from "./acoes";
import { BotaoEnviar, ResultadoAcao } from "@/components/formulario";
import { Botao, Campo, Entrada, Selecao } from "@/components/ui";
import { UFS } from "@/lib/ufs";

export function NovaEmpresa() {
  const [aberto, setAberto] = useState(false);
  const [estado, acao] = useActionState(cadastrarEmpresa, null);
  const erros = estado && !estado.ok ? estado.campos : undefined;

  if (!aberto) {
    return <Botao onClick={() => setAberto(true)}>Nova empresa</Botao>;
  }
  return (
    <form action={acao} className="grid gap-4 rounded-lg border border-stone-200 bg-white p-5 sm:grid-cols-6">
      <Campo rotulo="CNPJ" erro={erros?.cnpj} ajuda="Numérico ou alfanumérico" className="sm:col-span-2">
        <Entrada name="cnpj" required placeholder="12.ABC.345/01DE-35" autoComplete="off" />
      </Campo>
      <Campo rotulo="Razão social" erro={erros?.razaoSocial} className="sm:col-span-4">
        <Entrada name="razaoSocial" required maxLength={150} />
      </Campo>
      <Campo rotulo="UF" erro={erros?.uf}>
        <Selecao name="uf" defaultValue="SP">
          {UFS.map((uf) => (
            <option key={uf}>{uf}</option>
          ))}
        </Selecao>
      </Campo>
      <Campo rotulo="Município (código IBGE)" erro={erros?.municipioIbge} className="sm:col-span-2">
        <Entrada name="municipioIbge" required inputMode="numeric" pattern="\d{7}" placeholder="3554003" />
      </Campo>
      <Campo rotulo="Regime" erro={erros?.regime} className="sm:col-span-3">
        <Selecao name="regime" defaultValue="REGULAR">
          <option value="REGULAR">Regime regular (Lucro Real/Presumido)</option>
          <option value="SIMPLES_NACIONAL">Simples Nacional</option>
        </Selecao>
      </Campo>
      <div className="flex flex-col gap-3 sm:col-span-6">
        <ResultadoAcao estado={estado} />
        <div className="flex gap-2">
          <BotaoEnviar pendente="Cadastrando…">Cadastrar</BotaoEnviar>
          <Botao type="button" variante="fantasma" onClick={() => setAberto(false)}>
            Cancelar
          </Botao>
        </div>
      </div>
    </form>
  );
}
