import { api, problemOf, unwrap } from "@/lib/api/client";
import { Alert, Badge } from "@/components/ui";

/** Consulta a SEFAZ na hora. Sem certificado não há consulta, e a tela já pede o certificado logo abaixo. */
export async function SefazStatus({ companyId }: { companyId: string }) {
  const client = await api();
  const result = await client.GET("/api/companies/{companyId}/sefaz-status", { params: { path: { companyId } } });
  const problem = problemOf(result);
  if (problem?.code === "EMI-014") return null;
  if (problem) {
    return (
      <Alert tone="warning" title="Não deu para consultar a SEFAZ agora.">
        {problem.detail}
      </Alert>
    );
  }
  const status = unwrap(result);
  const production = status.environment === "PRODUCTION";
  return (
    <div className="flex flex-wrap items-center gap-2 text-sm">
      <Badge tone={status.available ? "positive" : "danger"}>{status.available ? "SEFAZ no ar" : "SEFAZ fora do ar"}</Badge>
      <Badge tone={production ? "neutral" : "warning"}>{production ? "Produção" : "Homologação"}</Badge>
      <span className="text-muted">
        {status.simulated ? "Autorizador simulado: as notas não chegam à SEFAZ." : [status.state, status.code, status.reason].filter(Boolean).join(" · ")}
      </span>
    </div>
  );
}
