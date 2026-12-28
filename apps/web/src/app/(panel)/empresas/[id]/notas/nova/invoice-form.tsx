"use client";

import { useActionState, useState } from "react";
import { emitir, previa } from "./acoes";
import { Alerta, Botao, Campo, Cartao, Entrada, Selecao, Selo, Tabela } from "@/components/ui";
import { UFS } from "@/lib/ufs";
import { moeda, percentual } from "@/lib/formatos";
import type { Esquemas } from "@/lib/api/client";

type Props = {
  empresaId: string;
  perfis: { id: string; nome: string }[];
  perfilAplicado: { nome: string; origem: string };
  ambiente: string;
  proximoNumero: number;
  serie: number;
};

type Item = { chave: number; codigo?: string; descricao?: string; ncm?: string; quantidade?: string; valorUnitario?: string };

const EXEMPLO = {
  destinatario: {
    documento: "11.444.777/0001-61",
    nome: "Atacado Curitiba Ltda",
    logradouro: "Av. Sete de Setembro",
    numeroEndereco: "200",
    bairro: "Centro",
    municipioIbge: "4106902",
    municipio: "Curitiba",
    uf: "PR",
    cep: "80010000",
  },
  itens: [
    { chave: 0, codigo: "ARZ-01", descricao: "Arroz tipo 1 5kg", ncm: "10063021", quantidade: "2", valorUnitario: "600" },
    { chave: 1, codigo: "FEI-01", descricao: "Feijão carioca 1kg", ncm: "07133319", quantidade: "10", valorUnitario: "8,50" },
  ],
};

