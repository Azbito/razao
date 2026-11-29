import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { api, dados } from "@/lib/api/client";
import { usuarioAtual } from "@/lib/sessao";
import { cnpj } from "@/lib/formatos";
import { Carregando, Selo, Tabela, Titulo, Vazio } from "@/components/ui";
import { NovaEmpresa } from "./nova-empresa";

export const metadata: Metadata = { title: "Empresas" };

export default function Empresas() {
  return (
    <div className="space-y-6">
      <Titulo subtitulo="Empresas-clientes do escritório. Cada escritório só enxerga as suas.">Empresas</Titulo>
      <Suspense fallback={<Carregando />}>
        <ListaEmpresas />
      </Suspense>
    </div>
  );
}

async function ListaEmpresas() {
  const [usuario, cliente] = await Promise.all([usuarioAtual(), api()]);
  const empresas = dados(await cliente.GET("/api/companies"));
  return (
    <div className="space-y-4">
      {usuario?.podeEscrever && <NovaEmpresa />}
      {empresas.length === 0 ? (
        <Vazio>Nenhuma empresa cadastrada ainda.</Vazio>
      ) : (
        <Tabela>
          <thead>
            <tr>
              <th>Razão social</th>
              <th>CNPJ</th>
              <th>UF</th>
              <th>Regime</th>
            </tr>
          </thead>
          <tbody>
            {empresas.map((e) => (
              <tr key={e.id} className="hover:bg-stone-50">
                <td>
                  <Link href={`/empresas/${e.id}/notas`} className="font-medium text-stone-900 hover:text-emerald-800">
                    {e.razaoSocial}
                  </Link>
                </td>
                <td className="font-mono text-xs">{cnpj(e.cnpj!)}</td>
                <td>{e.uf}</td>
                <td>
                  <Selo tom={e.regime === "REGULAR" ? "verde" : "ambar"}>{e.regime === "REGULAR" ? "Regular" : "Simples Nacional"}</Selo>
                </td>
              </tr>
            ))}
          </tbody>
        </Tabela>
      )}
    </div>
  );
}
