"use server";

import { refresh } from "next/cache";
import { act, type ActionState } from "@/lib/action";
import { unwrap } from "@/lib/api/client";
import { formReader, oneOf } from "@/lib/form-data";

export async function saveServiceSettings(companyId: string, _: ActionState, form: FormData): Promise<ActionState> {
  const { text, digits, checked } = formReader(form);
  const nextNumber = digits("nextNumber");
  const environment = oneOf(["TEST", "PRODUCTION"], text("environment"), "TEST");
  const result = await act(form, async (client) =>
    unwrap(
      await client.PUT("/api/companies/{companyId}/service-settings", {
        params: { path: { companyId } },
        body: {
          municipalRegistration: text("municipalRegistration")?.replace(/[^0-9A-Za-z]/g, ""),
          series: Number(digits("series") ?? 1),
          nextNumber: nextNumber ? Number(nextNumber) : undefined,
          environment,
          microEntrepreneur: checked("microEntrepreneur"),
          sendsIssRate: checked("sendsIssRate"),
        },
      }),
    ),
  );
  if (!result.ok) return result;
  refresh();
  return {
    ok: true,
    message: environment === "PRODUCTION" ? "Dados salvos. As próximas NFS-e saem em produção, com valor fiscal." : "Dados salvos. As próximas NFS-e saem em teste, sem valor fiscal.",
  };
}

export async function saveSettings(companyId: string, _: ActionState, form: FormData): Promise<ActionState> {
  const { text, digits, checked } = formReader(form);
  const nextNumber = digits("nextNumber");
  const environment = oneOf(["TEST", "PRODUCTION"], text("environment"), "TEST");
  const result = await act(form, async (client) =>
    unwrap(
      await client.PUT("/api/companies/{companyId}/invoice-settings", {
        params: { path: { companyId } },
        body: {
          defaultProfileId: text("defaultProfileId"),
          // "ISENTO" ou só números: o contador costuma colar com pontos.
          stateRegistration: digits("stateRegistration") ?? text("stateRegistration")?.toUpperCase() ?? "",
          series: Number(digits("series") ?? 1),
          nextNumber: nextNumber ? Number(nextNumber) : undefined,
          environment,
          microEntrepreneur: checked("microEntrepreneur"),
          address: {
            street: text("street") ?? "",
            number: text("number") ?? "",
            complement: text("complement"),
            district: text("district") ?? "",
            city: text("city") ?? "",
            postalCode: digits("postalCode") ?? "",
          },
        },
      }),
    ),
  );
  if (!result.ok) return result;
  refresh();
  return {
    ok: true,
    message: environment === "PRODUCTION" ? "Dados salvos. As próximas notas saem em produção, com valor fiscal." : "Dados salvos. As próximas notas saem em homologação, sem valor fiscal.",
  };
}