export function FormularioNota({ empresaId, perfis, perfilAplicado, ambiente, proximoNumero, serie }: Props) {
  const [estadoPrevia, acaoPrevia, calculando] = useActionState(previa.bind(null, empresaId), null);
  const [estadoEmissao, acaoEmitir, emitindo] = useActionState(emitir.bind(null, empresaId), null);
  const [itens, setItens] = useState<Item[]>([{ chave: 0 }]);
  const [destinatario, setDestinatario] = useState<Partial<typeof EXEMPLO.destinatario>>({});
  const [versao, setVersao] = useState(0);
  const ocupado = calculando || emitindo;
  const erro = (estadoEmissao && !estadoEmissao.ok ? estadoEmissao : null) ?? (estadoPrevia && !estadoPrevia.ok ? estadoPrevia : null);

  function preencherExemplo() {
    setDestinatario(EXEMPLO.destinatario);
    setItens(EXEMPLO.itens);
    setVersao((v) => v + 1);
  }

  return (
    <form key={versao} className="space-y-6">
      <div className="flex flex-wrap items-center gap-2 text-sm text-stone-600">
        <span>
          Perfil <strong className="text-stone-900">{perfilAplicado.nome}</strong> ({perfilAplicado.origem}) · série {serie} · próxima nº {proximoNumero}
        </span>
        <Selo tom={ambiente === "PRODUCAO" ? "vermelho" : "ambar"}>{ambiente === "PRODUCAO" ? "Produção" : "Homologação"}</Selo>
        <Botao type="button" variante="fantasma" className="ml-auto" onClick={preencherExemplo}>
          Preencher exemplo
        </Botao>
      </div>

      <Cartao titulo="Destinatário">
        <div className="grid gap-4 sm:grid-cols-6">
          <Campo rotulo="CPF ou CNPJ" className="sm:col-span-2">
            <Entrada name="documento" required defaultValue={destinatario.documento} autoComplete="off" />
          </Campo>
          <Campo rotulo="Nome ou razão social" className="sm:col-span-4">
            <Entrada name="nome" required maxLength={60} defaultValue={destinatario.nome} />
          </Campo>
          <Campo rotulo="Inscrição estadual" ajuda="Vazio = não contribuinte" className="sm:col-span-2">
            <Entrada name="inscricaoEstadual" inputMode="numeric" />
          </Campo>
          <Campo rotulo="E-mail" className="sm:col-span-4">
            <Entrada name="email" type="email" />
          </Campo>
          <Campo rotulo="Logradouro" className="sm:col-span-3">
            <Entrada name="logradouro" required defaultValue={destinatario.logradouro} />
          </Campo>
          <Campo rotulo="Número">
            <Entrada name="numeroEndereco" required defaultValue={destinatario.numeroEndereco} />
          </Campo>
          <Campo rotulo="Complemento" className="sm:col-span-2">
            <Entrada name="complemento" />
          </Campo>
          <Campo rotulo="Bairro" className="sm:col-span-2">
            <Entrada name="bairro" required defaultValue={destinatario.bairro} />
          </Campo>
          <Campo rotulo="Município" className="sm:col-span-2">
            <Entrada name="municipio" required defaultValue={destinatario.municipio} />
          </Campo>
          <Campo rotulo="Código IBGE">
            <Entrada name="municipioIbge" required inputMode="numeric" pattern="\d{7}" defaultValue={destinatario.municipioIbge} />
          </Campo>
          <Campo rotulo="UF">
            <Selecao name="uf" defaultValue={destinatario.uf ?? "SP"}>
              {UFS.map((uf) => (
                <option key={uf}>{uf}</option>
              ))}
            </Selecao>
          </Campo>
          <Campo rotulo="CEP" className="sm:col-span-2">
            <Entrada name="cep" required inputMode="numeric" defaultValue={destinatario.cep} />
          </Campo>
        </div>
      </Cartao>

      <Cartao
        titulo="Itens"
        acoes={
          <Botao type="button" variante="secundario" onClick={() => setItens((atual) => [...atual, { chave: Math.max(...atual.map((i) => i.chave)) + 1 }])}>
            Adicionar item
          </Botao>
        }
      >
        <div className="space-y-3">
          {itens.map((item, i) => (
            <div key={item.chave} className="grid items-end gap-3 sm:grid-cols-[7rem_1fr_7rem_6rem_8rem_6rem_auto]">
              <Campo rotulo="Código">
                <Entrada name={`itens.${i}.codigo`} required defaultValue={item.codigo} />
              </Campo>
              <Campo rotulo="Descrição">
                <Entrada name={`itens.${i}.descricao`} required defaultValue={item.descricao} />
              </Campo>
              <Campo rotulo="NCM">
                <Entrada name={`itens.${i}.ncm`} required inputMode="numeric" pattern="\d{8}" defaultValue={item.ncm} />
              </Campo>
              <Campo rotulo="Qtd.">
                <Entrada name={`itens.${i}.quantidade`} required inputMode="decimal" defaultValue={item.quantidade} />
              </Campo>
              <Campo rotulo="Valor unitário">
                <Entrada name={`itens.${i}.valorUnitario`} required inputMode="decimal" defaultValue={item.valorUnitario} />
              </Campo>
              <Campo rotulo="CFOP" ajuda="Do perfil">
                <Entrada name={`itens.${i}.cfop`} inputMode="numeric" pattern="\d{4}" placeholder="auto" />
              </Campo>
              <Botao
                type="button"
                variante="fantasma"
                aria-label={`Remover item ${i + 1}`}
                disabled={itens.length === 1}
                onClick={() => setItens((atual) => atual.filter((x) => x.chave !== item.chave))}
              >
                ✕
              </Botao>
            </div>
          ))}
        </div>
      </Cartao>

      <Cartao titulo="Opcional">
        <div className="grid gap-4 sm:grid-cols-2">
          <Campo rotulo="Outro perfil só para esta nota">
            <Selecao name="perfilId" defaultValue="">
              <option value="">Usar {perfilAplicado.nome}</option>
              {perfis.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.nome}
                </option>
              ))}
            </Selecao>
          </Campo>
          <Campo rotulo="Informações complementares" ajuda="Somadas ao texto do perfil">
            <Entrada name="informacoesComplementares" maxLength={2000} placeholder="Pedido 123" />
          </Campo>
        </div>
      </Cartao>

      {erro && <ErroDaApi erro={erro} />}
      {estadoPrevia?.ok && estadoPrevia.dados && <PreviaNota previa={estadoPrevia.dados} />}

      <div className="flex flex-wrap gap-3">
        <Botao type="submit" variante="secundario" formAction={acaoPrevia} disabled={ocupado}>
          {calculando ? "Calculando…" : "Ver prévia dos tributos"}
        </Botao>
        <Botao type="submit" formAction={acaoEmitir} disabled={ocupado}>
          {emitindo ? "Enviando à SEFAZ…" : "Emitir NF-e"}
        </Botao>
      </div>
    </form>
  );
}

