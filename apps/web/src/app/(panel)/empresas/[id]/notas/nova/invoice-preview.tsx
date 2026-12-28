import { Badge, Card, Table } from "@/components/ui";
import type { Schemas } from "@/lib/api/client";
import { decimal, money, percent } from "@/lib/format";

type Preview = Schemas["InvoicePreview"];
type Item = Schemas["PreparedInvoiceItem"];

/** Prévia: os mesmos números que iriam na nota, sem número reservado e sem nada gravado. */
export function InvoicePreviewCard({ preview }: { preview: Preview }) {
  const { items, reformTaxes: taxes } = preview;
  // Coluna que a nota não tem (PIS depois de 28/02/2027, CBS no MEI, DIFAL dentro do estado) não aparece vazia.
  const shows = {
    contributions: items.some((item) => item.pis || item.cofins),
    share: items.some((item) => item.interstateShare),
    reform: items.some((item) => item.ibsCbs?.cbs),
  };
  return (
    <Card
      title={`Prévia: ${preview.operationDescription}`}
      actions={
        <div className="flex flex-wrap gap-2">
          {preview.interstate && <Badge tone="info">Interestadual</Badge>}
          {preview.finalConsumer && <Badge tone="info">Consumidor final</Badge>}
        </div>
      }
    >
      <Table flush>
        <thead>
          <tr>
            <th>Item</th>
            <th>CFOP</th>
            <th className="text-right">Valor</th>
            <th className="text-right">ICMS</th>
            {shows.share && <th className="text-right">ICMS do destino</th>}
            {shows.contributions && <th className="text-right">PIS</th>}
            {shows.contributions && <th className="text-right">COFINS</th>}
            {shows.reform && <th className="text-right">CBS</th>}
            {shows.reform && <th className="text-right">IBS estadual</th>}
            {shows.reform && <th className="text-right">IBS municipal</th>}
          </tr>
        </thead>
        <tbody>
          {items.map((item) => (
            <PreviewRow key={item.number} item={item} shows={shows} />
          ))}
        </tbody>
      </Table>
      <dl className="mt-5 grid grid-cols-2 gap-4 text-sm sm:grid-cols-4">
        <Total label="Produtos" value={preview.productsAmount} />
        <Total label="CBS" value={taxes.cbs} />
        <Total label="IBS" value={taxes.ibsState + taxes.ibsCity} />
        <Total label="Valor da nota" value={preview.totalAmount} />
      </dl>
    </Card>
  );
}

function PreviewRow({ item, shows }: { item: Item; shows: { contributions: boolean; share: boolean; reform: boolean } }) {
  const { icms, pis, cofins, interstateShare: share, ibsCbs } = item;
  return (
    <tr>
      <td>
        <p>{item.description}</p>
        <p className="font-mono text-xs text-muted">
          NCM {item.commodityCode}
          {ibsCbs && ` · CST ${ibsCbs.taxSituation} / ${ibsCbs.taxClassification}`}
        </p>
        <p className="tabular text-xs text-muted">
          {decimal(item.quantity)} {item.unit} × {money(item.unitPrice)}
        </p>
      </td>
      <td className="font-mono">{item.operationCode}</td>
      <td className="tabular text-right">{money(item.amount)}</td>
      <TaxCell amount={icms.amount} rate={icms.rate} fallback={`CST ${icms.taxSituation}`} />
      {shows.share && <TaxCell amount={share && share.value + share.fund} rate={share?.destinationRate} fallback="Não se aplica" />}
      {shows.contributions && <TaxCell amount={pis?.amount} rate={pis?.rate} fallback={pis && `CST ${pis.taxSituation}`} />}
      {shows.contributions && <TaxCell amount={cofins?.amount} rate={cofins?.rate} fallback={cofins && `CST ${cofins.taxSituation}`} />}
      {shows.reform &&
        [ibsCbs?.cbs, ibsCbs?.ibsState, ibsCbs?.ibsCity].map((portion, column) => (
          <TaxCell key={column} amount={portion?.amount} rate={portion?.effectiveRate} reduction={portion?.reduction} />
        ))}
    </tr>
  );
}

function TaxCell({ amount, rate, reduction, fallback = "—" }: { amount?: number; rate?: number; reduction?: number; fallback?: string }) {
  if (amount === undefined) return <td className="text-right text-xs whitespace-nowrap text-muted">{fallback}</td>;
  return (
    <td className="tabular text-right whitespace-nowrap">
      {money(amount)}
      <span className="block text-xs text-muted">
        {percent(rate)}
        {reduction ? `, já com ${percent(reduction)} de redução` : ""}
      </span>
    </td>
  );
}

function Total({ label, value }: { label: string; value: number }) {
  return (
    <div>
      <dt className="text-xs text-muted">{label}</dt>
      <dd className="tabular text-base font-semibold">{money(value)}</dd>
    </div>
  );
}
