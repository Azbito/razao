import type { Schemas } from "@/lib/api/client";
import { decimal, formatServiceCode, money, percent } from "@/lib/format";
import { activityLabel } from "@/lib/labels";
import { Table } from "@/components/ui";

/** Documentos gravados antes da calculadora 1.7.3 ser lida por inteiro guardam linhas como "CBS: null". */
const calculationNotes = (text = "") =>
  text
    .split("\n")
    .filter((line) => !line.endsWith(": null"))
    .join("\n");

type Props = {
  items: Schemas["TaxDocumentViewItemView"][];
  /** A calculadora usou as alíquotas que o Razão mandou, e não as da base dela. */
  ownRates: boolean;
};

/** Tributos por item de um documento fiscal, com a memória de cálculo devolvida pela Receita. */
export function TaxedItems({ items, ownRates }: Props) {
  return (
    <section className="space-y-2">
      <ItemTable items={items} />
      {ownRates && <p className="text-xs text-muted">Cálculo da calculadora da Receita, com as alíquotas vigentes informadas pelo Razão.</p>}
    </section>
  );
}

function ItemTable({ items }: { items: Props["items"] }) {
  return (
    <Table>
      <thead>
        <tr>
          <th>Item</th>
          <th className="text-right">Quantidade</th>
          <th className="text-right">Valor</th>
          <th className="text-right">Base de CBS e IBS</th>
          <th className="text-right">CBS</th>
          <th className="text-right">IBS estadual</th>
          <th className="text-right">IBS municipal</th>
          <th className="text-right">Imposto Seletivo</th>
        </tr>
      </thead>
      {/* Um tbody por item: a memória de cálculo é a segunda linha dele. */}
      {items.map((item) => (
        <tbody key={item.number}>
          <tr>
            <td>
              <p className="font-medium">{item.description}</p>
              <p className="font-mono text-xs text-muted">
                {itemCode(item)}
                {item.taxSituation && ` · CST ${item.taxSituation} / ${item.taxClassification}`}
              </p>
              {item.activityCode && <p className="text-xs text-muted">{activityLabel(item.activityCode)}</p>}
            </td>
            <td className="tabular text-right">
              {decimal(item.quantity)} {item.unit}
            </td>
            <td className="tabular text-right">{money(item.amount)}</td>
            <td className="tabular text-right">{money(item.taxBase)}</td>
            <TaxCell value={item.cbs} rate={item.cbsRate} />
            <TaxCell value={item.ibsState} rate={item.ibsStateRate} />
            <TaxCell value={item.ibsCity} rate={item.ibsCityRate} />
            <td className="tabular text-right">{money(item.selectiveTax)}</td>
          </tr>
          {calculationNotes(item.calculationNote) && (
            <tr className="border-t-0!">
              <td colSpan={8} className="pt-0!">
                <details>
                  <summary className="w-fit cursor-pointer text-xs font-medium text-link">Memória de cálculo</summary>
                  <p className="mt-2 max-w-[75ch] text-sm leading-relaxed whitespace-pre-line text-ink">{calculationNotes(item.calculationNote)}</p>
                </details>
              </td>
            </tr>
          )}
        </tbody>
      ))}
    </Table>
  );
}

/** Serviço importado pode vir sem NBS; o código da lista nacional ele sempre tem. */
function itemCode({ commodityCode, serviceCode, serviceListCode }: Props["items"][number]) {
  if (commodityCode) return `NCM ${commodityCode}`;
  return [serviceListCode && `Serviço ${formatServiceCode(serviceListCode)}`, serviceCode && `NBS ${serviceCode}`].filter(Boolean).join(" · ");
}

function TaxCell({ value, rate }: { value: number; rate: number }) {
  return (
    <td className="tabular text-right">
      {money(value)}
      <span className="block text-xs text-muted">{percent(rate)}</span>
    </td>
  );
}