function ErroDaApi({ erro }: { erro: { codigo: string; mensagem: string; campos?: Record<string, string>; detalhes?: unknown[] } }) {
  const campos = Object.entries(erro.campos ?? {});
  return (
    <Alerta titulo={erro.mensagem}>
      {campos.length > 0 && (
        <ul className="list-inside list-disc">
          {campos.map(([campo, mensagem]) => (
            <li key={campo}>
              <span className="font-mono text-xs">{campo}</span>: {mensagem}
            </li>
          ))}
        </ul>
      )}
      <p className="mt-1 font-mono text-xs opacity-70">{erro.codigo}</p>
    </Alerta>
  );
}

function PreviaNota({ previa }: { previa: Esquemas["PreviaNota"] }) {
  const t = previa.tributosReforma;
  return (
    <Cartao
      titulo={`Prévia · ${previa.naturezaOperacao}`}
      acoes={
        <div className="flex gap-2">
          {previa.interestadual && <Selo tom="azul">Interestadual</Selo>}
          {previa.calculoSimulado && <Selo tom="ambar">Cálculo simulado</Selo>}
        </div>
      }
    >
      <Tabela>
        <thead>
          <tr>
            <th>Item</th>
            <th>CFOP</th>
            <th className="text-right">Valor</th>
            <th className="text-right">ICMS</th>
            <th className="text-right">PIS</th>
            <th className="text-right">COFINS</th>
            <th className="text-right">CBS</th>
            <th className="text-right">IBS UF</th>
            <th className="text-right">IBS mun.</th>
          </tr>
        </thead>
        <tbody>
          {previa.itens?.map((i) => (
            <tr key={i.numero}>
              <td>
                <p>{i.descricao}</p>
                <p className="font-mono text-xs text-stone-500">
                  NCM {i.ncm} · CST {i.ibsCbs.cst} / {i.ibsCbs.cClassTrib}
                </p>
              </td>
              <td className="font-mono">{i.cfop}</td>
              <td className="numero text-right">{moeda(i.valor)}</td>
              <Tributo aliquota={i.icms.aliquota} valor={i.icms.valor} cst={i.icms.cst} />
              <Tributo aliquota={i.pis.aliquota} valor={i.pis.valor} cst={i.pis.cst} />
              <Tributo aliquota={i.cofins.aliquota} valor={i.cofins.valor} cst={i.cofins.cst} />
              <Tributo aliquota={i.ibsCbs.cbs.aliquotaEfetiva} valor={i.ibsCbs.cbs.valor} reducao={i.ibsCbs.cbs.reducao} />
              <Tributo aliquota={i.ibsCbs.ibsUf.aliquotaEfetiva} valor={i.ibsCbs.ibsUf.valor} reducao={i.ibsCbs.ibsUf.reducao} />
              <Tributo aliquota={i.ibsCbs.ibsMunicipio.aliquotaEfetiva} valor={i.ibsCbs.ibsMunicipio.valor} reducao={i.ibsCbs.ibsMunicipio.reducao} />
            </tr>
          ))}
        </tbody>
      </Tabela>
      <dl className="mt-4 grid grid-cols-2 gap-4 text-sm sm:grid-cols-4">
        <Total rotulo="Valor da nota" valor={moeda(previa.valorProdutos)} />
        <Total rotulo="CBS" valor={moeda(t?.cbs)} />
        <Total rotulo="IBS" valor={moeda(Number(t?.ibsUf ?? 0) + Number(t?.ibsMunicipio ?? 0))} />
        <Total rotulo="Imposto seletivo" valor={moeda(t?.impostoSeletivo)} />
      </dl>
    </Cartao>
  );
}

function Tributo({ aliquota, valor, cst, reducao }: { aliquota?: number | null; valor?: number | null; cst?: string; reducao?: number | null }) {
  if (valor == null) {
    return <td className="text-right text-xs text-stone-400">CST {cst}</td>;
  }
  return (
    <td className="numero text-right">
      {moeda(valor)}
      <span className="block text-xs text-stone-500">
        {percentual(aliquota)}
        {reducao ? ` (−${percentual(reducao)})` : ""}
      </span>
    </td>
  );
}

function Total({ rotulo, valor }: { rotulo: string; valor: string }) {
  return (
    <div>
      <dt className="text-xs text-stone-500">{rotulo}</dt>
      <dd className="numero text-base font-semibold">{valor}</dd>
    </div>
  );
}
